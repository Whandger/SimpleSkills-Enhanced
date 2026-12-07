package com.github.ob_yekt.simpleskills.prayer.fx.school;

import static com.github.ob_yekt.simpleskills.prayer.fx.FxMath.*;

import com.github.ob_yekt.simpleskills.prayer.fx.FxCanvas;
import com.github.ob_yekt.simpleskills.prayer.fx.FxEmit;
import com.github.ob_yekt.simpleskills.prayer.fx.FxFrame;
import com.github.ob_yekt.simpleskills.prayer.fx.FxKit;
import net.minecraft.core.particles.ParticleTypes;

/**
 * New Skill — Profano. Sombra é matéria que engole a luz (camada MATTER, preta e opaca), recortada
 * por bordas de energia violeta/magenta; almas são luz fria e pálida; sangue é carmesim espesso.
 * Movimento: coisas são puxadas para dentro antes de explodirem para fora.
 */
public final class UnholyFx {
    static final int VOID = 0x07030B, SHADOW = 0x1E0E2A, SMOKE = 0x2C2236;
    static final int VIOLET = 0x9B4DFF, MAGENTA = 0xE0379B, PALE = 0xEBDDFF;
    static final int SOUL = 0x9FF3FF, SOUL_WHITE = 0xE8FDFF;
    static final int BLOOD = 0xC0182E, BLOOD_DARK = 0x4A0610, BLOOD_HOT = 0xFF5A5A;
    static final int TOXIC = 0x8CFF4A, TOXIC_DARK = 0x13200B;

    private UnholyFx() { }

    public static void draw(FxFrame f, FxCanvas g, FxCanvas k) {
        switch (f.ability) {
            case SHADOW_BOLT -> shadowBolt(f, g, k);
            case LIFE_DRAIN -> lifeDrain(f, g, k);
            case CURSE_OF_WEAKNESS -> curse(f, g, k);
            case CORRUPTION -> corruption(f, g, k);
            case SHADOWSTEP -> shadowstep(f, g, k);
            case SOUL_HARVEST -> soulHarvest(f, g);
            case DARK_PACT -> darkPact(f, g, k);
            case SOUL_EXPLOSION -> soulExplosion(f, g, k);
            case UNHOLY_GROUND -> unholyGround(f, g, k);
            case APOCALYPSE -> apocalypse(f, g, k);
            default -> { }
        }
    }

    /** Anel de frente para a câmera (horizonte de eventos, halos de alma). */
    private static void facingRing(FxFrame f, FxCanvas g, double x, double y, double z, double r, double w, int c,
                                   float a, long seed, double phase) {
        g.ring(x, y, z, f.camX - x, f.camY - y, f.camZ - z, r, w, c, a, 0.4, seed, phase);
    }

    /** Alma: cabeça luminosa fria e cauda que segue o caminho percorrido (pos(age - lag)). */
    private interface Path { double x(double a); double y(double a); double z(double a); }

    private static void soul(FxCanvas g, Path p, double a, double size, float alpha) {
        if (alpha <= 0.01f) return;
        g.begin();
        for (int s = 7; s >= 0; s--) {
            double back = a - s * 0.9;
            double u = 1 - s / 7.0;
            g.point(p.x(back), p.y(back), p.z(back), size * 0.7 * u + 0.01, mixColor(VIOLET, SOUL, u),
                    (float) (alpha * u * 0.8));
        }
        g.ribbon();
        g.glow(p.x(a), p.y(a), p.z(a), size * 1.8, SOUL_WHITE, SOUL, alpha * 0.9f);
    }

