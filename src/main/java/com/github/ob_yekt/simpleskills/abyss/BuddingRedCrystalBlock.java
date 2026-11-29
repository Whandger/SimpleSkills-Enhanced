package com.github.ob_yekt.simpleskills.abyss;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.AmethystClusterBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Crimson equivalent of vanilla Budding Amethyst.
 * It creates a small bud on an empty face and advances an attached bud through
 * medium, large and fully-grown cluster stages. Growth is one third as fast as
 * vanilla amethyst (1/15 chance instead of 1/5 per random tick).
 */
public final class BuddingRedCrystalBlock extends Block {
    private static final int GROW_CHANCE = 15;

    public BuddingRedCrystalBlock(BlockBehaviour.Properties properties) {
        super(properties);
    }

    @Override
    protected void randomTick(BlockState state, net.minecraft.server.level.ServerLevel level,
                              BlockPos pos, RandomSource random) {
        if (random.nextInt(GROW_CHANCE) != 0) {
            return;
        }

        // Match vanilla: select one face first; an occupied/invalid face wastes this tick.
        Direction direction = Direction.values()[random.nextInt(Direction.values().length)];
        BlockPos targetPos = pos.relative(direction);
        BlockState targetState = level.getBlockState(targetPos);

        if (canStartBud(targetState)) {
            boolean waterlogged = !targetState.getFluidState().isEmpty();
            BlockState newBud = AbyssContent.SMALL_RED_CRYSTAL_BUD.defaultBlockState()
                    .setValue(AmethystClusterBlock.FACING, direction)
                    .setValue(AmethystClusterBlock.WATERLOGGED, waterlogged);
            level.setBlock(targetPos, newBud, 3);
            return;
        }

        // A bud only advances when it is attached to this specific budding block.
        if (!targetState.hasProperty(AmethystClusterBlock.FACING)
                || targetState.getValue(AmethystClusterBlock.FACING) != direction) {
            return;
        }

        Block nextStage = nextStage(targetState);
        if (nextStage == null) {
            return;
        }

        BlockState grownState = nextStage.defaultBlockState()
                .setValue(AmethystClusterBlock.FACING, direction)
                .setValue(AmethystClusterBlock.WATERLOGGED,
                        targetState.getValue(AmethystClusterBlock.WATERLOGGED));
        level.setBlock(targetPos, grownState, 3);
    }

    private static boolean canStartBud(BlockState state) {
        return state.isAir()
                || (state.is(Blocks.WATER) && state.getFluidState().getAmount() == 8);
    }

    private static Block nextStage(BlockState state) {
        if (state.is(AbyssContent.SMALL_RED_CRYSTAL_BUD)) {
            return AbyssContent.MEDIUM_RED_CRYSTAL_BUD;
        }
        if (state.is(AbyssContent.MEDIUM_RED_CRYSTAL_BUD)) {
            return AbyssContent.LARGE_RED_CRYSTAL_BUD;
        }
        if (state.is(AbyssContent.LARGE_RED_CRYSTAL_BUD)) {
            return AbyssContent.RED_CRYSTAL_CLUSTER;
        }
        return null;
    }
}
