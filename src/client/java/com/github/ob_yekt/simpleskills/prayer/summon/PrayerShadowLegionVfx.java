package com.github.ob_yekt.simpleskills.prayer.summon;

import com.github.ob_yekt.simpleskills.prayer.PrayerVfxGeometry;
import com.github.ob_yekt.simpleskills.prayer.PrayerVfxPrimitives;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4fc;

/**
 * SHADOW_LEGION (vanilla-like) — um círculo de invocação violeta se abre sob o conjurador; dez colunas de
 * sombra sobem em volta dele, uma após a outra, e de cada uma sai uma silhueta de alma: a legião chegando.
 */
public final class PrayerShadowLegionVfx {
    private static final int COUNT = 10;

    private PrayerShadowLegionVfx() {}

    public static void draw(Matrix4fc m, VertexConsumer out, float age, int duration) {
        double t = Math.max(0.0, Math.min(1.0, age / Math.max(1.0, duration)));
        float fade = (float) (PrayerVfxPrimitives.smooth(0.0, 0.1, t) * (1.0 - PrayerVfxPrimitives.smooth(0.72, 1.0, t)));
        if (fade <= 0.005f) return;

        Vec3 ground = new Vec3(0, 0.04, 0);
        double open = PrayerVfxPrimitives.smooth(0.0, 0.22, t);
        double rot = age * 0.03;
        double radius = 3.4 * open;
        PrayerVfxPrimitives.circleSigil(m, out, ground, radius, rot, fade, 0.58f, 0.36f, 1.0f);
        PrayerVfxPrimitives.ringPlane(m, out, ground.add(0, 0.02, 0), PrayerVfxPrimitives.UP, radius * 1.08,
                0.03, -rot, 0.36f, 0.95f, 0.85f, 0.55f * fade);
        PrayerVfxPrimitives.runeHalo(m, out, ground.add(0, 0.03, 0), radius * 0.3, rot * 1.5, fade * 0.8f,
                0.62f, 0.4f, 1.0f);

        for (int i = 0; i < COUNT; i++) {
            double start = 0.12 + i * 0.035;
            double rise = PrayerVfxPrimitives.smooth(start, start + 0.18, t);
            if (rise <= 0.01) continue;
            double angle = Math.PI * 2 * i / COUNT + 0.3;
            double r = 2.4 + (i % 2) * 0.9;
            Vec3 base = new Vec3(Math.cos(angle) * r, 0.05, Math.sin(angle) * r);
            // coluna de sombra: tubo afinando para cima, borda violeta e núcleo pálido
            double height = 2.6 * rise;
            float column = fade * (float) (1.0 - PrayerVfxPrimitives.smooth(start + 0.3, start + 0.5, t));
            PrayerVfxGeometry.taperedTube(m, out, base, base.add(0, height, 0), 0.34, 0.04,
                    0.30f, 0.12f, 0.62f, 0.45f * column);
            PrayerVfxGeometry.taperedTube(m, out, base, base.add(0, height * 0.85, 0), 0.12, 0.01,
                    0.85f, 0.75f, 1.0f, 0.7f * column);
            PrayerVfxPrimitives.ringPlane(m, out, base.add(0, 0.03, 0), PrayerVfxPrimitives.UP, 0.5 * rise, 0.02,
                    rot * 2 + i, 0.6f, 0.4f, 1.0f, 0.8f * column);
            // a alma da sombra surge do topo da coluna e desce para o chão
            double soul = PrayerVfxPrimitives.smooth(start + 0.1, start + 0.3, t);
            if (soul > 0.01) {
                double y = 0.9 + (1.0 - soul) * 1.4;
                PrayerVfxPrimitives.soulFigure(m, out, base.add(0, y, 0), 0.75, age * 0.05 + i,
                        fade * (float) Math.min(1.0, soul * 1.5));
            }
        }
    }
}
