package com.github.ob_yekt.simpleskills.summoning;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.github.ob_yekt.simpleskills.Skills;
import com.github.ob_yekt.simpleskills.managers.XPManager;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Applies persistent rarity/level variants based on nearby players' combat and defense progression. */
public final class WorldMobScaling {
    private static final String APPLIED_TAG = "simpleskills_wild_variant";
    private static final String PENDING_TAG = "simpleskills_wild_variant_pending";
    private static final String VERSION_TAG = "simpleskills_wild_variant_v2";
    private static final String STAT_VERSION_TAG = "simpleskills_wild_variant_v3";
    /** Mobs scaled with the stronger level and rarity damage curve. */
    private static final String DAMAGE_VERSION_TAG = "simpleskills_wild_variant_dmg_v4";
    private static final double PLAYER_INFLUENCE_RADIUS = 32.0; // two chunks
    private static final List<Skills> DANGER_SKILLS = List.of(
            Skills.SLAYING, Skills.RANGED, Skills.DEFENSE, Skills.PRAYER, Skills.SUMMONING, Skills.ENCHANTING);
    private static final Map<java.util.UUID, Integer> LAST_SENT_PERCENT = new HashMap<>();
    private static int tickCounter;

    private WorldMobScaling() {}

    public static void register() {
        PayloadTypeRegistry.clientboundPlay().register(WorldThreatPayload.TYPE, WorldThreatPayload.CODEC);
        ServerTickEvents.END_SERVER_TICK.register(WorldMobScaling::tick);
    }

    /** Queue at spawn and apply immediately only when the mob is already inside a player's local influence. */
    public static void queueNaturalVariant(Mob mob, ServerLevel level) {
        if (mob.entityTags().contains(APPLIED_TAG) || mob.getCustomName() != null) return;
        mob.addTag(PENDING_TAG);
        applyNaturalVariant(mob, level);
    }

    public static void applyNaturalVariant(Mob mob, ServerLevel level) {
        // Passive creatures are deliberately excluded from World Danger: no scaling, powers, custom name or plate.
        if (isPassiveMob(mob)) {
            if (mob.entityTags().contains(APPLIED_TAG)) revertVariant(mob);
            mob.removeTag(PENDING_TAG);
            return;
        }
        if (mob.entityTags().contains(APPLIED_TAG)) {
            mob.removeTag(PENDING_TAG);
            return;
        }
        if (mob.getCustomName() != null) {
            mob.removeTag(PENDING_TAG);
            return;
        }
        if (!hasInfluencingPlayer(level, mob.position())) {
            mob.addTag(PENDING_TAG);
            return;
        }
        // World Danger off (O menu > Game): mobs stay vanilla; the pending tag lets them roll if it comes back on.
        if (!com.github.ob_yekt.simpleskills.managers.ConfigManager.isWorldDangerEnabled()) {
            mob.addTag(PENDING_TAG);
            return;
        }

        int progress = threatPercentAt(level, mob.position());
        int wildLevel = rollLevel(mob, progress);
        ShadowTier tier = rollTier(mob, progress);
        AttributeInstance attack = mob.getAttribute(Attributes.ATTACK_DAMAGE);

        double healthBefore = mob.getMaxHealth();
        double attackBefore = attack == null ? 0.0 : attack.getBaseValue();
        multiply(mob, Attributes.MAX_HEALTH, healthStatMultiplier(wildLevel, tier));
        multiply(mob, Attributes.ATTACK_DAMAGE, damageStatMultiplier(wildLevel, tier));
        WildMobPowers.trace(mob, "scaled to Lv %d %s: health %.1f -> %.1f (x%.3f), attack %.2f -> %.2f (x%.3f)",
                wildLevel, tier, healthBefore, mob.getMaxHealth(), healthStatMultiplier(wildLevel, tier),
                attackBefore, attack == null ? 0.0 : attack.getBaseValue(), damageStatMultiplier(wildLevel, tier));
        multiply(mob, Attributes.SCALE, sizeMultiplier(tier));
        mob.refreshDimensions();
        mob.setHealth(mob.getMaxHealth());
        mob.removeTag(PENDING_TAG);
        mob.addTag(APPLIED_TAG);
        mob.addTag(VERSION_TAG);
        mob.addTag(STAT_VERSION_TAG);
        mob.addTag(DAMAGE_VERSION_TAG);

        String tierName = tier.name().toLowerCase(java.util.Locale.ROOT);
        mob.addTag(APPLIED_TAG + "_tier_" + tierName);
        if (mob instanceof WorldMobVariantAccess variant) {
            variant.simpleskills$setWildLevel(wildLevel);
            variant.simpleskills$setWildTierOrdinal(tier.ordinal());
        }
        WildMobPowers.roll(mob, tier, wildLevel);
        mob.setCustomName(Component.translatable("summoning.simpleskills.wild_mob.name",
                Component.translatable("summoning.simpleskills.tier." + tierName), mob.getType().getDescription()));
        mob.setCustomNameVisible(true);
    }

