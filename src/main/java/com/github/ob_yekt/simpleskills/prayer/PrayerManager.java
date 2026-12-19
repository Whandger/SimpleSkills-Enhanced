package com.github.ob_yekt.simpleskills.prayer;

import com.github.ob_yekt.simpleskills.Skills;
import com.github.ob_yekt.simpleskills.abyss.item.CrimsonRuneItem;
import com.github.ob_yekt.simpleskills.aetherial.item.AngelicRuneItem;
import com.github.ob_yekt.simpleskills.managers.DatabaseManager;
import com.github.ob_yekt.simpleskills.managers.XPManager;
import com.github.ob_yekt.simpleskills.prayer.grimoire.GrimoireRunes;
import com.github.ob_yekt.simpleskills.settings.PlayerMinigamePrefs;
import com.github.ob_yekt.simpleskills.summoning.ShadowSummonManager;
import com.github.ob_yekt.simpleskills.summoning.MobPowerEvaluator;
import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Server-authoritative Prayer progression, loadout, cooldowns, and synchronized
 * cast loop.
 */
public final class PrayerManager {
    private static final Map<UUID, Map<String, Long>> COOLDOWNS = new ConcurrentHashMap<>();
    /** Fractional hit XP is accumulated so splitting one spell across many impacts does not lose XP to rounding. */
    private static final Map<UUID, Double> HIT_XP_REMAINDER = new ConcurrentHashMap<>();

    /**
     * Verdadeiro só enquanto um golpe de magia do Prayer está sendo aplicado. O evento de dano
     * usa essa marca para não conceder XP de combate (Slaying/Ranged) por magia; o XP de Prayer
     * é concedido separadamente somente quando um golpe realmente acerta uma criatura.
     */
    private static final ThreadLocal<Boolean> APPLYING_PRAYER_DAMAGE = ThreadLocal.withInitial(() -> false);

    public static boolean isApplyingPrayerDamage() {
        return APPLYING_PRAYER_DAMAGE.get();
    }

    private PrayerManager() {
    }

    /** XP por cast válido, ponderada pelo cooldown efetivo aplicado no servidor. */
    public static int castXp(PrayerAbility ability, int prayerLevel) {
        return PrayerScaling.castXp(ability, prayerLevel);
    }

    public static int castXp(PrayerAbility ability, int prayerLevel, int effectiveCooldownTicks) {
        return PrayerScaling.castXp(ability, prayerLevel, effectiveCooldownTicks);
    }

    private static int effectiveCooldownTicks(ServerPlayer player, PrayerAbility ability, int level) {
        int cooldown = PrayerScaling.cooldownTicks(ability, level);
        if (com.github.ob_yekt.simpleskills.crafting.CraftingEquipmentManager.hasActivePerk(player, "arcane_mastery")) {
            cooldown = Math.max(20, Math.round(cooldown * 0.85F));
        }
        return cooldown;
    }

    /** Returns the XP fraction for one successful hit against a real mob. */
    public static double prayerHitXp(ServerPlayer player, LivingEntity victim, PrayerAbility ability,
                                     int level, int effectiveCooldownTicks, float hitShare) {
        if (player == null || !player.isAlive() || !(victim instanceof Mob)
                || !MobPowerEvaluator.isEligible(victim)
                || ability == null || ability.usesSummoningLevel()) {
            return 0.0;
        }
        return PrayerScaling.hitXp(ability, level, effectiveCooldownTicks, hitShare);
    }

    /** Add a batch of successful-hit XP once per impact, avoiding one notification/database update per AoE target. */
    public static void awardPrayerXp(ServerPlayer player, double earned) {
        if (player == null || !player.isAlive() || !Double.isFinite(earned) || earned <= 0.0) return;
        double total = earned + HIT_XP_REMAINDER.getOrDefault(player.getUUID(), 0.0);
        int wholeXp = (int) Math.floor(total);
        HIT_XP_REMAINDER.put(player.getUUID(), total - wholeXp);
        if (wholeXp > 0) XPManager.addXPWithNotification(player, Skills.PRAYER, wholeXp);
    }

    /** Convenience for single projectile hits (e.g. one Light Spear). */
    public static void awardPrayerHitXp(ServerPlayer player, LivingEntity victim, PrayerAbility ability,
                                        int level, int effectiveCooldownTicks, float hitShare) {
        awardPrayerXp(player, prayerHitXp(player, victim, ability, level, effectiveCooldownTicks, hitShare));
    }

    public static void registerPayloads() {
        PayloadTypeRegistry.serverboundPlay().register(PrayerActionPayload.TYPE, PrayerActionPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(PrayerMenuDataPayload.TYPE, PrayerMenuDataPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(PrayerCooldownPayload.TYPE, PrayerCooldownPayload.CODEC);
    }

    public static void registerReceivers() {
        ServerPlayNetworking.registerGlobalReceiver(PrayerActionPayload.TYPE,
                (payload, context) -> context.server().execute(() -> handle(context.player(), payload)));

        // Ao entrar no mundo, envia o estado atual da roda. Sem isso o cliente não conhece a magia
        // equipada até abrir um menu, e a tecla de conjurar não faz nada.
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayer player = handler.getPlayer();
            if (player != null) server.execute(() -> {
                sendMenu(player);
                sendActiveCooldowns(player);
            });
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            ServerPlayer player = handler.getPlayer();
            if (player != null) HIT_XP_REMAINDER.remove(player.getUUID());
        });
    }

