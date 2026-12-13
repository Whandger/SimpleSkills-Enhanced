package com.github.ob_yekt.simpleskills.summoning;

import com.github.ob_yekt.simpleskills.Skills;
import com.github.ob_yekt.simpleskills.managers.DatabaseManager;
import com.github.ob_yekt.simpleskills.managers.XPManager;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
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
        Entity created = type.get().create(level, EntitySpawnReason.MOB_SUMMONED);
        Mob shadow = created instanceof Mob mob ? mob : ShadowSummonEntity.TYPE.create(level, EntitySpawnReason.MOB_SUMMONED);
        if (shadow == null) return;
        int summoningLevel = XPManager.getSkillLevel(uuid, Skills.SUMMONING);
        Vec3 look = player.getLookAngle();
        Vec3 side = new Vec3(-look.z, 0, look.x).normalize();
        Vec3 pos = player.position().add(side.scale(1.6)).add(look.x * 0.6, 0, look.z * 0.6);
        shadow.snapTo(pos.x, player.getY(), pos.z, player.getYRot(), 0.0F);
        if (created instanceof Mob nativeMob) {
            nativeMob.finalizeSpawn(level, level.getCurrentDifficultyAt(nativeMob.blockPosition()),
                    EntitySpawnReason.MOB_SUMMONED, null);
        }
        ((ShadowSummonAccess) shadow).simpleskills$configure(player, type.get(), record, summoningLevel, originalSpeed(type.get()));
        if (!level.noCollision(shadow)) {
            shadow.snapTo(player.getX(), player.getY(), player.getZ(), player.getYRot(), 0.0F);
        }
        level.addFreshEntity(shadow);
        ACTIVE.put(player.getUUID(), shadow.getUUID());

        level.playSound(null, shadow.getX(), shadow.getY(), shadow.getZ(), SoundEvents.EVOKER_PREPARE_SUMMON,
                SoundSource.PLAYERS, 0.9F, 0.7F);
        level.playSound(null, shadow.getX(), shadow.getY(), shadow.getZ(), SoundEvents.WARDEN_EMERGE,
                SoundSource.PLAYERS, 0.5F, 1.6F);
        ShadowAuraEntity.burst(level, shadow.position().add(0, 0.2, 0), 30, 0.5);
        sendStatus(player);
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
            COOLDOWN_UNTIL.merge(player.getUUID(), now + DISMISS_COOLDOWN_TICKS, Math::max);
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

    static void onShadowDestroyed(Mob shadow) {
        ShadowSummonAccess access = (ShadowSummonAccess) shadow;
        UUID owner = access.simpleskills$ownerUuid();
        if (owner == null) return;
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
        if (owner != null) ACTIVE.remove(owner, shadow.getUUID());
        if (shadow.level() instanceof ServerLevel level) {
            ShadowAuraEntity.burst(level, shadow.position().add(0, 0.5, 0), 16, 0.3);
        }
        shadow.discard();
        ServerPlayer player = access.simpleskills$ownerPlayer();
        if (player != null) sendStatus(player);
    }

    public static void onDisconnect(ServerPlayer player) {
        active(player).ifPresent(Entity::discard);
        ACTIVE.remove(player.getUUID());
    }

    public static void clearAll() {
        ACTIVE.clear();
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
