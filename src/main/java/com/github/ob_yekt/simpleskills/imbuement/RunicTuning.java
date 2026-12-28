package com.github.ob_yekt.simpleskills.imbuement;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The numbers both sides need for engraving and cooldowns, taken from the server's {@link RunicConfig}
 * and sent to clients with the rune state. One instance answers every question the same way on the server
 * (cooldowns, quality, XP) and on the client (tracing tolerance, tooltips), so what a tooltip shows is what
 * the server applies.
 */
public final class RunicTuning {
    private static volatile RunicTuning current = fromConfig();
    /** The copy the client received from the server, used by tooltips and the minigame. */
    private static volatile RunicTuning synced;

    private final double[] baseCooldown = new double[RuneType.values().length];
    /** How long each power's effect lasts, in seconds (buffs, holds, burning, marking window). */
    private final double[] duration = new double[RuneType.values().length];
    private final RuneComplexity[] complexity = new RuneComplexity[RuneType.values().length];
    private final List<List<RuneEquipment>> equipment = new ArrayList<>();
    private final double[] tolerance = new double[RuneComplexity.values().length];
    private final double[] stabilityLoss = new double[RuneComplexity.values().length];

    private double proficiencyExponent = 1.0;
    private int proficiencyMaxLevel = 99;
    private double maxToleranceBonus = 0.60;
    private double maxStabilityProtection = 0.55;
    private double maxMajorMistakeProtection = 0.20;
    private double maxRecoveryBonus = 1.0;
    private double cooldownPerLevel = 0.001;
    private double maxSmithingCooldown = 0.099;

    private double unstableCooldown = 1.06;
    private double perfectCooldown = 0.95;
    private double maxTotalCooldownReduction = 0.30;
    private double perfectMinAccuracy = 0.82;
    private double perfectMinStability = 0.85;
    private int perfectMaxFalters = 0;
    private double unstableBelowAccuracy = 0.50;
    private double unstableBelowStability = 0.50;
    private int unstableFromFalters = 2;

    private boolean resonanceEnabled = true;
    private double arcaneCooldownAtThree = 0.15;
    private double resonanceMaxBonus = 0.30;

    private RunicTuning() {
        for (RuneType type : RuneType.values()) {
            baseCooldown[type.ordinal()] = type.defaultCooldownSeconds();
            duration[type.ordinal()] = type.defaultDurationSeconds();
            complexity[type.ordinal()] = type.defaultComplexity();
            equipment.add(type.defaultEquipment());
        }
        for (RuneComplexity c : RuneComplexity.values()) {
            tolerance[c.ordinal()] = c.defaultTolerance();
            stabilityLoss[c.ordinal()] = c.defaultStabilityLoss();
        }
    }

    /** The server's tuning (also the client's until the server sends its own). */
    public static RunicTuning current() {
        return current;
    }

    /** What the client should show: the server's copy once it arrived, the local defaults before. */
    public static RunicTuning display() {
        RunicTuning value = synced;
        return value != null ? value : current;
    }

    /** Client only: stores the server's copy (or clears it on disconnect with {@code null}). */
    public static void setSynced(RunicTuning value) {
        synced = value;
    }

    /** Rebuilt whenever the configuration is (re)loaded. */
    static void rebuild() {
        current = fromConfig();
    }

