package com.github.ob_yekt.simpleskills.prayer.divine;

import com.github.ob_yekt.simpleskills.prayer.PrayerVfxGeometry;
import com.github.ob_yekt.simpleskills.prayer.PrayerVfxPrimitives;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4fc;

/**
 * Vanilla-like (Old Skills) VFX for HOLY_CONVERGENCE — also shared directly by AetherialHarpyAttackLayer.
 *
 * Phase 1 (0..24 ticks): 6 slender golden-white laser beams spin in a narrowing cone around the aim axis,
 * giving a clear visual telegraph that converges into the center.
 * Phase 2 (24..58 ticks): The 6 beams fuse into a concentrated, sleek radiant Holy laser with orbiting
 * light ribbons, sliding golden rings, and an impact starburst.
 * Phase 3 (58..68 ticks): Smooth radiant dissipation.
 */
public final class PrayerHolyConvergenceVfx {
    private static final int CONE_BEAMS = 6;
    public static final double CONVERGE_TICK = 24.0D;
    public static final double FIRE_END_TICK = 58.0D;

    private PrayerHolyConvergenceVfx() {}

    public static void draw(Matrix4fc m, VertexConsumer out, Vec3 destination, float age, int duration) {
        drawConeLaser(m, out, Vec3.ZERO, destination, age, duration, 1.0D, false);
    }

