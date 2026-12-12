package com.github.ob_yekt.simpleskills.aetherial;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.github.ob_yekt.simpleskills.aetherial.entity.AetherialHarpyEntity;
import com.github.ob_yekt.simpleskills.aetherial.entity.AetherialWispEntity;
import com.github.ob_yekt.simpleskills.aetherial.entity.LightSpearEntity;
import com.github.ob_yekt.simpleskills.aetherial.item.AngelicRuneItem;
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
    public static Item AETHERIAL_HARPY_SPAWN_EGG;
    public static Item AETHERIAL_WISP_SPAWN_EGG;

    private static boolean registered;

    private AetherialMobs() {}

    public static synchronized void register() {
        if (registered) return;
        registered = true;

        LightSpearEntity.register();
        AetherialHarpyEntity.register();
        AetherialWispEntity.register();

        ResourceKey<Item> runeKey = itemKey("angelic_rune");
        ANGELIC_RUNE = Registry.register(BuiltInRegistries.ITEM, runeKey,
                new AngelicRuneItem(new Item.Properties().setId(runeKey)));

        AETHERIAL_HARPY_SPAWN_EGG = registerSpawnEgg("aetherial_harpy_spawn_egg", AetherialHarpyEntity.TYPE);
        AETHERIAL_WISP_SPAWN_EGG = registerSpawnEgg("aetherial_wisp_spawn_egg", AetherialWispEntity.TYPE);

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

        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.SPAWN_EGGS).register(entries -> {
            entries.accept(AETHERIAL_HARPY_SPAWN_EGG);
            entries.accept(AETHERIAL_WISP_SPAWN_EGG);
        });
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.COMBAT).register(entries ->
                entries.accept(ANGELIC_RUNE));

        Simpleskills.LOGGER.info("Registered Aetherial Harpy, Elemental Wisps, Light Spear, and Angelic Runestone.");
    }

    public static List<Item> creativeItems() {
        return List.of(
                ANGELIC_RUNE,
                AETHERIAL_HARPY_SPAWN_EGG,
                AETHERIAL_WISP_SPAWN_EGG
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
