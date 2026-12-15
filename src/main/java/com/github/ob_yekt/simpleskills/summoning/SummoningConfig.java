package com.github.ob_yekt.simpleskills.summoning;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Every Summoning balancing value, loaded from {@code config/simpleskills/summoning.json}.
 * Missing keys fall back to the defaults below and are written back, so new options appear in old files.
 * Nothing else in the mod hardcodes a Summoning probability, XP amount or stat: read them from here.
 */
public final class SummoningConfig {
    private static final Path FILE = FabricLoader.getInstance().getConfigDir()
            .resolve("simpleskills").resolve("summoning.json");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    // ----- Mob Power Score -----
    public static double powerHealthWeight = 1.0;
    public static double powerAttackWeight = 4.0;
    public static double powerEliteBonus = 50.0;
    public static double powerBossBonus = 150.0;
    /** Bosses without an attack attribute (Ender Dragon, Wither) are evaluated with at least this attack. */
    public static double powerBossMinAttack = 10.0;
    /** Power at which a creature counts as "half" difficulty (normalized difficulty = power / (power + this)). */
    public static double powerHalfPoint = 100.0;
    /** Creatures with at least this max health are treated as elite even without the elite tag. */
    public static double eliteHealthThreshold = 150.0;

    // ----- Aura drops -----
    public static double auraBaseChance = 0.06;
    public static double auraLevelBonusPerLevel = 0.0010;
    public static double auraDifficultyPenalty = 0.08;
    public static double auraMinChance = 0.005;
    public static double auraMaxChance = 0.35;
    /** Floor for bosses so a boss kill always has a real chance to leave its aura. */
    public static double auraBossMinChance = 0.15;
    /** Global multiplier applied to every aura drop chance (difficulty modifier). */
    public static double auraChanceMultiplier = 1.0;
    /** Each natural mob level above 1 lowers the aura drop chance by this fraction (level 99 = x0.61). */
    public static double auraMobLevelReductionPerLevel = 0.004;
    /** Aura drop chance multipliers by the creature's rarity. */
    public static double auraUncommonMultiplier = 0.85;
    public static double auraRareMultiplier = 0.70;
    public static double auraEliteMultiplier = 0.55;
    public static double auraBossMultiplier = 0.40;
    /** Multiplier on difficulty penalties (aura and extraction). Above 1 = harder, below 1 = easier. */
    public static double difficultyMultiplier = 1.0;
    /** Mobs created by monster spawners / trial spawners roll auras with this multiplier. */
    public static double spawnerAuraMultiplier = 0.25;
    public static int auraLifetimeSeconds = 300;
    /** When true, only the player credited with the kill can extract its aura. */
    public static boolean auraOwnerOnly = true;
    public static double auraInteractRange = 6.0;

    // ----- Natural mob variants -----
    /** Extra max health per natural mob level; level 1 stays at the mob's normal base health. */
    public static double wildMobHealthPerLevel = 0.06;
    /** Extra damage per natural mob level; level 1 stays at the mob's normal damage (level 99 = x3.45). */
    public static double wildMobDamagePerLevel = 0.025;
    /** Damage multipliers by rarity, on top of the level (melee, projectiles, explosions, sonic boom). */
    public static double wildMobUncommonDamage = 1.25;
    public static double wildMobRareDamage = 1.5;
    public static double wildMobEliteDamage = 1.85;
    public static double wildMobBossDamage = 2.3;

    // ----- Loot bags (World Danger) -----
    // Chance that a creature with a rarity, killed by a player or their shadow, drops a loot bag of its rarity.
    public static double lootBagChanceCommon = 0.004;
    public static double lootBagChanceUncommon = 0.01;
    public static double lootBagChanceRare = 0.025;
    public static double lootBagChanceElite = 0.05;
    public static double lootBagChanceBoss = 0.12;
    /** Creatures from mob spawners drop bags this much less often (farms). */
    public static double lootBagSpawnerMultiplier = 0.1;