    public static RunicTuning fromConfig() {
        RunicTuning t = new RunicTuning();
        RunicConfig.Data d = RunicConfig.get();
        for (RuneType type : RuneType.values()) {
            t.baseCooldown[type.ordinal()] = Math.max(0.0, RunicConfig.ability(type).cooldownSeconds);
            t.duration[type.ordinal()] = Math.max(0.0, RunicConfig.ability(type).durationSeconds);
            t.complexity[type.ordinal()] = RunicConfig.complexity(type);
            t.equipment.set(type.ordinal(), List.copyOf(RunicConfig.equipment(type)));
        }
        for (RuneComplexity c : RuneComplexity.values()) {
            RunicConfig.ComplexityTuning ct = RunicConfig.complexityTuning(c);
            t.tolerance[c.ordinal()] = ct.toleranceMultiplier;
            t.stabilityLoss[c.ordinal()] = ct.stabilityLossMultiplier;
        }
        RunicConfig.Smithing s = d.smithing;
        t.proficiencyExponent = s.proficiencyExponent;
        t.proficiencyMaxLevel = Math.max(1, s.proficiencyMaxLevel);
        t.maxToleranceBonus = s.maxToleranceBonus;
        t.maxStabilityProtection = s.maxStabilityProtection;
        t.maxMajorMistakeProtection = s.maxMajorMistakeProtection;
        t.maxRecoveryBonus = s.maxRecoveryBonus;
        t.cooldownPerLevel = s.enabled ? s.cooldownReductionPerLevel : 0.0;
        t.maxSmithingCooldown = s.enabled ? s.maxCooldownReduction : 0.0;
        if (!s.enabled) {
            t.maxToleranceBonus = 0.0;
            t.maxStabilityProtection = 0.0;
            t.maxMajorMistakeProtection = 0.0;
            t.maxRecoveryBonus = 0.0;
        }
        RunicConfig.Quality q = d.quality;
        t.unstableCooldown = q.unstableCooldownMultiplier;
        t.perfectCooldown = q.perfectCooldownMultiplier;
        t.maxTotalCooldownReduction = q.maxTotalCooldownReduction;
        t.perfectMinAccuracy = q.perfectMinAccuracy;
        t.perfectMinStability = q.perfectMinStability;
        t.perfectMaxFalters = q.perfectMaxFalters;
        t.unstableBelowAccuracy = q.unstableBelowAccuracy;
        t.unstableBelowStability = q.unstableBelowStability;
        t.unstableFromFalters = q.unstableFromFalters;
        t.resonanceEnabled = d.resonance.enabled;
        t.arcaneCooldownAtThree = d.resonance.arcaneCooldownReductionAtThree;
        t.resonanceMaxBonus = d.resonance.maxBonus;
        return t;
    }

    // ------------------------------------------------------------------ smithing proficiency

    /** Smithing proficiency from 0 to 1: almost nothing at level 1, everything at level 99. */
    public double proficiency(int smithingLevel) {
        double p = Math.max(0, Math.min(proficiencyMaxLevel, smithingLevel)) / (double) proficiencyMaxLevel;
        return Math.pow(p, proficiencyExponent);
    }

    public RuneComplexity complexity(RuneType type) {
        return complexity[type.ordinal()];
    }

    /** Equipment kinds this rune can go on (only swords can actually be engraved for now). */
    public List<RuneEquipment> equipment(RuneType type) {
        return equipment.get(type.ordinal());
    }

    /** True when the rune can be engraved on equipment of this kind in this version. */
    public boolean canEngrave(RuneType type, RuneEquipment kind) {
        return kind != null && kind.supported() && equipment(type).contains(kind);
    }

    /** Multiplier on every tracing distance: tighter for elaborate runes, wider with Smithing. */
    public double toleranceScale(RuneType type, int smithingLevel) {
        return tolerance[complexity(type).ordinal()] * (1.0 + maxToleranceBonus * proficiency(smithingLevel));
    }

    /** Share of the stability lost to a small slip, after Smithing's protection. */
    public double slipLossScale(RuneType type, int smithingLevel) {
        return stabilityLoss[complexity(type).ordinal()] * (1.0 - maxStabilityProtection * proficiency(smithingLevel));
    }

    /** Share of the stability lost to a real falter, after Smithing's (smaller) protection. */
    public double falterLossScale(RuneType type, int smithingLevel) {
        return stabilityLoss[complexity(type).ordinal()] * (1.0 - maxMajorMistakeProtection * proficiency(smithingLevel));
    }

    /** How fast clean tracing wins back stability lost to small slips. */
    public double recoveryScale(int smithingLevel) {
        return 1.0 + maxRecoveryBonus * proficiency(smithingLevel);
    }

    // ------------------------------------------------------------------ quality

