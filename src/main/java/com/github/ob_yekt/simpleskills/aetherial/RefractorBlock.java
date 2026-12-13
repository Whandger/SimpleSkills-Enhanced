package com.github.ob_yekt.simpleskills.aetherial;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.TransparentBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 100% invisible optical refractor block backed by a client GPU depth-only pre-pass
 * (colorWrite = false, depthWrite = true) before opaque terrain, entities, block entities,
 * particles, classic translucency, and OIT.
 *
 * <p>Modes ({@link #OCCLUDE_MODE}):
 * <ul>
 *   <li>{@code 0}: Solid placeable/mineable Refractor block (full cube collision, occludes behind all exposed faces).</li>
 *   <li>{@code 1..9}: Intangible, replaceable open-top Sanctuary perimeter veil emitting only outward faces
 *       (1=DOWN, 2=N+D, 3=S+D, 4=E+D, 5=W+D, 6=NE+D, 7=NW+D, 8=SE+D, 9=SW+D).</li>
 * </ul>
 */
public final class RefractorBlock extends TransparentBlock {
    public static final int MODE_SOLID = 0;
    public static final int MODE_VEIL_DOWN = 1;
    public static final int MODE_VEIL_NORTH = 2;
    public static final int MODE_VEIL_SOUTH = 3;
    public static final int MODE_VEIL_EAST = 4;
    public static final int MODE_VEIL_WEST = 5;
    public static final int MODE_VEIL_NE = 6;
    public static final int MODE_VEIL_NW = 7;
    public static final int MODE_VEIL_SE = 8;
    public static final int MODE_VEIL_SW = 9;

    public static final IntegerProperty OCCLUDE_MODE = IntegerProperty.create("occlude_mode", 0, 9);

    public RefractorBlock(BlockBehaviour.Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(OCCLUDE_MODE, MODE_SOLID));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(OCCLUDE_MODE);
    }

    public static boolean isVeil(BlockState state) {
        return state.getBlock() instanceof RefractorBlock && state.getValue(OCCLUDE_MODE) != MODE_SOLID;
    }

    /** Returns true if a veil block with {@code mode} should emit an outward occlusion quad on {@code dir}. */
    public static boolean emitsVeilFace(int mode, Direction dir) {
        if (dir == Direction.UP) return false;
        if (dir == Direction.DOWN) return mode >= MODE_VEIL_DOWN;
        return switch (mode) {
            case MODE_VEIL_NORTH -> dir == Direction.NORTH;
            case MODE_VEIL_SOUTH -> dir == Direction.SOUTH;
            case MODE_VEIL_EAST -> dir == Direction.EAST;
            case MODE_VEIL_WEST -> dir == Direction.WEST;
            case MODE_VEIL_NE -> dir == Direction.NORTH || dir == Direction.EAST;
            case MODE_VEIL_NW -> dir == Direction.NORTH || dir == Direction.WEST;
            case MODE_VEIL_SE -> dir == Direction.SOUTH || dir == Direction.EAST;
            case MODE_VEIL_SW -> dir == Direction.SOUTH || dir == Direction.WEST;
            default -> false;
        };
    }

    /** Computes the outward veil mode for a perimeter column offset (dx, dz) from cluster center. */
    public static int veilModeForOffset(double dx, double dz) {
        double absX = Math.abs(dx);
        double absZ = Math.abs(dz);
        if (absX < 1e-4 && absZ < 1e-4) return MODE_VEIL_DOWN;
        // Only use single-face cardinal modes on the exact axis lines; everywhere else along the
        // curved ellipse emit both outward quadrant faces so voxel steps are 100% watertight.
        if (absZ < 0.75) return dx >= 0 ? MODE_VEIL_EAST : MODE_VEIL_WEST;
        if (absX < 0.75) return dz >= 0 ? MODE_VEIL_SOUTH : MODE_VEIL_NORTH;
        if (dx >= 0 && dz >= 0) return MODE_VEIL_SE;
        if (dx < 0 && dz >= 0) return MODE_VEIL_SW;
        if (dx >= 0) return MODE_VEIL_NE;
        return MODE_VEIL_NW;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        // Never emit quads into normal SOLID/CUTOUT/TRANSLUCENT chunk passes.
        // Geometry is compiled separately into the depth-only occlusion pre-pass.
        return RenderShape.INVISIBLE;
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state) {
        return true;
    }

    @Override
    protected VoxelShape getOcclusionShape(BlockState state) {
        return Shapes.empty();
    }

    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return 1.0F;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return isVeil(state) ? Shapes.empty() : Shapes.block();
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return isVeil(state) ? Shapes.empty() : Shapes.block();
    }

    @Override
    protected VoxelShape getBlockSupportShape(BlockState state, BlockGetter level, BlockPos pos) {
        return isVeil(state) ? Shapes.empty() : Shapes.block();
    }

    @Override
    protected boolean canBeReplaced(BlockState state, BlockPlaceContext context) {
        return isVeil(state);
    }

    @Override
    protected boolean canBeReplaced(BlockState state, Fluid fluid) {
        return isVeil(state);
    }
}
