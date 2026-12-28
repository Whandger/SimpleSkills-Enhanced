package com.github.ob_yekt.simpleskills.imbuement;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.github.ob_yekt.simpleskills.abyss.AbyssWorldgen;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;

/**
 * Adds engravable runes as bonus drops to chest loot tables across the world (vanilla structures,
 * Abyssal Kingdom &amp; Castle, Celestial / Aetherial Temple, and modded chests).
 *
 * <p>Uses {@link LootTableEvents#MODIFY_DROPS}, which runs <em>after</em> the chest's own loot table has
 * already rolled all of its normal items and only appends bonus rune stacks to the list — so it can never
 * override existing pools or cause a chest to open empty.
 */
public final class RunicChestLoot {
    private static final List<RuneFamily> ALL_ELEMENTAL = List.of(
            RuneFamily.FIRE, RuneFamily.FROST, RuneFamily.ARCANE, RuneFamily.NATURE, RuneFamily.LIGHTNING);
    private static final List<RuneType> ABYSS_SPECIALS = List.of(
            RuneType.SINGULARITY, RuneType.SOUL_WAVE, RuneType.CRIMSON_HARVEST);
    private static final List<RuneType> ALL_SPECIALS = List.of(
            RuneType.CRIMSON_HARVEST, RuneType.RADIANT_JUDGMENT, RuneType.SINGULARITY, RuneType.SOUL_WAVE);

    /** Non-loot / starter / nested sub-tables that must not receive bonus chest runes. */
    private static final Set<String> EXCLUDED_MINECRAFT_PATHS = Set.of(
            "chests/spawn_bonus_chest",
            "chests/jungle_temple_dispenser",
            "chests/trial_chambers/reward_common",
            "chests/trial_chambers/reward_rare",
            "chests/trial_chambers/reward_unique",
            "chests/trial_chambers/reward_ominous_common",
            "chests/trial_chambers/reward_ominous_rare",
            "chests/trial_chambers/reward_ominous_unique"
    );

    private record ChestProfile(String tier, double bonusRollChance, RuneRarity minRarity, double boost,
                                List<RuneFamily> families, List<RuneType> specials, double specialChance) {}

    private static final ChestProfile AETHERIAL_TEMPLE = new ChestProfile(
            "aetherial_temple", 0.25, RuneRarity.RARE, 3.5,
            ALL_ELEMENTAL, List.of(RuneType.RADIANT_JUDGMENT), 0.32);

    private static final ChestProfile ABYSSAL_SANCTUM = new ChestProfile(
            "abyssal_castle_sanctum", 0.20, RuneRarity.RARE, 3.5,
            ALL_ELEMENTAL, ABYSS_SPECIALS, 0.28);

    private static final ChestProfile ABYSSAL_LIBRARY = new ChestProfile(
            "abyssal_castle_library", 0.0, RuneRarity.UNCOMMON, 2.8,
            List.of(RuneFamily.ARCANE, RuneFamily.ARCANE, RuneFamily.LIGHTNING, RuneFamily.FROST,
                    RuneFamily.FIRE, RuneFamily.NATURE),
            ABYSS_SPECIALS, 0.15);

    private static final ChestProfile ABYSSAL_CASTLE = new ChestProfile(
            "abyssal_castle", 0.0, RuneRarity.UNCOMMON, 2.4,
            ALL_ELEMENTAL, ABYSS_SPECIALS, 0.10);

    private static final ChestProfile ABYSSAL_NOBLE = new ChestProfile(
            "abyssal_noble", 0.0, RuneRarity.UNCOMMON, 2.1,
            ALL_ELEMENTAL, ABYSS_SPECIALS, 0.06);

    private static final ChestProfile ABYSSAL_MERCHANT = new ChestProfile(
            "abyssal_merchant", 0.0, RuneRarity.COMMON, 1.6,
            ALL_ELEMENTAL, List.of(), 0.0);

    private static final ChestProfile ABYSSAL_HOUSE = new ChestProfile(
            "abyssal_house", 0.0, RuneRarity.COMMON, 1.3,
            ALL_ELEMENTAL, List.of(), 0.0);

