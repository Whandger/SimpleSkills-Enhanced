package com.github.ob_yekt.simpleskills.prayer.fx.school;

import static com.github.ob_yekt.simpleskills.prayer.fx.FxMath.*;

import com.github.ob_yekt.simpleskills.prayer.fx.FxCanvas;
import com.github.ob_yekt.simpleskills.prayer.fx.FxEmit;
import com.github.ob_yekt.simpleskills.prayer.fx.FxFrame;
import com.github.ob_yekt.simpleskills.prayer.fx.FxKit;
import net.minecraft.core.particles.ParticleTypes;

/**
 * New Skill — Invocador. As sombras são matéria escura (camada MATTER) com contorno violeta frio; a magia
 * que as alimenta é um verde-água espectral. Movimento: coisas sobem do chão, como se saíssem de baixo dele.
 */
public final class SummonFx {
    static final int VOID = 0x05030A, SHADOW = 0x1A1030, SMOKE = 0x2A2340;
    static final int VIOLET = 0x8E6BFF, LILAC = 0xC9B6FF, PALE = 0xEFE8FF;
    static final int SPIRIT = 0x5FF2D0, SPIRIT_WHITE = 0xDFFFF6;

    private SummonFx() { }

    public static void draw(FxFrame f, FxCanvas g, FxCanvas k) {
        switch (f.ability) {
            case SHADOW_LEGION -> legion(f, g, k);
            case SHADOW_MEND -> mend(f, g, k);
            default -> { }
        }
    }

    // SHADOW_LEGION — um selo violeta se abre sob o conjurador; dez poças de sombra se abrem em volta dele,
    //     uma após a outra, e de cada uma sobe uma coluna de fumaça negra com um núcleo frio: a legião sai do chão.
    private static void legion(FxFrame f, FxCanvas g, FxCanvas k) {
        double a = f.age, gy = f.originGround + 0.03;
        float life = (float) envelope(a, 0, 5, f.duration - 12, f.duration);
        double open = outCubic(ramp(0, 10, a));
        FxKit.sigil(g, 0, gy, 0, 3.6, open, a * 0.035, VIOLET, LILAC, 0.85f * life, f.seed);
        g.groundGlow(0, gy - 0.01, 0, 3.8 * open, SHADOW, 0.55f * life, 0.3, f.seed);
        k.disc(0, gy, 0, 0, 1, 0, 3.2 * open, VOID, SHADOW, 0.55f * life, 0f, 0.2, f.seed + 2);
        for (int i = 0; i < 10; i++) {
            double start = 5 + i * 1.6;
            double s = a - start;
            if (s < 0) continue;
            double ang = TAU * i / 10 + 0.3;
            double r = 2.4 + (i % 2) * 0.9;
            double x = Math.cos(ang) * r, z = Math.sin(ang) * r;
            double pool = outBack(ramp(0, 6, s));
            float fade = life * (float) (1 - ramp(18, 30, s));
            k.disc(x, gy + 0.01, z, 0, 1, 0, 0.55 * pool, VOID, SHADOW, 0.9f * fade, 0f, 0.35, f.seed + i);
            g.groundRing(x, gy + 0.03, z, 0.6 * pool, 0.05, VIOLET, 0.8f * fade, 0.4, f.seed + i, a * 0.08);
            // coluna: sobe rápido, depois se desfaz em fumaça
            double rise = outCubic(ramp(1, 9, s));
            double top = gy + 2.6 * rise;
            k.beam(x, gy, z, x, top, z, 0.42, 0.06, SHADOW, 0.85f * fade, 0f);
            g.energyBeam(x, gy, z, x, top * 0.9, z, 0.05, SPIRIT_WHITE, VIOLET, 0.55f * fade, 0f);
            FxKit.smoke(k, x, gy + 0.2, z, f.seed + 40 + i, f.count(5, 2), s - 2, 26, 0.4, 1.8, 0.25, 0.7,
                    VOID, SMOKE, 0.55f * life);
            // olhos da sombra que acabou de chegar
            double eyes = smooth(8, 12, s) * (1 - ramp(22, 30, s));
            if (eyes > 0.01) {
                double ex = -Math.sin(ang) * 0.09, ez = Math.cos(ang) * 0.09;
                g.glow(x + ex, gy + 1.55, z + ez, 0.07, PALE, VIOLET, (float) (0.9 * eyes * life));
                g.glow(x - ex, gy + 1.55, z - ez, 0.07, PALE, VIOLET, (float) (0.9 * eyes * life));
            }
        }
        g.glow(0, 1.1, 0, 1.0 + 0.4 * outCubic(ramp(0, 8, a)), LILAC, VIOLET, (float) (0.45 * (1 - ramp(0, 10, a))));
    }

