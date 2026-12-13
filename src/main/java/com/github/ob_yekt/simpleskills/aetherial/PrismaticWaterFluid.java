package com.github.ob_yekt.simpleskills.aetherial;

import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.InsideBlockEffectType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import org.jspecify.annotations.Nullable;

/**
 * Animated iridescent Prismatic Water native to the Aetherial Sanctuary.
 * Behaves like vanilla water while emitting cycling RGB shimmer dust and starlight sparkles.
 */
public abstract class PrismaticWaterFluid extends FlowingFluid {
    @Override
    public Fluid getFlowing() {
        return AetherialContent.FLOWING_PRISMATIC_WATER;
    }

    @Override
    public Fluid getSource() {
        return AetherialContent.PRISMATIC_WATER;
    }

    @Override
    public Item getBucket() {
        return AetherialContent.PRISMATIC_WATER_BUCKET;
    }

    @Override
    protected boolean canConvertToSource(ServerLevel level) {
        return level.getGameRules().get(GameRules.WATER_SOURCE_CONVERSION);
    }

    @Override
    protected void beforeDestroyingBlock(LevelAccessor level, BlockPos pos, BlockState state) {
        BlockEntity blockEntity = state.hasBlockEntity() ? level.getBlockEntity(pos) : null;
        Block.dropResources(state, level, pos, blockEntity);
    }

    @Override
    protected void entityInside(Level level, BlockPos pos, Entity entity, InsideBlockEffectApplier effectApplier) {
        effectApplier.apply(InsideBlockEffectType.EXTINGUISH);
    }

    @Override
    public int getSlopeFindDistance(LevelReader level) {
        return 4;
    }

    @Override
    public BlockState createLegacyBlock(FluidState fluidState) {
        return AetherialContent.PRISMATIC_WATER_BLOCK.defaultBlockState()
                .setValue(LiquidBlock.LEVEL, getLegacyLevel(fluidState));
    }

    @Override
    public boolean isSame(Fluid other) {
        return other == AetherialContent.PRISMATIC_WATER
                || other == AetherialContent.FLOWING_PRISMATIC_WATER;
    }

    @Override
    public int getDropOff(LevelReader level) {
        return 1;
    }

    @Override
    public int getTickDelay(LevelReader level) {
        return 5;
    }

    @Override
    public boolean canBeReplacedWith(FluidState state, BlockGetter level, BlockPos pos, Fluid other, Direction direction) {
        return direction == Direction.DOWN && !other.is(FluidTags.WATER);
    }

    @Override
    protected float getExplosionResistance() {
        return 100.0F;
    }

    @Override
    public Optional<SoundEvent> getPickupSound() {
        return Optional.of(SoundEvents.BUCKET_FILL);
    }

    @Override
    public @Nullable ParticleOptions getDripParticle() {
        return ParticleTypes.DRIPPING_WATER;
    }

    @Override
    public void animateTick(Level level, BlockPos pos, FluidState fluidState, RandomSource random) {
        if (!fluidState.isSource() && !fluidState.getValue(FALLING) && random.nextInt(96) == 0) {
            level.playLocalSound(
                    pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                    SoundEvents.WATER_AMBIENT, SoundSource.AMBIENT,
                    random.nextFloat() * 0.2F + 0.55F, random.nextFloat() * 0.4F + 0.85F, false);
        }

        boolean surface = level.getBlockState(pos.above()).isAir() || !fluidState.isSource();
        if (!surface) return;

        double px = pos.getX() + random.nextDouble();
        double pz = pos.getZ() + random.nextDouble();
        double py = pos.getY() + (fluidState.isSource() ? 0.92 : 0.45 + random.nextDouble() * 0.45);

        if (random.nextInt(4) == 0) {
            float hue = Mth.positiveModulo(
                    (float) (level.getGameTime() * 0.015 + (pos.getX() + pos.getY() + pos.getZ()) * 0.045 + random.nextFloat() * 0.18),
                    1.0F);
            int rgb = Mth.hsvToRgb(hue, 0.82F, 1.0F);
            level.addParticle(
                    new DustParticleOptions(rgb, 0.72F + random.nextFloat() * 0.45F),
                    px, py, pz,
                    (random.nextDouble() - 0.5) * 0.02,
                    0.025 + random.nextDouble() * 0.03,
                    (random.nextDouble() - 0.5) * 0.02);
        }
        if (random.nextInt(14) == 0) {
            level.addParticle(ParticleTypes.END_ROD, px, py + 0.08, pz, 0.0, 0.024, 0.0);
        } else if (random.nextInt(18) == 0) {
            level.addParticle(ParticleTypes.GLOW, px, py + 0.05, pz, 0.0, 0.015, 0.0);
        }
    }

    public static final class Flowing extends PrismaticWaterFluid {
        @Override
        protected void createFluidStateDefinition(StateDefinition.Builder<Fluid, FluidState> builder) {
            super.createFluidStateDefinition(builder);
            builder.add(LEVEL);
        }

        @Override
        public int getAmount(FluidState fluidState) {
            return fluidState.getValue(LEVEL);
        }

        @Override
        public boolean isSource(FluidState fluidState) {
            return false;
        }
    }

    public static final class Source extends PrismaticWaterFluid {
        @Override
        public int getAmount(FluidState fluidState) {
            return 8;
        }

        @Override
        public boolean isSource(FluidState fluidState) {
            return true;
        }
    }
}
