package com.github.ob_yekt.simpleskills.imbuement;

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

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

/**
 * One invisible LightBlock per rune element, the same way the Prayer spells light the world: ColorLight
 * gives each registry id its own colour (assets/colorlight/block/runes.json), so a Fire rune lights the
 * ground orange and a Frost rune blue. Without ColorLight they still give plain white light. They are
 * temporary world markers placed by {@link RunicLighting}, with no item form and no drops, and they clear
 * themselves if they are ever left behind ({@link RuneLightBlock}).
 */
public final class RuneLightingBlocks {
    private static final Map<RuneFamily, Block> BLOCKS = new EnumMap<>(RuneFamily.class);
    private static boolean registered;

    private RuneLightingBlocks() {}

    public static synchronized void register() {
        if (registered) return;
        registered = true;
        for (RuneFamily family : RuneFamily.values()) {
            BLOCKS.put(family, register("rune_light_" + family.name().toLowerCase(Locale.ROOT)));
        }
        Simpleskills.LOGGER.info("Registered {} ColorLight-compatible rune light emitters.", BLOCKS.size());
    }

    public static Block forFamily(RuneFamily family) {
        return BLOCKS.get(family);
    }

    private static Block register(String path) {
        ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK,
                Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, path));
        Block block = new RuneLightBlock(BlockBehaviour.Properties.of()
                .mapColor(MapColor.NONE)
                .noCollision()
                .noOcclusion()
                .noLootTable()
                .lightLevel(state -> state.getValue(LightBlock.LEVEL))
                .setId(key));
        return Registry.register(BuiltInRegistries.BLOCK, key, block);
    }
}