    private static final ChestProfile MODDED_DEFAULT = new ChestProfile(
            "other_modded", 0.0, RuneRarity.COMMON, 1.2,
            null, List.of(), 0.0);

    private RunicChestLoot() {}

    static void register() {
        LootTableEvents.MODIFY_DROPS.register(RunicChestLoot::onModifyDrops);
    }

    private static void onModifyDrops(Holder<LootTable> holder, LootContext context, List<ItemStack> drops) {
        if (holder == null || context == null || drops == null) return;
        RunicConfig.Data cfg = RunicConfig.get();
        if (!cfg.enabled || cfg.chestLoot == null || !cfg.chestLoot.enabled) return;

        ResourceKey<LootTable> key = holder.unwrapKey().orElse(null);
        if (key == null) return;
        Identifier id = key.identifier();
        String path = id.getPath();
        if (!path.startsWith("chests/") && !path.contains("/chests/")) return;

        try {
            ChestProfile profile = profileFor(id);
            if (profile == null) return;

            double chance = RunicConfig.chestChance(profile.tier());
            if (chance <= 0.0) return;

            RandomSource random = context.getRandom();
            RuneType first = null;
            if (random.nextDouble() < chance) {
                first = rollRune(profile, context, random, null);
                addRune(drops, first);
            }

            if (profile.bonusRollChance() > 0.0) {
                double bonusChance = Math.max(0.0, Math.min(1.0,
                        profile.bonusRollChance() * cfg.chestLoot.chanceMultiplier));
                if (random.nextDouble() < bonusChance) {
                    RuneType second = rollRune(profile, context, random, first);
                    addRune(drops, second);
                }
            }
        } catch (Exception e) {
            Simpleskills.LOGGER.warn("Failed to roll bonus chest rune for {}: {}", id, e.getMessage());
        }
    }

    private static void addRune(List<ItemStack> drops, RuneType type) {
        if (type == null) return;
        Item item = ImbuementItems.rune(type);
        if (item != null) drops.add(new ItemStack(item));
    }

    private static RuneType rollRune(ChestProfile profile, LootContext context, RandomSource random, RuneType avoid) {
        for (int attempt = 0; attempt < 3; attempt++) {
            RuneType picked = rollOnce(profile, context, random);
            if (picked != null && picked != avoid) return picked;
            if (attempt == 2) return picked;
        }
        return null;
    }

    private static RuneType rollOnce(ChestProfile profile, LootContext context, RandomSource random) {
        if (!profile.specials().isEmpty() && random.nextDouble() < profile.specialChance()) {
            return profile.specials().get(random.nextInt(profile.specials().size()));
        }
        List<RuneFamily> families = profile.families() != null
                ? profile.families()
                : contextFamilies(context);
        if (families.isEmpty()) families = ALL_ELEMENTAL;
        RuneFamily family = families.get(random.nextInt(families.size()));
        return RunicDrops.rollRarity(RuneType.ofFamily(family), profile.minRarity(), profile.boost(), random);
    }

    private static List<RuneFamily> contextFamilies(LootContext context) {
        List<RuneFamily> result = new ArrayList<>();
        ServerLevel level = context.getLevel();
        if (level == null) return ALL_ELEMENTAL;
        if (level.dimension().equals(Level.NETHER)) {
            result.add(RuneFamily.FIRE);
            return result;
        }
        if (level.dimension().equals(Level.END)) {
            result.add(RuneFamily.ARCANE);
            return result;
        }
        if (context.hasParameter(LootContextParams.ORIGIN)) {
            Vec3 origin = context.getParameter(LootContextParams.ORIGIN);
            if (origin != null) {
                BlockPos pos = BlockPos.containing(origin);
                if (level.dimension().equals(Level.OVERWORLD) && AbyssWorldgen.isAbyssY(pos.getY())) {
                    result.add(RuneFamily.ARCANE);
                    result.add(RuneFamily.FROST);
                }
                Holder<Biome> biome = level.getBiome(pos);
                String biomePath = biome.unwrapKey().map(k -> k.identifier().getPath()).orElse("");
                if (biome.value().getBaseTemperature() < 0.2F) result.add(RuneFamily.FROST);
                if (biomePath.contains("forest") || biomePath.contains("jungle") || biomePath.contains("swamp")
                        || biomePath.contains("taiga") || biomePath.contains("grove") || biomePath.contains("lush")) {
                    result.add(RuneFamily.NATURE);
                }
                if (biomePath.contains("desert") || biomePath.contains("badlands") || biomePath.contains("savanna")) {
                    result.add(RuneFamily.FIRE);
                }
                if (level.isThundering()) result.add(RuneFamily.LIGHTNING);
            }
        }
        return result.isEmpty() ? ALL_ELEMENTAL : result;
    }