    // ----- Extraction -----
    public static int extractionMaxAttempts = 3;
    public static double extractionBaseChance = 0.50;
    public static double extractionLevelBonusPerLevel = 0.0045;
    public static double extractionDifficultyPenalty = 0.55;
    /** Chance penalty per natural mob level above level 1. */
    public static double extractionMobLevelPenaltyPerLevel = 0.001;
    public static double extractionUncommonPenalty = 0.02;
    public static double extractionRarePenalty = 0.05;
    public static double extractionElitePenalty = 0.10;
    public static double extractionBossPenalty = 0.15;
    /** Bonus added to the chance for each failed attempt on the same aura. */
    public static double extractionFailureBonus = 0.05;
    /** Failure bonus once the Resonant Ritual milestone is unlocked. */
    public static double extractionFailureBonusResonant = 0.08;
    public static double extractionMinChance = 0.03;
    /** Never 1.0: extraction is never automatically guaranteed. */
    public static double extractionMaxChance = 0.95;
    /** The grimoire recommends, for each undiscovered creature, the level where the first attempt reaches this chance. */
    public static double recommendedExtractionChance = 0.40;
    /** The summon key recalls (teleports back) a shadow farther than this many blocks instead of dismissing it. */
    public static double recallDistance = 8.0;

    // ----- Summoning XP -----
    public static double absorbXpBase = 150.0;
    public static double absorbXpPerPower = 25.0;
    public static double absorbXpBossMultiplier = 2.0;
    /** Fraction of the absorption XP granted when extracting a creature already in the collection. */
    public static double duplicateXpFraction = 0.35;
    public static int maxShadowRank = 10;
    /** Kill bonus: XP when a shadow lands the killing blow (power x this, at least combatXpMin). */
    public static double combatXpPerPower = 18.0;
    public static double combatXpMin = 12.0;
    /** Per-hit XP: Summoning XP per point of health a shadow actually removes (Slaying gives 50 per point). */
    public static double combatHitXpPerDamage = 45.0;
    public static double combatHitXpPowerScaleDivisor = 150.0;
    public static double combatHitXpPowerMaxBonus = 2.0;
    /** A creature never yields hit XP for more than this many times its max health (no heal farming). */
    public static double combatHitXpCreditCap = 1.5;
    /** Kills of the same creature type inside this window start losing XP. */
    public static int combatDecayWindowSeconds = 120;
    public static int combatDecayFreeKills = 8;
    public static double combatDecayPerKill = 0.08;
    public static double combatDecayFloor = 0.35;
    public static double spawnerCombatXpMultiplier = 0.25;

    // ----- Summon stats -----
    // A shadow keeps the exact max health and attack damage of the creature it was extracted from
    // (natural level and rarity included); rank and late milestones multiply on top of that.
    /** Base attack damage for captured mobs that had no attack attribute. */
    public static double summonPassiveDamageFloor = 2.0;
    public static double summonRankBonusPerRank = 0.03;
    public static double summonArmorPerLevel = 0.10;
    public static double summonMinSpeed = 0.28;
    public static double summonSpeedMultiplier = 1.15;
    public static int summonCooldownSeconds = 60;
    public static double summonCooldownReductionPerLevel = 0.4;
    public static int summonMinCooldownSeconds = 15;
    public static double summonTeleportDistance = 20.0;
    public static double summonGuardRadius = 16.0;
    /** Flat attack damage every shadow gains at the Shadow Might milestone. */
    public static double shadowMightDamageBonus = 1.0;
    public static double lifestealFraction = 0.10;
    public static double regenPerSecondFraction = 0.02;
    /** Seconds a swimming shadow (fish, squid...) survives out of water before it starts drying out. */
    public static int aquaticMoistureSeconds = 15;
    /** Same for amphibious shadows (axolotls). */
    public static int amphibiousMoistureSeconds = 300;
    /** Dry-out damage per second, as a fraction of the shadow's max health (at least 1). */
    public static double aquaticDryOutDamageFraction = 0.10;

    // ----- Milestones (profession levels) -----
    public static int milestoneSpectral = 10;
    public static int milestoneRegeneration = 20;
    public static int milestoneCrimson = 25;
    public static int milestoneShadowMight = 30;
    public static int milestoneGalactic = 40;
    public static int milestoneResonantRitual = 45;
    public static int milestoneLifesteal = 50;
    public static int milestoneAstral = 60;
    public static int milestoneSwiftReturn = 70;
    public static int milestoneLingeringAura = 75;
    public static int milestoneSovereign = 85;
    public static int milestoneMonarch = 99;
    public static double sovereignDamageBonus = 0.15;
    public static double monarchStatBonus = 0.20;

    private SummoningConfig() {}