    // SHADOW_MEND — um fio de energia espectral sai da mão e alcança a sombra; a cura sobe pelo corpo dela
    //     em espiral, com um anel no chão e faíscas frias, e a escuridão em volta da sombra se recompõe.
    private static void mend(FxFrame f, FxCanvas g, FxCanvas k) {
        double a = f.age;
        float life = (float) envelope(a, 0, 3, f.duration - 10, f.duration);
        double tx = f.dx, ty = f.dy, tz = f.dz, gy = f.destGround + 0.03;
        double len = f.reach();
        double reach = outCubic(ramp(0, 6, a));
        float stream = life * (float) (1 - ramp(18, 28, a));
        if (len > 0.1) {
            double cx = tx * 0.5, cy = ty * 0.5 + 0.6 + len * 0.08, cz = tz * 0.5;
            for (int r = 0; r < 2; r++) {
                g.begin();
                int pts = 18;
                for (int i = 0; i < pts; i++) {
                    double u = reach * i / (pts - 1.0);
                    double wob = Math.sin(u * 12 - a * 0.5 + r * Math.PI) * 0.08 * Math.sin(Math.PI * u);
                    double x = FxKit.bez(0, cx, tx, u), y = FxKit.bez(0, cy, ty + 0.9, u) + wob, z = FxKit.bez(0, cz, tz, u);
                    g.point(x, y, z, 0.07, r == 0 ? SPIRIT : LILAC, (float) (stream * (0.4 + 0.6 * u)));
                }
                g.ribbon();
            }
            g.glow(0, 0, 0, 0.35, SPIRIT_WHITE, SPIRIT, 0.7f * stream);
        }
        double arrive = smooth(5, 8, a);
        if (arrive <= 0) return;
        float heal = life * (float) arrive;
        g.groundGlow(tx, gy, tz, 1.1, SPIRIT, 0.4f * heal, 0.25, f.seed);
        g.groundRing(tx, gy + 0.02, tz, 0.95 * outBack(ramp(5, 12, a)), 0.05, SPIRIT, 0.75f * heal, 0.35, f.seed, a * 0.06);
        g.groundRing(tx, gy + 0.03, tz, 0.62, 0.03, VIOLET, 0.6f * heal, 0.4, f.seed + 1, -a * 0.08);
        for (int p = 0; p < 3; p++) {
            double grow = smooth(6 + p * 2, 20 + p * 2, a);
            if (grow <= 0) continue;
            double base = p * TAU / 3 + a * 0.05;
            g.begin();
            for (int s = 0; s < 12; s++) {
                double u = s / 11.0 * grow;
                double ang = base + u * 3.2;
                double r = 0.6 - 0.28 * u;
                g.point(tx + Math.cos(ang) * r, gy + u * 2.0, tz + Math.sin(ang) * r,
                        0.09 * Math.sin(Math.PI * Math.min(1, u / Math.max(grow, 0.01))) + 0.01,
                        mixColor(SPIRIT, SPIRIT_WHITE, u), (float) (0.75 * heal * (0.4 + 0.6 * u)));
            }
            g.ribbon();
        }
        FxKit.loopSparks(g, tx, gy + 0.3, tz, f.seed + 5, f.count(8, 3), a, 10, 0.06, 0, 1, 0, 0.5, -0.004, 0.08,
                0.02, 1.2, SPIRIT_WHITE, SPIRIT, 0.8f * heal);
        double pulse = flash(a - 8, 1.2, 5);
        g.glow(tx, ty + 0.9, tz, 0.8 + 0.5 * outCubic(ramp(8, 18, a)), SPIRIT_WHITE, SPIRIT, (float) (0.5 * pulse));
    }

    public static void tick(FxEmit e, int t) {
        switch (e.ability) {
            case SHADOW_LEGION -> {
                if (t == 0) e.ring(ParticleTypes.REVERSE_PORTAL, 0, 0.2, 0, 3.0, 24, 0.02, 0.08);
                for (int i = 0; i < 10; i++) {
                    if (t == 5 + Math.round(i * 1.6f) + 1) {
                        double ang = Math.PI * 2 * i / 10 + 0.3, r = 2.4 + (i % 2) * 0.9;
                        double x = Math.cos(ang) * r, z = Math.sin(ang) * r;
                        e.burst(ParticleTypes.SQUID_INK, x, 0.4, z, 6, 0.3, 0.06);
                        e.burst(ParticleTypes.REVERSE_PORTAL, x, 0.8, z, 8, 0.3, 0.1);
                    }
                }
            }
            case SHADOW_MEND -> {
                if (t >= 6 && t < e.duration - 12 && t % 3 == 0)
                    e.burst(FxEmit.dust(0x5FF2D0, 0.9f), e.dx, e.dy + 0.8, e.dz, 3, 0.4, 0.03);
                if (t == 8) e.burst(ParticleTypes.HAPPY_VILLAGER, e.dx, e.dy + 1.0, e.dz, 6, 0.4, 0.05);
            }
            default -> { }
        }
    }
}
