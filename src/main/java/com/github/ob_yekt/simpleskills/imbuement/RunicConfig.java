package com.github.ob_yekt.simpleskills.imbuement;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.github.ob_yekt.simpleskills.crafting.CraftingRarity;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Server configuration for Runic Imbuement: {@code config/simpleskills/runic_imbuement.json}.
 * Missing entries fall back to the defaults below, and the file is rewritten with every known key.
 */
public final class RunicConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final Path PATH = FabricLoader.getInstance().getConfigDir()
            .resolve("simpleskills").resolve("runic_imbuement.json");

    /** Per-ability tuning. */
    public static final class Ability {
        public double cooldownSeconds;
        public double damage;
        public double durationSeconds;

        public Ability() {}

        Ability(RuneType type) {
            this.cooldownSeconds = type.defaultCooldownSeconds();
            this.damage = type.defaultDamage();
            this.durationSeconds = type.defaultDurationSeconds();
        }
    }

    /** Modest bonuses for repeating a family on the same sword. */
    public static final class Resonance {
        public boolean enabled = true;
        /** Fire: extra fire ability damage for each Fire rune beyond the first. */
        public double fireDamagePerExtraRune = 0.12;
        /** Frost: extra frost effect duration for each Frost rune beyond the first. */
        public double frostDurationPerExtraRune = 0.20;
        /** Lightning: extra Chain Lightning jumps for each Lightning rune beyond the first. */
        public int lightningExtraChainsPerExtraRune = 1;
        /** Arcane: cooldown reduction of Arcane abilities once three Arcane runes share a sword. */
        public double arcaneCooldownReductionAtThree = 0.15;
        /** Nature: extra healing for each Nature rune beyond the first. */
        public double natureHealingPerExtraRune = 0.15;
        /** Any other family: extra damage for each repeated rune. */
        public double otherDamagePerExtraRune = 0.06;
        /** Hard cap for any single resonance bonus. */
        public double maxBonus = 0.30;
    }

    /** Tracing difficulty of one complexity category. */
    public static final class ComplexityTuning {
        /** Multiplier on the tracing distances (follow, grab, falter); lower is stricter. */
        public double toleranceMultiplier = 1.0;
        /** Multiplier on the stability lost to slips and falters; higher is harsher. */
        public double stabilityLossMultiplier = 1.0;

        public ComplexityTuning() {}

        ComplexityTuning(RuneComplexity complexity) {
            this.toleranceMultiplier = complexity.defaultTolerance();
            this.stabilityLossMultiplier = complexity.defaultStabilityLoss();
        }
    }

    /**
     * Smithing and rune engraving. Proficiency grows linearly with every Smithing level:
     * {@code progress = (level / proficiencyMaxLevel) ^ proficiencyExponent}, from almost 0 at level 1 to 1 at 99.
     */
    public static final class Smithing {
        public boolean enabled = true;
        /** Smithing XP for a successful engraving, by the rune's rarity (before the quality multiplier). */
        public Map<String, Integer> xpPerRuneRarity = new LinkedHashMap<>();
        /** XP multiplier by engraving result: failed, unstable, stable, perfect. */
        public Map<String, Double> qualityXpMultiplier = new LinkedHashMap<>();
        /** 1.0 keeps the progression linear; above 1 back-loads it, below 1 front-loads it. */
        public double proficiencyExponent = 1.0;
        public int proficiencyMaxLevel = 99;
        /** Extra tracing distance at full proficiency (0.60 = the window is 60% wider at Smithing 99). */
        public double maxToleranceBonus = 0.60;
        /** Stability lost to small slips is reduced by up to this share at full proficiency. */
        public double maxStabilityProtection = 0.55;
        /** Stability lost to a real falter is reduced by up to this share at full proficiency. */
        public double maxMajorMistakeProtection = 0.20;
        /** Stability won back from small slips by tracing cleanly again: up to this much faster at 99. */
        public double maxRecoveryBonus = 1.0;
        /** Rune cooldown reduction per Smithing level (0.001 = 0.1% per level). */
        public double cooldownReductionPerLevel = 0.001;
        /** Cap of the Smithing cooldown reduction (0.099 = 9.9%, reached at level 99). */
        public double maxCooldownReduction = 0.099;
    }

    /** Engraving quality: how it is judged and its small efficiency effects. */
    public static final class Quality {
        /** Cooldown multiplier of runes engraved Unstable (1.06 = 6% longer). */
        public double unstableCooldownMultiplier = 1.06;
        /** Cooldown multiplier of runes engraved Perfect (0.95 = 5% shorter). */
        public double perfectCooldownMultiplier = 0.95;
        /** Smithing, quality and Rune Resonance together never cut a cooldown by more than this share. */
        public double maxTotalCooldownReduction = 0.30;
        /** Perfect needs at least this tracing accuracy (0..1), this much stability left and no more falters. */
        public double perfectMinAccuracy = 0.82;
        public double perfectMinStability = 0.85;
        public int perfectMaxFalters = 0;
        /** Below this accuracy or stability, or from this many falters, the engraving is Unstable. */
        public double unstableBelowAccuracy = 0.50;
        public double unstableBelowStability = 0.50;
        public int unstableFromFalters = 2;
    }

    /** Chest loot rune generation across vanilla, Abyssal, Aetherial and modded chests. */
    public static final class ChestLoot {
        public boolean enabled = true;
        /** Global multiplier applied to every chest tier's rune chance (1.0 = defaults). */
        public double chanceMultiplier = 1.0;
        /** Chance (0..1) per chest tier to contain an extra rune alongside its normal loot. */
        public Map<String, Double> tierChance = new LinkedHashMap<>();
    }

    public static final class Data {
        /**
         * Version of the ability defaults this file was written with. Version 2 turned Entangle into a root
         * (3 s) and Thunderclap into a short stun (1.5 s); older files that still hold the old untouched
         * values are moved to the new ones.
         */
        public int abilityDefaultsVersion = 0;
        /** Version of the mob drop defaults so untouched older configs pick up updated drop chances. */
        public int dropDefaultsVersion = 0;
        public boolean enabled = true;
        /** Chance that a slain mob drops a rune, by the mob's danger band. */
        public Map<String, Double> dropChance = new LinkedHashMap<>();
        /** Relative weight of each rune rarity inside a family pool. */
        public Map<String, Double> rarityWeights = new LinkedHashMap<>();
        /** Elite mobs and bosses push the rarity roll towards rarer runes (weight exponent divisor). */
        public double eliteRarityBoost = 1.6;
        public double bossRarityBoost = 3.0;
        /** Rune families each mob can drop. Unlisted hostile mobs use the biome / dimension fallback. */
        public Map<String, List<String>> mobFamilies = new LinkedHashMap<>();
        /** Exclusive rune pools for bosses and rare creatures (rune ids). */
        public Map<String, List<String>> exclusiveDrops = new LinkedHashMap<>();
        /** Chance for an exclusive drop when the creature dies. */
        public Map<String, Double> exclusiveDropChance = new LinkedHashMap<>();
        public ChestLoot chestLoot = new ChestLoot();
        /** Rune slots by crafted equipment rarity. Swords without a rarity count as common. */
        public Map<String, Integer> slotsPerRarity = new LinkedHashMap<>();
        /** Lapis lazuli consumed per engraving at the Rune Table. */
        public int lapisCost = 3;
        /** Experience levels consumed per engraving at the Rune Table. */
        public int xpLevelCost = 3;
        /** Global multiplier for all rune ability damage. */
        public double damageMultiplier = 1.0;
        /** Extra rune damage per Slaying level (0.004 = +39.6% at level 99). */
        public double damagePerSlayingLevel = 0.004;
        public Map<String, Ability> abilities = new LinkedHashMap<>();
        public Resonance resonance = new Resonance();
        public Smithing smithing = new Smithing();
        public Quality quality = new Quality();
        /** Drawing complexity of each rune: simple, intermediate, advanced or masterwork. */
        public Map<String, String> runeComplexity = new LinkedHashMap<>();
        /** Tracing difficulty of each complexity category. */
        public Map<String, ComplexityTuning> complexityTuning = new LinkedHashMap<>();
        /** Equipment each rune can be engraved on. Only "swords" can be engraved in this version. */
        public Map<String, List<String>> runeEquipment = new LinkedHashMap<>();
    }

    private static Data data = defaults();

    private RunicConfig() {}

    public static Data get() { return data; }

    public static void load() {
        Data loaded = null;
        if (Files.exists(PATH)) {
            try (Reader reader = Files.newBufferedReader(PATH)) {
                loaded = GSON.fromJson(reader, Data.class);
            } catch (Exception e) {
                Simpleskills.LOGGER.error("Failed to read runic_imbuement.json, using defaults", e);
            }
        }
        data = merge(loaded);
        save();
        RunicTuning.rebuild();
    }

    private static void save() {
        try {
            Files.createDirectories(PATH.getParent());
            try (Writer writer = Files.newBufferedWriter(PATH)) {
                GSON.toJson(data, writer);
            }
        } catch (Exception e) {
            Simpleskills.LOGGER.error("Failed to write runic_imbuement.json", e);
        }
    }

    // ------------------------------------------------------------------ queries

    public static int slotsFor(CraftingRarity rarity) {
        String key = rarity == null ? "common" : rarity.id();
        Integer value = data.slotsPerRarity.get(key);
        return Math.max(0, Math.min(SwordRunes.MAX_SLOTS, value == null ? 0 : value));
    }

    public static Ability ability(RuneType type) {
        Ability ability = data.abilities.get(type.id());
        return ability != null ? ability : new Ability(type);
    }

    public static double dropChance(String band) {
        Double value = data.dropChance.get(band);
        return value == null ? 0.0 : Math.max(0.0, Math.min(1.0, value));
    }

    public static double chestChance(String tier) {
        if (data.chestLoot == null || !data.chestLoot.enabled) return 0.0;
        Double value = data.chestLoot.tierChance.get(tier);
        if (value == null) return 0.0;
        return Math.max(0.0, Math.min(1.0, value * data.chestLoot.chanceMultiplier));
    }

    public static double rarityWeight(RuneRarity rarity) {
        Double value = data.rarityWeights.get(rarity.id());
        return value == null ? 0.0 : Math.max(0.0, value);
    }

    public static RuneComplexity complexity(RuneType type) {
        RuneComplexity value = RuneComplexity.byId(data.runeComplexity.get(type.id()));
        return value != null ? value : type.defaultComplexity();
    }

    public static ComplexityTuning complexityTuning(RuneComplexity complexity) {
        ComplexityTuning tuning = data.complexityTuning.get(complexity.id());
        return tuning != null ? tuning : new ComplexityTuning(complexity);
    }

    /** Equipment kinds the rune lists; unknown names are skipped. */
    public static List<RuneEquipment> equipment(RuneType type) {
        List<String> names = data.runeEquipment.get(type.id());
        if (names == null) return type.defaultEquipment();
        List<RuneEquipment> kinds = new ArrayList<>();
        for (String name : names) {
            RuneEquipment kind = RuneEquipment.byId(name);
            if (kind != null && !kinds.contains(kind)) kinds.add(kind);
        }
        return kinds;
    }

    /** Smithing XP for engraving a rune of this rarity, before the quality multiplier. */
    public static int smithingXp(RuneRarity rarity) {
        Integer value = data.smithing.xpPerRuneRarity.get(rarity.id());
        return Math.max(0, value == null ? 0 : value);
    }

    /** XP multiplier for an engraving result; {@code null} means a failed attempt. */
    public static double qualityXpMultiplier(EngravingQuality quality) {
        Double value = data.smithing.qualityXpMultiplier.get(quality == null ? "failed" : quality.id());
        return Math.max(0.0, value == null ? 0.0 : value);
    }

    // ------------------------------------------------------------------ defaults

    private static Data merge(Data loaded) {
        Data defaults = defaults();
        if (loaded == null) return defaults;
        if (loaded.dropChance == null) loaded.dropChance = new LinkedHashMap<>();
        if (loaded.rarityWeights == null) loaded.rarityWeights = new LinkedHashMap<>();
        if (loaded.mobFamilies == null) loaded.mobFamilies = new LinkedHashMap<>();
        if (loaded.exclusiveDrops == null) loaded.exclusiveDrops = new LinkedHashMap<>();
        if (loaded.exclusiveDropChance == null) loaded.exclusiveDropChance = new LinkedHashMap<>();
        if (loaded.chestLoot == null) loaded.chestLoot = new ChestLoot();
        if (loaded.chestLoot.tierChance == null) loaded.chestLoot.tierChance = new LinkedHashMap<>();
        if (loaded.slotsPerRarity == null) loaded.slotsPerRarity = new LinkedHashMap<>();
        if (loaded.abilities == null) loaded.abilities = new LinkedHashMap<>();
        if (loaded.resonance == null) loaded.resonance = new Resonance();
        if (loaded.smithing == null) loaded.smithing = new Smithing();
        if (loaded.smithing.xpPerRuneRarity == null) loaded.smithing.xpPerRuneRarity = new LinkedHashMap<>();
        if (loaded.smithing.qualityXpMultiplier == null) loaded.smithing.qualityXpMultiplier = new LinkedHashMap<>();
        if (loaded.quality == null) loaded.quality = new Quality();
        if (loaded.runeComplexity == null) loaded.runeComplexity = new LinkedHashMap<>();
        if (loaded.complexityTuning == null) loaded.complexityTuning = new LinkedHashMap<>();
        if (loaded.runeEquipment == null) loaded.runeEquipment = new LinkedHashMap<>();
        defaults.smithing.xpPerRuneRarity.forEach(loaded.smithing.xpPerRuneRarity::putIfAbsent);
        defaults.smithing.qualityXpMultiplier.forEach(loaded.smithing.qualityXpMultiplier::putIfAbsent);
        defaults.runeComplexity.forEach(loaded.runeComplexity::putIfAbsent);
        defaults.complexityTuning.forEach(loaded.complexityTuning::putIfAbsent);
        defaults.runeEquipment.forEach(loaded.runeEquipment::putIfAbsent);
        defaults.chestLoot.tierChance.forEach(loaded.chestLoot.tierChance::putIfAbsent);
        sanitize(loaded);
        defaults.dropChance.forEach(loaded.dropChance::putIfAbsent);
        defaults.rarityWeights.forEach(loaded.rarityWeights::putIfAbsent);
        defaults.mobFamilies.forEach(loaded.mobFamilies::putIfAbsent);
        defaults.exclusiveDrops.forEach(loaded.exclusiveDrops::putIfAbsent);
        defaults.exclusiveDropChance.forEach(loaded.exclusiveDropChance::putIfAbsent);
        defaults.slotsPerRarity.forEach(loaded.slotsPerRarity::putIfAbsent);
        defaults.abilities.forEach(loaded.abilities::putIfAbsent);
        migrateAbilities(loaded);
        migrateDrops(loaded, defaults);
        loaded.lapisCost = Math.max(0, loaded.lapisCost);
        loaded.xpLevelCost = Math.max(0, loaded.xpLevelCost);
        return loaded;
    }

    static final int ABILITY_DEFAULTS_VERSION = 2;
    static final int DROP_DEFAULTS_VERSION = 2;

    /** Moves values that were never edited from older ability defaults to the current ones. */
    private static void migrateAbilities(Data d) {
        if (d.abilityDefaultsVersion < 2) {
            migrateDuration(d, RuneType.ENTANGLE, 6.0);
            migrateDuration(d, RuneType.THUNDERCLAP, 2.0);
            // Lightning rework: Thunder Execution (chain_lightning) and Thunder God (overcharge).
            migrateDuration(d, RuneType.CHAIN_LIGHTNING, 0.0);
            migrateDuration(d, RuneType.OVERCHARGE, 8.0);
            Ability execution = d.abilities.get(RuneType.CHAIN_LIGHTNING.id());
            if (execution != null && Math.abs(execution.cooldownSeconds - 12.0) < 1.0E-6) {
                execution.cooldownSeconds = RuneType.CHAIN_LIGHTNING.defaultCooldownSeconds();
            }
            if (execution != null && Math.abs(execution.damage - 7.0) < 1.0E-6) {
                execution.damage = RuneType.CHAIN_LIGHTNING.defaultDamage();
            }
        }
        d.abilityDefaultsVersion = ABILITY_DEFAULTS_VERSION;
    }

    /** Moves untouched mob drop chances from version 1 defaults to the slightly higher version 2 rates. */
    private static void migrateDrops(Data d, Data defaults) {
        if (d.dropDefaultsVersion < 2) {
            migrateMapValue(d.dropChance, defaults.dropChance, "common", 0.004);
            migrateMapValue(d.dropChance, defaults.dropChance, "uncommon", 0.006);
            migrateMapValue(d.dropChance, defaults.dropChance, "rare", 0.010);
            migrateMapValue(d.dropChance, defaults.dropChance, "elite", 0.030);
            migrateMapValue(d.dropChance, defaults.dropChance, "boss", 0.35);
            migrateMapValue(d.exclusiveDropChance, defaults.exclusiveDropChance, "simpleskills:crimson_mimic", 0.06);
            migrateMapValue(d.exclusiveDropChance, defaults.exclusiveDropChance, "simpleskills:the_burrower", 0.04);
            migrateMapValue(d.exclusiveDropChance, defaults.exclusiveDropChance, "simpleskills:aetherial_harpy", 0.015);
            migrateMapValue(d.exclusiveDropChance, defaults.exclusiveDropChance, "simpleskills:the_watcher", 0.04);
            migrateMapValue(d.exclusiveDropChance, defaults.exclusiveDropChance, "minecraft:warden", 0.25);
            migrateMapValue(d.exclusiveDropChance, defaults.exclusiveDropChance, "minecraft:wither_skeleton", 0.006);
        }
        d.dropDefaultsVersion = DROP_DEFAULTS_VERSION;
    }

    private static void migrateMapValue(Map<String, Double> target, Map<String, Double> defaults,
                                        String key, double oldDefault) {
        Double current = target.get(key);
        Double updated = defaults.get(key);
        if (current != null && updated != null && Math.abs(current - oldDefault) < 1.0E-6) {
            target.put(key, updated);
        }
    }

    private static void migrateDuration(Data d, RuneType type, double oldDefault) {
        Ability ability = d.abilities.get(type.id());
        if (ability != null && Math.abs(ability.durationSeconds - oldDefault) < 1.0E-6) {
            ability.durationSeconds = type.defaultDurationSeconds();
        }
    }

    /** Keeps hand-edited values inside sensible bounds. */
    private static void sanitize(Data d) {
        Smithing s = d.smithing;
        s.proficiencyExponent = clamp(s.proficiencyExponent, 0.25, 4.0);
        s.proficiencyMaxLevel = Math.max(1, s.proficiencyMaxLevel);
        s.maxToleranceBonus = clamp(s.maxToleranceBonus, 0.0, 1.5);
        s.maxStabilityProtection = clamp(s.maxStabilityProtection, 0.0, 0.9);
        s.maxMajorMistakeProtection = clamp(s.maxMajorMistakeProtection, 0.0, 0.6);
        s.maxRecoveryBonus = clamp(s.maxRecoveryBonus, 0.0, 3.0);
        s.cooldownReductionPerLevel = clamp(s.cooldownReductionPerLevel, 0.0, 0.01);
        s.maxCooldownReduction = clamp(s.maxCooldownReduction, 0.0, 0.5);
        Quality q = d.quality;
        q.unstableCooldownMultiplier = clamp(q.unstableCooldownMultiplier, 1.0, 1.5);
        q.perfectCooldownMultiplier = clamp(q.perfectCooldownMultiplier, 0.5, 1.0);
        q.maxTotalCooldownReduction = clamp(q.maxTotalCooldownReduction, 0.0, 0.8);
        q.perfectMinAccuracy = clamp(q.perfectMinAccuracy, 0.0, 1.0);
        q.perfectMinStability = clamp(q.perfectMinStability, 0.0, 1.0);
        q.perfectMaxFalters = Math.max(0, q.perfectMaxFalters);
        q.unstableBelowAccuracy = clamp(q.unstableBelowAccuracy, 0.0, 1.0);
        q.unstableBelowStability = clamp(q.unstableBelowStability, 0.0, 1.0);
        q.unstableFromFalters = Math.max(1, q.unstableFromFalters);
        if (d.chestLoot != null) {
            d.chestLoot.chanceMultiplier = clamp(d.chestLoot.chanceMultiplier, 0.0, 5.0);
        }
        for (ComplexityTuning tuning : d.complexityTuning.values()) {
            if (tuning == null) continue;
            tuning.toleranceMultiplier = clamp(tuning.toleranceMultiplier, 0.4, 2.0);
            tuning.stabilityLossMultiplier = clamp(tuning.stabilityLossMultiplier, 0.2, 3.0);
        }
        d.complexityTuning.values().removeIf(java.util.Objects::isNull);
    }

    private static double clamp(double value, double min, double max) {
        return Double.isNaN(value) ? min : Math.max(min, Math.min(max, value));
    }

    private static Data defaults() {
        Data d = new Data();
        d.dropChance.put("common", 0.007);
        d.dropChance.put("uncommon", 0.011);
        d.dropChance.put("rare", 0.018);
        d.dropChance.put("elite", 0.050);
        d.dropChance.put("boss", 0.45);

        d.rarityWeights.put("common", 100.0);
        d.rarityWeights.put("uncommon", 50.0);
        d.rarityWeights.put("rare", 22.0);
        d.rarityWeights.put("epic", 8.0);
        d.rarityWeights.put("legendary", 2.5);
        d.rarityWeights.put("mythic", 1.0);

        families(d, "fire", "minecraft:blaze", "minecraft:magma_cube", "minecraft:ghast", "minecraft:hoglin",
                "minecraft:piglin_brute", "minecraft:zombified_piglin", "minecraft:piglin");
        families(d, "frost", "minecraft:stray", "minecraft:polar_bear");
        families(d, "arcane", "minecraft:enderman", "minecraft:endermite", "minecraft:shulker", "minecraft:witch",
                "minecraft:evoker", "minecraft:illusioner", "minecraft:vex", "minecraft:phantom");
        families(d, "nature", "minecraft:spider", "minecraft:cave_spider", "minecraft:bogged", "minecraft:creaking",
                "minecraft:slime", "minecraft:silverfish", "minecraft:ravager");
        families(d, "lightning", "minecraft:creeper", "minecraft:breeze", "minecraft:guardian",
                "minecraft:elder_guardian");
        d.mobFamilies.put("minecraft:wither_skeleton", new ArrayList<>(List.of("fire", "soul")));
        d.mobFamilies.put("minecraft:drowned", new ArrayList<>(List.of("frost", "lightning")));
        d.mobFamilies.put("minecraft:pillager", new ArrayList<>(List.of("fire", "lightning")));
        d.mobFamilies.put("minecraft:vindicator", new ArrayList<>(List.of("fire", "arcane")));

        exclusive(d, "simpleskills:crimson_colossus", 1.0, "crimson_harvest");
        exclusive(d, "simpleskills:crimson_mimic", 0.09, "crimson_harvest");
        exclusive(d, "simpleskills:the_burrower", 0.06, "crimson_harvest");
        exclusive(d, "simpleskills:celestial_seraphim", 1.0, "radiant_judgment");
        exclusive(d, "simpleskills:aetherial_harpy", 0.025, "radiant_judgment");
        exclusive(d, "simpleskills:abyssal_fallen_king", 1.0, "singularity");
        exclusive(d, "minecraft:ender_dragon", 1.0, "singularity");
        exclusive(d, "simpleskills:the_watcher", 0.06, "singularity");
        exclusive(d, "minecraft:warden", 0.35, "singularity", "soul_wave");
        exclusive(d, "simpleskills:abyssal_samurai", 1.0, "soul_wave");
        exclusive(d, "minecraft:wither", 1.0, "soul_wave");
        exclusive(d, "minecraft:wither_skeleton", 0.010, "soul_wave");

        d.chestLoot.tierChance.put("basic", 0.12);
        d.chestLoot.tierChance.put("adventure", 0.22);
        d.chestLoot.tierChance.put("major", 0.28);
        d.chestLoot.tierChance.put("endgame", 0.38);
        d.chestLoot.tierChance.put("abyssal_house", 0.20);
        d.chestLoot.tierChance.put("abyssal_merchant", 0.28);
        d.chestLoot.tierChance.put("abyssal_noble", 0.38);
        d.chestLoot.tierChance.put("abyssal_castle", 0.35);
        d.chestLoot.tierChance.put("abyssal_castle_library", 0.45);
        d.chestLoot.tierChance.put("abyssal_castle_sanctum", 0.60);
        d.chestLoot.tierChance.put("aetherial_temple", 0.65);
        d.chestLoot.tierChance.put("other_modded", 0.18);

        d.slotsPerRarity.put("common", 0);
        d.slotsPerRarity.put("rare", 1);
        d.slotsPerRarity.put("unique", 1);
        d.slotsPerRarity.put("epic", 2);
        d.slotsPerRarity.put("legendary", 3);
        d.slotsPerRarity.put("mythic", 4);
        d.slotsPerRarity.put("transcendent", 5);

        for (RuneType type : RuneType.values()) d.abilities.put(type.id(), new Ability(type));
        d.abilityDefaultsVersion = ABILITY_DEFAULTS_VERSION;
        d.dropDefaultsVersion = DROP_DEFAULTS_VERSION;

        d.smithing.xpPerRuneRarity.put("common", 300);
        d.smithing.xpPerRuneRarity.put("uncommon", 525);
        d.smithing.xpPerRuneRarity.put("rare", 900);
        d.smithing.xpPerRuneRarity.put("epic", 1500);
        d.smithing.xpPerRuneRarity.put("legendary", 2400);
        d.smithing.xpPerRuneRarity.put("mythic", 3600);
        d.smithing.qualityXpMultiplier.put("failed", 0.0);
        d.smithing.qualityXpMultiplier.put("unstable", 0.75);
        d.smithing.qualityXpMultiplier.put("stable", 1.0);
        d.smithing.qualityXpMultiplier.put("perfect", 1.25);
        for (RuneType type : RuneType.values()) {
            d.runeComplexity.put(type.id(), type.defaultComplexity().id());
            List<String> kinds = new ArrayList<>();
            for (RuneEquipment kind : type.defaultEquipment()) kinds.add(kind.id());
            d.runeEquipment.put(type.id(), kinds);
        }
        for (RuneComplexity complexity : RuneComplexity.values()) {
            d.complexityTuning.put(complexity.id(), new ComplexityTuning(complexity));
        }
        return d;
    }

    private static void families(Data d, String family, String... mobs) {
        for (String mob : mobs) d.mobFamilies.put(mob, new ArrayList<>(List.of(family)));
    }

    private static void exclusive(Data d, String mob, double chance, String... runes) {
        d.exclusiveDrops.put(mob, new ArrayList<>(List.of(runes)));
        d.exclusiveDropChance.put(mob, chance);
    }
}
