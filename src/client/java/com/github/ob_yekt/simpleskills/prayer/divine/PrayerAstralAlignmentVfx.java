package com.github.ob_yekt.simpleskills.prayer.divine;

import com.github.ob_yekt.simpleskills.prayer.PrayerVfxGeometry;
import com.github.ob_yekt.simpleskills.prayer.PrayerVfxPrimitives;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4fc;

/**
 * Vanilla-like (Old Skills) VFX for ASTRAL_ALIGNMENT (Signature Divine spell unlocked from Celestial Seraphim):
 * 3 horizontal aligned golden astrolabe rings overhead + ground concentric circles & triangles ->
 * 6 spiraling vertical Pillars of Creation -> final central Solar Beam & expanding golden ground shockwave!
 */
public final class PrayerAstralAlignmentVfx {
    private PrayerAstralAlignmentVfx() {}

    public static void draw(Matrix4fc m, VertexConsumer out, float age, int duration) {
        float fade = PrayerVfxPrimitives.fade(age, duration, 5, 10);
        if (fade <= 0.01F) return;

        Vec3 ground = new Vec3(0.0D, 0.08D, 0.0D);
        Vec3 sky = new Vec3(0.0D, 13.5D, 0.0D);
        double align = PrayerVfxPrimitives.smooth(0.0D, 32.0D, age);

        // 3 aligned overhead astrolabe rings
        double[] skyRadii = {3.2D, 5.2D, 7.2D};
        for (int i = 0; i < 3; i++) {
            double dir = (i % 2 == 0) ? 1.0D : -1.0D;
            PrayerVfxPrimitives.ringPlane(m, out, sky.add(0, (i - 1) * (1.0 - align) * 1.4, 0),
                    PrayerVfxPrimitives.UP, skyRadii[i] * align, 0.055D, dir * age * 0.06D,
                    1.0F, 0.90F, 0.45F, 0.85F * fade);
        }

        // Ground concentric circles + rotating sacred triangle telegraph
        PrayerVfxPrimitives.ringPlane(m, out, ground, PrayerVfxPrimitives.UP, 9.5D * align, 0.05D, age * 0.03D,
                1.0F, 0.86F, 0.36F, 0.72F * fade);
        PrayerVfxPrimitives.ringPlane(m, out, ground, PrayerVfxPrimitives.UP, 5.5D * align, 0.04D, -age * 0.04D,
                1.0F, 0.95F, 0.65F, 0.65F * fade);
        double triRot = age * 0.03D;
        for (int k = 0; k < 3; k++) {
            double a0 = triRot + k * (Math.PI * 2.0D / 3.0D);
            double a1 = triRot + ((k + 1) % 3) * (Math.PI * 2.0D / 3.0D);
            Vec3 p0 = new Vec3(Math.cos(a0) * 9.5D * align, 0.10D, Math.sin(a0) * 9.5D * align);
            Vec3 p1 = new Vec3(Math.cos(a1) * 9.5D * align, 0.10D, Math.sin(a1) * 9.5D * align);
            PrayerVfxGeometry.taperedTube(m, out, p0, p1, 0.05D, 0.05D, 1.0F, 0.92F, 0.50F, 0.70F * fade);
        }

        // Spiral Pillars of Creation (ticks 34..92)
        double pillarEnv = PrayerVfxPrimitives.smooth(32.0D, 38.0D, age)
                * (1.0D - PrayerVfxPrimitives.smooth(88.0D, 96.0D, age));
        if (pillarEnv > 0.02D) {
            for (int i = 0; i < 6; i++) {
                double ang = age * 0.075D + i * (Math.PI / 3.0D);
                double rad = (i % 2 == 0) ? 7.2D : 4.6D;
                Vec3 top = new Vec3(Math.cos(ang) * rad, 13.5D, Math.sin(ang) * rad);
                Vec3 bot = new Vec3(Math.cos(ang) * (rad * 1.15D), 0.10D, Math.sin(ang) * (rad * 1.15D));
                PrayerVfxGeometry.taperedTube(m, out, top, bot, 0.24D, 0.45D,
                        1.0F, 0.84F, 0.30F, (float) (0.50D * pillarEnv * fade));
                PrayerVfxGeometry.taperedTube(m, out, top, bot, 0.08D, 0.16D,
                        1.0F, 1.0F, 0.94F, (float) (0.94D * pillarEnv * fade));
                PrayerVfxPrimitives.ringPlane(m, out, bot, PrayerVfxPrimitives.UP, 0.95D, 0.04D, age * 0.2D + i,
                        0.50F, 0.88F, 1.0F, (float) (0.78D * pillarEnv * fade));
            }
        }

        // Climax Solar Beam + Expanding Golden Ground Shockwave (ticks 92..112)
        if (age >= 90.0F) {
            double cp = Math.min(1.0D, (age - 90.0D) / 22.0D);
            float ca = (float) Math.pow(1.0D - cp, 1.4D) * fade;
            PrayerVfxGeometry.taperedTube(m, out, sky, ground, 0.85D, 1.75D, 1.0F, 0.82F, 0.26F, 0.58F * ca);
            PrayerVfxGeometry.taperedTube(m, out, sky, ground, 0.35D, 0.65D, 1.0F, 1.0F, 0.95F, 0.98F * ca);
            PrayerVfxPrimitives.ringPlane(m, out, ground.add(0, 0.25, 0), PrayerVfxPrimitives.UP,
                    1.0D + cp * 13.5D, 0.18D, age * 0.12D, 1.0F, 0.92F, 0.45F, 0.95F * ca);
        }
    }
}