    /**
     * Grades a completed tracing. {@code accuracy} is 1 for a path traced exactly on the line and falls as
     * the wand strays; {@code stability} is what is left of it; {@code falters} counts the real mistakes.
     */
    public EngravingQuality grade(double accuracy, double stability, int falters) {
        if (falters >= unstableFromFalters || accuracy < unstableBelowAccuracy || stability < unstableBelowStability) {
            return EngravingQuality.UNSTABLE;
        }
        if (falters <= perfectMaxFalters && accuracy >= perfectMinAccuracy && stability >= perfectMinStability) {
            return EngravingQuality.PERFECT;
        }
        return EngravingQuality.STABLE;
    }

    // ------------------------------------------------------------------ cooldowns

    public double baseCooldownSeconds(RuneType type) {
        return baseCooldown[type.ordinal()];
    }

    /** How long the power's effect lasts, in seconds, before Rune Resonance. */
    public double durationSeconds(RuneType type) {
        return duration[type.ordinal()];
    }

    /** Smithing's cooldown reduction: 0.1% per level by default, 9.9% at level 99. */
    public double smithingCooldownReduction(int smithingLevel) {
        return Math.max(0.0, Math.min(maxSmithingCooldown, cooldownPerLevel * Math.max(0, smithingLevel)));
    }

    public double qualityCooldownMultiplier(EngravingQuality quality) {
        if (quality == EngravingQuality.UNSTABLE) return unstableCooldown;
        if (quality == EngravingQuality.PERFECT) return perfectCooldown;
        return 1.0;
    }

    private double resonanceCooldownMultiplier(RuneFamily family, Map<RuneFamily, Integer> familyCounts) {
        if (!resonanceEnabled || family != RuneFamily.ARCANE || familyCounts == null
                || familyCounts.getOrDefault(family, 0) < 3) {
            return 1.0;
        }
        return 1.0 - Math.min(Math.max(0.0, resonanceMaxBonus), Math.max(0.0, arcaneCooldownAtThree));
    }

    /**
     * The real cooldown of a rune, in seconds: base, Rune Resonance, engraving quality and Smithing. The
     * reductions together never go past {@code maxTotalCooldownReduction}. Used by the server when a rune
     * is cast and by the tooltips, so both always agree.
     */
    public double cooldownSeconds(RuneType type, EngravingQuality quality, int smithingLevel,
                                  Map<RuneFamily, Integer> familyCounts) {
        double base = baseCooldownSeconds(type);
        double multiplier = resonanceCooldownMultiplier(type.family(), familyCounts)
                * qualityCooldownMultiplier(quality)
                * (1.0 - smithingCooldownReduction(smithingLevel));
        multiplier = Math.max(1.0 - maxTotalCooldownReduction, multiplier);
        return Math.max(0.5, base * multiplier);
    }

    /** Same as {@link #cooldownSeconds} for the rune in {@code slot} of a sword. */
    public double cooldownSeconds(net.minecraft.world.item.ItemStack sword, int slot, int smithingLevel) {
        RuneType type = SwordRunes.slots(sword).get(slot);
        if (type == null) return 0.0;
        return cooldownSeconds(type, SwordRunes.quality(sword, slot), smithingLevel, SwordRunes.familyCounts(sword));
    }

    // ------------------------------------------------------------------ sync

    public JsonObject toJson() {
        JsonObject o = new JsonObject();
        JsonObject runes = new JsonObject();
        for (RuneType type : RuneType.values()) {
            JsonObject r = new JsonObject();
            r.addProperty("cd", baseCooldown[type.ordinal()]);
            r.addProperty("du", duration[type.ordinal()]);
            r.addProperty("cx", complexity[type.ordinal()].id());
            JsonArray kinds = new JsonArray();
            for (RuneEquipment kind : equipment.get(type.ordinal())) kinds.add(kind.id());
            r.add("eq", kinds);
            runes.add(type.id(), r);
        }
        o.add("runes", runes);
        JsonObject cx = new JsonObject();
        for (RuneComplexity c : RuneComplexity.values()) {
            JsonArray v = new JsonArray();
            v.add(tolerance[c.ordinal()]);
            v.add(stabilityLoss[c.ordinal()]);
            cx.add(c.id(), v);
        }
        o.add("cx", cx);
        double[] numbers = {proficiencyExponent, proficiencyMaxLevel, maxToleranceBonus, maxStabilityProtection,
                maxMajorMistakeProtection, maxRecoveryBonus, cooldownPerLevel, maxSmithingCooldown, unstableCooldown,
                perfectCooldown, maxTotalCooldownReduction, perfectMinAccuracy, perfectMinStability, perfectMaxFalters,
                unstableBelowAccuracy, unstableBelowStability, unstableFromFalters, resonanceEnabled ? 1 : 0,
                arcaneCooldownAtThree, resonanceMaxBonus};
        JsonArray n = new JsonArray();
        for (double value : numbers) n.add(value);
        o.add("n", n);
        return o;
    }