    // 11. SHADOW_BOLT — uma esfera de escuridão com horizonte violeta e disco de acreção acelera até o
    //     alvo deixando fumaça negra; no golpe ela implode e explode em estilhaços de sombra.
    private static void shadowBolt(FxFrame f, FxCanvas g, FxCanvas k) {
        double a = f.age, h = f.hit(0), s = a - h;
        if (s < 0) {
            double u = inCubic(ramp(3, h, a)) * 0.92 + ramp(3, h, a) * 0.08;
            double x = f.dx * u, y = f.dy * u + Math.sin(Math.PI * u) * 0.4, z = f.dz * u;
            double size = 0.32 * outBack(ramp(0, 5, a)) * (1 + 0.06 * noise(f.seed, a * 0.8));
            k.glow(x, y, z, size * 1.25, VOID, VOID, 0.97f);
            k.glow(x, y, z, size * 2.2, SHADOW, SMOKE, 0.45f);
            facingRing(f, g, x, y, z, size * 1.05, size * 0.18, VIOLET, 0.9f, f.seed, a * 0.2);
            facingRing(f, g, x, y, z, size * 1.0, size * 0.05, PALE, 0.8f, f.seed + 1, -a * 0.3);
            for (int d = 0; d < 2; d++) {
                double tilt = d == 0 ? 0.35 : -0.5;
                g.arc(x, y, z, tilt, 1, 0.2 * (d == 0 ? 1 : -1), size * (1.55 + 0.25 * d), size * 0.12,
                        a * (0.35 + 0.15 * d), 4.2, MAGENTA, 0.75f, 0.5, f.seed + 3 + d, a * 0.1);
            }
            FxKit.trail(g, 0, 0, 0, x, y, z, 2.4, size * 0.9, VIOLET, MAGENTA, 0.55f, f.seed, a, 0.25);
            for (int i = 1; i <= f.count(9, 4); i++) {
                double pa = a - i * 1.6;
                if (pa < 3) break;
                double pu = inCubic(ramp(3, h, pa)) * 0.92 + ramp(3, h, pa) * 0.08;
                double age = i / 9.0;
                k.glow(f.dx * pu + signed(f.seed, i, 1) * 0.12, f.dy * pu + Math.sin(Math.PI * pu) * 0.4 + age * 0.4,
                        f.dz * pu + signed(f.seed, i, 2) * 0.12, size * (0.9 + age * 1.3), SHADOW, SMOKE,
                        (float) (0.5 * (1 - age)));
            }
            g.glow(0, 0, 0, 0.5, VIOLET, MAGENTA, (float) (0.5 * (1 - ramp(0, 6, a))));
            return;
        }
        double tx = f.dx, ty = f.dy, tz = f.dz;
        double implode = 1 - ramp(0, 2, s);
        k.glow(tx, ty, tz, 0.42 * implode + 0.02, VOID, VOID, (float) implode);
        double blast = ramp(2, 12, s);
        float out = (float) Math.pow(1 - blast, 1.3);
        if (s >= 2) {
            double bs = s - 2;
            FxKit.impactFlash(g, tx, ty, tz, bs, 1.0, PALE, VIOLET, f.seed);
            k.glow(tx, ty, tz, 0.6 + 2.4 * outQuart(blast), VOID, SHADOW, 0.85f * out);
            facingRing(f, g, tx, ty, tz, 0.4 + 3.0 * outQuart(blast), 0.3 * out + 0.03, VIOLET, out, f.seed, 0);
            k.sparks(tx, ty, tz, f.seed + 9, f.count(22, 8), bs, 14, 0.5, 0, 0, 0, 1, 0.02, 0.12, 0.08, 1.6,
                    VOID, SHADOW, 0.95f);
            g.sparks(tx, ty, tz, f.seed + 10, f.count(14, 6), bs, 12, 0.45, 0, 0, 0, 1, 0.01, 0.1, 0.03, 1.4,
                    PALE, MAGENTA, 0.9f);
            FxKit.shockwave(g, tx, f.destGround, tz, bs, 2.6, 12, 0.3, MAGENTA, 0.7f, f.seed);
            FxKit.smoke(k, tx, ty - 0.3, tz, f.seed + 11, f.count(10, 4), bs, 34, 1.6, 1.5, 0.35, 1.2, SHADOW, SMOKE, 0.6f);
        } else {
            facingRing(f, g, tx, ty, tz, 0.4 * implode + 0.05, 0.08, PALE, (float) implode, f.seed, s);
        }
    }

    // 12. LIFE_DRAIN — três fitas carmesins trançadas puxam a vida do alvo até a mão do conjurador;
    //     gotas de sangue correm pelo fluxo e a vítima solta fiapos escuros.
    private static void lifeDrain(FxFrame f, FxCanvas g, FxCanvas k) {
        double a = f.age;
        float life = (float) envelope(a, 0, 4, f.duration - 10, f.duration);
        double tx = f.dx, ty = f.dy, tz = f.dz;
        double len = f.reach();
        if (len < 0.1) return;
        double nx = -tx / len, ny = -ty / len, nz = -tz / len; // do alvo para a mão
        double[] uv = FxKit.perp(nx, ny, nz);
        double ux = uv[0], uy = uv[1], uz = uv[2], vx = uv[3], vy = uv[4], vz = uv[5];
        int pts = Math.min(40, 10 + (int) (len * 3));
        // o fio sai da mão e alcança o alvo em 4 ticks; só então o alvo começa a sangrar energia
        double reach = outCubic(ramp(0, 4, a));
        double u0 = 1 - reach;
        float arrived = (float) smooth(3, 5, a);
        for (int r = 0; r < 3; r++) {
            g.begin();
            for (int i = 0; i < pts; i++) {
                double u = u0 + reach * i / (double) (pts - 1);
                double ang = r * TAU / 3 + u * 7 - a * 0.45;
                double rad = 0.22 * Math.sin(Math.PI * u) + 0.03;
                double x = tx + nx * len * u + (ux * Math.cos(ang) + vx * Math.sin(ang)) * rad;
                double y = ty + ny * len * u + (uy * Math.cos(ang) + vy * Math.sin(ang)) * rad;
                double z = tz + nz * len * u + (uz * Math.cos(ang) + vz * Math.sin(ang)) * rad;
                float pa = life * (float) (0.55 + 0.45 * Math.sin(u * 12 - a * 0.6));
                g.point(x, y, z, 0.07, r == 0 ? BLOOD_HOT : BLOOD, pa * 0.8f);
            }
            g.ribbon();
        }
        k.begin();
        for (int i = 0; i < pts; i++) {
            double u = u0 + reach * i / (double) (pts - 1);
            k.point(tx + nx * len * u, ty + ny * len * u, tz + nz * len * u, 0.18, BLOOD_DARK, 0.35f * life);
        }
        k.ribbon();
        for (int b = 0; b < f.count(10, 4); b++) {
            double u = (a * 0.045 + hash(f.seed, b, 3)) % 1.0;
            if (u < u0) continue;
            double ang = hash(f.seed, b, 4) * TAU + u * 7;
            double rad = 0.16 * Math.sin(Math.PI * u);
            double x = tx + nx * len * u + (ux * Math.cos(ang) + vx * Math.sin(ang)) * rad;
            double y = ty + ny * len * u + (uy * Math.cos(ang) + vy * Math.sin(ang)) * rad;
            double z = tz + nz * len * u + (uz * Math.cos(ang) + vz * Math.sin(ang)) * rad;
            k.glow(x, y, z, 0.09, BLOOD, BLOOD_DARK, 0.9f * life);
            g.glow(x, y, z, 0.12, BLOOD_HOT, BLOOD, 0.45f * life);
        }
        g.glow(tx, ty, tz, 0.9 + 0.1 * Math.sin(a * 0.5), BLOOD, BLOOD_DARK, 0.4f * life * arrived);
        for (int w = 0; w < 6; w++) {
            double u = (a * 0.03 + hash(f.seed, w, 5)) % 1.0;
            double ang = hash(f.seed, w, 6) * TAU;
            k.glow(tx + Math.cos(ang) * (0.3 + u * 0.4), ty - 0.4 + u * 1.2, tz + Math.sin(ang) * (0.3 + u * 0.4),
                    0.14 + u * 0.12, SHADOW, SMOKE, (float) (0.5 * life * arrived * Math.sin(Math.PI * u)));
        }
        double beat = Math.pow(Math.max(0, Math.sin(a * 0.42)), 6);
        g.glow(0, 0, 0, 0.45 + 0.25 * beat, BLOOD_HOT, BLOOD, (float) (life * (0.45 + 0.4 * beat)));
    }

