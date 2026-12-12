package com.github.ob_yekt.simpleskills.prayer;

import com.github.ob_yekt.simpleskills.Simpleskills;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

/**
 * Separate invisible LightBlock registrations let ColorLight assign a different RGB tint to
 * each Prayer discipline/element. The blocks are temporary world markers and have no item form.
 */
public final class PrayerLightingBlocks {
    public static Block ELECTRICITY;
    public static Block ICE;
    public static Block FIRE;
    public static Block HOLY;
    public static Block UNHOLY;
    /** Crimson Colossus: crystal barrier and attacks. */
    public static Block CRIMSON;
    /** Angelic Holy Convergence cone laser. */
    public static Block ANGELIC_LASER;
    /** Angelic Spears of Light volley. */
    public static Block LIGHT_SPEAR;

    private static boolean registered;

    private PrayerLightingBlocks() {}

    public static synchronized void register() {
        if (registered) return;
        registered = true;

        ELECTRICITY = register("prayer_light_electricity");
        ICE = register("prayer_light_ice");
        FIRE = register("prayer_light_fire");
        HOLY = register("prayer_light_holy");
        UNHOLY = register("prayer_light_unholy");
        CRIMSON = register("crimson_light");
        ANGELIC_LASER = register("prayer_light_angelic_laser");
        LIGHT_SPEAR = register("prayer_light_light_spear");

        Simpleskills.LOGGER.info("Registered eight ColorLight-compatible Prayer light emitters.");
    }

    private static Block register(String path) {
        ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK,
                Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, path));
        Block block = new LightBlock(BlockBehaviour.Properties.of()
                .mapColor(MapColor.NONE)
                .noCollision()
                .noOcclusion()
                .noLootTable()
                .lightLevel(state -> state.getValue(LightBlock.LEVEL))
                .setId(key));
        return Registry.register(BuiltInRegistries.BLOCK, key, block);
    }
}
