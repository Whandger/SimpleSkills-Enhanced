package com.github.ob_yekt.simpleskills.mixin;

import com.github.ob_yekt.simpleskills.aetherial.RefractorBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.lighting.ChunkSkyLightSources;
import net.minecraft.world.level.lighting.LightEngine;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Allows skylight to refract cleanly past floating structures cloaked underneath by
 * {@link RefractorBlock}, preventing floating islands from casting a giant shadow onto
 * the Overworld ground below while leaving ordinary terrain and buildings unaffected.
 */
@Mixin(ChunkSkyLightSources.class)
public abstract class ChunkSkyLightSourcesMixin {
    @Unique
    private static final int MAX_REFRACTOR_SEARCH_DEPTH = 112;

    @Shadow
    @Final
    private int minY;

    @Shadow
    private static boolean isEdgeOccluded(BlockState topState, BlockState bottomState) {
        throw new AssertionError();
    }

    @Shadow
    private int get(int index) {
        throw new AssertionError();
    }

    @Shadow
    private void set(int index, int value) {
        throw new AssertionError();
    }

    @Shadow
    private static int index(int x, int z) {
        throw new AssertionError();
    }

    @Inject(method = "findLowestSourceY", at = @At("RETURN"), cancellable = true)
    private void simpleskills$refractSkylightInChunk(
            ChunkAccess chunk, int topSectionIndex, int x, int z, CallbackInfoReturnable<Integer> cir) {
        int firstOccludedY = cir.getReturnValue();
        if (firstOccludedY <= this.minY) return;

        int refractorY = simpleskills$findLowestRefractorBelow(chunk, x, z, firstOccludedY - 1);
        if (refractorY == Integer.MIN_VALUE) return;

        // Continue scanning strictly below the lowest RefractorBlock in this floating canopy
        // to locate the actual Overworld terrain occluder beneath it.
        int groundY = simpleskills$scanChunkBelow(chunk, x, z, refractorY - 1);
        cir.setReturnValue(groundY);
    }

    @Inject(method = "findLowestSourceBelow", at = @At("RETURN"), cancellable = true)
    private void simpleskills$refractSkylightOnDynamicUpdate(
            BlockGetter level, BlockPos startPos, BlockState startState, CallbackInfoReturnable<Integer> cir) {
        int firstOccludedY = cir.getReturnValue();
        if (firstOccludedY <= this.minY) return;

        int refractorY = simpleskills$findLowestRefractorBelowGetter(
                level, startPos.getX(), startPos.getZ(), firstOccludedY - 1);
        if (refractorY == Integer.MIN_VALUE) return;

        int groundY = simpleskills$scanGetterBelow(level, startPos.getX(), startPos.getZ(), refractorY - 1);
        cir.setReturnValue(groundY);
    }

    @Inject(method = "update", at = @At("HEAD"), cancellable = true)
    private void simpleskills$refractOnBlockChange(
            BlockGetter level, int x, int y, int z, CallbackInfoReturnable<Boolean> cir) {
        int idx = index(x & 15, z & 15);
        int oldVal = this.get(idx);
        BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos(x, y, z);
        boolean atPosIsRefractor = level.getBlockState(probe).getBlock() instanceof RefractorBlock;
        // Fast path: normal ground/underground edits at or below oldVal do not scan above unless
        // a RefractorBlock is placed directly here.
        if (!atPosIsRefractor && y <= oldVal) {
            return;
        }

        // Recompute column cleanly from above the edited position downward (handles placing or
        // breaking RefractorBlocks as well as editing floating structures above a Refractor layer).
        int topY = Math.min(level.getMaxY(), y + MAX_REFRACTOR_SEARCH_DEPTH);
        int firstOccluded = simpleskills$scanGetterBelow(level, x, z, topY);
        int resolved = firstOccluded;
        if (firstOccluded > this.minY) {
            int refY = simpleskills$findLowestRefractorBelowGetter(level, x, z, firstOccluded - 1);
            if (refY != Integer.MIN_VALUE) {
                resolved = simpleskills$scanGetterBelow(level, x, z, refY - 1);
            }
        }
        int clamped = Math.max(resolved, this.minY);
        if (clamped != oldVal) {
            this.set(idx, clamped);
            cir.setReturnValue(true);
        } else {
            cir.setReturnValue(false);
        }
    }