    // 13. CURSE_OF_WEAKNESS — um glifo maldito voa até a vítima, um selo hexagonal se fecha sobre a
    //     cabeça e correntes de sombra descem em espiral apertando o corpo.
    private static void curse(FxFrame f, FxCanvas g, FxCanvas k) {
        double a = f.age, h = f.hit(0), s = a - h;
        double tx = f.dx, ty = f.dy, tz = f.dz;
        if (s < 0) {
            double u = outCubic(ramp(0, h, a));
            double x = tx * u, y = ty * u + Math.sin(Math.PI * u) * 0.5, z = tz * u;
            k.glow(x, y, z, 0.22, SHADOW, SMOKE, 0.8f);
            g.orb(x, y, z, 0.1, PALE, VIOLET, 0.9f);
            g.ring(x, y, z, f.camX - x, f.camY - y, f.camZ - z, 0.26, 0.04, TOXIC, 0.6f, 0.6, f.seed, a * 0.4);
            FxKit.trail(g, 0, 0, 0, x, y, z, 2.0, 0.12, VIOLET, TOXIC, 0.5f, f.seed, a, 0.3);
            return;
        }
        float life = (float) envelope(s, 0, 2, f.duration - h - 12, f.duration - h);
        double topY = ty + 1.3;
        double close = outBack(ramp(0, 5, s));
        double sealR = lerp(1.5, 0.62, close);
        for (int e = 0; e < 6; e++) {
            double a0 = TAU * e / 6 + s * 0.05, a1 = TAU * (e + 1) / 6 + s * 0.05;
            g.beam(tx + Math.cos(a0) * sealR, topY, tz + Math.sin(a0) * sealR,
                    tx + Math.cos(a1) * sealR, topY, tz + Math.sin(a1) * sealR, 0.05, 0.05, VIOLET, life, life);
            g.beam(tx + Math.cos(a0) * sealR, topY, tz + Math.sin(a0) * sealR,
                    tx + Math.cos(a0 + 2 * TAU / 6) * sealR, topY, tz + Math.sin(a0 + 2 * TAU / 6) * sealR,
                    0.025, 0.025, TOXIC, life * 0.55f, life * 0.55f);
        }
        g.glow(tx, topY, tz, 0.8, VIOLET, MAGENTA, 0.3f * life);
        FxKit.impactFlash(g, tx, ty, tz, s, 0.7, PALE, TOXIC, f.seed);
        for (int c = 0; c < 3; c++) {
            g.begin();
            k.begin();
            double tight = lerp(1.0, 0.45, outCubic(ramp(0, 8, s)));
            for (int i = 0; i < 18; i++) {
                double u = i / 17.0;
                double grow = ramp(0, 6, s - u * 3);
                if (grow <= 0) break;
                double ang = c * TAU / 3 + u * 9 + s * 0.12;
                double r = tight * (0.55 + 0.1 * Math.sin(u * 20));
                double x = tx + Math.cos(ang) * r, y = topY - u * 2.4, z = tz + Math.sin(ang) * r;
                float la = life * (float) grow;
                k.point(x, y, z, 0.09, SHADOW, 0.75f * la);
                g.point(x, y, z, 0.05, i % 3 == 0 ? TOXIC : VIOLET, 0.6f * la);
            }
            k.ribbon();
            g.ribbon();
        }
        for (int d = 0; d < f.count(8, 3); d++) {
            double u = ((s * 0.05) + hash(f.seed, d, 7)) % 1.0;
            double ang = hash(f.seed, d, 8) * TAU;
            k.glow(tx + Math.cos(ang) * 0.5, topY - u * 2.6, tz + Math.sin(ang) * 0.5, 0.06, TOXIC_DARK, SHADOW,
                    (float) (0.8 * life * Math.sin(Math.PI * u)));
        }
    }