    /**
     * World Danger switched off: a creature that already rolled goes back to vanilla (level, rarity, size, powers
     * and name). It is marked pending again, so it rolls anew if World Danger comes back on.
     */
    public static void revertVariant(Mob mob) {
        if (!mob.entityTags().contains(APPLIED_TAG)) return;
        ShadowTier tier = variantTier(mob);
        if (tier == null) tier = ShadowTier.COMMON;
        int level = mob instanceof WorldMobVariantAccess variant ? Math.max(1, variant.simpleskills$wildLevel()) : 1;
        float healthRatio = mob.getMaxHealth() <= 0.0F ? 1.0F : mob.getHealth() / mob.getMaxHealth();
        WildMobPowers.clear(mob);
        divideBase(mob, Attributes.MAX_HEALTH, healthStatMultiplier(level, tier));
        divideBase(mob, Attributes.ATTACK_DAMAGE, damageStatMultiplier(level, tier));
        divideBase(mob, Attributes.SCALE, sizeMultiplier(tier));
        mob.refreshDimensions();
        mob.setHealth(Math.max(1.0F, Math.min(mob.getMaxHealth(), mob.getMaxHealth() * healthRatio)));
        mob.entityTags().removeIf(tag -> tag.startsWith(APPLIED_TAG));
        mob.removeTag(VERSION_TAG);
        mob.removeTag(STAT_VERSION_TAG);
        mob.removeTag(DAMAGE_VERSION_TAG);
        mob.setCustomName(null);
        mob.setCustomNameVisible(false);
        if (mob instanceof WorldMobVariantAccess variant) {
            variant.simpleskills$setWildLevel(0);
            variant.simpleskills$setWildTierOrdinal(-1);
        }
        mob.addTag(PENDING_TAG);
    }

    public static ShadowTier variantTier(Mob mob) {
        if (mob instanceof WorldMobVariantAccess variant) {
            int ordinal = variant.simpleskills$wildTierOrdinal();
            if (ordinal >= 0 && ordinal < ShadowTier.values().length) return ShadowTier.values()[ordinal];
        }
        for (ShadowTier tier : ShadowTier.values()) {
            String tag = APPLIED_TAG + "_tier_" + tier.name().toLowerCase(java.util.Locale.ROOT);
            if (mob.entityTags().contains(tag)) return tier;
        }
        return null;
    }

