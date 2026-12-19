package com.github.ob_yekt.simpleskills.imbuement;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Holds no data: it only gives the Rune Table a renderer, which draws the sword a player is engraving
 * (sent to nearby clients by {@link RunicTablePayload}) lying on the table.
 */
public final class RunicTableBlockEntity extends BlockEntity {
    public RunicTableBlockEntity(BlockPos pos, BlockState state) {
        super(RunicTableContent.BLOCK_ENTITY_TYPE, pos, state);
    }
}