    @Unique
    private int simpleskills$findLowestRefractorBelow(ChunkAccess chunk, int localX, int localZ, int startY) {
        int minSearchY = Math.max(chunk.getMinY(), startY - MAX_REFRACTOR_SEARCH_DEPTH);
        int lowestRefractor = Integer.MIN_VALUE;
        int startSec = chunk.getSectionIndex(Math.min(chunk.getMaxY(), startY));
        int endSec = chunk.getSectionIndex(minSearchY);
        for (int secIdx = startSec; secIdx >= endSec; secIdx--) {
            if (secIdx < 0 || secIdx >= chunk.getSectionsCount()) continue;
            LevelChunkSection section = chunk.getSection(secIdx);
            if (section.hasOnlyAir()) continue;
            int secBaseY = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(secIdx));
            int hi = Math.min(15, startY - secBaseY);
            int lo = Math.max(0, minSearchY - secBaseY);
            for (int ly = hi; ly >= lo; ly--) {
                if (section.getBlockState(localX, ly, localZ).getBlock() instanceof RefractorBlock) {
                    lowestRefractor = secBaseY + ly;
                }
            }
        }
        return lowestRefractor;
    }

    @Unique
    private int simpleskills$scanChunkBelow(ChunkAccess chunk, int localX, int localZ, int startY) {
        if (startY < chunk.getMinY()) return this.minY;
        BlockState topState = Blocks.AIR.defaultBlockState();
        int topY = startY + 1;
        int startSec = chunk.getSectionIndex(Math.min(chunk.getMaxY(), startY));
        for (int secIdx = startSec; secIdx >= 0; secIdx--) {
            LevelChunkSection section = chunk.getSection(secIdx);
            int secBaseY = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(secIdx));
            if (section.hasOnlyAir()) {
                topState = Blocks.AIR.defaultBlockState();
                topY = secBaseY;
                continue;
            }
            int hi = Math.min(15, startY - secBaseY);
            for (int ly = hi; ly >= 0; ly--) {
                BlockState bottomState = section.getBlockState(localX, ly, localZ);
                if (isEdgeOccluded(topState, bottomState)) {
                    return topY;
                }
                topState = bottomState;
                topY = secBaseY + ly;
            }
        }
        return this.minY;
    }

    @Unique
    private int simpleskills$findLowestRefractorBelowGetter(BlockGetter level, int x, int z, int startY) {
        int minSearchY = Math.max(this.minY + 1, startY - MAX_REFRACTOR_SEARCH_DEPTH);
        int lowestRefractor = Integer.MIN_VALUE;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = Math.min(level.getMaxY(), startY); y >= minSearchY; y--) {
            pos.set(x, y, z);
            if (level.getBlockState(pos).getBlock() instanceof RefractorBlock) {
                lowestRefractor = y;
            }
        }
        return lowestRefractor;
    }

    @Unique
    private int simpleskills$scanGetterBelow(BlockGetter level, int x, int z, int startY) {
        if (startY <= this.minY) return this.minY;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BlockState topState = Blocks.AIR.defaultBlockState();
        int topY = startY + 1;
        for (int y = Math.min(level.getMaxY(), startY); y > this.minY; y--) {
            pos.set(x, y, z);
            BlockState bottomState = level.getBlockState(pos);
            if (isEdgeOccluded(topState, bottomState)) {
                return topY;
            }
            topState = bottomState;
            topY = y;
        }
        return this.minY;
    }
}