    /** Migrates the old nameplate format and restores a derived level for variants saved before level sync existed. */
    public static void refreshLoadedVariantName(Mob mob) {
        if (!mob.entityTags().contains(APPLIED_TAG)) return;
        ShadowTier tier = variantTier(mob);
        if (tier == null) return;
        if (!mob.entityTags().contains(VERSION_TAG)) {
            if (tier == ShadowTier.COMMON && mob instanceof WorldMobVariantAccess variant
                    && variant.simpleskills$wildLevel() <= 1) {
                undoCommonLevelOneScaling(mob);
                mob.entityTags().removeIf(tag -> tag.equals(APPLIED_TAG) || tag.startsWith(APPLIED_TAG + "_tier_"));
                mob.setCustomName(null);
                variant.simpleskills$setWildLevel(0);
                variant.simpleskills$setWildTierOrdinal(-1);
                mob.addTag(PENDING_TAG);
                return;
            }
            mob.addTag(VERSION_TAG);
        }
        if (!mob.entityTags().contains(STAT_VERSION_TAG)) {
            int level = mob instanceof WorldMobVariantAccess variant ? variant.simpleskills$wildLevel() : 1;
            if (level <= 0) {
                level = SummoningBalance.shadowLevel(MobPowerEvaluator.evaluate(mob).power(), 0);
                if (mob instanceof WorldMobVariantAccess variant) variant.simpleskills$setWildLevel(level);
            }
            rescalePreviousVariant(mob, tier, level);
            mob.addTag(STAT_VERSION_TAG);
            mob.addTag(DAMAGE_VERSION_TAG);
        }
        if (!mob.entityTags().contains(DAMAGE_VERSION_TAG)) {
            // Saved with the old damage curve (+1 % per level x size rarity): move its attack to the current one.
            int level = mob instanceof WorldMobVariantAccess variant ? Math.max(1, variant.simpleskills$wildLevel()) : 1;
            divideBase(mob, Attributes.ATTACK_DAMAGE, levelMultiplier(level, 0.01) * rarityStatMultiplier(tier));
            multiply(mob, Attributes.ATTACK_DAMAGE, damageStatMultiplier(level, tier));
            mob.addTag(DAMAGE_VERSION_TAG);
        }
        if (mob instanceof WorldMobVariantAccess variant) variant.simpleskills$setWildTierOrdinal(tier.ordinal());
        if (mob instanceof WorldMobVariantAccess variant && variant.simpleskills$wildLevel() <= 0) {
            int level = SummoningBalance.shadowLevel(MobPowerEvaluator.evaluate(mob).power(), 0);
            variant.simpleskills$setWildLevel(level);
        }
        // Passive creatures should look and behave exactly like their vanilla counterparts after an update.
        if (isPassiveMob(mob)) {
            revertVariant(mob);
            return;
        }
        // Variants saved before mob powers existed roll theirs once now.
        if (mob instanceof WorldMobVariantAccess variant) WildMobPowers.roll(mob, tier, variant.simpleskills$wildLevel());
        String tierName = tier.name().toLowerCase(java.util.Locale.ROOT);
        mob.setCustomName(Component.translatable("summoning.simpleskills.wild_mob.name",
                Component.translatable("summoning.simpleskills.tier." + tierName), mob.getType().getDescription()));
        mob.setCustomNameVisible(true);
    }

    /**
     * Levels move in a band that rises with World Danger instead of always rolling from level 1.
     * At 50 % danger, mobs roll levels 33-50; at 100 %, they roll levels 66-99.
     * A slight upper-end bias makes high-danger areas feel threatening without making every mob max level.
     */
    private static int rollLevel(Mob mob, int progress) {
        double danger = Math.max(0.0, Math.min(100.0, progress));
        int minLevel = 1 + (int) Math.floor(danger * 0.65);
        int maxLevel = 1 + (int) Math.floor(danger * 0.98);
        if (maxLevel <= minLevel) return minLevel;

        int range = maxLevel - minLevel + 1;
        double roll = Math.pow(mob.getRandom().nextDouble(), 0.70);
        int offset = Math.min(range - 1, (int) Math.floor(roll * range));
        return minLevel + offset;
    }

    /**
     * Rarity progression accelerates before the endgame. At 50 % danger, roughly half of hostile spawns
     * are already above Common; at maximum danger, Common falls to 15 %.
     * Maximum-danger distribution: Common 15 %, Uncommon 38 %, Rare 26 %, Elite 15 %, Boss 6 %.
     */
    private static ShadowTier rollTier(Mob mob, int progress) {
        double danger = Math.max(0.0, Math.min(100.0, progress)) / 100.0;
        double rarityProgress = Math.pow(danger, 0.75);
        double roll = mob.getRandom().nextDouble() * 100.0;

        double common = 100.0 - 85.0 * rarityProgress;
        double uncommon = 38.0 * rarityProgress;
        double rare = 26.0 * rarityProgress;
        double elite = 15.0 * rarityProgress;

        if (roll < common) return ShadowTier.COMMON;
        roll -= common;
        if (roll < uncommon) return ShadowTier.UNCOMMON;
        roll -= uncommon;
        if (roll < rare) return ShadowTier.RARE;
        roll -= rare;
        if (roll < elite) return ShadowTier.ELITE;
        return ShadowTier.BOSS;
    }

