package com.github.ob_yekt.simpleskills.imbuement;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The invisible light a rune effect leaves in the air for a moment. {@link RunicLighting} puts the cell back
 * when the effect fades; this block also checks on itself every few seconds and turns back into air when no
 * effect is lighting it any more, so a light can never stay behind in the world (a crash, or its chunk being
 * saved and unloaded while it shone).
 */
public final class RuneLightBlock extends LightBlock {
    private static final int SELF_CHECK_TICKS = 100;

    public RuneLightBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (!level.isClientSide() && !oldState.is(this)) level.scheduleTick(pos, this, SELF_CHECK_TICKS);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (RunicLighting.isLit(level, pos)) {
            level.scheduleTick(pos, this, SELF_CHECK_TICKS);
            return;
        }
        BlockState empty = state.getValue(WATERLOGGED) ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState();
        level.setBlock(pos, empty, Block.UPDATE_ALL);
    }
}
