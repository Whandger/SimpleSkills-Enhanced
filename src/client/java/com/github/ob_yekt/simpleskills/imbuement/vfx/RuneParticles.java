package com.github.ob_yekt.simpleskills.imbuement.vfx;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Small helpers for the few vanilla particles the non-Lightning runes add for density. */
final class RuneParticles {
    private RuneParticles() {}

    /** Vanilla sprites born within this distance of the eye fill the screen with big pixels; they are skipped. */
    private static final double EYE_CLEARANCE = 1.3;

    private static boolean nearEye(double x, double y, double z) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.gameRenderer == null) return false;
        Vec3 eye = mc.gameRenderer.mainCamera().position();
        double dx = x - eye.x, dy = y - eye.y, dz = z - eye.z;
        return dx * dx + dy * dy + dz * dz < EYE_CLEARANCE * EYE_CLEARANCE;
    }

    static void spawn(ClientLevel level, ParticleOptions particle, Vec3 at, double spread, RandomSource random,
                      double vx, double vy, double vz) {
        double x = at.x + (random.nextDouble() - 0.5) * 2 * spread;
        double y = at.y + (random.nextDouble() - 0.5) * 2 * spread;
        double z = at.z + (random.nextDouble() - 0.5) * 2 * spread;
        if (nearEye(x, y, z)) return;
        level.addParticle(particle, x, y, z,
                vx + (random.nextDouble() - 0.5) * 0.02, vy, vz + (random.nextDouble() - 0.5) * 0.02);
    }

    static void burst(ClientLevel level, ParticleOptions particle, Vec3 at, int count, double speed, RandomSource random) {
        if (nearEye(at.x, at.y, at.z)) return;
        for (int i = 0; i < count; i++) {
            Vec3 v = new Vec3(random.nextDouble() - 0.5, random.nextDouble() - 0.3, random.nextDouble() - 0.5)
                    .normalize().scale(speed * (0.4 + random.nextDouble() * 0.6));
            level.addParticle(particle, at.x, at.y, at.z, v.x, v.y, v.z);
        }
    }

    static void ring(ClientLevel level, ParticleOptions particle, Vec3 c, double radius, int count, RandomSource random) {
        for (int i = 0; i < count; i++) {
            double ang = random.nextDouble() * Math.PI * 2;
            level.addParticle(particle, c.x + Math.cos(ang) * radius, c.y, c.z + Math.sin(ang) * radius,
                    Math.cos(ang) * 0.05, 0.02, Math.sin(ang) * 0.05);
        }
    }

    /** Pieces of the block the blade struck, thrown up from the ground. */
    static void groundDebris(ClientLevel level, Vec3 at, int count, double speed, RandomSource random) {
        BlockPos pos = BlockPos.containing(at.x, at.y - 0.2, at.z);
        BlockState state = level.getBlockState(pos);
        if (state.isAir()) return;
        BlockParticleOption particle = new BlockParticleOption(ParticleTypes.BLOCK, state);
        for (int i = 0; i < count; i++) {
            double ang = random.nextDouble() * Math.PI * 2;
            double s = speed * (0.4 + random.nextDouble() * 0.6);
            level.addParticle(particle, at.x + Math.cos(ang) * 0.3, at.y + 0.1, at.z + Math.sin(ang) * 0.3,
                    Math.cos(ang) * s, 0.15 + random.nextDouble() * 0.3, Math.sin(ang) * s);
        }
    }
}