    private static void handle(ServerPlayer player, PrayerActionPayload payload) {
        if (payload == null || payload.value().length() > 64)
            return;
        // Jogador morto não troca slot, não equipa e não conjura (cura/teleporte/XP em corpo).
        // OPEN é respondido mesmo assim: o cliente recebe a resposta, zera o pedido
        // pendente e não abre tela com o jogador morto. Sem resposta, o pedido ficaria preso.
        if (!player.isAlive() && payload.action() != PrayerActionPayload.OPEN)
            return;
        DatabaseManager db = DatabaseManager.getInstance();
        String uuid = player.getStringUUID();
        db.ensurePlayerInitialized(uuid);
        switch (payload.action()) {
            case PrayerActionPayload.EQUIP_TO_SLOT -> {
                int sep = payload.value().indexOf(':');
                if (sep < 0)
                    return;
                int slot;
                try {
                    slot = Integer.parseInt(payload.value().substring(0, sep));
                } catch (NumberFormatException ignored) {
                    return;
                }
                if (slot < 0 || slot >= PrayerLoadout.SLOTS)
                    return;
                PrayerAbility ability = find(payload.value().substring(sep + 1));
                int level = ability == null ? 0 : abilityLevel(uuid, ability);
                if (ability == null || !ability.isUnlocked(level, db.hasAngelicRuneUnlocked(uuid), db.hasDefeatedSeraphim(uuid))
                        || ability.specialization() != PrayerSpecialization.fromId(db.getPrayerSpecialization(uuid))) {
                    player.sendSystemMessage(Component.translatable("gui.simpleskills.prayer.unavailable"), true);
                    return;
                }
                List<String> loadout = readLoadout(db.getPrayerLoadout(uuid));
                for (int i = 0; i < loadout.size(); i++) {
                    if (ability.id().equals(loadout.get(i)))
                        loadout.set(i, "");
                }
                loadout.set(slot, ability.id());
                db.setPrayerLoadout(uuid, writeLoadout(loadout));
                db.setPrayerActiveSlot(uuid, slot);
                sendMenu(player);
            }
            case PrayerActionPayload.OPEN -> sendMenu(player);
            case PrayerActionPayload.SELECT_SPECIALIZATION -> {
                PrayerSpecialization selected = PrayerSpecialization.fromId(payload.value());
                // Uma roda só: a aba muda apenas quais magias aparecem para colocar nos espaços.
                db.setPrayerSpecialization(uuid, selected.id());
                sendMenu(player);
            }
            case PrayerActionPayload.EQUIP -> {
                PrayerAbility ability = find(payload.value());
                int level = ability == null ? 0 : abilityLevel(uuid, ability);
                if (ability == null || !ability.isUnlocked(level, db.hasAngelicRuneUnlocked(uuid), db.hasDefeatedSeraphim(uuid))
                        || ability.specialization() != PrayerSpecialization.fromId(db.getPrayerSpecialization(uuid))) {
                    player.sendSystemMessage(Component.translatable("gui.simpleskills.prayer.unavailable"), true);
                    return;
                }
                // Coloca no espaço ativo sem apagar as outras magias (ver PrayerLoadout.place).
                int slot = db.getPrayerActiveSlot(uuid);
                List<String> loadout = readLoadout(db.getPrayerLoadout(uuid));
                String replaced = PrayerLoadout.place(loadout, slot, ability.id());
                db.setPrayerLoadout(uuid, writeLoadout(loadout));
                sendMenu(player);
                PrayerAbility replacedAbility = find(replaced);
                if (replacedAbility != null) {
                    player.sendSystemMessage(Component.translatable("gui.simpleskills.prayer.replaced",
                            Component.translatable(ability.translationKey()),
                            Component.translatable(replacedAbility.translationKey()), slot + 1), true);
                } else {
                    player.sendSystemMessage(Component.translatable("gui.simpleskills.prayer.equip_success",
                            Component.translatable(ability.translationKey())), true);
                }
            }
            case PrayerActionPayload.SELECT_SLOT -> {
                try {
                    int slot = Integer.parseInt(payload.value());
                    if (slot < 0 || slot >= PrayerLoadout.SLOTS)
                        return;
                    db.setPrayerActiveSlot(uuid, slot);
                    sendMenu(player);
                } catch (NumberFormatException ignored) {
                }
            }
            // Magias só saem pelo Grimório (GRIMOIRE_CAST); o CAST antigo (tecla / runas) foi removido.
            case PrayerActionPayload.GRIMOIRE_CAST -> castFromGrimoire(player, payload.value());
            case PrayerActionPayload.GRIMOIRE_RUNE -> {
                try {
                    GrimoireRunes.toggle(player, Integer.parseInt(payload.value()));
                } catch (NumberFormatException ignored) {
                }
            }
            default -> {
            }
        }
    }

    private static boolean isShieldStack(ItemStack stack) {
        return !stack.isEmpty() && (stack.getItem() instanceof ShieldItem || stack.has(DataComponents.BLOCKS_ATTACKS));
    }

    private static boolean isHoldingShield(Player player) {
        return isShieldStack(player.getMainHandItem()) || isShieldStack(player.getOffhandItem());
    }

    private static boolean isUsingOrBlockingWithShield(Player player) {
        return player.isBlocking() || (player.isUsingItem() && isShieldStack(player.getUseItem()));
    }