    /** Reads what {@link #toJson()} wrote; anything missing keeps its default. */
    public static RunicTuning fromJson(JsonObject o) {
        RunicTuning t = new RunicTuning();
        if (o == null) return t;
        if (o.has("runes") && o.get("runes").isJsonObject()) {
            for (Map.Entry<String, JsonElement> entry : o.getAsJsonObject("runes").entrySet()) {
                RuneType type = RuneType.byId(entry.getKey());
                if (type == null || !entry.getValue().isJsonObject()) continue;
                JsonObject r = entry.getValue().getAsJsonObject();
                if (r.has("cd")) t.baseCooldown[type.ordinal()] = Math.max(0.0, r.get("cd").getAsDouble());
                if (r.has("du")) t.duration[type.ordinal()] = Math.max(0.0, r.get("du").getAsDouble());
                RuneComplexity c = r.has("cx") ? RuneComplexity.byId(r.get("cx").getAsString()) : null;
                if (c != null) t.complexity[type.ordinal()] = c;
                if (r.has("eq") && r.get("eq").isJsonArray()) {
                    List<RuneEquipment> kinds = new ArrayList<>();
                    for (JsonElement e : r.getAsJsonArray("eq")) {
                        RuneEquipment kind = RuneEquipment.byId(e.getAsString());
                        if (kind != null && !kinds.contains(kind)) kinds.add(kind);
                    }
                    t.equipment.set(type.ordinal(), List.copyOf(kinds));
                }
            }
        }
        if (o.has("cx") && o.get("cx").isJsonObject()) {
            for (Map.Entry<String, JsonElement> entry : o.getAsJsonObject("cx").entrySet()) {
                RuneComplexity c = RuneComplexity.byId(entry.getKey());
                if (c == null || !entry.getValue().isJsonArray() || entry.getValue().getAsJsonArray().size() < 2) continue;
                t.tolerance[c.ordinal()] = entry.getValue().getAsJsonArray().get(0).getAsDouble();
                t.stabilityLoss[c.ordinal()] = entry.getValue().getAsJsonArray().get(1).getAsDouble();
            }
        }
        if (o.has("n") && o.get("n").isJsonArray()) {
            JsonArray n = o.getAsJsonArray("n");
            double[] v = new double[20];
            if (n.size() < v.length) return t;
            for (int i = 0; i < v.length; i++) v[i] = n.get(i).getAsDouble();
            t.proficiencyExponent = v[0];
            t.proficiencyMaxLevel = Math.max(1, (int) v[1]);
            t.maxToleranceBonus = v[2];
            t.maxStabilityProtection = v[3];
            t.maxMajorMistakeProtection = v[4];
            t.maxRecoveryBonus = v[5];
            t.cooldownPerLevel = v[6];
            t.maxSmithingCooldown = v[7];
            t.unstableCooldown = v[8];
            t.perfectCooldown = v[9];
            t.maxTotalCooldownReduction = v[10];
            t.perfectMinAccuracy = v[11];
            t.perfectMinStability = v[12];
            t.perfectMaxFalters = (int) v[13];
            t.unstableBelowAccuracy = v[14];
            t.unstableBelowStability = v[15];
            t.unstableFromFalters = (int) v[16];
            t.resonanceEnabled = v[17] != 0;
            t.arcaneCooldownAtThree = v[18];
            t.resonanceMaxBonus = v[19];
        }
        return t;
    }
}
