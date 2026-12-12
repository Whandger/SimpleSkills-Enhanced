package com.github.ob_yekt.simpleskills.aetherial;

import com.github.ob_yekt.simpleskills.Simpleskills;
import java.util.List;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

/** Blocks and items for the Aetherial Sanctuary. */
public final class AetherialContent {
    public static final String NAMESPACE = "aetherial_sanctuary";
    private AetherialContent() {}

    public static Block SERAPHIC_GRASS_BLOCK;
    public static Block SERAPHIC_DIRT;
    public static Block IVORY_LOG;
    public static Block IVORY_PLANKS;
    public static Block GOLDEN_LEAVES;
    public static Block REFRACTOR_BLOCK;
    public static Block CELESTIAL_QUARTZ_BLOCK;
    public static Block CELESTIAL_QUARTZ_PILLAR;

    // White & Gold architectural building set (slabs, stairs, wall, chiseled gold, lantern)
    public static Block CELESTIAL_QUARTZ_SLAB;
    public static Block CELESTIAL_QUARTZ_STAIRS;
    public static Block CELESTIAL_MARBLE;
    public static Block CELESTIAL_MARBLE_SLAB;
    public static Block CELESTIAL_MARBLE_STAIRS;
    public static Block CELESTIAL_MARBLE_BRICKS;
    public static Block CELESTIAL_MARBLE_BRICK_SLAB;
    public static Block CELESTIAL_MARBLE_BRICK_STAIRS;
    public static Block CELESTIAL_MARBLE_BRICK_WALL;
    public static Block GILDED_CELESTIAL_BRICKS;
    public static Block GILDED_CELESTIAL_BRICK_SLAB;
    public static Block GILDED_CELESTIAL_BRICK_STAIRS;
    public static Block CHISELED_CELESTIAL_GOLD;
    public static Block AETHERIAL_LANTERN;
    public static Block SERAPHIM_ALTAR;

    public static FlowingFluid PRISMATIC_WATER;
    public static FlowingFluid FLOWING_PRISMATIC_WATER;
    public static Block PRISMATIC_WATER_BLOCK;

    public static Item SERAPHIC_GRASS_BLOCK_ITEM;
    public static Item SERAPHIC_DIRT_ITEM;
    public static Item IVORY_LOG_ITEM;
    public static Item IVORY_PLANKS_ITEM;
    public static Item GOLDEN_LEAVES_ITEM;
    public static Item REFRACTOR_BLOCK_ITEM;
    public static Item CELESTIAL_QUARTZ_BLOCK_ITEM;
    public static Item CELESTIAL_QUARTZ_PILLAR_ITEM;

    public static Item CELESTIAL_QUARTZ_SLAB_ITEM;
    public static Item CELESTIAL_QUARTZ_STAIRS_ITEM;
    public static Item CELESTIAL_MARBLE_ITEM;
    public static Item CELESTIAL_MARBLE_SLAB_ITEM;
    public static Item CELESTIAL_MARBLE_STAIRS_ITEM;
    public static Item CELESTIAL_MARBLE_BRICKS_ITEM;
    public static Item CELESTIAL_MARBLE_BRICK_SLAB_ITEM;
    public static Item CELESTIAL_MARBLE_BRICK_STAIRS_ITEM;
    public static Item CELESTIAL_MARBLE_BRICK_WALL_ITEM;
    public static Item GILDED_CELESTIAL_BRICKS_ITEM;
    public static Item GILDED_CELESTIAL_BRICK_SLAB_ITEM;
    public static Item GILDED_CELESTIAL_BRICK_STAIRS_ITEM;
    public static Item CHISELED_CELESTIAL_GOLD_ITEM;
    public static Item AETHERIAL_LANTERN_ITEM;
    public static Item SERAPHIM_ALTAR_ITEM;
    public static Item PRISMATIC_WATER_BUCKET;

    private static boolean registered;

