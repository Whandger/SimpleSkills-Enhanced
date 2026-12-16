package com.github.ob_yekt.simpleskills.summoning;

import com.github.ob_yekt.simpleskills.Skills;
import com.github.ob_yekt.simpleskills.managers.DatabaseManager;
import com.github.ob_yekt.simpleskills.managers.XPManager;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.phys.Vec3;

/**
 * Owns the player -> active shadow relation. One active shadow per player for now; the map holds a
 * single entry per owner, so multi-summon later only needs this map to hold a list.
 */
public final class ShadowSummonManager {
    private static final Map<UUID, UUID> ACTIVE = new HashMap<>();
    /** Server tick at which each player may summon again. */
    private static final Map<UUID, Long> COOLDOWN_UNTIL = new HashMap<>();
    private static final int DISMISS_COOLDOWN_TICKS = 40;

    /** Legião das Sombras (magia do Invocador): quantas sombras surgem e por quanto tempo ficam. */
    public static final int LEGION_SIZE = 10;
    public static final int LEGION_LIFETIME_TICKS = 200;
    /** Dono -> (sombra temporária -> tick do servidor em que ela some). Separado da sombra principal. */
    private static final Map<UUID, Map<UUID, Long>> LEGION = new HashMap<>();
    /** Duração da animação de saída de uma sombra da legião (afunda no chão encolhendo, soltando fumaça). */
    private static final int FADE_TICKS = 24;
    /** Sombras da legião saindo de cena: sem IA e invulneráveis até sumirem. */
    private static final Map<UUID, Fade> FADING = new HashMap<>();

    private record Fade(ServerLevel level, long start, double startY, double sink, double startScale) { }

    private ShadowSummonManager() {}

    public static Optional<Mob> active(ServerPlayer player) {
        UUID id = ACTIVE.get(player.getUUID());
        if (id == null) return Optional.empty();
        Entity entity = ((ServerLevel) player.level()).getEntity(id);
        if (entity instanceof Mob mob && mob instanceof ShadowSummonAccess shadow
                && shadow.simpleskills$isShadowSummon() && mob.isAlive()) return Optional.of(mob);
        ACTIVE.remove(player.getUUID());
        return Optional.empty();
    }

    private static Optional<ShadowSummonAccess> activeShadow(ServerPlayer player) {
        return active(player).map(entity -> (ShadowSummonAccess) entity);
    }

    public static void toggle(ServerPlayer player) {
        if (active(player).isPresent()) {
            dismiss(player, true);
        } else {
            summon(player);
        }
    }

    /**
     * The summon key: a shadow farther than {@code recallDistance} (or in another dimension) is called back to
     * its owner; a nearby one is dismissed; with none out, the equipped shadow is summoned.
     */
    public static void toggleOrRecall(ServerPlayer player) {
        Optional<Mob> active = active(player);
        if (active.isPresent()) {
            Mob shadow = active.get();
            double max = SummoningConfig.recallDistance;
            if (shadow.level() == player.level() && shadow.distanceToSqr(player) > max * max) {
                shadow.setTarget(null);
                if (shadow instanceof ShadowSummonEntity generic) generic.teleportToOwner(player);
                else ShadowSummonBehavior.teleportToOwner(shadow, player);
                ServerLevel level = (ServerLevel) shadow.level();
                level.playSound(null, shadow.getX(), shadow.getY(), shadow.getZ(), SoundEvents.ENDERMAN_TELEPORT,
                        SoundSource.PLAYERS, 0.5F, 0.6F);
                return;
            }
        }
        toggle(player);
    }

