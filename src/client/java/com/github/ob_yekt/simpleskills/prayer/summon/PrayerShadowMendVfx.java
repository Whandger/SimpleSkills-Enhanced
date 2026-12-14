package com.github.ob_yekt.simpleskills.prayer.summon;

import com.github.ob_yekt.simpleskills.prayer.PrayerVfxGeometry;
import com.github.ob_yekt.simpleskills.prayer.PrayerVfxPrimitives;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4fc;

/**
 * SHADOW_MEND (vanilla-like) — um fio de alma verde-água sai da mão do conjurador e alcança a sombra;
 * em volta dela sobe uma espiral de luz com um anel no chão, e pequenas cruzes de cura sobem do corpo.
 */
public final class PrayerShadowMendVfx {
    private PrayerShadowMendVfx() {}

    public static void draw(Matrix4fc m, VertexConsumer out, Vec3 hand, Vec3 target, float age, int duration) {
        double t = Math.max(0.0, Math.min(1.0, age / Math.max(1.0, duration)));
        float fade = (float) (PrayerVfxPrimitives.smooth(0.0, 0.08, t) * (1.0 - PrayerVfxPrimitives.smooth(0.7, 1.0, t)));
        if (fade <= 0.005f) return;
        Vec3 body = target.add(0, 0.8, 0);

        // 1. fio da mão até a sombra (chega em ~25% da animação), ondulando
        double reach = PrayerVfxPrimitives.smooth(0.0, 0.25, t);
        Vec3 path = body.subtract(hand);
        Vec3[] frame = PrayerVfxPrimitives.basis(PrayerVfxPrimitives.safeNormalize(path, PrayerVfxPrimitives.UP));
        float stream = fade * (float) (1.0 - PrayerVfxPrimitives.smooth(0.45, 0.7, t));
        int segments = 18;
        for (int strand = 0; strand < 2; strand++) {
            Vec3 previous = hand;
            for (int i = 1; i <= segments; i++) {
                double u = reach * i / segments;
                double wave = Math.sin(u * Math.PI * 4 - age * 0.5 + strand * Math.PI) * 0.18 * Math.sin(Math.PI * u);
                Vec3 next = hand.add(path.scale(u)).add(frame[0].scale(wave)).add(frame[1].scale(wave * 0.5));
                PrayerVfxGeometry.tube(m, out, previous, next, 0.05, 0.25f, 0.95f, 0.75f, 0.35f * stream);
                PrayerVfxGeometry.tube(m, out, previous, next, 0.018, 0.8f, 1.0f, 0.95f, 0.85f * stream);
                previous = next;
            }
        }

        // 2. na sombra: anel no chão, espiral subindo e cruzes de cura
        double arrive = PrayerVfxPrimitives.smooth(0.2, 0.35, t);
        if (arrive <= 0.01) return;
        float heal = fade * (float) arrive;
        Vec3 feet = target.add(0, 0.04, 0);
        double rot = age * 0.08;
        PrayerVfxPrimitives.ringPlane(m, out, feet, PrayerVfxPrimitives.UP, 0.9 * arrive, 0.025, rot,
                0.3f, 1.0f, 0.78f, 0.9f * heal);
        PrayerVfxPrimitives.ringPlane(m, out, feet.add(0, 0.02, 0), PrayerVfxPrimitives.UP, 0.62 * arrive, 0.015, -rot,
                0.62f, 0.42f, 1.0f, 0.7f * heal);
        for (int coil = 0; coil < 2; coil++) {
            Vec3 previous = null;
            for (int i = 0; i <= 24; i++) {
                double u = i / 24.0;
                double climb = PrayerVfxPrimitives.smooth(0.25, 0.6, t);
                if (u > climb) break;
                double angle = u * Math.PI * 5 + rot + coil * Math.PI;
                double radius = 0.7 * (1.0 - u * 0.4);
                Vec3 point = feet.add(Math.cos(angle) * radius, u * 2.0, Math.sin(angle) * radius);
                if (previous != null) {
                    PrayerVfxGeometry.tube(m, out, previous, point, 0.035, 0.35f, 1.0f, 0.8f, 0.75f * heal);
                }
                previous = point;
            }
        }
        for (int i = 0; i < 5; i++) {
            double start = 0.3 + i * 0.07;
            double up = PrayerVfxPrimitives.smooth(start, start + 0.3, t);
            if (up <= 0.01 || up >= 0.99) continue;
            double angle = i * 2.4;
            Vec3 c = body.add(Math.cos(angle) * 0.4, up * 1.3, Math.sin(angle) * 0.4);
            float a = heal * (float) Math.sin(Math.PI * up);
            double s = 0.13;
            PrayerVfxGeometry.tube(m, out, c.add(0, -s, 0), c.add(0, s, 0), 0.03, 0.55f, 1.0f, 0.85f, a);
            PrayerVfxGeometry.tube(m, out, c.add(-s, 0, 0), c.add(s, 0, 0), 0.03, 0.55f, 1.0f, 0.85f, a);
        }
    }
}