    /**
     * Clique direito com o Grimório na mão principal: a página aberta é um espaço da roda. O espaço
     * vira o ativo (a HUD e a roda acompanham) e a magia dele é conjurada pelo fluxo normal de cast,
     * que valida desbloqueio, recarga e aplica os bônus de runa uma única vez.
     */
    private static void castFromGrimoire(ServerPlayer player, String value) {
        if (!GrimoireRunes.isGrimoire(player.getMainHandItem()) || isUsingOrBlockingWithShield(player))
            return;
        int sep = value.indexOf(':');
        if (sep < 0)
            return;
        int slot;
        try {
            slot = Integer.parseInt(value.substring(0, sep));
        } catch (NumberFormatException ignored) {
            return;
        }
        if (slot < 0 || slot >= PrayerLoadout.SLOTS)
            return;
        String abilityId = value.substring(sep + 1);
        DatabaseManager db = DatabaseManager.getInstance();
        String uuid = player.getStringUUID();
        List<String> loadout = readLoadout(db.getPrayerLoadout(uuid));
        if (abilityId.isBlank() || !abilityId.equals(loadout.get(slot))) {
            // Página desatualizada (o loadout mudou): reenvia o estado para o cliente se corrigir.
            sendMenu(player);
            return;
        }
        if (db.getPrayerActiveSlot(uuid) != slot) {
            db.setPrayerActiveSlot(uuid, slot);
            sendMenu(player);
        }
        cast(player, abilityId);
    }

    /** Recargas ainda ativas (ex.: após reconectar), para a HUD e as páginas do Grimório. */
    private static void sendActiveCooldowns(ServerPlayer player) {
        Map<String, Long> cooldowns = COOLDOWNS.get(player.getUUID());
        if (cooldowns == null || !ServerPlayNetworking.canSend(player, PrayerCooldownPayload.TYPE))
            return;
        long now = player.level().getGameTime();
        for (Map.Entry<String, Long> entry : cooldowns.entrySet()) {
            long remaining = entry.getValue() - now;
            if (remaining > 0)
                ServerPlayNetworking.send(player, new PrayerCooldownPayload(entry.getKey(), (int) Math.min(72_000, remaining)));
        }
    }

