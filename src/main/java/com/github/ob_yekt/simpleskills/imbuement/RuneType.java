package com.github.ob_yekt.simpleskills.imbuement;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Every engravable rune. Each rune is one item with one active ability.
 * Cooldowns and damage are defaults; {@link RunicConfig} can override them.
 */
public enum RuneType {
    // Fire
    INFERNO_SLASH(RuneFamily.FIRE, RuneRarity.COMMON, 8, 7.0F, 0),
    FLAMEBURST(RuneFamily.FIRE, RuneRarity.UNCOMMON, 12, 6.0F, 5),
    PHOENIX_STRIKE(RuneFamily.FIRE, RuneRarity.RARE, 20, 10.0F, 4),
    METEOR_BRAND(RuneFamily.FIRE, RuneRarity.EPIC, 25, 14.0F, 6),
    // Frost
    ICE_LANCE(RuneFamily.FROST, RuneRarity.COMMON, 8, 7.0F, 3),
    FROST_NOVA(RuneFamily.FROST, RuneRarity.UNCOMMON, 14, 5.0F, 4),
    GLACIAL_STEP(RuneFamily.FROST, RuneRarity.RARE, 12, 4.0F, 3),
    ABSOLUTE_ZERO(RuneFamily.FROST, RuneRarity.EPIC, 30, 4.0F, 4),
    // Arcane
    VOID_SLASH(RuneFamily.ARCANE, RuneRarity.COMMON, 10, 8.0F, 0),
    BLINK(RuneFamily.ARCANE, RuneRarity.UNCOMMON, 15, 0.0F, 0),
    ARCANE_NOVA(RuneFamily.ARCANE, RuneRarity.RARE, 20, 9.0F, 0),
    GRAVITON(RuneFamily.ARCANE, RuneRarity.EPIC, 25, 1.5F, 4),
    RIFT(RuneFamily.ARCANE, RuneRarity.EPIC, 30, 3.0F, 5),
    // Nature
    ENTANGLE(RuneFamily.NATURE, RuneRarity.COMMON, 12, 1.0F, 3),
    THORN_PRISON(RuneFamily.NATURE, RuneRarity.UNCOMMON, 16, 4.0F, 3),
    EARTHSHATTER(RuneFamily.NATURE, RuneRarity.RARE, 18, 9.0F, 0),
    NATURES_EMBRACE(RuneFamily.NATURE, RuneRarity.EPIC, 25, 2.0F, 8),
    // Lightning
    // (Saved ids keep their first names: storm_dash is Flash Strike, chain_lightning is Thunder Execution and
    // overcharge is Thunder God, so swords engraved before the Lightning rework keep their runes.)
    STORM_DASH(RuneFamily.LIGHTNING, RuneRarity.COMMON, 10, 6.0F, 0),
    THUNDERCLAP(RuneFamily.LIGHTNING, RuneRarity.UNCOMMON, 15, 6.0F, 1.5),
    CHAIN_LIGHTNING(RuneFamily.LIGHTNING, RuneRarity.RARE, 20, 9.0F, 3),
    OVERCHARGE(RuneFamily.LIGHTNING, RuneRarity.EPIC, 25, 0.0F, 5),
    // Special runes (boss and region exclusives)
    CRIMSON_HARVEST(RuneFamily.BLOOD, RuneRarity.LEGENDARY, 22, 10.0F, 0),
    RADIANT_JUDGMENT(RuneFamily.DIVINE, RuneRarity.LEGENDARY, 28, 12.0F, 6),
    SINGULARITY(RuneFamily.VOID, RuneRarity.MYTHIC, 35, 18.0F, 3),
    SOUL_WAVE(RuneFamily.SOUL, RuneRarity.MYTHIC, 26, 14.0F, 0);

    private final RuneFamily family;
    private final RuneRarity rarity;
    private final int cooldownSeconds;
    private final float damage;
    private final double durationSeconds;

    RuneType(RuneFamily family, RuneRarity rarity, int cooldownSeconds, float damage, double durationSeconds) {
        this.family = family;
        this.rarity = rarity;
        this.cooldownSeconds = cooldownSeconds;
        this.damage = damage;
        this.durationSeconds = durationSeconds;
    }