    /** Non-hostile creatures without an attack attribute are not part of World Danger. */
    public static boolean isPassiveMob(Mob mob) {
        AttributeInstance attack = mob.getAttribute(Attributes.ATTACK_DAMAGE);
        return !(mob instanceof Enemy) && (attack == null || attack.getBaseValue() <= 0.0);
    }

    private static void multiply(Mob mob, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> type,
                                 double multiplier) {
        AttributeInstance attribute = mob.getAttribute(type);
        if (attribute != null && attribute.getBaseValue() > 0.0) {
            attribute.setBaseValue(attribute.getBaseValue() * multiplier);
        }
    }

    public static double healthStatMultiplier(int level, ShadowTier tier) {
        return levelMultiplier(level, SummoningConfig.wildMobHealthPerLevel) * rarityStatMultiplier(tier);
    }

    public static double damageStatMultiplier(int level, ShadowTier tier) {
        return levelMultiplier(level, SummoningConfig.wildMobDamagePerLevel) * rarityDamageMultiplier(tier);
    }

    /** Rarity weighs more on damage than on health and size, so a rare creature is felt in every hit. */
    public static double rarityDamageMultiplier(ShadowTier tier) {
        return switch (tier) {
            case COMMON -> 1.0;
            case UNCOMMON -> SummoningConfig.wildMobUncommonDamage;
            case RARE -> SummoningConfig.wildMobRareDamage;
            case ELITE -> SummoningConfig.wildMobEliteDamage;
            case BOSS -> SummoningConfig.wildMobBossDamage;
        };
    }

    public static double rarityStatMultiplier(ShadowTier tier) {
        return switch (tier) {
            case COMMON -> 1.0;
            case UNCOMMON -> 1.2;
            case RARE -> 1.4;
            case ELITE -> 1.6;
            case BOSS -> 1.8;
        };
    }

    /** Size of a creature (and of its shadow): rarity size, tripled by the Giant power. */
    public static double creatureScale(ShadowTier tier, int powers) {
        return Math.max(0.15, sizeMultiplier(tier) * (WildMobPower.GIANT.in(powers) ? 3.0 : 1.0));
    }

    public static double sizeMultiplier(ShadowTier tier) {
        return rarityStatMultiplier(tier);
    }

    private static double levelMultiplier(int level, double perLevel) {
        return 1.0 + Math.max(0, Math.min(99, level) - 1) * Math.max(0.0, perLevel);
    }

    private static void rescalePreviousVariant(Mob mob, ShadowTier tier, int level) {
        double oldTierFactor = switch (tier) {
            case COMMON -> 0.25;
            case UNCOMMON -> 0.40;
            case RARE -> 0.55;
            case ELITE -> 0.75;
            case BOSS -> 1.00;
        };
        double oldStatMultiplier = 1.0 + (level / 99.0) * oldTierFactor;
        float healthRatio = mob.getMaxHealth() <= 0.0F ? 1.0F : mob.getHealth() / mob.getMaxHealth();
        divideBase(mob, Attributes.MAX_HEALTH, oldStatMultiplier);
        divideBase(mob, Attributes.ATTACK_DAMAGE, oldStatMultiplier);
        divideBase(mob, Attributes.SCALE, sizeMultiplier(tier));
        multiply(mob, Attributes.MAX_HEALTH, healthStatMultiplier(level, tier));
        multiply(mob, Attributes.ATTACK_DAMAGE, damageStatMultiplier(level, tier));
        multiply(mob, Attributes.SCALE, sizeMultiplier(tier));
        mob.refreshDimensions();
        mob.setHealth(Math.max(0.0F, Math.min(mob.getMaxHealth(), mob.getMaxHealth() * healthRatio)));
    }