    private static void cast(ServerPlayer player, String abilityId) {
        DatabaseManager db = DatabaseManager.getInstance();
        String uuid = player.getStringUUID();
        int activeSlot = db.getPrayerActiveSlot(uuid);
        List<String> loadout = readLoadout(db.getPrayerLoadout(uuid));
        if (!abilityId.equals(loadout.get(activeSlot)))
            return;
        PrayerAbility ability = find(abilityId);
        if (ability == null)
            return;
        if (ability.usesSummoningLevel()
                && !com.github.ob_yekt.simpleskills.managers.ConfigManager.isSummonsEnabled()) {
            player.sendSystemMessage(Component.translatable("summoning.simpleskills.disabled"), true);
            return;
        }
        // Nível da escola da magia: Summoning para o Invocador, Prayer para as outras.
        int level = abilityLevel(uuid, ability);
        if (!ability.isUnlocked(level, db.hasAngelicRuneUnlocked(uuid), db.hasDefeatedSeraphim(uuid)))
            return;
        long now = player.level().getGameTime();
        long readyAt = COOLDOWNS.computeIfAbsent(player.getUUID(), ignored -> new ConcurrentHashMap<>())
                .getOrDefault(ability.id(), 0L);
        // O Grimório conta como foco, igual às runas: segurá-lo não bloqueia a conjuração.
        boolean runeInMainHand = player.getMainHandItem().getItem() instanceof CrimsonRuneItem
                || player.getMainHandItem().getItem() instanceof AngelicRuneItem
                || GrimoireRunes.isGrimoire(player.getMainHandItem());
        boolean holdingAnyRune = CrimsonRuneItem.isHeldBy(player) || AngelicRuneItem.isHeldBy(player);
        if (now < readyAt
                || (!player.getMainHandItem().isEmpty() && !runeInMainHand)
                || isUsingOrBlockingWithShield(player)
                || (holdingAnyRune && isHoldingShield(player)))
            return;

        // Store the actual cooldown once per cast; delayed/projectile impacts use the same value even
        // if the player changes equipment before the spell lands.
        int cooldown = effectiveCooldownTicks(player, ability, level);
        ServerLevel serverLevel = (ServerLevel) player.level();
        float scaling = PrayerScaling.damageScale(level);
        Vec3 castStart = player.position();
        boolean friendlyFire = PlayerMinigamePrefs.isPrayerFriendlyFireOn(player.getUUID());
        boolean allowPlayerTargeting = friendlyFire || ability == PrayerAbility.SACRED_HEALING;
        PrayerTargeting.Aim aim = PrayerTargeting.aim(player, spellRange(player), allowPlayerTargeting);
        LivingEntity target = aim.entity();
        Vec3 castPoint = aim.point();
        // Aimbot desligado (tecla O > Oração): mira livre. A magia vai até o ponto da mira, sem travar
        // nem perseguir ninguém, e não precisa de inimigo; o dano sai em quem estiver lá no impacto.
        boolean freeAim = !PlayerMinigamePrefs.isPrayerAimbotOn(player.getUUID());
        LivingEntity lockedTarget = freeAim ? null : target;
        // Magias de área de dano explodem onde o jogador mira, assentadas no chão sob a mira.
        // (Sanctuary é cura em volta do conjurador e continua nele.)
        Vec3 areaOrigin = ability == PrayerAbility.SANCTUARY ? player.position()
                : PrayerTargeting.groundPoint(serverLevel, aim);

        int impactTick = ability.impactTick();
        boolean validCast = false;
        Mob mendTarget = null;

        // 1. Validate target / apply immediate self-effects (if impactTick == 0)
        if (ability == PrayerAbility.SHADOW_LEGION) {
            // As 10 sombras mais fortes da coleção surgem em volta do conjurador por 10 segundos.
            validCast = ShadowSummonManager.summonLegion(player) > 0;
            if (!validCast) {
                player.sendSystemMessage(Component.translatable("gui.simpleskills.prayer.legion_empty"), true);
                return;
            }
        } else if (ability == PrayerAbility.SHADOW_MEND) {
            // Cura a sombra na mira ou, sem nenhuma na mira, a sombra mais ferida por perto.
            mendTarget = ShadowSummonManager.mendTarget(player, 32.0);
            if (mendTarget == null || mendTarget.getHealth() >= mendTarget.getMaxHealth()) {
                player.sendSystemMessage(Component.translatable("gui.simpleskills.prayer.mend_none"), true);
                return;
            }
            mendTarget.heal(mendTarget.getMaxHealth() * ShadowSummonManager.mendFraction(level));
            validCast = true;
        } else if (ability == PrayerAbility.HOLY_CONVERGENCE || ability == PrayerAbility.SPEARS_OF_LIGHT
                || ability == PrayerAbility.ASTRAL_ALIGNMENT) {
            validCast = true;
        } else if (ability.id().equals("lightning_bolt")) {
            validCast = true;
            if (impactTick <= 0) {
                executeDelayedImpact(serverLevel, player.getUUID(),
                        lockedTarget != null ? lockedTarget.getUUID() : null, castPoint, ability, level, 1.0f, freeAim,
                        friendlyFire, cooldown);
            }
        } else if (ability.id().equals("light_orb")) {
            validCast = applyEffect(player, "minecraft:night_vision", PrayerScaling.buffDurationTicks(400, level), 0);
        } else if (ability.id().equals("purification")) {
            for (String effect : List.of("minecraft:poison", "minecraft:wither", "minecraft:slowness",
                    "minecraft:weakness", "minecraft:blindness", "minecraft:mining_fatigue")) {
                validCast |= removeEffect(player, effect);
            }
        } else if (ability.id().equals("divine_protection")) {
            validCast = applyEffect(player, "minecraft:resistance", PrayerScaling.buffDurationTicks(160, level),
                    Math.min(PrayerScaling.DIVINE_PROTECTION_MAX_POWER, PrayerScaling.buffPower(level)));
        } else if (ability.id().equals("sacred_healing")) {
            LivingEntity recipient = target instanceof Player ? target : player;
            float before = recipient.getHealth();
            recipient.heal(Math.min(8.0f, (3.0f + level * 0.08f) * scaling));
            validCast = recipient.getHealth() > before;
        } else if (ability.specialization() == PrayerSpecialization.DIVINE && ability.id().contains("healing")) {
            float before = player.getHealth();
            player.heal(Math.min(8.0f, (3.0f + level * 0.08f) * scaling));
            validCast = player.getHealth() > before;
        } else if (ability.id().equals("sanctuary")) {
            for (ServerPlayer ally : serverLevel.players()) {
                if (ally.level() != player.level() || ally.distanceToSqr(player) > 144)
                    continue;
                float before = ally.getHealth();
                ally.heal(Math.min(5.0f, 2.0f + level * 0.05f));
                validCast |= ally.getHealth() > before;
            }
        } else if (ability.specialization() == PrayerSpecialization.UNHOLY && ability.id().equals("shadowstep")) {
            Vec3 look = player.getLookAngle();
            player.teleportTo(player.getX() + look.x * 4, player.getY(), player.getZ() + look.z * 4);
            validCast = true;
        } else if (ability.id().equals("dark_pact")) {
            if (player.getHealth() > 6.0f) {
                player.hurtServer(serverLevel, player.damageSources().magic(), 4.0f);
                validCast = applyEffect(player, "minecraft:strength", PrayerScaling.buffDurationTicks(160, level), PrayerScaling.buffPower(level));
            }
        } else if (isAreaSpell(ability)) {
            double radius = PrayerScaling.areaRadius(ability);
            // O centro já é um ponto à vista (a mira para no primeiro bloco); o dano da área também não
            // checa linha de visão, então a validação segue a mesma regra.
            List<LivingEntity> victims = serverLevel.getEntitiesOfClass(LivingEntity.class,
                    new AABB(BlockPos.containing(areaOrigin)).inflate(radius),
                    entity -> canPrayerDamage(entity, player, friendlyFire));
            validCast = freeAim || !victims.isEmpty() || ability.id().equals("absolute_zero");
            if (validCast && impactTick <= 0) {
                executeDelayedImpact(serverLevel, player.getUUID(), null, areaOrigin, ability, level, 1.0f, false,
                        friendlyFire, cooldown);
            }
        } else if (freeAim) {
            validCast = true;
            if (impactTick <= 0) {
                executeDelayedImpact(serverLevel, player.getUUID(), null, castPoint, ability, level, 1.0f, true,
                        friendlyFire, cooldown);
            }
        } else if (canPrayerDamage(target, player, friendlyFire)) {
            // O raio da mira já para no primeiro bloco: se achou o alvo, ele está à vista, a qualquer distância.
            validCast = true;
            if (impactTick <= 0) {
                executeDelayedImpact(serverLevel, player.getUUID(), target.getUUID(), castPoint, ability, level, 1.0f,
                        false, friendlyFire, cooldown);
            }
        }

        if (!validCast) {
            player.sendSystemMessage(Component.translatable("gui.simpleskills.prayer.no_target"), true);
            return;
        }

        // 2. Spawn VFX and attach delayed damage payload if impactTick > 0
        boolean areaSpell = isAreaSpell(ability);
        LivingEntity visualTarget = ability.id().equals("divine_healing") ? player
                : !areaSpell && target != null && target.isAlive()
                        && (!ability.id().equals("sacred_healing") || target instanceof Player) ? target : player;

        Vec3 impact = switch (ability) {
            case SHADOW_BOLT -> lockedTarget != null
                    ? PrayerTargeting.bodyPoint(lockedTarget, 0.5)
                    : castPoint;
            case HOLY_BOLT, DIVINE_SMITE, LIFE_DRAIN, CURSE_OF_WEAKNESS, CORRUPTION,
                    SPARK, CHAIN_LIGHTNING, FIREBALL, ICE_SHARD, ICE_PRISON, LIGHTNING_BOLT ->
                castPoint;
            case HOLY_CONVERGENCE -> player.getEyePosition().add(player.getLookAngle().scale(80.0));
            case SHADOW_LEGION -> player.position();
            case SHADOW_MEND -> mendTarget.position();
            case SHADOWSTEP, SPEARS_OF_LIGHT -> player.position();
            default -> areaSpell && ability != PrayerAbility.SANCTUARY ? areaOrigin
                    : new Vec3(visualTarget.getX(), visualTarget.getY(), visualTarget.getZ());
        };

        Vec3 look = player.getLookAngle();
        Vec3 handSide = look.cross(new Vec3(0, 1, 0)).normalize().scale(0.28);
        Vec3 origin = new Vec3(player.getX(), player.getY() + player.getBbHeight() * 0.72, player.getZ())
                .add(handSide).add(look.scale(0.28));
        if (ability == PrayerAbility.SHADOWSTEP)
            origin = castStart;

        // Payload antes do spawn: o cliente recebe dono e alvo já no primeiro pacote.
        UUID targetUuid = (!areaSpell && lockedTarget != null) ? lockedTarget.getUUID() : null;
        PrayerVisualEffects.play(serverLevel, origin, impact, ability, level, player, visual -> {
            visual.setFriendlyFire(friendlyFire);
            visual.setPrayerXpCooldownTicks(cooldown);
            if (impactTick > 0) {
                visual.setSpellPayload(player.getUUID(), targetUuid, impact, ability, level, impactTick);
                visual.setFreeAim(freeAim);
                visual.initProjectileFlight();
            }
        });

        // 3. Apply cooldown. Offensive Prayer XP is awarded later, only for successful mob hits;
        // utility spells and Summoner abilities retain their effect-based cast reward.
        COOLDOWNS.get(player.getUUID()).put(ability.id(), now + cooldown);
        com.github.ob_yekt.simpleskills.advancements.RuneLegacyAdvancements.onSpellCast(player);
        if (ServerPlayNetworking.canSend(player, PrayerCooldownPayload.TYPE))
            ServerPlayNetworking.send(player, new PrayerCooldownPayload(ability.id(), cooldown));
        if (ability.usesSummoningLevel()) {
            XPManager.addXPWithNotification(player, Skills.SUMMONING, PrayerScaling.summonerCastXp(ability, level));
        } else if (PrayerScaling.grantsPrayerXpOnCast(ability)) {
            XPManager.addXPWithNotification(player, Skills.PRAYER, castXp(ability, level, cooldown));
        }
        sendMenu(player);
    }

