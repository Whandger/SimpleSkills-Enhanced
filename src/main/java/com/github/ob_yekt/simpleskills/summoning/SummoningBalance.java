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
     * Aura Drop Chance = Base + Level Bonus - Difficulty Penalty, times source multipliers, clamped.
     * Bosses never fall below the boss floor.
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

        double chance = (base + levelBonus - penalty) * SummoningConfig.auraChanceMultiplier;
        if (killedByShadow) chance *= SummoningConfig.shadowKillAuraMultiplier;
        if (fromSpawner) chance *= SummoningConfig.spawnerAuraMultiplier;

        double min = profile.boss() ? Math.max(SummoningConfig.auraMinChance, SummoningConfig.auraBossMinChance)
                : SummoningConfig.auraMinChance;
        chance = clamp(chance, min, Math.max(min, SummoningConfig.auraMaxChance));
        return new Chance(chance, mods);
    }

    /**
     * Extraction Chance = Base + Level Bonus - Difficulty Penalty - Elite/Boss Penalty + Failure Bonus, clamped.
     *
     * @param failedAttempts attempts already failed on this aura (0 for the first attempt)
     */
    public static Chance extractionChance(int summoningLevel, MobProfile profile, int failedAttempts) {
        List<Modifier> mods = new ArrayList<>();
        int level = clampLevel(summoningLevel);
        double base = SummoningConfig.extractionBaseChance;
        double levelBonus = level * SummoningConfig.extractionLevelBonusPerLevel;
        double difficulty = profile.difficulty() * SummoningConfig.extractionDifficultyPenalty * SummoningConfig.difficultyMultiplier;
        double classPenalty = profile.boss() ? SummoningConfig.extractionBossPenalty
                : profile.elite() ? SummoningConfig.extractionElitePenalty : 0.0;
        classPenalty *= SummoningConfig.difficultyMultiplier;
        double perFailure = level >= SummoningConfig.milestoneResonantRitual
                ? SummoningConfig.extractionFailureBonusResonant : SummoningConfig.extractionFailureBonus;
        double failureBonus = Math.max(0, failedAttempts) * perFailure;

        mods.add(new Modifier("summoning.simpleskills.modifier.base", base));
        mods.add(new Modifier("summoning.simpleskills.modifier.level", levelBonus));
        mods.add(new Modifier("summoning.simpleskills.modifier.difficulty", -difficulty));
        if (classPenalty > 0) {
            mods.add(new Modifier(profile.boss() ? "summoning.simpleskills.modifier.boss"
                    : "summoning.simpleskills.modifier.elite", -classPenalty));
        }
        if (failureBonus > 0) mods.add(new Modifier("summoning.simpleskills.modifier.failures", failureBonus));

        double chance = clamp(base + levelBonus - difficulty - classPenalty + failureBonus,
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
                              boolean shadowBolt, boolean regeneration, boolean lifesteal) {}

    /** Overall stat multiplier from profession level, duplicate rank and late milestones. */
    public static double statScale(int summoningLevel, int rank) {
        int level = clampLevel(summoningLevel);
        double scale = SummoningConfig.summonLevelScaleBase + level * SummoningConfig.summonLevelScalePerLevel;
        scale *= 1.0 + Math.max(0, rank) * SummoningConfig.summonRankBonusPerRank;
        if (level >= SummoningConfig.milestoneMonarch) scale *= 1.0 + SummoningConfig.monarchStatBonus;
        return scale;
    }

    /**
     * Health and damage use soft caps (floor + span * x / (x + halfPoint)), so a captured boss is stronger
     * than a chicken but never anywhere near its original boss strength.
     */
    public static SummonStats summonStats(int summoningLevel, ShadowRecord record, double originalSpeed) {
        int level = clampLevel(summoningLevel);
        double scale = statScale(level, record.rank());
        double health = SummoningConfig.summonHealthFloor + SummoningConfig.summonHealthSpan
                * (record.maxHealth() / (record.maxHealth() + SummoningConfig.summonHealthHalfPoint));
        double damage = SummoningConfig.summonDamageFloor + SummoningConfig.summonDamageSpan
                * (record.attack() / (record.attack() + SummoningConfig.summonDamageHalfPoint));
        double damageScale = scale;
        if (level >= SummoningConfig.milestoneSovereign) damageScale *= 1.0 + SummoningConfig.sovereignDamageBonus;
        double speed = Math.max(SummoningConfig.summonMinSpeed, originalSpeed * SummoningConfig.summonSpeedMultiplier);
        return new SummonStats(
                Math.max(1.0, health * scale),
                Math.max(0.5, damage * damageScale),
                speed,
                level * SummoningConfig.summonArmorPerLevel,
                level >= SummoningConfig.milestoneShadowBolt,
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
                new Milestone(SummoningConfig.milestoneShadowBolt, "summoning.simpleskills.milestone.shadow_bolt"),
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