    public static synchronized void register() {
        if (registered) return;
        registered = true;

        PRISMATIC_WATER = Registry.register(BuiltInRegistries.FLUID,
                Identifier.fromNamespaceAndPath(NAMESPACE, "prismatic_water"),
                new PrismaticWaterFluid.Source());
        FLOWING_PRISMATIC_WATER = Registry.register(BuiltInRegistries.FLUID,
                Identifier.fromNamespaceAndPath(NAMESPACE, "flowing_prismatic_water"),
                new PrismaticWaterFluid.Flowing());
        PRISMATIC_WATER_BLOCK = registerBlock("prismatic_water", new LiquidBlock(
                PRISMATIC_WATER,
                BlockBehaviour.Properties.of()
                        .mapColor(MapColor.COLOR_LIGHT_BLUE)
                        .replaceable()
                        .noCollision()
                        .strength(100.0F)
                        .pushReaction(PushReaction.POPPED)
                        .noLootTable()
                        .liquid()
                        .sound(SoundType.EMPTY)
                        .lightLevel(state -> 6)
                        .setId(blockKey("prismatic_water"))));

        SERAPHIC_GRASS_BLOCK = registerBlock("seraphic_grass_block", BlockBehaviour.Properties.of()
                .mapColor(MapColor.COLOR_LIGHT_BLUE).instrument(NoteBlockInstrument.BASS)
                .sound(SoundType.GRASS).strength(0.6F).setId(blockKey("seraphic_grass_block")));
        SERAPHIC_DIRT = registerBlock("seraphic_dirt", BlockBehaviour.Properties.of()
                .mapColor(MapColor.SAND).instrument(NoteBlockInstrument.BASEDRUM)
                .sound(SoundType.GRAVEL).strength(0.5F).setId(blockKey("seraphic_dirt")));
        IVORY_LOG = registerBlock("ivory_log", new RotatedPillarBlock(BlockBehaviour.Properties.of()
                .mapColor(MapColor.SNOW).instrument(NoteBlockInstrument.BASS)
                .sound(SoundType.WOOD).strength(2.0F).setId(blockKey("ivory_log"))));
        IVORY_PLANKS = registerBlock("ivory_planks", BlockBehaviour.Properties.of()
                .mapColor(MapColor.SNOW).instrument(NoteBlockInstrument.BASS)
                .sound(SoundType.WOOD).strength(2.0F).setId(blockKey("ivory_planks")));
        GOLDEN_LEAVES = registerBlock("golden_leaves", new AetherialLeavesBlock(BlockBehaviour.Properties.of()
                .mapColor(MapColor.GOLD).instrument(NoteBlockInstrument.HARP)
                .sound(SoundType.GRASS).strength(0.2F).randomTicks().noOcclusion().lightLevel(state -> 7)
                .setId(blockKey("golden_leaves"))));

        // Invisible optical refractor backed by the client GPU depth-mask occlusion pre-pass.
        REFRACTOR_BLOCK = registerBlock("refractor_block", new RefractorBlock(BlockBehaviour.Properties.of()
                .mapColor(MapColor.COLOR_LIGHT_BLUE).instrument(NoteBlockInstrument.HAT)
                .sound(SoundType.GLASS).strength(0.3F).noOcclusion()
                .isValidSpawn((state, level, pos, type) -> false)
                .isRedstoneConductor((state, level, pos) -> false)
                .isSuffocating((state, level, pos) -> false)
                .setId(blockKey("refractor_block"))));

        CELESTIAL_QUARTZ_BLOCK = registerBlock("celestial_quartz_block", new AetherialGlowBlock(
                marbleProperties("celestial_quartz_block", MapColor.QUARTZ, 1.8F, 6.0F)));
        CELESTIAL_QUARTZ_PILLAR = registerBlock("celestial_quartz_pillar", new AetherialGlowPillarBlock(
                marbleProperties("celestial_quartz_pillar", MapColor.QUARTZ, 1.8F, 6.0F)));
        CELESTIAL_QUARTZ_SLAB = registerBlock("celestial_quartz_slab", new SlabBlock(
                marbleProperties("celestial_quartz_slab", MapColor.QUARTZ, 1.8F, 6.0F)));
        CELESTIAL_QUARTZ_STAIRS = registerBlock("celestial_quartz_stairs", new StairBlock(
                CELESTIAL_QUARTZ_BLOCK.defaultBlockState(),
                marbleProperties("celestial_quartz_stairs", MapColor.QUARTZ, 1.8F, 6.0F)));

        CELESTIAL_MARBLE = registerBlock("celestial_marble", new Block(
                marbleProperties("celestial_marble", MapColor.QUARTZ, 1.8F, 6.0F)));
        CELESTIAL_MARBLE_SLAB = registerBlock("celestial_marble_slab", new SlabBlock(
                marbleProperties("celestial_marble_slab", MapColor.QUARTZ, 1.8F, 6.0F)));
        CELESTIAL_MARBLE_STAIRS = registerBlock("celestial_marble_stairs", new StairBlock(
                CELESTIAL_MARBLE.defaultBlockState(),
                marbleProperties("celestial_marble_stairs", MapColor.QUARTZ, 1.8F, 6.0F)));

        CELESTIAL_MARBLE_BRICKS = registerBlock("celestial_marble_bricks", new Block(
                marbleProperties("celestial_marble_bricks", MapColor.QUARTZ, 2.0F, 6.5F)));
        CELESTIAL_MARBLE_BRICK_SLAB = registerBlock("celestial_marble_brick_slab", new SlabBlock(
                marbleProperties("celestial_marble_brick_slab", MapColor.QUARTZ, 2.0F, 6.5F)));
        CELESTIAL_MARBLE_BRICK_STAIRS = registerBlock("celestial_marble_brick_stairs", new StairBlock(
                CELESTIAL_MARBLE_BRICKS.defaultBlockState(),
                marbleProperties("celestial_marble_brick_stairs", MapColor.QUARTZ, 2.0F, 6.5F)));
        CELESTIAL_MARBLE_BRICK_WALL = registerBlock("celestial_marble_brick_wall", new WallBlock(
                marbleProperties("celestial_marble_brick_wall", MapColor.QUARTZ, 2.0F, 6.5F)));

        GILDED_CELESTIAL_BRICKS = registerBlock("gilded_celestial_bricks", new AetherialGlowBlock(
                marbleProperties("gilded_celestial_bricks", MapColor.GOLD, 2.2F, 7.0F)));
        GILDED_CELESTIAL_BRICK_SLAB = registerBlock("gilded_celestial_brick_slab", new SlabBlock(
                marbleProperties("gilded_celestial_brick_slab", MapColor.GOLD, 2.2F, 7.0F)));
        GILDED_CELESTIAL_BRICK_STAIRS = registerBlock("gilded_celestial_brick_stairs", new StairBlock(
                GILDED_CELESTIAL_BRICKS.defaultBlockState(),
                marbleProperties("gilded_celestial_brick_stairs", MapColor.GOLD, 2.2F, 7.0F)));

        CHISELED_CELESTIAL_GOLD = registerBlock("chiseled_celestial_gold", new AetherialGlowBlock(
                marbleProperties("chiseled_celestial_gold", MapColor.GOLD, 2.4F, 7.5F)
                        .lightLevel(state -> 7)));
        AETHERIAL_LANTERN = registerBlock("aetherial_lantern", new AetherialGlowBlock(
                BlockBehaviour.Properties.of()
                        .mapColor(MapColor.GOLD)
                        .instrument(NoteBlockInstrument.BELL)
                        .sound(SoundType.GLASS)
                        .strength(1.2F, 4.0F)
                        .lightLevel(state -> 15)
                        .setId(blockKey("aetherial_lantern"))));

        SERAPHIC_GRASS_BLOCK_ITEM = registerItem(SERAPHIC_GRASS_BLOCK, "seraphic_grass_block");
        SERAPHIC_DIRT_ITEM = registerItem(SERAPHIC_DIRT, "seraphic_dirt");
        IVORY_LOG_ITEM = registerItem(IVORY_LOG, "ivory_log");
        IVORY_PLANKS_ITEM = registerItem(IVORY_PLANKS, "ivory_planks");
        GOLDEN_LEAVES_ITEM = registerItem(GOLDEN_LEAVES, "golden_leaves");
        REFRACTOR_BLOCK_ITEM = registerItem(REFRACTOR_BLOCK, "refractor_block");
        CELESTIAL_QUARTZ_BLOCK_ITEM = registerItem(CELESTIAL_QUARTZ_BLOCK, "celestial_quartz_block");
        CELESTIAL_QUARTZ_PILLAR_ITEM = registerItem(CELESTIAL_QUARTZ_PILLAR, "celestial_quartz_pillar");

        CELESTIAL_QUARTZ_SLAB_ITEM = registerItem(CELESTIAL_QUARTZ_SLAB, "celestial_quartz_slab");
        CELESTIAL_QUARTZ_STAIRS_ITEM = registerItem(CELESTIAL_QUARTZ_STAIRS, "celestial_quartz_stairs");
        CELESTIAL_MARBLE_ITEM = registerItem(CELESTIAL_MARBLE, "celestial_marble");
        CELESTIAL_MARBLE_SLAB_ITEM = registerItem(CELESTIAL_MARBLE_SLAB, "celestial_marble_slab");
        CELESTIAL_MARBLE_STAIRS_ITEM = registerItem(CELESTIAL_MARBLE_STAIRS, "celestial_marble_stairs");
        CELESTIAL_MARBLE_BRICKS_ITEM = registerItem(CELESTIAL_MARBLE_BRICKS, "celestial_marble_bricks");
        CELESTIAL_MARBLE_BRICK_SLAB_ITEM = registerItem(CELESTIAL_MARBLE_BRICK_SLAB, "celestial_marble_brick_slab");
        CELESTIAL_MARBLE_BRICK_STAIRS_ITEM = registerItem(CELESTIAL_MARBLE_BRICK_STAIRS, "celestial_marble_brick_stairs");
        CELESTIAL_MARBLE_BRICK_WALL_ITEM = registerItem(CELESTIAL_MARBLE_BRICK_WALL, "celestial_marble_brick_wall");
        GILDED_CELESTIAL_BRICKS_ITEM = registerItem(GILDED_CELESTIAL_BRICKS, "gilded_celestial_bricks");
        GILDED_CELESTIAL_BRICK_SLAB_ITEM = registerItem(GILDED_CELESTIAL_BRICK_SLAB, "gilded_celestial_brick_slab");
        GILDED_CELESTIAL_BRICK_STAIRS_ITEM = registerItem(GILDED_CELESTIAL_BRICK_STAIRS, "gilded_celestial_brick_stairs");
        CHISELED_CELESTIAL_GOLD_ITEM = registerItem(CHISELED_CELESTIAL_GOLD, "chiseled_celestial_gold");
        AETHERIAL_LANTERN_ITEM = registerItem(AETHERIAL_LANTERN, "aetherial_lantern");
        SERAPHIM_ALTAR = registerBlock("seraphim_altar", new SeraphimAltarBlock(
                BlockBehaviour.Properties.of()
                        .mapColor(MapColor.GOLD)
                        .instrument(NoteBlockInstrument.CHIME)
                        .sound(SoundType.AMETHYST)
                        .strength(-1.0F, 3600000.0F)
                        .lightLevel(state -> 15)
                        .noLootTable()
                        .setId(blockKey("seraphim_altar"))));
        SERAPHIM_ALTAR_ITEM = registerItem(SERAPHIM_ALTAR, "seraphim_altar");
        ResourceKey<Item> bucketKey = itemKey("prismatic_water_bucket");
        PRISMATIC_WATER_BUCKET = Registry.register(BuiltInRegistries.ITEM, bucketKey,
                new BucketItem(PRISMATIC_WATER,
                        new Item.Properties().craftRemainder(Items.BUCKET).stacksTo(1).setId(bucketKey)));

        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.BUILDING_BLOCKS).register(entries -> {
            for (Item item : creativeItems()) {
                if (item != PRISMATIC_WATER_BUCKET) {
                    entries.accept(item);
                }
            }
        });
        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(entries ->
                entries.accept(PRISMATIC_WATER_BUCKET));

