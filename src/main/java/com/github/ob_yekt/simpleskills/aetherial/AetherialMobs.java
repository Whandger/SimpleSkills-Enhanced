package com.github.ob_yekt.simpleskills.aetherial;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.github.ob_yekt.simpleskills.aetherial.entity.AetherialHarpyEntity;
import com.github.ob_yekt.simpleskills.aetherial.entity.AetherialWispEntity;
import com.github.ob_yekt.simpleskills.aetherial.entity.CelestialSeraphimEntity;
import com.github.ob_yekt.simpleskills.aetherial.entity.LightSpearEntity;
import com.github.ob_yekt.simpleskills.aetherial.entity.SeraphicLightSlashEntity;
import com.github.ob_yekt.simpleskills.aetherial.entity.SeraphimPartEntity;
import com.github.ob_yekt.simpleskills.aetherial.item.AngelicRuneItem;
import com.github.ob_yekt.simpleskills.aetherial.item.SeraphicBladeItem;
import com.github.ob_yekt.simpleskills.aetherial.item.SeraphicElytraItem;
import net.minecraft.world.item.Rarity;
import java.util.List;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Registers the Aetherial Sanctuary flying enemies (Aetherial Harpy & Elemental Wisps),
 * the Light Spear projectile entity, the Angelic Runestone drop, spawn eggs, and sky spawning.
 */
public final class AetherialMobs {
    public static Item ANGELIC_RUNE;
    public static Item HOLY_ORB;
    public static Item FIRE_ORB;
    public static Item ICE_ORB;
    public static Item THUNDER_ORB;
    public static Item CELESTIAL_CATALYST;
    public static Item SERAPHIC_FEATHER;
    public static Item SERAPHIC_ELYTRA;
    public static Item SERAPHIC_BLADE;
    public static Item AETHERIAL_HARPY_SPAWN_EGG;
    public static Item AETHERIAL_WISP_SPAWN_EGG;
    public static Item CELESTIAL_SERAPHIM_SPAWN_EGG;

    private static boolean registered;

    private AetherialMobs() {}

    public static synchronized void register() {
        if (registered) return;
        registered = true;

        LightSpearEntity.register();
        SeraphicLightSlashEntity.register();
        AetherialHarpyEntity.register();
        AetherialWispEntity.register();
        SeraphimPartEntity.register();
        CelestialSeraphimEntity.register();

        ResourceKey<Item> runeKey = itemKey("angelic_rune");
        ANGELIC_RUNE = Registry.register(BuiltInRegistries.ITEM, runeKey,
                new AngelicRuneItem(new Item.Properties().setId(runeKey)));

        HOLY_ORB = registerSimpleItem("holy_orb", Rarity.RARE, 16);
        FIRE_ORB = registerSimpleItem("fire_orb", Rarity.RARE, 16);
        ICE_ORB = registerSimpleItem("ice_orb", Rarity.RARE, 16);
        THUNDER_ORB = registerSimpleItem("thunder_orb", Rarity.RARE, 16);
        CELESTIAL_CATALYST = registerSimpleItem("celestial_catalyst", Rarity.EPIC, 1);
        SERAPHIC_FEATHER = registerSimpleItem("seraphic_feather", Rarity.EPIC, 16);

        ResourceKey<Item> elytraKey = itemKey("seraphic_elytra");
        SERAPHIC_ELYTRA = Registry.register(BuiltInRegistries.ITEM, elytraKey,
                new SeraphicElytraItem(new Item.Properties().setId(elytraKey), SERAPHIC_FEATHER));

        ResourceKey<Item> bladeKey = itemKey("seraphic_blade");
        SERAPHIC_BLADE = Registry.register(BuiltInRegistries.ITEM, bladeKey,
                new SeraphicBladeItem(new Item.Properties().setId(bladeKey)));

        AETHERIAL_HARPY_SPAWN_EGG = registerSpawnEgg("aetherial_harpy_spawn_egg", AetherialHarpyEntity.TYPE);
        AETHERIAL_WISP_SPAWN_EGG = registerSpawnEgg("aetherial_wisp_spawn_egg", AetherialWispEntity.TYPE);
        CELESTIAL_SERAPHIM_SPAWN_EGG = registerSpawnEgg("celestial_seraphim_spawn_egg", CelestialSeraphimEntity.TYPE);

        SpawnPlacements.register(
                AetherialHarpyEntity.TYPE,
                SpawnPlacementTypes.NO_RESTRICTIONS,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                AetherialHarpyEntity::checkHarpySpawnRules
        );
        SpawnPlacements.register(
                AetherialWispEntity.TYPE,
                SpawnPlacementTypes.NO_RESTRICTIONS,
                Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                AetherialWispEntity::checkWispSpawnRules
        );

        // Spawning is controlled strictly by AetherialMobSpawner (no vanilla BiomeModifications flood).
        AetherialMobSpawner.register();
        SeraphimArenaManager.register();

        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries -> {
            entries.accept(AETHERIAL_HARPY_SPAWN_EGG);
            entries.accept(AETHERIAL_WISP_SPAWN_EGG);
            entries.accept(CELESTIAL_SERAPHIM_SPAWN_EGG);
        });
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.COMBAT).register(entries -> {
            entries.accept(ANGELIC_RUNE);
            entries.accept(SERAPHIC_BLADE);
        });
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries -> {
            entries.accept(SERAPHIC_ELYTRA);
            entries.accept(CELESTIAL_CATALYST);
        });
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.INGREDIENTS).register(entries -> {
            entries.accept(HOLY_ORB);
            entries.accept(FIRE_ORB);
            entries.accept(ICE_ORB);
            entries.accept(THUNDER_ORB);
            entries.accept(SERAPHIC_FEATHER);
        });

        Simpleskills.LOGGER.info("Registered Aetherial Harpy, Elemental Wisps, Celestial Seraphim boss, and Seraphic gear.");
    }

    public static List<Item> creativeItems() {
        return List.of(
                ANGELIC_RUNE,
                HOLY_ORB,
                FIRE_ORB,
                ICE_ORB,
                THUNDER_ORB,
                CELESTIAL_CATALYST,
                SERAPHIC_FEATHER,
                SERAPHIC_ELYTRA,
                SERAPHIC_BLADE,
                AETHERIAL_HARPY_SPAWN_EGG,
                AETHERIAL_WISP_SPAWN_EGG,
                CELESTIAL_SERAPHIM_SPAWN_EGG
        );
    }

    private static Item registerSimpleItem(String path, Rarity rarity, int stackSize) {
        ResourceKey<Item> key = itemKey(path);
        return Registry.register(BuiltInRegistries.ITEM, key,
                new Item(new Item.Properties().setId(key).stacksTo(stackSize).rarity(rarity).fireResistant()));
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
