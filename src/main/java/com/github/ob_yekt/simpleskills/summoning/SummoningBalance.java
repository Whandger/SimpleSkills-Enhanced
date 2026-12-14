package com.github.ob_yekt.simpleskills.summoning;

import java.util.ArrayList;
import java.util.List;

/**
 * Every Summoning formula. The server uses these numbers for its rolls, and the extraction screen shows
 * the exact same breakdown, so the displayed chance is always the chance that will be rolled.
 */
public final class SummoningBalance {
    public static final int MAX_LEVEL = 99;

    private SummoningBalance() {}

    // =====================================================================================
    // Probabilities
    // =====================================================================================

    /** One line of a chance breakdown (translation key + signed contribution as a fraction). */
    public record Modifier(String key, double value) {}

    /** A probability with the modifiers that produced it, before and after clamping. */
    public record Chance(double value, List<Modifier> modifiers) {}

    /**
     * Aura Drop Chance = (Base + Level Bonus - Difficulty Penalty) x mob-level factor x rarity factor,
     * times source multipliers, clamped. Bosses never fall below the boss floor.
     */
    public static Chance auraDropChance(int summoningLevel, MobProfile profile, boolean killedByShadow,
                                        boolean fromSpawner) {
        List<Modifier> mods = new ArrayList<>();
        double base = SummoningConfig.auraBaseChance;
        double levelBonus = clampLevel(summoningLevel) * SummoningConfig.auraLevelBonusPerLevel;
        double penalty = profile.difficulty() * SummoningConfig.auraDifficultyPenalty * SummoningConfig.difficultyMultiplier;
        mods.add(new Modifier("summoning.simpleskills.modifier.base", base));
        mods.add(new Modifier("summoning.simpleskills.modifier.level", levelBonus));
        mods.add(new Modifier("summoning.simpleskills.modifier.difficulty", -penalty));

        double mobLevelFactor = Math.max(0.05, 1.0 - Math.max(0, profile.mobLevel() - 1)
                * SummoningConfig.auraMobLevelReductionPerLevel * SummoningConfig.difficultyMultiplier);
        double rarityFactor = switch (profile.tier()) {
            case COMMON -> 1.0;
            case UNCOMMON -> SummoningConfig.auraUncommonMultiplier;
            case RARE -> SummoningConfig.auraRareMultiplier;
            case ELITE -> SummoningConfig.auraEliteMultiplier;
            case BOSS -> SummoningConfig.auraBossMultiplier;
        };
        double chance = (base + levelBonus - penalty) * mobLevelFactor * rarityFactor
                * SummoningConfig.auraChanceMultiplier;
        if (killedByShadow) chance *= SummoningConfig.shadowKillAuraMultiplier;
        if (fromSpawner) chance *= SummoningConfig.spawnerAuraMultiplier;

        double min = profile.boss() ? Math.max(SummoningConfig.auraMinChance, SummoningConfig.auraBossMinChance)
                : SummoningConfig.auraMinChance;
        chance = clamp(chance, min, Math.max(min, SummoningConfig.auraMaxChance));
        return new Chance(chance, mods);
    }