    // 14. CORRUPTION — uma semente tóxica implanta-se no alvo e veias ramificadas rastejam pela
    //     superfície em volta dele, borbulhando matéria podre.
    private static void corruption(FxFrame f, FxCanvas g, FxCanvas k) {
        double a = f.age, h = f.hit(0), s = a - h;
        double tx = f.dx, ty = f.dy, tz = f.dz;
        if (s < 0) {
            double u = ramp(1, h, a);
            u = u * u * (3 - 2 * u);
            double wob = Math.sin(a * 0.9) * 0.12 * Math.sin(Math.PI * u);
            double x = tx * u + wob, y = ty * u + Math.sin(Math.PI * u) * 0.35, z = tz * u - wob;
            k.glow(x, y, z, 0.24, TOXIC_DARK, VOID, 0.9f);
            g.orb(x, y, z, 0.09, 0xE6FFD0, TOXIC, 0.95f);
            FxKit.trail(g, 0, 0, 0, x, y, z, 1.8, 0.14, TOXIC, VIOLET, 0.55f, f.seed, a, 0.35);
            return;
        }
        float life = (float) envelope(s, 0, 2, f.duration - h - 10, f.duration - h);
        FxKit.impactFlash(g, tx, ty, tz, s, 0.6, 0xE6FFD0, TOXIC, f.seed);
        k.glow(tx, ty, tz, 0.55, VOID, TOXIC_DARK, 0.8f * life);
        double grow = outCubic(ramp(0, 12, s));
        for (int v = 0; v < 10; v++) {
            double th = hash(f.seed, v, 9) * TAU, ph = Math.acos(signed(f.seed, v, 10) * 0.8);
            double r = (0.9 + 0.6 * hash(f.seed, v, 11)) * grow;
            double ex = tx + Math.sin(ph) * Math.cos(th) * r, ey = ty + Math.cos(ph) * r, ez = tz + Math.sin(ph) * Math.sin(th) * r;
            float va = life * (float) (0.6 + 0.4 * Math.sin(s * 0.3 + v));
            g.lightning(tx, ty, tz, ex, ey, ez, f.seed + v * 3L + (long) (s / 6), 3, 0.35, 0.03,
                    v % 3 == 0 ? 0xE6FFD0 : TOXIC, v % 2 == 0 ? TOXIC : VIOLET, va * 0.8f, 1, 0.4);
        }
        for (int b = 0; b < f.count(10, 4); b++) {
            double start = hash(f.seed, b, 12) * 18;
            double u = ramp(start, start + 7, s);
            if (u <= 0 || u >= 1) continue;
            double th = hash(f.seed, b, 13) * TAU, ph = Math.acos(signed(f.seed, b, 14));
            double rr = 0.45 + 0.35 * hash(f.seed, b, 15);
            double x = tx + Math.sin(ph) * Math.cos(th) * rr, y = ty + Math.cos(ph) * rr, z = tz + Math.sin(ph) * Math.sin(th) * rr;
            double size = 0.06 + 0.12 * Math.sin(Math.PI * u);
            k.glow(x, y, z, size, TOXIC_DARK, VOID, 0.85f * life);
            if (u > 0.85) g.glow(x, y, z, size * 1.8, TOXIC, TOXIC, (float) (0.6 * (1 - u) / 0.15 * life));
        }
    }

    // 15. SHADOWSTEP — a origem é engolida por um vórtice negro, uma fenda de sombra rasga o espaço
    //     até o destino e a sombra explode para fora onde o conjurador reaparece.
    private static void shadowstep(FxFrame f, FxCanvas g, FxCanvas k) {
        double a = f.age;
        double oy = f.originGround + 1.0;
        double ex = f.dx, ey = f.dy + 1.0, ez = f.dz;
        double collapse = ramp(0, 10, a);
        float og = (float) (1 - smooth(6, 14, a));
        k.glow(0, oy, 0, 1.1 * (1 - collapse) + 0.1, VOID, SHADOW, 0.9f * og);
        facingRing(f, g, 0, oy, 0, 1.0 * (1 - outCubic(collapse)) + 0.08, 0.15, VIOLET, og, f.seed, a * 0.3);
        FxKit.converge(g, 0, oy, 0, f.seed, f.count(12, 5), collapse, 1.8, 4.0, 0.035, PALE, VIOLET, og);
        float rift = (float) envelope(a, 0, 2, 6, 18);
        if (rift > 0.01f) {
            k.begin();
            g.begin();
            for (int i = 0; i <= 16; i++) {
                double u = i / 16.0;
                double off = noise(f.seed, u * 5 + a * 0.2) * 0.25 * Math.sin(Math.PI * u);
                double x = ex * u + off, y = oy + (ey - oy) * u + off * 0.5, z = ez * u - off;
                double w = 0.35 * Math.sin(Math.PI * u) + 0.05;
                k.point(x, y, z, w, VOID, rift * 0.85f);
                g.point(x, y, z, w * 0.35, VIOLET, rift * 0.7f);
            }
            k.ribbon();
            g.ribbon();
        }
        double s = a - 3;
        if (s >= 0) {
            FxKit.impactFlash(g, ex, ey, ez, s, 0.7, PALE, VIOLET, f.seed);
            FxKit.smoke(k, ex, ey - 0.6, ez, f.seed + 4, f.count(14, 6), s, 30, 1.8, 0.8, 0.3, 1.1, SHADOW, SMOKE, 0.75f);
            FxKit.shockwave(g, ex, f.destGround, ez, s, 2.4, 12, 0.25, VIOLET, 0.7f, f.seed);
            k.sparks(ex, ey, ez, f.seed + 5, f.count(14, 6), s, 12, 0.32, 0, 0, 0, 1, 0.01, 0.12, 0.06, 1.5,
                    VOID, SHADOW, 0.9f);
        }
    }