    /**
     * Executes damage, debuffs, chain jumps, and impact particles at the exact
     * frame the visual arrives.
     */
    public static void executeDelayedImpact(ServerLevel serverLevel, UUID casterUuid, UUID targetUuid,
            Vec3 impactPos, PrayerAbility ability, int level) {
        executeDelayedImpact(serverLevel, casterUuid, targetUuid, impactPos, ability, level, 1.0f);
    }

    /** hitShare: fração do dano deste golpe (1 para golpe único; 1/7 por feixe do Holy Bolt). */
    public static void executeDelayedImpact(ServerLevel serverLevel, UUID casterUuid, UUID targetUuid,
            Vec3 impactPos, PrayerAbility ability, int level, float hitShare) {
        executeDelayedImpact(serverLevel, casterUuid, targetUuid, impactPos, ability, level, hitShare, false);
    }

    /**
     * freeAim: magia lançada sem alvo travado. Sem targetUuid, o golpe de alvo único acerta a entidade
     * elegível que estiver no ponto de impacto (ou ninguém, se errou).
     */
    public static void executeDelayedImpact(ServerLevel serverLevel, UUID casterUuid, UUID targetUuid,
            Vec3 impactPos, PrayerAbility ability, int level, float hitShare, boolean freeAim) {
        executeDelayedImpact(serverLevel, casterUuid, targetUuid, impactPos, ability, level, hitShare, freeAim, false);
    }

    /** Friendly Fire is captured at cast time so delayed impacts use the same preference. */
    public static void executeDelayedImpact(ServerLevel serverLevel, UUID casterUuid, UUID targetUuid,
            Vec3 impactPos, PrayerAbility ability, int level, float hitShare, boolean freeAim, boolean friendlyFire) {
        executeDelayedImpact(serverLevel, casterUuid, targetUuid, impactPos, ability, level, hitShare,
                freeAim, friendlyFire, -1);
    }