    /**
     * Extraction Chance = Base + Summoning Bonus - Creature Power, mob-level, rarity and failure penalties.
     *
     * @param failedAttempts attempts already failed on this aura (0 for the first attempt)
     */
    public static Chance extractionChance(int summoningLevel, MobProfile profile, int failedAttempts) {
        List<Modifier> mods = new ArrayList<>();
        int level = clampLevel(summoningLevel);
        double base = SummoningConfig.extractionBaseChance;
        double levelBonus = level * SummoningConfig.extractionLevelBonusPerLevel;
        double difficulty = profile.difficulty() * SummoningConfig.extractionDifficultyPenalty * SummoningConfig.difficultyMultiplier;
        double mobLevelPenalty = Math.max(0, profile.mobLevel() - 1)
                * SummoningConfig.extractionMobLevelPenaltyPerLevel * SummoningConfig.difficultyMultiplier;
        double rarityPenalty = switch (profile.tier()) {
            case COMMON -> 0.0;
            case UNCOMMON -> SummoningConfig.extractionUncommonPenalty;
            case RARE -> SummoningConfig.extractionRarePenalty;
            case ELITE -> SummoningConfig.extractionElitePenalty;
            case BOSS -> SummoningConfig.extractionBossPenalty;
        } * SummoningConfig.difficultyMultiplier;
        double perFailure = level >= SummoningConfig.milestoneResonantRitual
                ? SummoningConfig.extractionFailureBonusResonant : SummoningConfig.extractionFailureBonus;
        double failurePenalty = Math.max(0, failedAttempts) * perFailure;

        mods.add(new Modifier("summoning.simpleskills.modifier.base", base));
        mods.add(new Modifier("summoning.simpleskills.modifier.level", levelBonus));
        mods.add(new Modifier("summoning.simpleskills.modifier.difficulty", -difficulty));
        if (mobLevelPenalty > 0.0) {
            mods.add(new Modifier("summoning.simpleskills.modifier.mob_level", -mobLevelPenalty));
        }
        if (rarityPenalty > 0.0) mods.add(new Modifier("summoning.simpleskills.modifier." + profile.tier().id(), -rarityPenalty));
        if (failurePenalty > 0) mods.add(new Modifier("summoning.simpleskills.modifier.failures", -failurePenalty));

        double chance = clamp(base + levelBonus - difficulty - mobLevelPenalty - rarityPenalty - failurePenalty,
                SummoningConfig.extractionMinChance, SummoningConfig.extractionMaxChance);
        return new Chance(chance, mods);
    }

    /** Rounds a probability to the precision the UI displays (0.1 %), so display and roll are identical. */
    public static double displayRounded(double chance) {
        return Math.round(chance * 1000.0) / 1000.0;
    }

    // =====================================================================================
    // XP
    // =====================================================================================

    public static int absorptionXp(MobProfile profile) {
        double xp = SummoningConfig.absorbXpBase + profile.power() * SummoningConfig.absorbXpPerPower;
        if (profile.boss()) xp *= SummoningConfig.absorbXpBossMultiplier;
        return (int) Math.round(xp);
    }

    public static int duplicateXp(MobProfile profile) {
        return Math.max(1, (int) Math.round(absorptionXp(profile) * SummoningConfig.duplicateXpFraction));
    }

    public static int combatXp(MobProfile victim) {
        return (int) Math.round(Math.max(SummoningConfig.combatXpMin, victim.power() * SummoningConfig.combatXpPerPower));
    }

    // =====================================================================================
    // Summon stats
    // =====================================================================================

    public record SummonStats(double maxHealth, double attackDamage, double movementSpeed, double armor,
                              boolean regeneration, boolean lifesteal) {}

    /** Bonus multiplier on top of the captured creature's stats: duplicate rank and the Monarch milestone. */
    public static double statScale(int summoningLevel, int rank) {
        int level = clampLevel(summoningLevel);
        double scale = 1.0 + Math.max(0, rank) * SummoningConfig.summonRankBonusPerRank;
        if (level >= SummoningConfig.milestoneMonarch) scale *= 1.0 + SummoningConfig.monarchStatBonus;
        return scale;
    }

    /**
     * Health and damage are the exact values of the creature that was killed, so its natural level and rarity
     * carry over; duplicate rank and late milestones multiply on top.
     */
    public static SummonStats summonStats(int summoningLevel, ShadowRecord record, double originalSpeed) {
        int level = clampLevel(summoningLevel);
        double scale = statScale(level, record.rank());
        ShadowTier tier = ShadowTier.byId(record.tier());
        double health = Math.max(1.0, record.maxHealth());
        double damage = record.attack() > 0.0 ? record.attack()
                : SummoningConfig.summonPassiveDamageFloor * (record.wildVariant()
                        ? WorldMobScaling.damageStatMultiplier(record.mobLevel(), tier) : 1.0);
        double damageScale = scale;
        if (level >= SummoningConfig.milestoneSovereign) damageScale *= 1.0 + SummoningConfig.sovereignDamageBonus;
        double speed = Math.max(SummoningConfig.summonMinSpeed, originalSpeed * SummoningConfig.summonSpeedMultiplier);
        double flatDamage = level >= SummoningConfig.milestoneShadowMight ? SummoningConfig.shadowMightDamageBonus : 0.0;
        return new SummonStats(
                Math.max(1.0, health * scale),
                Math.max(0.5, damage * damageScale + flatDamage),
                speed,
                level * SummoningConfig.summonArmorPerLevel,
                level >= SummoningConfig.milestoneRegeneration,
                level >= SummoningConfig.milestoneLifesteal);
    }