    // 16. SOUL_HARVEST — almas brotam do chão por toda a área (na mira), pairam, e no golpe voam em
    //     arco até a mão do conjurador, onde são absorvidas num pulso frio.
    private static void soulHarvest(FxFrame f, FxCanvas g) {
        double a = f.age, h = f.hit(0), gy = f.originGround;
        float area = (float) envelope(a, 0, 6, h + 4, h + 20);
        g.groundRing(0, gy + 0.05, 0, 6.2, 0.18, VIOLET, 0.35f * area, 0.6, f.seed, a * 0.01);
        FxKit.sigil(g, 0, gy + 0.05, 0, 2.2, ramp(0, 10, a), -a * 0.02, VIOLET, SOUL, 0.5f * area, f.seed);
        final double cx = f.hx, cy = f.hy, cz = f.hz;
        final double arc = Math.min(5.0, 1.0 + Math.sqrt(cx * cx + cz * cz) * 0.2);
        int n = f.count(12, 5);
        for (int i = 0; i < n; i++) {
            final double sx = FxKit.discX(f.seed, i, 6), sz = FxKit.discZ(f.seed, i, 6);
            final double born = hash(f.seed, i, 16) * 10;
            final double leave = h - 6 + hash(f.seed, i, 17) * 4;
            final double arrive = leave + 7 + Math.min(6, Math.sqrt(cx * cx + cz * cz) * 0.15);
            final double hover = 1.0 + 0.6 * hash(f.seed, i, 18);
            final double phase0 = Math.atan2(sz, sx);
            final double r0 = Math.sqrt(sx * sx + sz * sz);
            final long sd = f.seed + i;
            Path p = new Path() {
                double u(double t) { return inCubic(ramp(leave, arrive, t)); }
                public double x(double t) {
                    double u = u(t), ang = phase0 + u * 3.5, r = r0 * (1 - u);
                    return Math.cos(ang) * r + cx * u + noise(sd, t * 0.1) * 0.25 * (1 - u);
                }
                public double y(double t) {
                    double u = u(t), rise = outCubic(ramp(born, born + 8, t)) * hover;
                    return lerp(gy + rise, cy, u) + Math.sin(Math.PI * u) * arc
                            + Math.sin(t * 0.2 + sd) * 0.1 * (1 - u);
                }
                public double z(double t) {
                    double u = u(t), ang = phase0 + u * 3.5, r = r0 * (1 - u);
                    return Math.sin(ang) * r + cz * u + noise(sd ^ 3, t * 0.1) * 0.25 * (1 - u);
                }
            };
            if (a < born || a > arrive + 1) continue;
            soul(g, p, a, 0.13, (float) (smooth(born, born + 4, a) * (1 - smooth(arrive - 1, arrive + 1, a))));
        }
        // absorção: quando as almas chegam à mão do conjurador
        double s = a - (h + 2 + Math.min(6, Math.sqrt(cx * cx + cz * cz) * 0.15));
        g.glow(cx, cy, cz, 0.8 + 0.6 * outCubic(s / 8), SOUL_WHITE, SOUL, (float) (0.7 * flash(s, 1.5, 5)));
        if (s >= 0) facingRing(f, g, cx, cy, cz, 0.3 + 1.6 * outQuart(s / 10), 0.12, SOUL,
                (float) (0.7 * (1 - ramp(0, 12, s))), f.seed, 0);
    }

