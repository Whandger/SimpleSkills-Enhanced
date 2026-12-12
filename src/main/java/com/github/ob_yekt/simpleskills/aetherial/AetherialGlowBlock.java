package com.github.ob_yekt.simpleskills.aetherial;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

/** Celestial quartz with a faint, upward drifting sparkle at night. */
public final class AetherialGlowBlock extends Block {
    public AetherialGlowBlock(BlockBehaviour.Properties properties) { super(properties); }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!AetherialVisibilityState.isRevealed()) return;
        long dayTime = Math.floorMod(level.getOverworldClockTime(), 24_000L);
        if (dayTime >= 13_000L && dayTime < 23_000L && random.nextInt(120) == 0) {
            level.addParticle(ParticleTypes.WAX_ON,
                    pos.getX() + random.nextDouble(), pos.getY() + random.nextDouble(), pos.getZ() + random.nextDouble(),
                    (random.nextDouble() - 0.5) * 0.006, 0.01 + random.nextDouble() * 0.014,
                    (random.nextDouble() - 0.5) * 0.006);
        }
    }
}
