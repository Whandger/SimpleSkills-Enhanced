package com.github.ob_yekt.simpleskills.cooking;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/** Cast-iron frying pan that sits directly above a furnace or campfire heat source. */
public final class FryingPanBlock extends BaseEntityBlock {
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;

    // Exact directional collision & outline shapes matching the 3.5px-tall 3D skillet model
    // (bowl centered 1px back from the handle so the full handle fits cleanly in 0..16).
    private static final VoxelShape SHAPE_NORTH = Shapes.or(
            Block.box(2.5, 0.0, 5.75, 13.5, 3.5, 12.25),
            Block.box(4.75, 0.0, 3.5, 11.25, 3.5, 14.5),
            Block.box(6.75, 2.0, 0.0, 9.25, 3.25, 3.5),
            Block.box(6.5, 2.4, 14.5, 9.5, 3.1, 15.5));
    private static final VoxelShape SHAPE_SOUTH = Shapes.or(
            Block.box(2.5, 0.0, 3.75, 13.5, 3.5, 10.25),
            Block.box(4.75, 0.0, 1.5, 11.25, 3.5, 12.5),
            Block.box(6.75, 2.0, 12.5, 9.25, 3.25, 16.0),
            Block.box(6.5, 2.4, 0.5, 9.5, 3.1, 1.5));
    private static final VoxelShape SHAPE_EAST = Shapes.or(
            Block.box(3.75, 0.0, 2.5, 10.25, 3.5, 13.5),
            Block.box(1.5, 0.0, 4.75, 12.5, 3.5, 11.25),
            Block.box(12.5, 2.0, 6.75, 16.0, 3.25, 9.25),
            Block.box(0.5, 2.4, 6.5, 1.5, 3.1, 9.5));
    private static final VoxelShape SHAPE_WEST = Shapes.or(
            Block.box(5.75, 0.0, 2.5, 12.25, 3.5, 13.5),
            Block.box(3.5, 0.0, 4.75, 14.5, 3.5, 11.25),
            Block.box(0.0, 2.0, 6.75, 3.5, 3.25, 9.25),
            Block.box(14.5, 2.4, 6.5, 15.5, 3.1, 9.5));

    public FryingPanBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction facing = context.getHorizontalDirection().getOpposite();
        return defaultBlockState().setValue(FACING, facing);
    }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        // Intentionally allows unlit furnaces/campfires so the pan does not break when fuel runs out;
        // actual cooking heat is gated separately by FryingPanBlockEntity.isHeatSourceActive().
        BlockState support = level.getBlockState(pos.below());
        boolean heatBlock = support.getBlock() instanceof AbstractFurnaceBlock
                || support.getBlock() instanceof CampfireBlock;
        return heatBlock && support.hasProperty(BlockStateProperties.LIT);
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks,
                                     BlockPos pos, Direction direction, BlockPos neighbourPos,
                                     BlockState neighbourState, RandomSource random) {
        BlockState updated = super.updateShape(state, level, ticks, pos, direction, neighbourPos,
                neighbourState, random);
        if (direction == Direction.DOWN && !updated.canSurvive(level, pos)) {
            return Blocks.AIR.defaultBlockState();
        }
        return updated;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(FACING)) {
            case NORTH -> SHAPE_NORTH;
            case SOUTH -> SHAPE_SOUTH;
            case WEST -> SHAPE_WEST;
            case EAST -> SHAPE_EAST;
            default -> SHAPE_NORTH;
        };
    }

    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return 1.0F;
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state) {
        return true;
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new FryingPanBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide()
                ? createTickerHelper(type, FryingPanContent.BLOCK_ENTITY_TYPE, FryingPanBlockEntity::clientTick)
                : createTickerHelper(type, FryingPanContent.BLOCK_ENTITY_TYPE, FryingPanBlockEntity::serverTick);
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                          Player player, InteractionHand hand, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof FryingPanBlockEntity pan)) {
            return InteractionResult.PASS;
        }

        if (stack.is(FryingPanContent.SPATULA)) {
            if (pan.hasFood()) {
                player.swing(hand, stack.getInteractAnimation(), false);
                if (level.isClientSide()) {
                    FryingPanContent.notifySpatulaCollect(hand);
                } else {
                    pan.collectFood(player);
                }
            }
            return InteractionResult.SUCCESS;
        }

        if (FryingPanRecipes.get(stack.getItem()) != null) {
            if (pan.hasFood() || level.isClientSide()) {
                if (!pan.hasFood()) player.swing(hand, stack.getInteractAnimation(), false);
                return InteractionResult.SUCCESS;
            }
            if (pan.insertFood(stack, player)) {
                player.swing(hand, stack.getInteractAnimation(), false);
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        }

        return InteractionResult.PASS;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                               Player player, BlockHitResult hit) {
        return InteractionResult.PASS;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }
}