    private static ChestProfile profileFor(Identifier id) {
        String namespace = id.getNamespace();
        String path = id.getPath();

        if (Simpleskills.MOD_ID.equals(namespace)) {
            return switch (path) {
                case "chests/aetherial_temple" -> AETHERIAL_TEMPLE;
                case "chests/abyssal_castle_sanctum" -> ABYSSAL_SANCTUM;
                case "chests/abyssal_castle_library" -> ABYSSAL_LIBRARY;
                case "chests/abyssal_castle" -> ABYSSAL_CASTLE;
                case "chests/abyssal_noble" -> ABYSSAL_NOBLE;
                case "chests/abyssal_merchant" -> ABYSSAL_MERCHANT;
                case "chests/abyssal_house" -> ABYSSAL_HOUSE;
                default -> MODDED_DEFAULT;
            };
        }

        if ("minecraft".equals(namespace)) {
            if (EXCLUDED_MINECRAFT_PATHS.contains(path)) return null;

            return switch (path) {
                // Endgame vanilla structures
                case "chests/ancient_city" -> new ChestProfile(
                        "endgame", 0.0, RuneRarity.UNCOMMON, 2.0,
                        List.of(RuneFamily.ARCANE, RuneFamily.FROST, RuneFamily.LIGHTNING),
                        List.of(RuneType.SINGULARITY, RuneType.SOUL_WAVE), 0.08);
                case "chests/end_city_treasure" -> new ChestProfile(
                        "endgame", 0.0, RuneRarity.UNCOMMON, 2.0,
                        List.of(RuneFamily.ARCANE, RuneFamily.ARCANE, RuneFamily.LIGHTNING),
                        List.of(RuneType.SINGULARITY), 0.08);
                case "chests/bastion_treasure" -> new ChestProfile(
                        "endgame", 0.0, RuneRarity.UNCOMMON, 2.0,
                        List.of(RuneFamily.FIRE, RuneFamily.FIRE, RuneFamily.LIGHTNING),
                        List.of(RuneType.SOUL_WAVE), 0.06);
                case "chests/trial_chambers/reward_ominous" -> new ChestProfile(
                        "endgame", 0.0, RuneRarity.UNCOMMON, 2.0,
                        ALL_ELEMENTAL, ALL_SPECIALS, 0.05);

                // Major structures (mansions, fortresses, bastions, strongholds, buried treasure, vaults)
                case "chests/woodland_mansion" -> new ChestProfile(
                        "major", 0.0, RuneRarity.COMMON, 1.6,
                        List.of(RuneFamily.ARCANE, RuneFamily.NATURE, RuneFamily.FIRE, RuneFamily.LIGHTNING),
                        List.of(), 0.0);
                case "chests/stronghold_library" -> new ChestProfile(
                        "major", 0.0, RuneRarity.COMMON, 1.6,
                        List.of(RuneFamily.ARCANE, RuneFamily.ARCANE, RuneFamily.LIGHTNING, RuneFamily.FROST),
                        List.of(), 0.0);
                case "chests/nether_bridge" -> new ChestProfile(
                        "major", 0.0, RuneRarity.COMMON, 1.6,
                        List.of(RuneFamily.FIRE, RuneFamily.FIRE, RuneFamily.ARCANE),
                        List.of(), 0.0);
                case "chests/bastion_other", "chests/bastion_bridge", "chests/bastion_hoglin_stable" -> new ChestProfile(
                        "major", 0.0, RuneRarity.COMMON, 1.6,
                        List.of(RuneFamily.FIRE),
                        List.of(), 0.0);
                case "chests/buried_treasure" -> new ChestProfile(
                        "major", 0.0, RuneRarity.COMMON, 1.6,
                        List.of(RuneFamily.FROST, RuneFamily.LIGHTNING, RuneFamily.ARCANE),
                        List.of(), 0.0);
                case "chests/ancient_city_ice_box" -> new ChestProfile(
                        "major", 0.0, RuneRarity.COMMON, 1.6,
                        List.of(RuneFamily.FROST),
                        List.of(), 0.0);
                case "chests/trial_chambers/reward" -> new ChestProfile(
                        "major", 0.0, RuneRarity.COMMON, 1.6,
                        ALL_ELEMENTAL, List.of(), 0.0);

                // Classic adventure structures (pyramids, temples, dungeons, mineshafts, outposts, ruins)
                case "chests/desert_pyramid" -> new ChestProfile(
                        "adventure", 0.0, RuneRarity.COMMON, 1.2,
                        List.of(RuneFamily.FIRE, RuneFamily.LIGHTNING, RuneFamily.ARCANE),
                        List.of(), 0.0);
                case "chests/jungle_temple" -> new ChestProfile(
                        "adventure", 0.0, RuneRarity.COMMON, 1.2,
                        List.of(RuneFamily.NATURE, RuneFamily.NATURE, RuneFamily.LIGHTNING),
                        List.of(), 0.0);
                case "chests/pillager_outpost" -> new ChestProfile(
                        "adventure", 0.0, RuneRarity.COMMON, 1.2,
                        List.of(RuneFamily.FIRE, RuneFamily.LIGHTNING),
                        List.of(), 0.0);
                case "chests/shipwreck_treasure", "chests/underwater_ruin_big" -> new ChestProfile(
                        "adventure", 0.0, RuneRarity.COMMON, 1.2,
                        List.of(RuneFamily.FROST, RuneFamily.LIGHTNING, RuneFamily.ARCANE),
                        List.of(), 0.0);
                case "chests/ruined_portal" -> new ChestProfile(
                        "adventure", 0.0, RuneRarity.COMMON, 1.2,
                        List.of(RuneFamily.FIRE),
                        List.of(), 0.0);
                case "chests/simple_dungeon", "chests/abandoned_mineshaft",
                        "chests/stronghold_corridor", "chests/stronghold_crossing",
                        "chests/trial_chambers/corridor", "chests/trial_chambers/entrance",
                        "chests/trial_chambers/intersection", "chests/trial_chambers/intersection_barrel",
                        "chests/trial_chambers/supply" -> new ChestProfile(
                        "adventure", 0.0, RuneRarity.COMMON, 1.2,
                        ALL_ELEMENTAL, List.of(), 0.0);

                // Basic world chests (igloo, small shipwrecks/ruins, villages)
                case "chests/igloo_chest" -> new ChestProfile(
                        "basic", 0.0, RuneRarity.COMMON, 1.0,
                        List.of(RuneFamily.FROST),
                        List.of(), 0.0);
                case "chests/shipwreck_supply", "chests/shipwreck_map", "chests/underwater_ruin_small" -> new ChestProfile(
                        "basic", 0.0, RuneRarity.COMMON, 1.0,
                        List.of(RuneFamily.FROST, RuneFamily.LIGHTNING),
                        List.of(), 0.0);
                default -> {
                    if (path.startsWith("chests/village/")) {
                        yield new ChestProfile("basic", 0.0, RuneRarity.COMMON, 1.0, null, List.of(), 0.0);
                    }
                    yield new ChestProfile("adventure", 0.0, RuneRarity.COMMON, 1.2, null, List.of(), 0.0);
                }
            };
        }

        // Any other mod or datapack chest loot table.
        return MODDED_DEFAULT;
    }
}