    private static void tick(MinecraftServer server) {
        if (++tickCounter < 20) return;
        tickCounter = 0;
        Set<java.util.UUID> online = new HashSet<>();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            online.add(player.getUUID());
            ServerLevel level = (ServerLevel) player.level();
            AABB localArea = player.getBoundingBox().inflate(PLAYER_INFLUENCE_RADIUS);
            if (!com.github.ob_yekt.simpleskills.managers.ConfigManager.isWorldDangerEnabled()) {
                for (Mob mob : level.getEntitiesOfClass(Mob.class, localArea,
                        candidate -> candidate.entityTags().contains(APPLIED_TAG))) {
                    revertVariant(mob);
                }
                Integer previous = LAST_SENT_PERCENT.put(player.getUUID(), -1);
                if ((previous == null || previous != -1) && ServerPlayNetworking.canSend(player, WorldThreatPayload.TYPE)) {
                    ServerPlayNetworking.send(player, new WorldThreatPayload(-1));
                }
                continue;
            }
            for (Mob mob : level.getEntitiesOfClass(Mob.class, localArea,
                    candidate -> candidate.entityTags().contains(APPLIED_TAG) && isPassiveMob(candidate))) {
                revertVariant(mob);
            }
            for (Mob mob : level.getEntitiesOfClass(Mob.class, localArea,
                    candidate -> candidate.entityTags().contains(PENDING_TAG))) {
                applyNaturalVariant(mob, level);
            }
            int percent = threatPercentAt(level, player.position());
            Integer previous = LAST_SENT_PERCENT.put(player.getUUID(), percent);
            if (previous != null && previous == percent) continue;
            if (ServerPlayNetworking.canSend(player, WorldThreatPayload.TYPE)) {
                ServerPlayNetworking.send(player, new WorldThreatPayload(percent));
            }
        }
        LAST_SENT_PERCENT.keySet().retainAll(online);
    }

    private static int threatPercentAt(ServerLevel level, Vec3 position) {
        double radiusSqr = PLAYER_INFLUENCE_RADIUS * PLAYER_INFLUENCE_RADIUS;
        double total = 0.0;
        int count = 0;
        for (ServerPlayer player : level.players()) {
            if (!player.isAlive() || player.isSpectator() || player.distanceToSqr(position) > radiusSqr) continue;
            for (Skills skill : DANGER_SKILLS) {
                total += XPManager.getSkillLevel(player.getStringUUID(), skill);
            }
            count++;
        }
        if (count == 0) return 0;
        double maxTotal = (double) DANGER_SKILLS.size() * XPManager.getMaxLevel();
        return (int) Math.round(Math.max(0.0, Math.min(1.0, (total / count) / maxTotal)) * 100.0);
    }

    private static boolean hasInfluencingPlayer(ServerLevel level, Vec3 position) {
        double radiusSqr = PLAYER_INFLUENCE_RADIUS * PLAYER_INFLUENCE_RADIUS;
        for (ServerPlayer player : level.players()) {
            if (player.isAlive() && !player.isSpectator() && player.distanceToSqr(position) <= radiusSqr) return true;
        }
        return false;
    }

    /** Undo only the tiny old Common Lv. 1 multiplier so affected saved mobs can be rolled near players. */
    private static void undoCommonLevelOneScaling(Mob mob) {
        double oldMultiplier = 1.0 + (1.0 / 99.0) * 0.25;
        float healthRatio = mob.getMaxHealth() <= 0.0F ? 1.0F : mob.getHealth() / mob.getMaxHealth();
        divideBase(mob, Attributes.MAX_HEALTH, oldMultiplier);
        divideBase(mob, Attributes.ATTACK_DAMAGE, oldMultiplier);
        mob.setHealth(Math.max(0.0F, Math.min(mob.getMaxHealth(), mob.getMaxHealth() * healthRatio)));
    }

    private static void divideBase(Mob mob, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> type,
                                   double divisor) {
        AttributeInstance attribute = mob.getAttribute(type);
        if (attribute != null && attribute.getBaseValue() > 0.0) {
            attribute.setBaseValue(attribute.getBaseValue() / divisor);
        }
    }
}
