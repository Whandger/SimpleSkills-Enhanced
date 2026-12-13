package com.github.ob_yekt.simpleskills.prayer.divine;

import com.github.ob_yekt.simpleskills.prayer.PrayerVfxPrimitives;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4fc;

/**
 * Vanilla-like (Old Skills) VFX for SPEARS_OF_LIGHT:
 * Draws a radiant angelic aureole ring and pulsing golden summoning glyphs around the caster
 * while the real LightSpearEntity projectiles materialize every 0.1s and fire every 0.2s.
 */
public final class PrayerSpearsOfLightVfx {
    private PrayerSpearsOfLightVfx() {}

    public static void draw(Matrix4fc m, VertexConsumer out, float age, int duration) {
        float fade = PrayerVfxPrimitives.fade(age, duration, 4, 8);
        if (fade <= 0.01F) return;

        Vec3 ground = new Vec3(0.0D, 0.06D, 0.0D);
        Vec3 haloCenter = new Vec3(0.0D, 2.05D, 0.0D);

        // Ground consecration ring beneath the caster
        PrayerVfxPrimitives.ringPlane(m, out, ground, PrayerVfxPrimitives.UP,
                1.45D, 0.024D, age * 0.07D,
                1.0F, 0.86F, 0.36F, 0.65F * fade);
        PrayerVfxPrimitives.ringPlane(m, out, ground, PrayerVfxPrimitives.UP,
                1.05D, 0.016D, -age * 0.10D,
                1.0F, 0.96F, 0.72F, 0.55F * fade);

        // Elevated golden summoning halo
        double pulse = 1.0D + 0.08D * Math.sin(age * 0.85D);
        PrayerVfxPrimitives.ringPlane(m, out, haloCenter, PrayerVfxPrimitives.UP,
                1.35D * pulse, 0.022D, age * 0.11D,
                1.0F, 0.92F, 0.52F, 0.78F * fade);

        // 8 golden star nodes pulsing in sync with the 0.1s spear summoning cadence
        for (int i = 0; i < 8; i++) {
            double ang = age * 0.08D + i * (Math.PI * 0.25D);
            double r = 1.35D * pulse;
            Vec3 node = new Vec3(Math.cos(ang) * r, 2.05D + Math.sin(age * 0.22D + i) * 0.18D, Math.sin(ang) * r);
            float nodePulse = (float) (0.55D + 0.45D * Math.sin(age * 1.4D + i * 0.9D)) * fade;
            PrayerVfxPrimitives.starburst(m, out, node, PrayerVfxPrimitives.UP,
                    0.22D, nodePulse, 1.0F, 0.96F, 0.72F);
        }
    }
}