    // 17. DARK_PACT — um selo de sangue no chão, um coração carmesim batendo sobre a cabeça e gotas
    //     escorrendo dele para o peito; labaredas escuras sobem em volta do conjurador.
    private static void darkPact(FxFrame f, FxCanvas g, FxCanvas k) {
        double a = f.age, gy = f.originGround;
        float life = (float) envelope(a, 0, 6, f.duration - 16, f.duration);
        FxKit.sigil(g, 0, gy + 0.04, 0, 1.7, ramp(0, 8, a), a * 0.03, BLOOD, BLOOD_HOT, 0.75f * life, f.seed);
        k.disc(0, gy + 0.03, 0, 0, 1, 0, 1.5, BLOOD_DARK, BLOOD_DARK, 0.45f * life, 0f, 0.15, f.seed);
        double beatPhase = (a % 20) / 20.0;
        double beat = Math.exp(-beatPhase * 18) + 0.6 * Math.exp(-Math.abs(beatPhase - 0.18) * 30);
        double hy = gy + 2.6;
        double hs = 0.2 * (1 + 0.35 * beat) * outBack(ramp(2, 9, a));
        k.glow(0, hy, 0, hs * 1.4, BLOOD_DARK, VOID, 0.85f * life);
        g.orb(0, hy, 0, hs, BLOOD_HOT, BLOOD, life * (float) (0.6 + 0.4 * beat));
        g.glow(0, hy, 0, 1.2, BLOOD, BLOOD_DARK, (float) (0.25 * beat * life));
        for (int d = 0; d < f.count(8, 3); d++) {
            double u = (a * 0.04 + hash(f.seed, d, 19)) % 1.0;
            double ang = hash(f.seed, d, 20) * TAU;
            double bend = Math.sin(Math.PI * u) * 0.45;
            double x = Math.cos(ang) * bend, y = lerp(hy, gy + 1.2, inQuad(u)), z = Math.sin(ang) * bend;
            k.glow(x, y, z, 0.07, BLOOD, BLOOD_DARK, 0.9f * life);
            g.glow(x, y, z, 0.1, BLOOD_HOT, BLOOD, 0.35f * life);
        }
        for (int fl = 0; fl < 7; fl++) {
            double ang = TAU * fl / 7 + hash(f.seed, fl, 21);
            double base = 0.75;
            g.begin();
            k.begin();
            for (int i = 0; i < 9; i++) {
                double u = i / 8.0;
                double sway = fbm(f.seed + fl, a * 0.12 - u * 1.6) * 0.18 * u;
                double r = base - u * 0.25;
                double x = Math.cos(ang + sway) * r, y = gy + u * (1.3 + 0.4 * hash(f.seed, fl, 22)), z = Math.sin(ang + sway) * r;
                double w = 0.12 * (1 - u) + 0.01;
                float fa = life * (float) (0.7 * (1 - u) * (0.7 + 0.3 * noise(f.seed + fl, a * 0.4)));
                g.point(x, y, z, w, mixColor(BLOOD_HOT, BLOOD, u), fa);
                k.point(x, y + 0.15, z, w * 1.4, BLOOD_DARK, fa * 0.5f);
            }
            g.ribbon();
            k.ribbon();
        }
    }

    // 18. SOUL_EXPLOSION — almas orbitam um núcleo negro cada vez mais rápido e mais perto, até que
    //     ele detona e as lança para fora em riscos frios até a borda da área.
    private static void soulExplosion(FxFrame f, FxCanvas g, FxCanvas k) {
        double a = f.age, h = f.hit(0), s = a - h, gy = f.originGround, cy = gy + 1.0;
        double charge = smooth(0, h, a);
        float pre = (float) envelope(a, 0, 4, h, h + 1);
        k.glow(0, cy, 0, 0.25 + 0.4 * charge, VOID, SHADOW, 0.95f * pre);
        facingRing(f, g, 0, cy, 0, 0.3 + 0.35 * charge, 0.08, VIOLET, pre, f.seed, a * 0.3);
        g.groundRing(0, gy + 0.05, 0, 6.2, 0.15, VIOLET, 0.3f * (float) envelope(a, 0, 6, h + 4, h + 24), 0.6, f.seed, 0);
        int n = f.count(12, 6);
        for (int i = 0; i < n; i++) {
            final int idx = i;
            final double r0 = 1.6 + 0.4 * hash(f.seed, i, 23);
            final double tilt = signed(f.seed, i, 24) * 0.6;
            final double ph0 = TAU * i / n;
            if (s < 0) {
                Path p = new Path() {
                    double ang(double t) { return ph0 + t * 0.06 + inCubic(smooth(0, h, t)) * 9; }
                    double r(double t) { return r0 * (1 - 0.55 * smooth(0, h, t)); }
                    public double x(double t) { return Math.cos(ang(t)) * r(t); }
                    public double y(double t) { return cy + Math.sin(ang(t) * 1.5 + idx) * tilt * r(t); }
                    public double z(double t) { return Math.sin(ang(t)) * r(t); }
                };
                soul(g, p, a, 0.11, (float) smooth(0, 6, a));
            } else {
                double dirA = ph0 + h * 0.06 + 9;
                double dx = Math.cos(dirA), dy = Math.sin(dirA * 1.5 + idx) * tilt * 0.5, dz = Math.sin(dirA);
                double d = 0.7 + 6.0 * outQuart(s / 10);
                float sa = (float) (1 - ramp(4, 16, s));
                g.energyBeam(dx * Math.max(0.5, d - 2.2), cy + dy * (d - 2.2), dz * Math.max(0.5, d - 2.2),
                        dx * d, cy + dy * d, dz * d, 0.06, SOUL_WHITE, SOUL, 0f, sa);
                g.glow(dx * d, cy + dy * d, dz * d, 0.25, SOUL_WHITE, SOUL, sa);
            }
        }
        if (s >= 0) {
            FxKit.impactFlash(g, 0, cy, 0, s, 1.6, SOUL_WHITE, VIOLET, f.seed);
            float out = (float) Math.pow(1 - ramp(0, 14, s), 1.3);
            k.glow(0, cy, 0, 0.6 + 3.5 * outQuart(s / 10), VOID, SHADOW, 0.75f * out);
            FxKit.shockwave(g, 0, gy, 0, s, 6.4, 14, 0.5, SOUL, 0.8f, f.seed);
            FxKit.shockwave(g, 0, gy, 0, s - 2, 5.0, 16, 0.25, VIOLET, 0.6f, f.seed + 1);
            FxKit.smoke(k, 0, gy + 0.4, 0, f.seed + 2, f.count(14, 6), s, 32, 4.5, 1.2, 0.5, 1.5, SHADOW, SMOKE, 0.55f);
        }
    }