    /** The cooldown is captured at cast time so gear changes while a projectile is travelling do not alter its XP. */
    public static void executeDelayedImpact(ServerLevel serverLevel, UUID casterUuid, UUID targetUuid,
            Vec3 impactPos, PrayerAbility ability, int level, float hitShare, boolean freeAim,
            boolean friendlyFire, int xpCooldownTicks) {
        if (casterUuid == null || impactPos == null || ability == null)
            return;
        Entity casterEntity = serverLevel.getEntity(casterUuid);
        if (!(casterEntity instanceof ServerPlayer player) || !player.isAlive())
            return;
        int effectiveXpCooldown = xpCooldownTicks > 0
                ? xpCooldownTicks : effectiveCooldownTicks(player, ability, level);

        // The Crimson Rune adds +20% damage; the Angelic Rune adds +25% to Divine spells (+20% otherwise).
        // Runes socketed in a held Grimoire count too, each rune type once (see GrimoireRunes.damageBonus).
        float runeBonus = GrimoireRunes.damageBonus(player, ability);
        float scaling = PrayerScaling.damageScale(level) + runeBonus;
        Vec3 particlePos = impactPos;

        if (ability == PrayerAbility.HOLY_CONVERGENCE) {
            return; // Continuous 80-block sweeping beam (small cone + central laser) handled in PrayerVfxEntity
        }

        if (ability == PrayerAbility.SHADOW_BOLT) {
            float damage = (4.0f + level * 0.13f) * scaling * hitShare;
            double hitXp = 0.0;
            AABB blastBox = AABB.ofSize(impactPos, 4.2, 3.5, 4.2);
            for (LivingEntity victim : serverLevel.getEntitiesOfClass(LivingEntity.class, blastBox,
                    entity -> canPrayerDamage(entity, player, friendlyFire))) {
                if (hurtPrayer(serverLevel, victim, player.damageSources().indirectMagic(player, player), damage, false)) {
                    hitXp += prayerHitXp(player, victim, ability, level, effectiveXpCooldown, hitShare);
                    applyEffect(victim, "minecraft:slowness", 40, 1);
                    Vec3 knock = PrayerTargeting.bodyPoint(victim, 0.5).subtract(impactPos);
                    if (knock.lengthSqr() > 1.0E-4) {
                        Vec3 push = knock.normalize().scale(0.45);
                        victim.setDeltaMovement(victim.getDeltaMovement().add(push.x, 0.22, push.z));
                        victim.needsSync = true;
                    }
                }
            }
            awardPrayerXp(player, hitXp);
            PrayerVisualEffects.spawnImpactParticles(serverLevel, impactPos, ability);
            return;
        }

        if (isAreaSpell(ability)) {
            double radius = PrayerScaling.areaRadius(ability);
            float damage = (3.0f + level * 0.15f) * scaling * hitShare;
            double hitXp = 0.0;
            // Área com vários golpes (raios, pulsos): o mob fica no lugar, sem ser empurrado a cada golpe
            boolean keepVelocity = hitShare < 1.0f;
            for (LivingEntity victim : serverLevel.getEntitiesOfClass(LivingEntity.class,
                    new AABB(BlockPos.containing(impactPos)).inflate(radius),
                    entity -> canPrayerDamage(entity, player, friendlyFire))) {
                if (hurtPrayer(serverLevel, victim, player.damageSources().indirectMagic(player, player), damage, keepVelocity)) {
                    hitXp += prayerHitXp(player, victim, ability, level, effectiveXpCooldown, hitShare);
                    if (ability.element() == PrayerElement.FIRE)
                        victim.igniteForSeconds(3.0f);
                    if (ability.element() == PrayerElement.ICE || ability.id().equals("radiant_nova"))
                        applyEffect(victim, "minecraft:slowness", 60, 1);
                    if (ability.id().equals("soul_harvest"))
                        player.heal(Math.max(0.5f, damage * 0.12f));
                }
            }
            awardPrayerXp(player, hitXp);
            if (ability.id().equals("absolute_zero")) {
                for (LivingEntity victim : serverLevel.getEntitiesOfClass(LivingEntity.class,
                        new AABB(BlockPos.containing(impactPos)).inflate(5.0),
                        entity -> canPrayerDamage(entity, player, friendlyFire))) {
                    applyEffect(victim, "minecraft:slowness", 100, 4);
                }
            }
        } else {
            LivingEntity target = resolveImpactTarget(serverLevel, player, targetUuid, impactPos, freeAim, friendlyFire);
            if (target != null) {
                particlePos = PrayerTargeting.bodyPoint(target, 0.5);
                float damage = (4.0f + level * 0.12f) * scaling * hitShare;
                if (ability.specialization() == PrayerSpecialization.UNHOLY && ability.id().equals("life_drain"))
                    damage *= 0.7f;
                if (ability.id().equals("holy_bolt"))
                    damage *= 1.2f;
                if (ability.id().equals("divine_smite"))
                    damage *= 1.75f;

                // Cada golpe conta, mesmo dentro da invencibilidade pós-dano do mob (feixes do Holy Bolt,
                // raios e pulsos de área). Ver hurtPrayer.
                boolean hit = hurtPrayerAt(serverLevel, target, player.damageSources().indirectMagic(player, player),
                        damage, false, impactPos);
                if (hit) {
                    double hitXp = prayerHitXp(player, target, ability, level, effectiveXpCooldown, hitShare);
                    if (ability.specialization() == PrayerSpecialization.UNHOLY && ability.id().equals("life_drain")) {
                        player.heal(Math.max(1.0f, damage * 0.35f));
                    }
                    if (ability.id().equals("curse_of_weakness"))
                        applyEffect(target, "minecraft:weakness", 100, Math.min(2, level / 40));
                    if (ability.id().equals("corruption"))
                        applyEffect(target, "minecraft:wither", 80, Math.min(1, level / 60));
                    if (ability.element() == PrayerElement.ICE || ability.id().equals("ice_prison"))
                        applyEffect(target, "minecraft:slowness", ability.id().equals("ice_prison") ? 100 : 50,
                                ability.id().equals("ice_prison") ? 3 : 1);
                    if (ability.element() == PrayerElement.FIRE)
                        target.igniteForSeconds(3.0f);

                    if (ability.id().equals("chain_lightning")) {
                        var nearby = serverLevel.getEntitiesOfClass(LivingEntity.class,
                                new AABB(target.blockPosition()).inflate(5.0),
                                entity -> entity != target && canPrayerDamage(entity, player, friendlyFire));
                        int jumps = 0;
                        LivingEntity source = target;
                        for (LivingEntity chained : nearby) {
                            if (jumps++ >= 3)
                                break;
                            Vec3 from = PrayerTargeting.bodyPoint(source, 0.55);
                            Vec3 to = PrayerTargeting.bodyPoint(chained, 0.55);
                            PrayerVisualEffects.playConnection(serverLevel, from, to, ability);
                            if (hurtPrayer(serverLevel, chained, player.damageSources().indirectMagic(player, player),
                                    damage * 0.65f, false)) {
                                hitXp += prayerHitXp(player, chained, ability, level, effectiveXpCooldown, hitShare * 0.65f);
                            }
                            source = chained;
                        }
                    }
                    awardPrayerXp(player, hitXp);
                }
            }
        }

        PrayerVisualEffects.spawnImpactParticles(serverLevel, particlePos, ability);
    }