    public RuneFamily family() { return family; }
    public RuneRarity rarity() { return rarity; }
    public int defaultCooldownSeconds() { return cooldownSeconds; }
    public float defaultDamage() { return damage; }
    public double defaultDurationSeconds() { return durationSeconds; }

    /**
     * The sword technique the power is performed with: every rune leaves the blade through a slash, a thrust,
     * a strike to the ground, a dash or an invocation with the sword as its focus.
     */
    public RuneMotion motion() {
        return switch (this) {
            case INFERNO_SLASH -> RuneMotion.SLASH_DIAGONAL;
            case FLAMEBURST, EARTHSHATTER -> RuneMotion.SLAM;
            case PHOENIX_STRIKE -> RuneMotion.LUNGE;
            case METEOR_BRAND -> RuneMotion.SLASH_RISING;
            case ICE_LANCE -> RuneMotion.THRUST;
            case CHAIN_LIGHTNING -> RuneMotion.MARK_STANCE;
            case FROST_NOVA, THORN_PRISON -> RuneMotion.STAB_DOWN;
            case GLACIAL_STEP -> RuneMotion.DASH;
            case ABSOLUTE_ZERO, GRAVITON, SINGULARITY -> RuneMotion.PLANT;
            case VOID_SLASH -> RuneMotion.SLASH;
            case BLINK -> RuneMotion.BLINK;
            case ARCANE_NOVA -> RuneMotion.SPIN_SLAM;
            case RIFT -> RuneMotion.SLASH_VERTICAL;
            case ENTANGLE -> RuneMotion.SWEEP_LOW;
            case NATURES_EMBRACE -> RuneMotion.CHANNEL;
            case OVERCHARGE -> RuneMotion.THUNDER_RAISE;
            case STORM_DASH -> RuneMotion.FLASH;
            case THUNDERCLAP -> RuneMotion.LEAP_SLAM;
            case CRIMSON_HARVEST -> RuneMotion.REAP;
            case RADIANT_JUDGMENT -> RuneMotion.RAISE;
            case SOUL_WAVE -> RuneMotion.SLASH_BACKHAND;
        };
    }

    /**
     * How elaborate this rune's drawing is, from its power: common runes are simple, the boss runes are
     * masterworks. {@link RunicConfig} can override it per rune.
     */
    public RuneComplexity defaultComplexity() {
        return switch (this) {
            case INFERNO_SLASH, FLAMEBURST, ICE_LANCE, VOID_SLASH, ENTANGLE, STORM_DASH -> RuneComplexity.SIMPLE;
            case PHOENIX_STRIKE, FROST_NOVA, GLACIAL_STEP, BLINK, ARCANE_NOVA, THORN_PRISON, EARTHSHATTER, THUNDERCLAP, CHAIN_LIGHTNING -> RuneComplexity.INTERMEDIATE;
            case METEOR_BRAND, ABSOLUTE_ZERO, GRAVITON, RIFT, NATURES_EMBRACE, OVERCHARGE -> RuneComplexity.ADVANCED;
            case CRIMSON_HARVEST, RADIANT_JUDGMENT, SINGULARITY, SOUL_WAVE -> RuneComplexity.MASTERWORK;
        };
    }

    /** Equipment this rune can be engraved on by default. Only swords for now. */
    public java.util.List<RuneEquipment> defaultEquipment() {
        return java.util.List.of(RuneEquipment.SWORDS);
    }

    /** Stable id used in item ids, saved sword data, config and translations. */
    public String id() { return name().toLowerCase(Locale.ROOT); }

    /** Item path, e.g. {@code rune_inferno_slash}. */
    public String itemPath() { return "rune_" + id(); }

    public String translationKey() { return "item.simpleskills." + itemPath(); }

    public static RuneType byId(String id) {
        if (id == null || id.isEmpty()) return null;
        String normalized = id.toLowerCase(Locale.ROOT);
        for (RuneType type : values()) if (type.id().equals(normalized)) return type;
        return null;
    }

    public static List<RuneType> ofFamily(RuneFamily family) {
        List<RuneType> list = new ArrayList<>();
        for (RuneType type : values()) if (type.family == family) list.add(type);
        return list;
    }
}