    public static void load() {
        JsonObject defaults = snapshot();
        JsonObject file = new JsonObject();
        try {
            if (Files.exists(FILE)) {
                file = JsonParser.parseString(Files.readString(FILE, StandardCharsets.UTF_8)).getAsJsonObject();
            }
        } catch (Exception e) {
            Simpleskills.LOGGER.error("Invalid summoning.json, using defaults: {}", e.getMessage());
            file = new JsonObject();
        }

        boolean changed = false;
        for (Map.Entry<String, JsonElement> entry : defaults.entrySet()) {
            if (!file.has(entry.getKey())) {
                file.add(entry.getKey(), entry.getValue());
                changed = true;
            }
        }
        // Settings that no longer exist (e.g. the removed Shadow Bolt and summon size cap) are dropped.
        for (String key : new java.util.ArrayList<>(file.keySet())) {
            if (!defaults.has(key)) {
                file.remove(key);
                changed = true;
            }
        }
        changed |= upgradeChangedDefaults(file, defaults);
        apply(file);

        if (changed) {
            try {
                Files.createDirectories(FILE.getParent());
                Files.writeString(FILE, GSON.toJson(file), StandardCharsets.UTF_8);
            } catch (IOException e) {
                Simpleskills.LOGGER.error("Could not write summoning.json: {}", e.getMessage());
            }
        }
        Simpleskills.LOGGER.info("Loaded summoning.json");
    }

    /**
     * Keys whose default changed in an update, with the old default. A file still holding that old default was
     * never customised, so it moves to the new default; any other value is the admin's choice and stays.
     */
    private static final Map<String, Double> CHANGED_DEFAULTS = Map.of(
            "wild_mob_damage_per_level", 0.01,
            "combat_xp_per_power", 6.0,
            "combat_xp_min", 4.0,
            "combat_hit_xp_per_damage", 20.0,
            "combat_decay_free_kills", 3.0,
            "combat_decay_per_kill", 0.12,
            "combat_decay_floor", 0.10);

    private static boolean upgradeChangedDefaults(JsonObject file, JsonObject defaults) {
        boolean changed = false;
        for (Map.Entry<String, Double> entry : CHANGED_DEFAULTS.entrySet()) {
            String key = entry.getKey();
            try {
                if (file.has(key) && defaults.has(key) && file.get(key).getAsDouble() == entry.getValue()) {
                    file.add(key, defaults.get(key));
                    changed = true;
                    Simpleskills.LOGGER.info("summoning.json: {} moved from the old default {} to the new default {}",
                            key, entry.getValue(), defaults.get(key));
                }
            } catch (RuntimeException ignored) {
                // not a number: apply() reports it and keeps the default
            }
        }
        return changed;
    }

    /** Current values as JSON (field name -> value). */
    private static JsonObject snapshot() {
        JsonObject json = new JsonObject();
        for (java.lang.reflect.Field field : SummoningConfig.class.getDeclaredFields()) {
            if (!java.lang.reflect.Modifier.isStatic(field.getModifiers())
                    || java.lang.reflect.Modifier.isFinal(field.getModifiers())) continue;
            try {
                Object value = field.get(null);
                if (value instanceof Number number) json.addProperty(toKey(field.getName()), number);
                else if (value instanceof Boolean bool) json.addProperty(toKey(field.getName()), bool);
            } catch (IllegalAccessException ignored) {
                // public static fields are always accessible
            }
        }
        return json;
    }

    private static void apply(JsonObject json) {
        for (java.lang.reflect.Field field : SummoningConfig.class.getDeclaredFields()) {
            if (!java.lang.reflect.Modifier.isStatic(field.getModifiers())
                    || java.lang.reflect.Modifier.isFinal(field.getModifiers())) continue;
            String key = toKey(field.getName());
            if (!json.has(key)) continue;
            try {
                JsonElement value = json.get(key);
                Class<?> type = field.getType();
                if (type == double.class) field.setDouble(null, value.getAsDouble());
                else if (type == int.class) field.setInt(null, value.getAsInt());
                else if (type == boolean.class) field.setBoolean(null, value.getAsBoolean());
            } catch (Exception e) {
                Simpleskills.LOGGER.warn("Invalid value for {} in summoning.json, keeping default", key);
            }
        }
        // Safety clamps: extraction must never be guaranteed, bosses must always be able to drop their aura.
        extractionMaxChance = Math.min(extractionMaxChance, 0.99);
        extractionMaxAttempts = Math.max(1, extractionMaxAttempts);
        auraBossMinChance = Math.max(auraBossMinChance, 0.001);
        auraMinChance = Math.max(0.0, auraMinChance);
    }

    /** camelCase field name -> snake_case JSON key. */
    private static String toKey(String fieldName) {
        StringBuilder out = new StringBuilder();
        for (char c : fieldName.toCharArray()) {
            if (Character.isUpperCase(c)) out.append('_').append(Character.toLowerCase(c));
            else out.append(c);
        }
        return out.toString();
    }
}