    /** Friendly Fire permits other players, but never the caster or spectators. */
    private static boolean canPrayerDamage(LivingEntity target, ServerPlayer caster, boolean friendlyFire) {
        return target != null && target != caster && target.isAlive() && !target.isSpectator()
                && (friendlyFire || !(target instanceof Player));
    }

    /** Quem leva o golpe de alvo único: o alvo travado (aimbot) ou a entidade no ponto de impacto (mira livre). */
    private static LivingEntity resolveImpactTarget(ServerLevel serverLevel, ServerPlayer player, UUID targetUuid,
                                                    Vec3 impactPos, boolean freeAim, boolean friendlyFire) {
        if (targetUuid != null) {
            // Allow up to 4.5 blocks of movement leeway so normal mob walking connects,
            // while dashes/teleports dodge it
            return serverLevel.getEntity(targetUuid) instanceof LivingEntity target
                    && canPrayerDamage(target, player, friendlyFire)
                    && PrayerTargeting.distanceToBody(serverLevel, target, impactPos) <= 4.5 ? target : null;
        }
        if (!freeAim) return null;

        LivingEntity nearest = null;
        double nearestDistance = FREE_AIM_HIT_RADIUS * FREE_AIM_HIT_RADIUS;
        for (LivingEntity candidate : serverLevel.getEntitiesOfClass(LivingEntity.class,
                AABB.ofSize(impactPos, 6.0, 6.0, 6.0),
                entity -> canPrayerDamage(entity, player, friendlyFire))) {
            AABB body = candidate.getBoundingBox();
            double dx = Math.max(body.minX - impactPos.x, Math.max(0.0, impactPos.x - body.maxX));
            double dy = Math.max(body.minY - impactPos.y, Math.max(0.0, impactPos.y - body.maxY));
            double dz = Math.max(body.minZ - impactPos.z, Math.max(0.0, impactPos.z - body.maxZ));
            double distance = dx * dx + dy * dy + dz * dz;
            if (distance <= nearestDistance) {
                nearestDistance = distance;
                nearest = candidate;
            }
        }
        if (nearest == null) {
            // Os olhos do Serafim ficam fora da hitbox principal: um impacto num olho acerta o Serafim.
            for (var part : serverLevel.getEntitiesOfClass(
                    com.github.ob_yekt.simpleskills.aetherial.entity.SeraphimPartEntity.class,
                    AABB.ofSize(impactPos, 6.0, 6.0, 6.0), pt -> pt.isSpellSolid(serverLevel))) {
                var boss = part.parentBoss(serverLevel);
                if (boss != null && canPrayerDamage(boss, player, friendlyFire)
                        && part.getBoundingBox().inflate(FREE_AIM_HIT_RADIUS).contains(impactPos)) {
                    return boss;
                }
            }
        }
        return nearest;
    }

    /**
     * Dano de magia que ignora a invencibilidade pós-dano do mob: zera o contador antes do golpe,
     * para cada raio, feixe ou pulso contar. keepVelocity segura a velocidade do mob (sem knockback).
     */
    /** Public helper for player-steered 80-block Holy Convergence (small cone rays + concentrated beam). */
    public static boolean canPrayerDamageEntity(LivingEntity target, ServerPlayer caster, boolean friendlyFire) {
        return canPrayerDamage(target, caster, friendlyFire);
    }

    /** Public direct prayer damage hook for summoned Prayer projectiles (e.g. Spears of Light). */
    public static boolean hurtPrayerDirect(ServerLevel level, LivingEntity victim, DamageSource source,
                                           float amount, boolean keepVelocity) {
        return hurtPrayer(level, victim, source, amount, keepVelocity);
    }

    /** Refreshes the player's Prayer skillbook/wheel state on the client (e.g. after Angelic Rune unlock). */
    public static void refreshMenu(ServerPlayer player) {
        if (player != null) sendMenu(player);
    }

    /**
     * Like hurtPrayer, for a hit that knows where it landed. On the Seraphim a point on a lit eye breaks
     * that eye; everything else takes normal Prayer damage.
     */
    public static boolean hurtPrayerAt(ServerLevel level, LivingEntity victim, DamageSource source,
                                       float amount, boolean keepVelocity, Vec3 point) {
        if (victim instanceof com.github.ob_yekt.simpleskills.aetherial.entity.CelestialSeraphimEntity seraphim) {
            APPLYING_PRAYER_DAMAGE.set(true);
            try {
                return seraphim.hurtAtPoint(level, source, amount, point);
            } finally {
                APPLYING_PRAYER_DAMAGE.set(false);
            }
        }
        return hurtPrayer(level, victim, source, amount, keepVelocity);
    }

