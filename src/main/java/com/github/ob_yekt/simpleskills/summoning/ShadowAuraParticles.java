package com.github.ob_yekt.simpleskills.summoning;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Client-side particle choreography of a Shadow Aura (purely visual, driven by the synced phase).
 * Runs from {@link ShadowAuraEntity#tick()} on the client only.
 */
public final class ShadowAuraParticles {
    private static final int PURPLE = 0xFF8A3CFF;
    private static final int DEEP = 0xFF2A0F45;
    private static final int BLUE = 0xFF59C8FF;

    private ShadowAuraParticles() {}

    static void tick(ShadowAuraEntity aura) {
        Level level = aura.level();
        RandomSource random = aura.getRandom();
        float age = aura.phaseAge(0.0F);
        double x = aura.getX();
        double y = aura.getY();
        double z = aura.getZ();

        switch (aura.phase()) {
            case ShadowAuraEntity.PHASE_RISING -> {
                for (int i = 0; i < 4; i++) {
                    double a = random.nextDouble() * Math.PI * 2.0;
                    double r = 0.3 + random.nextDouble() * 0.9;
                    level.addParticle(ShadowAuraEntity.dust(DEEP, 1.4F), x + Math.cos(a) * r, y + 0.05, z + Math.sin(a) * r,
                            0.0, 0.06 + random.nextDouble() * 0.05, 0.0);
                }
            }
            case ShadowAuraEntity.PHASE_FAILED -> {
                for (int i = 0; i < 6; i++) {
                    level.addParticle(ParticleTypes.SMOKE, x + gauss(random, 0.4), y + 0.4 + random.nextDouble() * 0.9,
                            z + gauss(random, 0.4), gauss(random, 0.05), 0.04, gauss(random, 0.05));
                }
                if (age < 3) {
                    for (int i = 0; i < 18; i++) {
                        level.addParticle(ShadowAuraEntity.dust(0xFFFF3B5C, 1.2F), x, y + 0.7, z,
                                gauss(random, 0.25), gauss(random, 0.15), gauss(random, 0.25));
                    }
                }
            }
            case ShadowAuraEntity.PHASE_SUCCESS -> tickSuccess(aura, level, random, age, x, y, z);
            case ShadowAuraEntity.PHASE_DISSIPATE -> {
                double spread = 0.4 + age / ShadowAuraEntity.DISSIPATE_TICKS * 1.6;
                for (int i = 0; i < 8; i++) {
                    level.addParticle(ParticleTypes.LARGE_SMOKE, x + gauss(random, spread), y + 0.3 + random.nextDouble() * 1.4,
                            z + gauss(random, spread), gauss(random, 0.04), 0.06, gauss(random, 0.04));
                }
                for (int i = 0; i < 4; i++) {
                    level.addParticle(ParticleTypes.SOUL, x + gauss(random, 0.5), y + 0.5 + random.nextDouble(), z + gauss(random, 0.5),
                            0.0, 0.08, 0.0);
                }
            }
            default -> ambient(level, random, aura.tickCount, x, y, z);
        }
    }

    private static void ambient(Level level, RandomSource random, int tick, double x, double y, double z) {
        // Orbiting motes around the floating silhouette.
        double t = tick * 0.12;
        for (int i = 0; i < 3; i++) {
            double a = t + i * (Math.PI * 2.0 / 3.0);
            level.addParticle(ShadowAuraEntity.dust(i == 2 ? BLUE : PURPLE, 0.9F),
                    x + Math.cos(a) * 0.85, y + 0.6 + Math.sin(t * 0.7 + i) * 0.35, z + Math.sin(a) * 0.85, 0, 0.01, 0);
        }
        if (random.nextInt(3) == 0) {
            level.addParticle(ParticleTypes.REVERSE_PORTAL, x + gauss(random, 0.45), y + 0.15, z + gauss(random, 0.45),
                    0.0, 0.05, 0.0);
        }
        if (random.nextInt(6) == 0) {
            level.addParticle(ParticleTypes.SMOKE, x + gauss(random, 0.35), y + 0.2 + random.nextDouble(), z + gauss(random, 0.35),
                    0.0, 0.02, 0.0);
        }
        if (random.nextInt(4) == 0) {
            // Cyan soul flames licking up from the rune circle's rim.
            double a = random.nextDouble() * Math.PI * 2.0;
            double r = 0.7 + random.nextDouble() * 0.35;
            level.addParticle(ParticleTypes.SOUL_FIRE_FLAME, x + Math.cos(a) * r, y + 0.05, z + Math.sin(a) * r,
                    0.0, 0.025, 0.0);
        }
        if (random.nextInt(3) == 0) {
            level.addParticle(ShadowAuraEntity.dust(0xFF07040C, 1.1F), x + gauss(random, 0.5), y + 0.3 + random.nextDouble() * 1.2,
                    z + gauss(random, 0.5), 0.0, 0.03, 0.0);
        }
    }

    /**
     * 0-15 glow, 15-35 energy converges, 35-55 shadow rises, 55-66 faces the player,
     * 66-78 becomes energy, 78-100 energy streams into the player.
     */
    private static void tickSuccess(ShadowAuraEntity aura, Level level, RandomSource random, float age,
                                    double x, double y, double z) {
        if (age < 15) {
            ambient(level, random, aura.tickCount, x, y, z);
            ambient(level, random, aura.tickCount + 7, x, y, z);
        } else if (age < 35) {
            // Ring of energy collapsing toward the centre.
            for (int i = 0; i < 10; i++) {
                double a = random.nextDouble() * Math.PI * 2.0;
                double r = 1.8 + random.nextDouble() * 0.6;
                double px = x + Math.cos(a) * r;
                double pz = z + Math.sin(a) * r;
                level.addParticle(ParticleTypes.REVERSE_PORTAL, px, y + 0.1, pz, (x - px) * 0.12, 0.05, (z - pz) * 0.12);
            }
            level.addParticle(ParticleTypes.ENCHANT, x, y + 1.5, z, gauss(random, 1.0), -0.6, gauss(random, 1.0));
        } else if (age < 66) {
            for (int i = 0; i < 5; i++) {
                level.addParticle(ShadowAuraEntity.dust(i % 2 == 0 ? PURPLE : DEEP, 1.6F), x + gauss(random, 0.5),
                        y + random.nextDouble() * 0.3, z + gauss(random, 0.5), 0.0, 0.12 + random.nextDouble() * 0.08, 0.0);
            }
            if (age < 37) {
                for (int i = 0; i < 30; i++) {
                    double a = i / 30.0 * Math.PI * 2.0;
                    level.addParticle(ShadowAuraEntity.dust(BLUE, 1.0F), x + Math.cos(a) * 0.6, y + 0.05, z + Math.sin(a) * 0.6,
                            Math.cos(a) * 0.25, 0.0, Math.sin(a) * 0.25);
                }
            }
        } else {
            Entity absorber = level.getEntity(aura.absorberId());
            Vec3 target = absorber != null ? absorber.position().add(0, absorber.getBbHeight() * 0.6, 0)
                    : new Vec3(x, y + 2.5, z);
            double progress = Mth.clamp((age - 66.0) / 34.0, 0.0, 1.0);
            Vec3 orb = new Vec3(x, y + 0.9, z).lerp(target, progress * progress);
            for (int i = 0; i < 8; i++) {
                level.addParticle(ShadowAuraEntity.dust(i % 3 == 0 ? BLUE : PURPLE, 1.3F),
                        orb.x + gauss(random, 0.15), orb.y + gauss(random, 0.15), orb.z + gauss(random, 0.15), 0, 0, 0);
            }
            level.addParticle(ParticleTypes.END_ROD, orb.x, orb.y, orb.z, gauss(random, 0.02), gauss(random, 0.02), gauss(random, 0.02));
            if (age > 96) {
                for (int i = 0; i < 12; i++) {
                    level.addParticle(ParticleTypes.REVERSE_PORTAL, target.x + gauss(random, 0.4), target.y + gauss(random, 0.5),
                            target.z + gauss(random, 0.4), 0, 0, 0);
                }
            }
        }
    }

    private static double gauss(RandomSource random, double scale) {
        return random.nextGaussian() * scale;
    }
}