    /**
     * Reusable converging-cone Holy laser renderer.
     *
     * @param enhanced when true (e.g. Harpy under Enhanced VFX setting), adds richer orbiting ribbons & flares
     */
    public static void drawConeLaser(Matrix4fc m, VertexConsumer out, Vec3 origin, Vec3 destination,
                                     float age, int duration, double scale, boolean enhanced) {
        float fade = PrayerVfxPrimitives.fade(age, duration, 2, 7);
        if (fade <= 0.01F) return;

        Vec3 delta = destination.subtract(origin);
        double len = delta.length();
        if (len < 0.25D) {
            delta = new Vec3(0.0D, 0.0D, 14.0D * scale);
            len = delta.length();
        }
        Vec3 dir = delta.scale(1.0D / len);
        Vec3 upRef = Math.abs(dir.y) > 0.92D ? new Vec3(1.0D, 0.0D, 0.0D) : PrayerVfxPrimitives.UP;
        Vec3 right = dir.cross(upRef).normalize();
        Vec3 up = right.cross(dir).normalize();

        double converge = PrayerVfxPrimitives.smooth(0.0D, CONVERGE_TICK, age);
        double fire = PrayerVfxPrimitives.smooth(CONVERGE_TICK - 1.5D, CONVERGE_TICK + 2.5D, age)
                * (1.0D - PrayerVfxPrimitives.smooth(FIRE_END_TICK - 4.0D, duration, age));

        // Origin angelic halo ring & core glow
        double haloR = (0.34D + 0.22D * (1.0D - converge) + 0.14D * fire) * scale;
        PrayerVfxPrimitives.ringPlane(m, out, origin, dir, haloR, 0.022D * scale, age * 0.20D,
                1.0F, 0.90F, 0.46F, 0.85F * fade);
        if (enhanced) {
            PrayerVfxPrimitives.ringPlane(m, out, origin, dir, haloR * 1.45D, 0.015D * scale, -age * 0.14D,
                    1.0F, 0.96F, 0.72F, 0.55F * fade);
        }
        PrayerVfxPrimitives.starburst(m, out, origin, dir,
                (0.28D + 0.35D * converge + 0.25D * fire) * scale,
                (float) (0.75D + 0.25D * fire) * fade, 1.0F, 0.96F, 0.72F);

        // Phase 1: 6 spinning sub-lasers arranged in a shrinking cone
        double coneWeight = (1.0D - PrayerVfxPrimitives.smooth(CONVERGE_TICK, CONVERGE_TICK + 4.0D, age));
        if (coneWeight > 0.01D) {
            double openFactor = Math.pow(1.0D - converge, 1.45D);
            double startRadius = (0.32D * openFactor + 0.05D) * scale;
            double endRadius = Math.min(11.0D * scale, (0.35D + len * 0.14D) * openFactor + 0.06D * scale);
            double spinAngle = age * (0.16D + 0.22D * converge);
            float beamAlpha = (float) (PrayerVfxPrimitives.smooth(0.0D, 4.0D, age) * coneWeight * fade);

            // Faint center lock ring at target so fast players can read and dodge
            PrayerVfxPrimitives.ringPlane(m, out, destination, dir,
                    Math.max(0.18D * scale, endRadius), 0.018D * scale, -spinAngle,
                    1.0F, 0.88F, 0.42F, 0.65F * beamAlpha);

            double outerR = (0.045D + 0.020D * converge) * scale;
            double coreR = (0.020D + 0.010D * converge) * scale;

            for (int i = 0; i < CONE_BEAMS; i++) {
                double a = spinAngle + (i * (Math.PI * 2.0D / CONE_BEAMS));
                double c = Math.cos(a);
                double s = Math.sin(a);
                Vec3 radial = right.scale(c).add(up.scale(s));
                Vec3 bStart = origin.add(radial.scale(startRadius));
                Vec3 bEnd = destination.add(radial.scale(endRadius));

                // Outer golden aura
                PrayerVfxGeometry.taperedTube(m, out, bStart, bEnd,
                        outerR, outerR * 0.85D,
                        1.0F, 0.82F, 0.28F, 0.42F * beamAlpha);
                // Crisp white-gold inner beam
                PrayerVfxGeometry.taperedTube(m, out, bStart, bEnd,
                        coreR, coreR * 0.75D,
                        1.0F, 0.99F, 0.88F, 0.95F * beamAlpha);
            }
        }

        // Convergence snap flash right when all 6 beams meet at center
        double snapAge = age - CONVERGE_TICK;
        if (snapAge >= -1.0D && snapAge <= 8.0D) {
            double snapP = Math.max(0.0D, (snapAge + 1.0D) / 9.0D);
            float snapA = (float) Math.pow(1.0D - snapP, 1.5D) * fade;
            PrayerVfxPrimitives.starburst(m, out, origin, dir, (0.5D + snapP * 1.4D) * scale,
                    snapA, 1.0F, 0.97F, 0.78F);
            PrayerVfxPrimitives.ringPlane(m, out, destination, dir, (0.25D + snapP * 1.9D) * scale,
                    0.032D * scale, age * 0.25D, 1.0F, 0.92F, 0.55F, 0.9F * snapA);
        }

        // Phase 2: Concentrated central Holy Laser (sleeker than Colossus, radiant gold & white)
        if (fire > 0.01D) {
            double pulse = 1.0D + 0.14D * Math.sin(age * 2.2D);
            double outerR = 0.24D * fire * pulse * scale;
            double midR = 0.14D * fire * pulse * scale;
            double coreR = 0.062D * fire * scale;

            // Warm golden outer aura
            PrayerVfxGeometry.taperedTube(m, out, origin, destination,
                    outerR * 0.85D, outerR * 1.08D,
                    1.0F, 0.78F, 0.22F, (float) (0.36D * fire * fade));
            // Luminous gold mid beam
            PrayerVfxGeometry.taperedTube(m, out, origin, destination,
                    midR, midR,
                    1.0F, 0.93F, 0.55F, (float) (0.76D * fire * fade));
            // Pure radiant white core
            PrayerVfxGeometry.taperedTube(m, out, origin, destination,
                    coreR, coreR,
                    1.0F, 1.0F, 0.96F, (float) (0.98D * fire * fade));

            // Sliding angelic rings traveling down the central 80-block beam
            int ringCount = Math.min(18, Math.max(4, (int) (len / (4.5D * scale))));
            for (int r = 0; r < ringCount; r++) {
                double frac = ((r / (double) ringCount) + (age * 0.045D)) % 1.0D;
                Vec3 ringCenter = origin.add(dir.scale(frac * len));
                double ringR = (0.20D + 0.22D * Math.sin(frac * Math.PI)) * fire * scale;
                PrayerVfxPrimitives.ringPlane(m, out, ringCenter, dir,
                        ringR, 0.022D * scale, age * 0.22D + r,
                        1.0F, 0.94F, 0.62F, (float) (0.58D * fire * fade));
            }

            // Helical golden light filaments coiling tightly around the central beam (extra rich in Enhanced)
            int strands = enhanced ? 3 : 2;
            int segs = enhanced ? 28 : 18;
            double coilR = (enhanced ? 0.28D : 0.22D) * fire * scale;
            for (int s = 0; s < strands; s++) {
                double basePhase = s * (Math.PI * 2.0D / strands) - age * 0.35D;
                Vec3 prev = null;
                for (int k = 0; k <= segs; k++) {
                    double u = k / (double) segs;
                    double ang = basePhase + u * Math.PI * 10.0D;
                    double env = Math.sin(u * Math.PI);
                    Vec3 pt = origin.add(dir.scale(u * len))
                            .add(right.scale(Math.cos(ang) * coilR * env))
                            .add(up.scale(Math.sin(ang) * coilR * env));
                    if (prev != null) {
                        PrayerVfxGeometry.taperedTube(m, out, prev, pt,
                                0.018D * scale, 0.018D * scale,
                                1.0F, 0.96F, 0.70F, (float) (0.65D * fire * fade));
                    }
                    prev = pt;
                }
            }

            // Impact starburst & golden corona at destination
            PrayerVfxPrimitives.starburst(m, out, destination, dir,
                    (0.55D + 0.20D * Math.sin(age * 2.8D)) * fire * scale,
                    (float) (0.90D * fire * fade), 1.0F, 0.96F, 0.72F);
            PrayerVfxPrimitives.ringPlane(m, out, destination, dir,
                    (0.45D + 0.14D * Math.sin(age * 1.9D)) * fire * scale,
                    0.022D * scale, -age * 0.24D,
                    1.0F, 0.86F, 0.36F, (float) (0.72D * fire * fade));
        }
    }
}