        Simpleskills.LOGGER.info("Registered Aetherial Sanctuary blocks and white-and-gold architectural set.");
    }

    public static List<Item> creativeItems() {
        return List.of(
                SERAPHIC_GRASS_BLOCK_ITEM,
                SERAPHIC_DIRT_ITEM,
                IVORY_LOG_ITEM,
                IVORY_PLANKS_ITEM,
                GOLDEN_LEAVES_ITEM,
                REFRACTOR_BLOCK_ITEM,
                CELESTIAL_QUARTZ_BLOCK_ITEM,
                CELESTIAL_QUARTZ_PILLAR_ITEM,
                CELESTIAL_QUARTZ_SLAB_ITEM,
                CELESTIAL_QUARTZ_STAIRS_ITEM,
                CELESTIAL_MARBLE_ITEM,
                CELESTIAL_MARBLE_SLAB_ITEM,
                CELESTIAL_MARBLE_STAIRS_ITEM,
                CELESTIAL_MARBLE_BRICKS_ITEM,
                CELESTIAL_MARBLE_BRICK_SLAB_ITEM,
                CELESTIAL_MARBLE_BRICK_STAIRS_ITEM,
                CELESTIAL_MARBLE_BRICK_WALL_ITEM,
                GILDED_CELESTIAL_BRICKS_ITEM,
                GILDED_CELESTIAL_BRICK_SLAB_ITEM,
                GILDED_CELESTIAL_BRICK_STAIRS_ITEM,
                CHISELED_CELESTIAL_GOLD_ITEM,
                AETHERIAL_LANTERN_ITEM,
                SERAPHIM_ALTAR_ITEM,
                PRISMATIC_WATER_BUCKET
        );
    }

    /** True if the block belongs to the Sanctuary's architectural marble/quartz/gold building set. */
    public static boolean isTempleArchitecture(Block block) {
        return block == CELESTIAL_QUARTZ_BLOCK
                || block == CELESTIAL_QUARTZ_PILLAR
                || block == CELESTIAL_QUARTZ_SLAB
                || block == CELESTIAL_QUARTZ_STAIRS
                || block == CELESTIAL_MARBLE
                || block == CELESTIAL_MARBLE_SLAB
                || block == CELESTIAL_MARBLE_STAIRS
                || block == CELESTIAL_MARBLE_BRICKS
                || block == CELESTIAL_MARBLE_BRICK_SLAB
                || block == CELESTIAL_MARBLE_BRICK_STAIRS
                || block == CELESTIAL_MARBLE_BRICK_WALL
                || block == GILDED_CELESTIAL_BRICKS
                || block == GILDED_CELESTIAL_BRICK_SLAB
                || block == GILDED_CELESTIAL_BRICK_STAIRS
                || block == CHISELED_CELESTIAL_GOLD
                || block == AETHERIAL_LANTERN
                || block == SERAPHIM_ALTAR;
    }

    private static BlockBehaviour.Properties marbleProperties(String path, MapColor color, float destroyTime, float resistance) {
        return BlockBehaviour.Properties.of()
                .mapColor(color)
                .instrument(NoteBlockInstrument.BASEDRUM)
                .sound(SoundType.STONE)
                .strength(destroyTime, resistance)
                .requiresCorrectToolForDrops()
                .setId(blockKey(path));
    }

    private static Block registerBlock(String path, Block block) {
        return Registry.register(BuiltInRegistries.BLOCK, blockKey(path), block);
    }

    private static Block registerBlock(String path, BlockBehaviour.Properties properties) {
        return registerBlock(path, new Block(properties));
    }

    private static Item registerItem(Block block, String path) {
        ResourceKey<Item> key = itemKey(path);
        BlockItem item = new BlockItem(block,
                new Item.Properties().setId(key).useBlockDescriptionPrefix());
        item.registerBlocks(Item.BY_BLOCK, item);
        return Registry.register(BuiltInRegistries.ITEM, key, item);
    }

    private static ResourceKey<Item> itemKey(String path) {
        return ResourceKey.create(Registries.ITEM,
                Identifier.fromNamespaceAndPath(NAMESPACE, path));
    }

    private static ResourceKey<Block> blockKey(String path) {
        return ResourceKey.create(Registries.BLOCK,
                Identifier.fromNamespaceAndPath(NAMESPACE, path));
    }
}