    public static void summon(ServerPlayer player) {
        if (active(player).isPresent()) return;
        if (!com.github.ob_yekt.simpleskills.managers.ConfigManager.isSummonsEnabled()) {
            player.sendSystemMessage(Component.translatable("summoning.simpleskills.disabled"), true);
            return;
        }
        String uuid = player.getStringUUID();
        long now = player.level().getServer().getTickCount();
        long ready = COOLDOWN_UNTIL.getOrDefault(player.getUUID(), 0L);
        if (now < ready) {
            player.sendSystemMessage(Component.translatable("summoning.simpleskills.summon.cooldown",
                    String.format(java.util.Locale.ROOT, "%.1f", (ready - now) / 20.0)), true);
            return;
        }

        DatabaseManager db = DatabaseManager.getInstance();
        String equipped = db.getEquippedShadow(uuid);
        if (equipped == null) {
            player.sendSystemMessage(Component.translatable("summoning.simpleskills.summon.none_equipped"), true);
            return;
        }
        ShadowRecord record = db.getShadow(uuid, equipped);
        Identifier id = Identifier.tryParse(equipped);
        Optional<EntityType<?>> type = id == null ? Optional.empty() : BuiltInRegistries.ENTITY_TYPE.getOptional(id);
        if (record == null || type.isEmpty()) {
            // The creature's mod was removed: keep the record, but it cannot be summoned.
            player.sendSystemMessage(Component.translatable("summoning.simpleskills.summon.unavailable", equipped), true);
            return;
        }

        ServerLevel level = (ServerLevel) player.level();
        int summoningLevel = XPManager.getSkillLevel(uuid, Skills.SUMMONING);
        Vec3 look = player.getLookAngle();
        Vec3 side = new Vec3(-look.z, 0, look.x).normalize();
        Vec3 pos = player.position().add(side.scale(1.6)).add(look.x * 0.6, 0, look.z * 0.6);
        Mob shadow = spawnShadow(player, level, type.get(), record, summoningLevel, pos);
        if (shadow == null) return;
        ACTIVE.put(player.getUUID(), shadow.getUUID());

        level.playSound(null, shadow.getX(), shadow.getY(), shadow.getZ(), SoundEvents.EVOKER_PREPARE_SUMMON,
                SoundSource.PLAYERS, 0.9F, 0.7F);
        level.playSound(null, shadow.getX(), shadow.getY(), shadow.getZ(), SoundEvents.WARDEN_EMERGE,
                SoundSource.PLAYERS, 0.5F, 1.6F);
        ShadowAuraEntity.burst(level, shadow.position().add(0, 0.2, 0), 30, 0.5);
        sendStatus(player);
    }

    /** Creates, configures and adds one shadow of the given record at pos (falls back to the owner's feet). */
    private static Mob spawnShadow(ServerPlayer player, ServerLevel level, EntityType<?> type, ShadowRecord record,
                                   int summoningLevel, Vec3 pos) {
        Entity created = type.create(level, EntitySpawnReason.MOB_SUMMONED);
        Mob shadow = created instanceof Mob mob ? mob : ShadowSummonEntity.TYPE.create(level, EntitySpawnReason.MOB_SUMMONED);
        if (shadow == null) return null;
        shadow.snapTo(pos.x, player.getY(), pos.z, player.getYRot(), 0.0F);
        if (created instanceof Mob nativeMob) {
            nativeMob.finalizeSpawn(level, level.getCurrentDifficultyAt(nativeMob.blockPosition()),
                    EntitySpawnReason.MOB_SUMMONED, null);
            // Vanilla spawning may roll a baby (and a chicken mount for baby zombies); the shadow is the adult
            // creature the player killed.
            Entity mount = nativeMob.getVehicle();
            if (mount != null) {
                nativeMob.stopRiding();
                mount.discard();
            }
            nativeMob.setBaby(false);
        }
        ((ShadowSummonAccess) shadow).simpleskills$configure(player, type, record, summoningLevel, originalSpeed(type));
        if (!level.noCollision(shadow)) {
            shadow.snapTo(player.getX(), player.getY(), player.getZ(), player.getYRot(), 0.0F);
        }
        level.addFreshEntity(shadow);
        return shadow;
    }

    // ------------------------------------------------------------------ Legion of Shadows