    private static boolean hurtPrayer(ServerLevel level, LivingEntity victim, DamageSource source,
                                      float amount, boolean keepVelocity) {
        victim.damageCooldownTime = 0;
        Vec3 velocity = victim.getDeltaMovement();
        boolean hit;
        APPLYING_PRAYER_DAMAGE.set(true);
        try {
            hit = victim.hurtServer(level, source, amount);
        } finally {
            APPLYING_PRAYER_DAMAGE.set(false);
        }
        if (hit && keepVelocity) {
            victim.setDeltaMovement(velocity);
            victim.needsSync = true;
        }
        return hit;
    }

    private static boolean applyEffect(ServerPlayer player, String effectId, int duration, int amplifier) {
        return applyEffect((LivingEntity) player, effectId, duration, amplifier);
    }

    private static boolean applyEffect(LivingEntity entity, String effectId, int duration, int amplifier) {
        return BuiltInRegistries.MOB_EFFECT.get(Identifier.parse(effectId))
                .map(effect -> entity.addEffect(new MobEffectInstance(effect, duration, amplifier, false, true)))
                .orElse(false);
    }

    private static boolean removeEffect(LivingEntity entity, String effectId) {
        return BuiltInRegistries.MOB_EFFECT.get(Identifier.parse(effectId)).map(entity::removeEffect).orElse(false);
    }

    private static PrayerAbility find(String id) {
        for (PrayerAbility ability : PrayerAbility.values())
            if (ability.id().equals(id))
                return ability;
        return null;
    }

    /**
     * Alcance das magias: tudo o que o servidor mantém carregado (distância de visão), sem limite fixo.
     * Além disso não há mobs carregados, e o raio da mira não força o carregamento de chunks.
     */
    private static double spellRange(ServerPlayer player) {
        int viewChunks = player.level().getServer().getPlayerList().getViewDistance();
        return Math.max(64.0, viewChunks * 16.0);
    }

    /** Mira livre: distância máxima entre o ponto de impacto e o corpo do mob para o golpe contar. */
    private static final double FREE_AIM_HIT_RADIUS = 1.0;

    private static boolean isAreaSpell(PrayerAbility ability) {
        return switch (ability.id()) {
            case "radiant_nova", "celestial_wrath", "astral_alignment", "soul_harvest", "soul_explosion", "unholy_ground",
                    "apocalypse", "flame_burst", "burning_ground", "frost_nova", "inferno", "blizzard",
                    "meteor", "thunderstorm", "absolute_zero", "storm_judgment", "sanctuary" ->
                true;
            default -> false;
        };
    }

    /** Nível que desbloqueia e escala a magia: Summoning para o Invocador, Prayer para as outras escolas. */
    private static int abilityLevel(String uuid, PrayerAbility ability) {
        return XPManager.getSkillLevel(uuid, ability.usesSummoningLevel() ? Skills.SUMMONING : Skills.PRAYER);
    }

    private static List<String> readLoadout(String raw) {
        List<String> slots = new java.util.ArrayList<>(java.util.Collections.nCopies(PrayerLoadout.SLOTS, ""));
        if (raw == null || raw.isBlank() || raw.equals("[]"))
            return slots;
        try {
            var json = JsonParser.parseString(raw);
            if (json.isJsonArray()) {
                JsonArray array = json.getAsJsonArray();
                for (int i = 0; i < Math.min(PrayerLoadout.SLOTS, array.size()); i++) {
                    if (array.get(i).isJsonPrimitive())
                        slots.set(i, array.get(i).getAsString());
                }
            } else if (json.isJsonPrimitive()) {
                // Migra o loadout antigo de magia única para o slot 1.
                slots.set(0, json.getAsString());
            }
        } catch (RuntimeException ignored) {
            if (!raw.contains(",") && raw.length() <= 64)
                slots.set(0, raw);
        }
        for (int i = 0; i < slots.size(); i++)
            slots.set(i, PrayerAbility.migrateLegacyId(slots.get(i)));
        for (int i = 0; i < slots.size(); i++)
            if (find(slots.get(i)) == null)
                slots.set(i, "");
        return slots;
    }

    private static String writeLoadout(List<String> loadout) {
        JsonArray array = new JsonArray();
        for (int i = 0; i < PrayerLoadout.SLOTS; i++)
            array.add(i < loadout.size() ? loadout.get(i) : "");
        return array.toString();
    }

    private static void sendMenu(ServerPlayer player) {
        var db = DatabaseManager.getInstance();
        String uuid = player.getStringUUID();
        int level = XPManager.getSkillLevel(uuid, Skills.PRAYER);
        String specialization = db.getPrayerSpecialization(uuid);
        int activeSlot = db.getPrayerActiveSlot(uuid);
        List<String> loadout = readLoadout(db.getPrayerLoadout(uuid));
        var abilities = PrayerAbility.forSpecialization(PrayerSpecialization.fromId(specialization)).stream()
                .map(PrayerAbility::id).collect(java.util.stream.Collectors.joining(","));
        if (ServerPlayNetworking.canSend(player, PrayerMenuDataPayload.TYPE)) {
            ServerPlayNetworking.send(player, new PrayerMenuDataPayload(specialization, level, loadout.get(activeSlot),
                    abilities, writeLoadout(loadout), activeSlot, db.hasAngelicRuneUnlocked(uuid),
                    db.hasDefeatedSeraphim(uuid), XPManager.getSkillLevel(uuid, Skills.SUMMONING)));
        }
    }
}