    /** Cooldown after a shadow is destroyed, in ticks. */
    public static int summonCooldownTicks(int summoningLevel) {
        int level = clampLevel(summoningLevel);
        double seconds = SummoningConfig.summonCooldownSeconds - level * SummoningConfig.summonCooldownReductionPerLevel;
        seconds = Math.max(SummoningConfig.summonMinCooldownSeconds, seconds);
        if (level >= SummoningConfig.milestoneSwiftReturn) seconds *= 0.5;
        return (int) Math.round(seconds * 20.0);
    }

    public static int auraLifetimeTicks(int summoningLevel) {
        int ticks = Math.max(20, SummoningConfig.auraLifetimeSeconds * 20);
        return clampLevel(summoningLevel) >= SummoningConfig.milestoneLingeringAura ? ticks * 2 : ticks;
    }

    // =====================================================================================
    // Milestones (shown in the Skills Overview and in the Grimoire "Upgrades" tab)
    // =====================================================================================

    public record Milestone(int level, String key) {}

    public static List<Milestone> milestones() {
        return List.of(
                new Milestone(1, "summoning.simpleskills.milestone.extraction"),
                new Milestone(SummoningConfig.milestoneSpectral, "summoning.simpleskills.milestone.spectral"),
                new Milestone(SummoningConfig.milestoneRegeneration, "summoning.simpleskills.milestone.regeneration"),
                new Milestone(SummoningConfig.milestoneCrimson, "summoning.simpleskills.milestone.crimson"),
                new Milestone(SummoningConfig.milestoneShadowMight, "summoning.simpleskills.milestone.shadow_might"),
                new Milestone(SummoningConfig.milestoneGalactic, "summoning.simpleskills.milestone.galactic"),
                new Milestone(SummoningConfig.milestoneResonantRitual, "summoning.simpleskills.milestone.resonant_ritual"),
                new Milestone(SummoningConfig.milestoneLifesteal, "summoning.simpleskills.milestone.lifesteal"),
                new Milestone(SummoningConfig.milestoneAstral, "summoning.simpleskills.milestone.astral"),
                new Milestone(SummoningConfig.milestoneSwiftReturn, "summoning.simpleskills.milestone.swift_return"),
                new Milestone(SummoningConfig.milestoneLingeringAura, "summoning.simpleskills.milestone.lingering_aura"),
                new Milestone(SummoningConfig.milestoneSovereign, "summoning.simpleskills.milestone.sovereign"),
                new Milestone(SummoningConfig.milestoneMonarch, "summoning.simpleskills.milestone.monarch"));
    }

    // =====================================================================================

    /** Displayed creature level: 1.5 x sqrt(Mob Power Score), plus one per rank (duplicates absorbed); 1..99. */
    public static int shadowLevel(double power, int rank) {
        int base = (int) Math.round(1.5 * Math.sqrt(Math.max(0.0, power)));
        return Math.max(1, Math.min(MAX_LEVEL, base + Math.max(0, rank)));
    }

    /** A captured shadow keeps its source mob level; absorbed duplicates add one level each. */
    public static int shadowLevel(int mobLevel, int rank) {
        return Math.max(1, Math.min(MAX_LEVEL, Math.max(1, mobLevel) + Math.max(0, rank)));
    }

    /** Lowest Summoning level whose first extraction attempt reaches {@code recommendedExtractionChance}. */
    public static int recommendedLevel(MobProfile profile) {
        for (int level = 1; level <= MAX_LEVEL; level++) {
            if (extractionChance(level, profile, 0).value() >= SummoningConfig.recommendedExtractionChance) return level;
        }
        return MAX_LEVEL;
    }

    public static int clampLevel(int level) {
        return Math.max(1, Math.min(MAX_LEVEL, level));
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