    // 19. UNHOLY_GROUND — a terra apodrece em volta do conjurador: mancha escura que se espalha,
    //     rachaduras violeta, névoa rasteira e espinhos que irrompem a cada golpe.
    private static void unholyGround(FxFrame f, FxCanvas g, FxCanvas k) {
        double a = f.age, gy = f.originGround + 0.04;
        float life = (float) envelope(a, 0, 4, f.duration - 12, f.duration);
        double spread = outCubic(ramp(0, 12, a));
        k.disc(0, gy, 0, 0, 1, 0, 6.3 * spread, SHADOW, VOID, 0.62f * life, 0.35f * life, 0.12, f.seed);
        for (int c = 0; c < 11; c++) {
            double ang = TAU * c / 11 + signed(f.seed, c, 25) * 0.25;
            double len = 6.0 * spread * (0.6 + 0.4 * hash(f.seed, c, 26));
            float ca = life * (float) (0.55 + 0.45 * Math.sin(a * 0.2 + c));
            g.lightning(0, gy + 0.03, 0, Math.cos(ang) * len, gy + 0.03, Math.sin(ang) * len, f.seed + c, 4, 0.18,
                    0.03, MAGENTA, VIOLET, ca * 0.7f, 2, 0.35);
        }
        FxKit.loopPuffs(k, 0, gy + 0.2, 0, f.seed + 3, f.count(20, 8), a, 40, 6.0, 0.05, 0.5, 0.6, 1.4, SHADOW, SMOKE,
                0.35f * life);
        for (int i = 0; i < f.hitCount(); i++) {
            double s = a - f.hit(i);
            if (s < -1 || s > 16) continue;
            for (int t = 0; t < 4; t++) {
                long sd = f.seed + i * 31L + t;
                double x = FxKit.discX(sd, 0, 5.5), z = FxKit.discZ(sd, 0, 5.5);
                double up = s < 0 ? 0 : outBack(ramp(0, 3, s)) * (1 - smooth(9, 16, s));
                double hgt = (0.9 + 0.7 * hash(sd, 0, 27)) * up;
                double lean = signed(sd, 0, 28) * 0.3;
                if (hgt > 0.02) {
                    k.shard(x, gy, z, x + lean, gy + hgt, z - lean, 0.16, 0x2A1238, 0.95f, sd);
                    g.beam(x, gy, z, x + lean, gy + hgt, z - lean, 0.04, 0.0, MAGENTA, 0.6f, 0f);
                }
                if (s >= 0) FxKit.impactFlash(g, x, gy + 0.2, z, s, 0.4, PALE, MAGENTA, sd);
            }
        }
    }

    // 20. APOCALYPSE — uma fenda rasgada abre no céu, monólitos negros caem dela em brasa nos três
    //     golpes e fraturas vermelhas correm pelo chão; cinzas e brasas caem por toda a área.
    private static void apocalypse(FxFrame f, FxCanvas g, FxCanvas k) {
        double a = f.age, gy = f.originGround, skyY = gy + 15;
        float life = (float) envelope(a, 0, 10, f.duration - 16, f.duration);
        double open = outCubic(ramp(0, 10, a));
        k.begin();
        g.begin();
        for (int i = 0; i <= 20; i++) {
            double u = i / 20.0;
            double x = lerp(-8, 8, u), z = noise(f.seed, u * 4) * 2.2;
            double y = skyY + noise(f.seed ^ 9, u * 6) * 0.6;
            double w = (1.4 * Math.sin(Math.PI * u) + 0.1) * open * (1 + 0.1 * noise(f.seed, a * 0.1 + u * 3));
            k.point(x, y, z, w, VOID, 0.95f * life);
            g.point(x, y, z, w * 0.55, BLOOD, 0.5f * life);
        }
        k.ribbon();
        g.ribbon();
        g.lightning(-8, skyY, noise(f.seed, 0) * 2.2, 8, skyY, noise(f.seed, 4) * 2.2, f.seed + (long) (a / 5), 4, 0.12,
                0.08, BLOOD_HOT, BLOOD, 0.8f * life, 3, 0.25);
        g.glow(0, skyY, 0, 9, BLOOD, BLOOD_DARK, 0.2f * life);
        FxKit.loopSparks(g, 0, skyY, 0, f.seed, f.count(28, 10), a, 30, 0.12, 0, -1, 0, 0.85, 0.006, 0.02,
                0.03, 2.5, BLOOD_HOT, BLOOD, 0.7f * life);
        for (int i = 0; i < f.hitCount(); i++) {
            double s = a - f.hit(i);
            if (s < -8 || s > 30) continue;
            long sd = f.seed + i * 101L;
            double x = FxKit.discX(sd, 0, 5.5), z = FxKit.discZ(sd, 0, 5.5);
            double sx = x * 0.3, sz = z * 0.3 + noise(f.seed, 2) * 2;
            if (s < 0) {
                double u = inQuad((s + 8) / 8);
                double mx = lerp(sx, x, u), my = lerp(skyY, gy + 1.4, u), mz = lerp(sz, z, u);
                k.shard(mx, my + 1.6, mz, mx, my - 1.4, mz, 0.55, 0x120A10, 1f, sd);
                g.energyBeam(sx, skyY, sz, mx, my, mz, 0.18, BLOOD_HOT, BLOOD, 0f, 0.8f);
                g.glow(mx, my - 1.2, mz, 1.0, BLOOD_HOT, BLOOD, 0.7f);
                continue;
            }
            FxKit.impactFlash(g, x, gy + 0.5, z, s, 2.0, BLOOD_HOT, BLOOD, sd);
            FxKit.shockwave(g, x, gy, z, s, 5.5, 14, 0.5, BLOOD, 0.85f, sd);
            double sink = smooth(6, 30, s);
            k.shard(x, gy - 0.3 - sink * 2.5, z, x + 0.2, gy + 2.6 - sink * 2.5, z, 0.6, 0x120A10, 1f - (float) sink, sd);
            float frac = (float) envelope(s, 0, 1, 10, 30);
            for (int c = 0; c < 7; c++) {
                double ang = TAU * c / 7 + signed(sd, c, 29) * 0.3;
                double len = (2.5 + 2.5 * hash(sd, c, 30)) * outQuart(s / 6);
                g.lightning(x, gy + 0.04, z, x + Math.cos(ang) * len, gy + 0.04, z + Math.sin(ang) * len, sd + c, 3,
                        0.25, 0.05, BLOOD_HOT, BLOOD, frac, 1, 0.3);
            }
            g.sparks(x, gy + 0.3, z, sd + 7, f.count(24, 8), s, 26, 0.45, 0, 1, 0, 0.55, 0.035, 0.05, 0.04, 1.8,
                    BLOOD_HOT, BLOOD, 1f);
            FxKit.smoke(k, x, gy + 0.3, z, sd + 8, f.count(14, 6), s, 40, 3.0, 2.5, 0.5, 1.8, 0x1A1418, 0x3A3236, 0.7f);
        }
    }