    /**
     * Legião das Sombras: as {@link #LEGION_SIZE} sombras mais fortes da coleção (maior Mob Power Score) surgem
     * em círculo em volta do dono por {@link #LEGION_LIFETIME_TICKS}. Não mexem na sombra principal nem na recarga
     * dela; uma nova conjuração substitui a legião anterior. Retorna quantas surgiram (0 = coleção vazia).
     */
    public static int summonLegion(ServerPlayer player) {
        dismissLegion(player, false);
        String uuid = player.getStringUUID();
        List<ShadowRecord> records = new ArrayList<>(DatabaseManager.getInstance().getShadows(uuid));
        records.sort(Comparator.comparingDouble(ShadowRecord::power).reversed());
        ServerLevel level = (ServerLevel) player.level();
        int summoningLevel = XPManager.getSkillLevel(uuid, Skills.SUMMONING);
        long expires = (long) level.getServer().getTickCount() + LEGION_LIFETIME_TICKS;
        int planned = Math.min(LEGION_SIZE, records.size());
        Map<UUID, Long> legion = new HashMap<>();
        for (ShadowRecord record : records) {
            if (legion.size() >= LEGION_SIZE) break;
            Identifier id = Identifier.tryParse(record.mobId());
            Optional<EntityType<?>> type = id == null ? Optional.empty() : BuiltInRegistries.ENTITY_TYPE.getOptional(id);
            if (type.isEmpty()) continue;
            double angle = Math.PI * 2.0 * legion.size() / Math.max(1, planned) + Math.toRadians(player.getYRot());
            double radius = 2.4 + (legion.size() % 2) * 0.9;
            Vec3 pos = player.position().add(Math.cos(angle) * radius, 0, Math.sin(angle) * radius);
            Mob shadow = spawnShadow(player, level, type.get(), record, summoningLevel, pos);
            if (shadow == null) continue;
            legion.put(shadow.getUUID(), expires);
            ShadowAuraEntity.burst(level, shadow.position().add(0, 0.2, 0), 22, 0.45);
        }
        if (legion.isEmpty()) return 0;
        LEGION.put(player.getUUID(), legion);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.EVOKER_PREPARE_SUMMON,
                SoundSource.PLAYERS, 1.1F, 0.55F);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.WARDEN_EMERGE,
                SoundSource.PLAYERS, 0.7F, 1.3F);
        return legion.size();
    }

    public static boolean isLegion(Mob shadow) {
        ShadowSummonAccess access = (ShadowSummonAccess) shadow;
        UUID owner = access.simpleskills$ownerUuid();
        Map<UUID, Long> legion = owner == null ? null : LEGION.get(owner);
        return legion != null && legion.containsKey(shadow.getUUID());
    }

    /** Some com a legião do jogador (fim do tempo, nova conjuração, desconexão). */
    public static void dismissLegion(ServerPlayer player, boolean withEffects) {
        Map<UUID, Long> legion = LEGION.remove(player.getUUID());
        if (legion == null) return;
        for (UUID id : legion.keySet()) {
            Entity entity = ((ServerLevel) player.level()).getEntity(id);
            if (entity instanceof Mob mob) fadeOut(mob, withEffects);
        }
    }

    /**
     * Saída da sombra da legião. Com efeitos, ela para, fica invulnerável e afunda no chão encolhendo durante
     * {@link #FADE_TICKS}, soltando fumaça de sombra, e só então some (ver {@link #tickFading}); sem efeitos
     * (nova conjuração, desconexão) some na hora.
     */
    private static void fadeOut(Mob shadow, boolean withEffects) {
        if (!withEffects || !(shadow.level() instanceof ServerLevel level) || FADING.containsKey(shadow.getUUID())) {
            FADING.remove(shadow.getUUID());
            shadow.discard();
            return;
        }
        shadow.setNoAi(true);
        shadow.setNoGravity(true);
        shadow.noPhysics = true;
        shadow.setDeltaMovement(Vec3.ZERO);
        shadow.getNavigation().stop();
        var scale = shadow.getAttribute(Attributes.SCALE);
        FADING.put(shadow.getUUID(), new Fade(level, level.getServer().getTickCount(), shadow.getY(),
                shadow.getBbHeight() * 0.9, scale == null ? 1.0 : scale.getBaseValue()));
        ShadowAuraEntity.burst(level, shadow.position().add(0, 0.1, 0), 14, 0.5);
        level.playSound(null, shadow.getX(), shadow.getY(), shadow.getZ(), SoundEvents.SOUL_ESCAPE.value(),
                SoundSource.PLAYERS, 0.6F, 0.8F);
    }

    private static void tickFading(long now) {
        if (FADING.isEmpty()) return;
        Iterator<Map.Entry<UUID, Fade>> it = FADING.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Fade> entry = it.next();
            Fade fade = entry.getValue();
            if (!(fade.level().getEntity(entry.getKey()) instanceof Mob shadow) || shadow.isRemoved()) {
                it.remove();
                continue;
            }
            double p = Math.min(1.0, (now - fade.start()) / (double) FADE_TICKS);
            double eased = p * p;
            shadow.setDeltaMovement(Vec3.ZERO);
            shadow.setPos(shadow.getX(), fade.startY() - fade.sink() * eased, shadow.getZ());
            ShadowSummonBehavior.setBase(shadow, Attributes.SCALE, fade.startScale() * (1.0 - 0.55 * eased));
            ServerLevel level = fade.level();
            if ((now - fade.start()) % 2 == 0) {
                ShadowAuraEntity.burst(level, new Vec3(shadow.getX(), fade.startY() + 0.1, shadow.getZ()), 3, 0.45);
                level.sendParticles(ParticleTypes.SQUID_INK, shadow.getX(), fade.startY() + 0.15, shadow.getZ(),
                        2, 0.35, 0.05, 0.35, 0.01);
                level.sendParticles(ParticleTypes.REVERSE_PORTAL, shadow.getX(), shadow.getY() + shadow.getBbHeight() * 0.6,
                        shadow.getZ(), 3, 0.25, 0.3, 0.25, 0.02);
            }
            if (p >= 1.0) {
                it.remove();
                ShadowAuraEntity.burst(level, new Vec3(shadow.getX(), fade.startY() + 0.2, shadow.getZ()), 10, 0.4);
                level.sendParticles(ParticleTypes.LARGE_SMOKE, shadow.getX(), fade.startY() + 0.2, shadow.getZ(),
                        4, 0.3, 0.1, 0.3, 0.01);
                shadow.discard();
            }
        }
    }

    /** True enquanto a sombra faz a animação de saída da legião. */
    public static boolean isFading(Mob shadow) {
        return FADING.containsKey(shadow.getUUID());
    }

    /** Fim do tempo das sombras da legião e animações de saída (chamado a cada tick do servidor). */
    public static void tickLegions(MinecraftServer server) {
        long now = server.getTickCount();
        tickFading(now);
        // Summons turned off in the O menu: every summon and Legion fades out.
        if (now % 20 == 0 && !com.github.ob_yekt.simpleskills.managers.ConfigManager.isSummonsEnabled()) {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                if (active(player).isPresent()) dismiss(player, true);
                dismissLegion(player, true);
            }
        }
        if (LEGION.isEmpty()) return;
        Iterator<Map.Entry<UUID, Map<UUID, Long>>> owners = LEGION.entrySet().iterator();
        while (owners.hasNext()) {
            Map.Entry<UUID, Map<UUID, Long>> entry = owners.next();
            ServerPlayer owner = server.getPlayerList().getPlayer(entry.getKey());
            Iterator<Map.Entry<UUID, Long>> shadows = entry.getValue().entrySet().iterator();
            while (shadows.hasNext()) {
                Map.Entry<UUID, Long> shadow = shadows.next();
                if (now < shadow.getValue()) continue;
                shadows.remove();
                if (owner != null && ((ServerLevel) owner.level()).getEntity(shadow.getKey()) instanceof Mob mob) {
                    fadeOut(mob, true);
                }
            }
            if (entry.getValue().isEmpty()) owners.remove();
        }
    }

    // ------------------------------------------------------------------ Shadow Mend

    /**
     * Sombra que a Cura de Sombra deve curar: a sombra do jogador na mira (até {@code range} blocos); sem nenhuma
     * na mira, a mais ferida (em proporção da vida) dentro do alcance. Null se nenhuma precisa de cura.
     */
    public static Mob mendTarget(ServerPlayer player, double range) {
        ServerLevel level = (ServerLevel) player.level();
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        List<Mob> own = level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(range),
                mob -> mob.isAlive() && mob instanceof ShadowSummonAccess access && access.simpleskills$isShadowSummon()
                        && player.getUUID().equals(access.simpleskills$ownerUuid()));
        Mob aimed = null;
        double best = Double.MAX_VALUE;
        for (Mob mob : own) {
            Optional<Vec3> hit = mob.getBoundingBox().inflate(0.3).clip(eye, eye.add(look.scale(range)));
            if (hit.isPresent() && hit.get().distanceToSqr(eye) < best) {
                best = hit.get().distanceToSqr(eye);
                aimed = mob;
            }
        }
        if (aimed != null && aimed.getHealth() < aimed.getMaxHealth()) return aimed;
        Mob wounded = null;
        float lowest = 1.0F;
        for (Mob mob : own) {
            float fraction = mob.getHealth() / Math.max(1.0F, mob.getMaxHealth());
            if (fraction < lowest) {
                lowest = fraction;
                wounded = mob;
            }
        }
        return wounded;
    }

    /** Cura de Sombra: fração da vida máxima da sombra, crescendo com o nível de Summoning (30% -> ~70%). */
    public static float mendFraction(int summoningLevel) {
        return 0.30F + Math.max(0, Math.min(99, summoningLevel) - 1) * 0.004F;
    }

    /** Movement speed of the original creature (default attribute), used to keep its pace recognisable. */
    @SuppressWarnings("unchecked")
    static double originalSpeed(EntityType<?> type) {
        try {
            AttributeSupplier supplier = DefaultAttributes.getSupplier((EntityType<? extends LivingEntity>) type);
            if (supplier.hasAttribute(Attributes.MOVEMENT_SPEED)) return supplier.getValue(Attributes.MOVEMENT_SPEED);
        } catch (RuntimeException ignored) {
            // Non-living or modded type without default attributes.
        }
        return 0.25;
    }

    public static void dismiss(ServerPlayer player, boolean withEffects) {
        Optional<Mob> shadow = active(player);
        // Vida que faltava na hora de dispensar: dispensar ferida não pode virar uma cura instantânea.
        float missing = shadow.map(s -> 1.0F - s.getHealth() / Math.max(1.0F, s.getMaxHealth())).orElse(0.0F);
        ACTIVE.remove(player.getUUID());
        shadow.ifPresent(s -> {
            if (withEffects && s.level() instanceof ServerLevel level) {
                ShadowAuraEntity.burst(level, s.position().add(0, s.getBbHeight() * 0.5, 0), 24, 0.4);
                level.playSound(null, s.getX(), s.getY(), s.getZ(), SoundEvents.SOUL_ESCAPE.value(),
                        SoundSource.PLAYERS, 1.0F, 0.9F);
            }
            s.discard();
        });
        if (withEffects) {
            long now = player.level().getServer().getTickCount();
            // Recarga proporcional à vida perdida, até a recarga cheia de sombra destruída (nunca menos de 2 s).
            int level = XPManager.getSkillLevel(player.getStringUUID(), Skills.SUMMONING);
            int cooldown = Math.max(DISMISS_COOLDOWN_TICKS,
                    Math.round(Math.clamp(missing, 0.0F, 1.0F) * SummoningBalance.summonCooldownTicks(level)));
            COOLDOWN_UNTIL.merge(player.getUUID(), now + cooldown, Math::max);
            if (cooldown > DISMISS_COOLDOWN_TICKS) {
                player.sendSystemMessage(Component.translatable("summoning.simpleskills.summon.dismissed_wounded",
                        String.format(java.util.Locale.ROOT, "%.1f", cooldown / 20.0)), true);
            }
        }
        sendStatus(player);
    }

    /** Re-applies the equipped shadow (after an equip or appearance change). */
    public static void refresh(ServerPlayer player) {
        Optional<Mob> shadow = active(player);
        if (shadow.isEmpty()) return;
        String equipped = DatabaseManager.getInstance().getEquippedShadow(player.getStringUUID());
        if (equipped == null) {
            dismiss(player, true);
            return;
        }
        ShadowSummonAccess access = (ShadowSummonAccess) shadow.get();
        if (!equipped.equals(access.simpleskills$mobId())) {
            dismiss(player, true);
            COOLDOWN_UNTIL.remove(player.getUUID());
            summon(player);
            return;
        }
        ShadowRecord record = DatabaseManager.getInstance().getShadow(player.getStringUUID(), equipped);
        if (record != null) access.simpleskills$setAppearance(ShadowAppearance.byId(record.appearance()));
    }

    public static void onShadowDestroyed(Mob shadow) {
        ShadowSummonAccess access = (ShadowSummonAccess) shadow;
        UUID owner = access.simpleskills$ownerUuid();
        if (owner == null) return;
        if (FADING.remove(shadow.getUUID()) != null) return; // legião saindo de cena
        // Sombra da legião: só sai da lista; não dá recarga nem aviso de sombra principal destruída.
        Map<UUID, Long> legion = LEGION.get(owner);
        if (legion != null && legion.remove(shadow.getUUID()) != null) {
            if (legion.isEmpty()) LEGION.remove(owner);
            return;
        }
        ACTIVE.remove(owner, shadow.getUUID());
        ServerPlayer player = access.simpleskills$ownerPlayer();
        if (player == null) return;
        int level = XPManager.getSkillLevel(player.getStringUUID(), Skills.SUMMONING);
        int cooldown = SummoningBalance.summonCooldownTicks(level);
        COOLDOWN_UNTIL.put(owner, (long) player.level().getServer().getTickCount() + cooldown);
        player.sendSystemMessage(Component.translatable("summoning.simpleskills.summon.destroyed",
                cooldown / 20), true);
        sendStatus(player);
    }

    static void onOwnerLost(Mob shadow) {
        ShadowSummonAccess access = (ShadowSummonAccess) shadow;
        UUID owner = access.simpleskills$ownerUuid();
        FADING.remove(shadow.getUUID());
        if (owner != null) {
            ACTIVE.remove(owner, shadow.getUUID());
            Map<UUID, Long> legion = LEGION.get(owner);
            if (legion != null && legion.remove(shadow.getUUID()) != null && legion.isEmpty()) LEGION.remove(owner);
        }
        if (shadow.level() instanceof ServerLevel level) {
            ShadowAuraEntity.burst(level, shadow.position().add(0, 0.5, 0), 16, 0.3);
        }
        shadow.discard();
        ServerPlayer player = access.simpleskills$ownerPlayer();
        if (player != null) sendStatus(player);
    }

    public static void onDisconnect(ServerPlayer player) {
        ShadowCommands.onDisconnect(player);
        active(player).ifPresent(Entity::discard);
        ACTIVE.remove(player.getUUID());
        dismissLegion(player, false);
    }

    public static void clearAll() {
        ShadowCommands.clearAll();
        ACTIVE.clear();
        LEGION.clear();
        FADING.clear();
        COOLDOWN_UNTIL.clear();
    }

    public static void sendStatus(ServerPlayer player) {
        if (!ServerPlayNetworking.canSend(player, SummonStatusPayload.TYPE)) return;
        Optional<Mob> shadow = active(player);
        Optional<ShadowSummonAccess> access = activeShadow(player);
        MinecraftServer server = player.level().getServer();
        long remaining = Math.max(0L, COOLDOWN_UNTIL.getOrDefault(player.getUUID(), 0L) - server.getTickCount());
        ServerPlayNetworking.send(player, new SummonStatusPayload(
                shadow.map(Entity::getId).orElse(-1),
                access.map(ShadowSummonAccess::simpleskills$mobId).orElse(""),
                (int) remaining));
    }
}
