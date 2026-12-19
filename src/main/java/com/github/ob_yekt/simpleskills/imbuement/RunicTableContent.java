package com.github.ob_yekt.simpleskills.imbuement;

import com.github.ob_yekt.simpleskills.Simpleskills;
import java.util.Set;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;

/** Registration of the Rune Table block and its item. */
public final class RunicTableContent {
    private static final ResourceKey<Block> BLOCK_KEY = ResourceKey.create(
            Registries.BLOCK, Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "runic_table"));
    private static final ResourceKey<Item> ITEM_KEY = ResourceKey.create(
            Registries.ITEM, Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "runic_table"));

    public static Block RUNIC_TABLE;
    public static Item RUNIC_TABLE_ITEM;
    public static BlockEntityType<RunicTableBlockEntity> BLOCK_ENTITY_TYPE;
    private static boolean registered;

    private RunicTableContent() {}

    public static synchronized void register() {
        if (registered) return;
        registered = true;
        RUNIC_TABLE = Registry.register(BuiltInRegistries.BLOCK, BLOCK_KEY,
                new RunicTableBlock(BlockBehaviour.Properties.of()
                        .mapColor(MapColor.COLOR_BLACK)
                        .instrument(NoteBlockInstrument.BASEDRUM)
                        .strength(3.5F, 1200.0F)
                        .sound(SoundType.POLISHED_DEEPSLATE)
                        .lightLevel(state -> 6)
                        .noOcclusion()
                        .requiresCorrectToolForDrops()
                        .setId(BLOCK_KEY)));
        BlockItem item = new BlockItem(RUNIC_TABLE, new Item.Properties().setId(ITEM_KEY).useBlockDescriptionPrefix());
        item.registerBlocks(Item.BY_BLOCK, item);
        RUNIC_TABLE_ITEM = Registry.register(BuiltInRegistries.ITEM, ITEM_KEY, item);
        BLOCK_ENTITY_TYPE = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,
                Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "runic_table"),
                new BlockEntityType<>(RunicTableBlockEntity::new, Set.of(RUNIC_TABLE)));
    }
}
