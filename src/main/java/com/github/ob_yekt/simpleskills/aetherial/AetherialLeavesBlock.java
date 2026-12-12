package com.github.ob_yekt.simpleskills.aetherial;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.sounds.AmbientLeavesBlockSoundPlayer;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

/** Gold leaves that shed a few upward motes after dusk. */
public final class AetherialLeavesBlock extends LeavesBlock {
    public AetherialLeavesBlock(BlockBehaviour.Properties properties) {
        super(AmbientLeavesBlockSoundPlayer.noAmbientSound(), properties);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!AetherialVisibilityState.isRevealed()) return;
        super.animateTick(state, level, pos, random);
        long dayTime = Math.floorMod(level.getOverworldClockTime(), 24_000L);
        if (dayTime >= 13_000L && dayTime < 23_000L && random.nextInt(80) == 0) {
            level.addParticle(ParticleTypes.WAX_ON,
                    pos.getX() + random.nextDouble(), pos.getY() + random.nextDouble(), pos.getZ() + random.nextDouble(),
                    (random.nextDouble() - 0.5) * 0.008, 0.012 + random.nextDouble() * 0.018,
                    (random.nextDouble() - 0.5) * 0.008);
        }
    }
}
