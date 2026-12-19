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

    public static final class Data {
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

    public static double rarityWeight(RuneRarity rarity) {
        Double value = data.rarityWeights.get(rarity.id());
        return value == null ? 0.0 : Math.max(0.0, value);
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
        if (loaded.slotsPerRarity == null) loaded.slotsPerRarity = new LinkedHashMap<>();
        if (loaded.abilities == null) loaded.abilities = new LinkedHashMap<>();
        if (loaded.resonance == null) loaded.resonance = new Resonance();
        defaults.dropChance.forEach(loaded.dropChance::putIfAbsent);
        defaults.rarityWeights.forEach(loaded.rarityWeights::putIfAbsent);
        defaults.mobFamilies.forEach(loaded.mobFamilies::putIfAbsent);
        defaults.exclusiveDrops.forEach(loaded.exclusiveDrops::putIfAbsent);
        defaults.exclusiveDropChance.forEach(loaded.exclusiveDropChance::putIfAbsent);
        defaults.slotsPerRarity.forEach(loaded.slotsPerRarity::putIfAbsent);
        defaults.abilities.forEach(loaded.abilities::putIfAbsent);
        loaded.lapisCost = Math.max(0, loaded.lapisCost);
        loaded.xpLevelCost = Math.max(0, loaded.xpLevelCost);
        return loaded;
    }

    private static Data defaults() {
        Data d = new Data();
        d.dropChance.put("common", 0.004);
        d.dropChance.put("uncommon", 0.006);
        d.dropChance.put("rare", 0.010);
        d.dropChance.put("elite", 0.030);
        d.dropChance.put("boss", 0.35);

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
        exclusive(d, "simpleskills:crimson_mimic", 0.06, "crimson_harvest");
        exclusive(d, "simpleskills:the_burrower", 0.04, "crimson_harvest");
        exclusive(d, "simpleskills:celestial_seraphim", 1.0, "radiant_judgment");
        exclusive(d, "simpleskills:aetherial_harpy", 0.015, "radiant_judgment");
        exclusive(d, "simpleskills:abyssal_fallen_king", 1.0, "singularity");
        exclusive(d, "minecraft:ender_dragon", 1.0, "singularity");
        exclusive(d, "simpleskills:the_watcher", 0.04, "singularity");
        exclusive(d, "minecraft:warden", 0.25, "singularity", "soul_wave");
        exclusive(d, "simpleskills:abyssal_samurai", 1.0, "soul_wave");
        exclusive(d, "minecraft:wither", 1.0, "soul_wave");
        exclusive(d, "minecraft:wither_skeleton", 0.006, "soul_wave");

        d.slotsPerRarity.put("common", 0);
        d.slotsPerRarity.put("rare", 1);
        d.slotsPerRarity.put("unique", 1);
        d.slotsPerRarity.put("epic", 2);
        d.slotsPerRarity.put("legendary", 3);
        d.slotsPerRarity.put("mythic", 4);
        d.slotsPerRarity.put("transcendent", 5);

        for (RuneType type : RuneType.values()) d.abilities.put(type.id(), new Ability(type));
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
