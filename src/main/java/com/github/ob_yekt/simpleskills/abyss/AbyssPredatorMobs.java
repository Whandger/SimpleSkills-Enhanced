package com.github.ob_yekt.simpleskills.abyss;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.github.ob_yekt.simpleskills.abyss.entity.CrimsonMimicEntity;
import com.github.ob_yekt.simpleskills.abyss.entity.TheBurrowerEntity;
import com.github.ob_yekt.simpleskills.abyss.entity.TheWatcherEntity;
import java.util.List;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Registers the three Abyssal predator mobs (Crimson Mimic, The Watcher, The Burrower),
 * their drops and crafted gear (Crystal Ender Pearl, Crystalline Silk, Abyssal Bow),
 * spawn eggs, spawn placements, and natural Abyss spawning rules.
 */
public final class AbyssPredatorMobs {
    public static Item CRIMSON_MIMIC_SPAWN_EGG;
    public static Item THE_WATCHER_SPAWN_EGG;
    public static Item THE_BURROWER_SPAWN_EGG;

    public static Item CRIMSON_CRYSTAL_PEARL;
    public static Item CRYSTALLINE_SILK;
    public static Item ABYSSAL_BOW;
    public static Item RAW_BURROWER_MEAT;
    public static Item COOKED_BURROWER_MEAT;

    private static boolean registered;

    private AbyssPredatorMobs() {}

    public static synchronized void register() {
        if (registered) return;
        registered = true;

        CrimsonMimicEntity.register();
        TheWatcherEntity.register();
        TheBurrowerEntity.register();

        CRIMSON_MIMIC_SPAWN_EGG = registerSpawnEgg("crimson_mimic_spawn_egg", CrimsonMimicEntity.TYPE);
        THE_WATCHER_SPAWN_EGG = registerSpawnEgg("the_watcher_spawn_egg", TheWatcherEntity.TYPE);
        THE_BURROWER_SPAWN_EGG = registerSpawnEgg("the_burrower_spawn_egg", TheBurrowerEntity.TYPE);

        ResourceKey<Item> pearlKey = itemKey("crimson_crystal_pearl");
        CRIMSON_CRYSTAL_PEARL = Registry.register(BuiltInRegistries.ITEM, pearlKey,
                new CrimsonCrystalPearlItem(new Item.Properties().setId(pearlKey).stacksTo(16).rarity(Rarity.RARE)));

        ResourceKey<Item> silkKey = itemKey("crystalline_silk");
        CRYSTALLINE_SILK = Registry.register(BuiltInRegistries.ITEM, silkKey,
                new Item(new Item.Properties().setId(silkKey).stacksTo(64).rarity(Rarity.UNCOMMON)));

        ResourceKey<Item> bowKey = itemKey("abyssal_bow");
        ABYSSAL_BOW = Registry.register(BuiltInRegistries.ITEM, bowKey,
                new AbyssalBowItem(new Item.Properties().setId(bowKey).durability(960).enchantable(14).rarity(Rarity.RARE)));

        ResourceKey<Item> rawBurrowerKey = itemKey("raw_burrower_meat");
        RAW_BURROWER_MEAT = Registry.register(BuiltInRegistries.ITEM, rawBurrowerKey,
                new RawBurrowerMeatItem(new Item.Properties()
                        .setId(rawBurrowerKey)
                        .food(new FoodProperties(0, 0.0F, true))));

        // Cooked Burrower Meat: double vanilla Steak (8 nutrition / 12.8 saturation -> 16 nutrition / 25.6 saturation)
        ResourceKey<Item> cookedBurrowerKey = itemKey("cooked_burrower_meat");
        COOKED_BURROWER_MEAT = Registry.register(BuiltInRegistries.ITEM, cookedBurrowerKey,
                new Item(new Item.Properties()
                        .setId(cookedBurrowerKey)
                        .rarity(Rarity.UNCOMMON)
                        .food(new FoodProperties(16, 25.6F, false))));

        SpawnPlacements.register(
                CrimsonMimicEntity.TYPE,
                SpawnPlacementTypes.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                CrimsonMimicEntity::checkMimicSpawnRules
        );
        SpawnPlacements.register(
                TheWatcherEntity.TYPE,
                SpawnPlacementTypes.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                TheWatcherEntity::checkWatcherSpawnRules
        );
        SpawnPlacements.register(
                TheBurrowerEntity.TYPE,
                SpawnPlacementTypes.ON_GROUND,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                TheBurrowerEntity::checkBurrowerSpawnRules
        );

        var abyssBiomes = BiomeSelectors.foundInOverworld()
                .or(BiomeSelectors.includeByKey(AbyssWorldgen.CRIMSON_CRYSTAL_BIOME));

        // Mimics spawn strictly on exposed faces of plain RED_CRYSTAL_BLOCK via CrimsonMimicSpawner;
        // Watcher and Burrower spawn naturally in The Abyss with strict territorial spacing caps.
        CrimsonMimicSpawner.register();
        BiomeModifications.addSpawn(abyssBiomes, MobCategory.MONSTER, TheWatcherEntity.TYPE, 4, 1, 1);
        BiomeModifications.addSpawn(abyssBiomes, MobCategory.MONSTER, TheBurrowerEntity.TYPE, 4, 1, 1);

        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries -> {
            entries.accept(CRIMSON_MIMIC_SPAWN_EGG);
            entries.accept(THE_WATCHER_SPAWN_EGG);
            entries.accept(THE_BURROWER_SPAWN_EGG);
        });
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.COMBAT).register(entries ->
                entries.accept(ABYSSAL_BOW));
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries ->
                entries.accept(CRIMSON_CRYSTAL_PEARL));
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.INGREDIENTS).register(entries ->
                entries.accept(CRYSTALLINE_SILK));
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FOOD_AND_DRINKS).register(entries -> {
            entries.accept(RAW_BURROWER_MEAT);
            entries.accept(COOKED_BURROWER_MEAT);
        });

        Simpleskills.LOGGER.info("Registered Abyss predators, Crystal Ender Pearl, Crystalline Silk, and Abyssal Bow.");
    }

    public static List<Item> creativeItems() {
        return List.of(
                CRIMSON_CRYSTAL_PEARL,
                CRYSTALLINE_SILK,
                ABYSSAL_BOW,
                RAW_BURROWER_MEAT,
                COOKED_BURROWER_MEAT,
                CRIMSON_MIMIC_SPAWN_EGG,
                THE_WATCHER_SPAWN_EGG,
                THE_BURROWER_SPAWN_EGG
        );
    }

    private static ResourceKey<Item> itemKey(String path) {
        return ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, path));
    }

    private static Item registerSpawnEgg(String path, EntityType<?> entityType) {
        ResourceKey<Item> key = itemKey(path);
        return Registry.register(
                BuiltInRegistries.ITEM,
                key,
                new SpawnEggItem(new Item.Properties().setId(key).spawnEgg(entityType))
        );
    }
}