    // ---- Partículas (cliente) ------------------------------------------------------------------

    public static void tick(FxEmit e, int t) {
        switch (e.ability) {
            case SHADOW_BOLT -> {
                if (t == e.hit(0) + 2) {
                    e.burst(ParticleTypes.SQUID_INK, e.dx, e.dy, e.dz, 10, 0.4, 0.12);
                    e.burst(ParticleTypes.REVERSE_PORTAL, e.dx, e.dy, e.dz, 16, 0.5, 0.3);
                }
            }
            case LIFE_DRAIN -> {
                if (t >= 4 && t < e.duration - 10 && t % 2 == 0) e.burst(FxEmit.dust(0xB0101E, 1.1f), e.dx, e.dy, e.dz, 2, 0.4, 0.02);
            }
            case CURSE_OF_WEAKNESS -> {
                if (t == e.hit(0)) e.burst(ParticleTypes.WITCH, e.dx, e.dy + 0.6, e.dz, 12, 0.5, 0.08);
            }
            case CORRUPTION -> {
                if (t > e.hit(0) && t % 3 == 0) e.burst(FxEmit.dust(0x5FB82E, 0.9f), e.dx, e.dy, e.dz, 2, 0.6, 0.02);
            }
            case SHADOWSTEP -> {
                if (t == 0) e.burst(ParticleTypes.REVERSE_PORTAL, 0, 1, 0, 18, 0.5, 0.15);
                if (t == 3) {
                    e.burst(ParticleTypes.SQUID_INK, e.dx, e.dy + 1, e.dz, 8, 0.5, 0.1);
                    e.burst(ParticleTypes.LARGE_SMOKE, e.dx, e.dy + 0.5, e.dz, 6, 0.6, 0.04);
                }
            }
            case SOUL_HARVEST -> {
                if (t < e.hit(0) && t % 3 == 0) e.area(ParticleTypes.SOUL, 0, 0.1, 0, 6, 2, 0.05);
                if (t == e.hit(0)) e.burst(ParticleTypes.SCULK_SOUL, 0, 0.6, 0, 8, 1.5, 0.06);
            }
            case DARK_PACT -> {
                if (t < e.duration - 16 && t % 4 == 0) e.ring(FxEmit.dust(0x9E0F22, 1.3f), 0, 0.2, 0, 0.75, 3, 0.0, 0.05);
            }
            case SOUL_EXPLOSION -> {
                if (t == e.hit(0)) {
                    e.ring(ParticleTypes.SOUL, 0, 1.0, 0, 0.6, 18, 0.35, 0.05);
                    e.ring(ParticleTypes.SOUL_FIRE_FLAME, 0, 0.3, 0, 0.8, 16, 0.3, 0.02);
                }
            }
            case UNHOLY_GROUND -> {
                if (t % 4 == 0 && t < e.duration - 12) e.area(ParticleTypes.SMOKE, 0, 0.1, 0, 6, 3, 0.02);
                if (e.isHit(t)) e.area(ParticleTypes.REVERSE_PORTAL, 0, 0.2, 0, 5.5, 10, 0.15);
            }
            case APOCALYPSE -> {
                if (t % 3 == 0 && t < e.duration - 16) e.area(ParticleTypes.ASH, 0, 6, 0, 9, 6, -0.05);
                for (int i = 0; i < e.hitCount(); i++) {
                    if (e.hit(i) != t) continue;
                    long sd = e.seed + i * 101L;
                    double x = FxKit.discX(sd, 0, 5.5), z = FxKit.discZ(sd, 0, 5.5);
                    e.groundDust(x, 0, z, 30, 2.5, 0.35);
                    e.burst(ParticleTypes.LAVA, x, 0.5, z, 6, 0.6, 0.2);
                    e.burst(ParticleTypes.LARGE_SMOKE, x, 0.5, z, 8, 1.2, 0.08);
                }
            }
            default -> { }
        }
    }
}
