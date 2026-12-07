package com.github.ob_yekt.simpleskills.prayer.fx.school;

import static com.github.ob_yekt.simpleskills.prayer.fx.FxMath.*;

import com.github.ob_yekt.simpleskills.prayer.fx.FxCanvas;
import com.github.ob_yekt.simpleskills.prayer.fx.FxEmit;
import com.github.ob_yekt.simpleskills.prayer.fx.FxFrame;
import com.github.ob_yekt.simpleskills.prayer.fx.FxKit;
import net.minecraft.core.particles.ParticleTypes;

/**
 * New Skill — Fogo. Fogo é energia e matéria: chama emite luz (núcleo amarelo-branco, corpo laranja,
 * ponta vermelha que some) e solta fuligem que escurece, sobe e esfria. Línguas de chama são fitas
 * cujo ruído sobe com o tempo, então a chama "corre" para cima em vez de tremer no lugar.
 */
public final class FireFx {
    static final int WHITE_HOT = 0xFFF6D8, YELLOW = 0xFFC93D, ORANGE = 0xFF7A1A, RED = 0xD6280A, EMBER = 0xFF4A12;
    static final int SMOKE_DARK = 0x1E1A18, SMOKE_LIGHT = 0x5A524C, SCORCH = 0x120C08, ROCK = 0x2A1E18;

    private FireFx() { }

    public static void draw(FxFrame f, FxCanvas g, FxCanvas k) {
        switch (f.ability) {
            case FIREBALL -> fireball(f, g, k);
            case FLAME_BURST -> flameBurst(f, g, k);
            case BURNING_GROUND -> burningGround(f, g, k);
            case INFERNO -> inferno(f, g, k);
            case METEOR -> meteor(f, g, k);
            default -> { }
        }
    }

    /**
     * Língua de chama vertical: base larga e quente, ponta fina e vermelha que some, ondulando com
     * ruído que sobe. (x,y,z) base, height altura, width largura da base.
     */
    private static void tongue(FxCanvas g, double x, double y, double z, double height, double width, long seed,
                               double age, float a) {
        if (a <= 0.01f || height <= 0.02) return;
        g.begin();
        int pts = 8;
        for (int i = 0; i < pts; i++) {
            double u = i / (double) (pts - 1);
            double sway = fbm(seed, age * 0.22 - u * 1.8) * 0.22 * u * height;
            double sway2 = fbm(seed ^ 0x3FL, age * 0.22 - u * 1.8) * 0.22 * u * height;
            double w = width * (1 - u * 0.85) * (0.85 + 0.15 * noise(seed + 5, age * 0.5 + u * 4));
            g.point(x + sway, y + u * height, z + sway2, w, ramp3(WHITE_HOT, ORANGE, RED, u * 1.1),
                    (float) (a * (1 - Math.pow(u, 1.6)) * (u < 0.1 ? 0.6 + u * 4 : 1)));
        }
        g.ribbon();
    }

    /** Explosão de fogo: flash, bolas de fogo que viram fuligem, onda, brasas e queimado no chão. */
    private static void explosion(FxFrame f, FxCanvas g, FxCanvas k, double x, double y, double z, double gy,
                                  double s, double size, long seed) {
        if (s < 0) return;
        FxKit.impactFlash(g, x, y, z, s, size, WHITE_HOT, ORANGE, seed);
        g.puffs(x, y, z, seed, f.count(14, 6), s, 16, size * 1.6, 0.7, size * 0.6, size * 0.35, size * 1.1, YELLOW, RED,
                0.85f);
        FxKit.smoke(k, x, y + 0.2, z, seed + 1, f.count(14, 6), s - 3, 46, size * 1.7, size * 2.6, size * 0.4,
                size * 1.5, SMOKE_DARK, SMOKE_LIGHT, 0.72f);
        FxKit.shockwave(g, x, gy, z, s, size * 3.2, 11, size * 0.35, ORANGE, 0.8f, seed);
        g.sparks(x, y, z, seed + 2, f.count(30, 10), s, 26, 0.42 * size, 0, 1, 0, 0.75, 0.03, 0.05, 0.03, 1.6,
                YELLOW, EMBER, 1f);
        k.disc(x, gy + 0.03, z, 0, 1, 0, size * 1.4, SCORCH, SCORCH, 0.7f * (float) envelope(s, 0, 2, 30, 60), 0f,
                0.35, seed);
        g.groundGlow(x, gy + 0.04, z, size * 1.5, ORANGE, (float) (0.6 * envelope(s, 0, 1, 4, 34)), 0.4, seed);
    }

    // 26. FIREBALL — uma bola de fogo que ferve na superfície, com línguas sendo arrastadas para trás,
    //     fuligem e brasas pingando pelo caminho; no golpe, explosão em fogo que vira fumaça.
    private static void fireball(FxFrame f, FxCanvas g, FxCanvas k) {
        double a = f.age, h = f.hit(0), s = a - h;
        if (s < 0) {
            double u = ramp(1, h, a);
            u = 0.25 * u + 0.75 * u * u;
            double x = f.dx * u, y = f.dy * u, z = f.dz * u;
            double len = f.reach() + 1.0E-6;
            double nx = f.dx / len, ny = f.dy / len, nz = f.dz / len;
            double size = 0.3 * outBack(ramp(0, 4, a));
            g.glow(x, y, z, size * 3.0, ORANGE, RED, 0.35f);
            g.glow(x, y, z, size * 1.3, YELLOW, ORANGE, 0.9f);
            g.glow(x, y, z, size * 0.6, WHITE_HOT, YELLOW, 1f);
            for (int b = 0; b < 6; b++) {
                double ph = a * 0.3 + b * 1.7;
                double ox = noise(f.seed + b, ph) * size * 0.8, oy = noise(f.seed + b + 9, ph) * size * 0.8,
                        oz = noise(f.seed + b + 17, ph) * size * 0.8;
                g.glow(x + ox, y + oy, z + oz, size * 0.75, YELLOW, RED, 0.5f);
            }
            double[] uv = FxKit.perp(nx, ny, nz);
            for (int t = 0; t < 5; t++) {
                double ang = TAU * t / 5 + a * 0.15;
                double off = size * 0.6;
                double bx = x + (uv[0] * Math.cos(ang) + uv[3] * Math.sin(ang)) * off;
                double by = y + (uv[1] * Math.cos(ang) + uv[4] * Math.sin(ang)) * off;
                double bz = z + (uv[2] * Math.cos(ang) + uv[5] * Math.sin(ang)) * off;
                g.begin();
                for (int i = 0; i < 7; i++) {
                    double v = i / 6.0;
                    double back = v * (1.2 + 0.5 * hash(f.seed, t, 1));
                    double w1 = fbm(f.seed + t, a * 0.3 - v * 2) * 0.25 * v;
                    g.point(bx - nx * back + uv[0] * w1, by - ny * back + uv[1] * w1 + v * 0.15, bz - nz * back + uv[2] * w1,
                            size * 0.5 * (1 - v), ramp3(YELLOW, ORANGE, RED, v), (float) (0.75 * (1 - v)));
                }
                g.ribbon();
            }
            for (int i = 1; i <= f.count(10, 4); i++) {
                double pa = a - i * 1.3;
                if (pa < 1) break;
                double pu = ramp(1, h, pa);
                pu = 0.25 * pu + 0.75 * pu * pu;
                double age = i / 10.0;
                k.glow(f.dx * pu, f.dy * pu + age * 0.6, f.dz * pu, 0.2 + age * 0.55, SMOKE_DARK, SMOKE_LIGHT,
                        (float) (0.5 * (1 - age)));
                double drop = 0.02 * (i * 1.3) * (i * 1.3) * 0.5;
                g.glow(f.dx * pu + signed(f.seed, i, 2) * 0.2, f.dy * pu - drop, f.dz * pu + signed(f.seed, i, 3) * 0.2,
                        0.05, YELLOW, EMBER, (float) (0.9 * (1 - age)));
            }
            g.glow(0, 0, 0, 0.5, YELLOW, ORANGE, (float) (0.6 * (1 - ramp(0, 5, a))));
            return;
        }
        explosion(f, g, k, f.dx, f.dy, f.dz, f.destGround, s, 1.0, f.seed);
    }

    // 27. FLAME_BURST — o calor se junta aos pés do conjurador e explode num anel de chamas que corre
    //     até a borda da área, deixando chão em brasa, focos de fogo e fumaça subindo.
    private static void flameBurst(FxFrame f, FxCanvas g, FxCanvas k) {
        double a = f.age, h = f.hit(0), s = a - h, gy = f.originGround;
        double heat = smooth(0, h, a);
        g.groundGlow(0, gy + 0.04, 0, 1.2 + heat * 0.6, ORANGE, (float) (0.55 * heat * (1 - ramp(0, 6, s))), 0.4, f.seed);
        for (int i = 0; i < 6 && s < 2; i++) {
            double ang = TAU * i / 6 + a * 0.05;
            tongue(g, Math.cos(ang) * 0.6, gy, Math.sin(ang) * 0.6, 0.5 * heat + 0.1, 0.12, f.seed + i, a,
                    (float) (0.8 * heat));
        }
        if (s < 0) return;
        double r = lerp(0.6, 4.4, outQuart(s / 9));
        double wall = envelope(s, 0, 2, 6, 26);
        int n = f.count(30, 14);
        for (int i = 0; i < n; i++) {
            double ang = TAU * i / n + signed(f.seed, i, 4) * 0.08;
            double rr = r * (0.94 + 0.12 * hash(f.seed, i, 5));
            double hgt = (1.4 + 1.0 * hash(f.seed, i, 6)) * wall * (0.8 + 0.2 * noise(f.seed + i, a * 0.4));
            tongue(g, Math.cos(ang) * rr, gy, Math.sin(ang) * rr, hgt, 0.32, f.seed + i, a, (float) wall);
        }
        FxKit.impactFlash(g, 0, gy + 0.6, 0, s, 1.2, WHITE_HOT, ORANGE, f.seed);
        FxKit.shockwave(g, 0, gy, 0, s, 4.8, 10, 0.5, YELLOW, 0.8f, f.seed);
        g.groundRing(0, gy + 0.05, 0, r * 0.85, r * 0.3, EMBER, (float) (0.45 * envelope(s, 0, 2, 10, 40)), 0.6, f.seed, 0);
        k.disc(0, gy + 0.03, 0, 0, 1, 0, r, SCORCH, SCORCH, 0.55f * (float) envelope(s, 0, 4, 30, f.duration - h), 0.1f,
                0.2, f.seed);
        for (int p = 0; p < f.count(9, 4); p++) {
            double x = FxKit.discX(f.seed, p, 4.0), z = FxKit.discZ(f.seed, p, 4.0);
            double life = envelope(s, 4 + p, 8 + p, 20 + p * 2, 40 + p * 2);
            tongue(g, x, gy, z, 0.6 * life, 0.14, f.seed + 50 + p, a, (float) life);
        }
        g.sparks(0, gy + 0.3, 0, f.seed + 7, f.count(30, 10), s, 30, 0.3, 0, 1, 0, 0.8, 0.012, 0.03, 0.025, 2.0,
                YELLOW, EMBER, 0.9f);
        FxKit.smoke(k, 0, gy + 0.6, 0, f.seed + 8, f.count(14, 6), s - 4, 46, 4.0, 3.0, 0.5, 1.6, SMOKE_DARK, SMOKE_LIGHT,
                0.55f);
    }

    // 28. BURNING_GROUND — o chão racha em veios de lava, focos de chama acendem e apagam cada um no
    //     seu ritmo, brasas sobem; a cada golpe as chamas dão um salto.
    private static void burningGround(FxFrame f, FxCanvas g, FxCanvas k) {
        double a = f.age, gy = f.originGround;
        float life = (float) envelope(a, 0, 6, f.duration - 12, f.duration);
        double spread = outCubic(ramp(0, 8, a));
        k.disc(0, gy + 0.03, 0, 0, 1, 0, 4.3 * spread, SCORCH, SCORCH, 0.6f * life, 0.25f * life, 0.15, f.seed);
        g.groundGlow(0, gy + 0.05, 0, 4.4 * spread, EMBER, 0.35f * life, 0.3, f.seed);
        for (int c = 0; c < 9; c++) {
            double ang = TAU * c / 9 + signed(f.seed, c, 7) * 0.3;
            double len = 4.1 * spread * (0.6 + 0.4 * hash(f.seed, c, 8));
            float glow = life * (float) (0.6 + 0.4 * Math.sin(a * 0.15 + c * 1.3));
            g.lightning(0, gy + 0.05, 0, Math.cos(ang) * len, gy + 0.05, Math.sin(ang) * len, f.seed + c, 4, 0.2, 0.05,
                    YELLOW, ORANGE, glow * 0.75f, 2, 0.35);
        }
        double surge = 0;
        for (int i = 0; i < f.hitCount(); i++) surge = Math.max(surge, flash(a - f.hit(i), 1.0, 4.0));
        int n = f.count(22, 10);
        for (int i = 0; i < n; i++) {
            double x = FxKit.discX(f.seed, i, 4.0), z = FxKit.discZ(f.seed, i, 4.0);
            double cycle = 0.5 + 0.5 * noise(f.seed + i, a * 0.08);
            double hgt = (0.35 + 0.9 * cycle + 0.8 * surge) * spread * life;
            tongue(g, x, gy, z, hgt, 0.18 + 0.08 * cycle, f.seed + i, a, (float) (life * (0.6 + 0.4 * cycle)));
        }
        FxKit.loopSparks(g, 0, gy + 0.2, 0, f.seed, f.count(24, 10), a, 20, 0.1, 0, 1, 0, 0.6, -0.004, 0.02,
                0.02, 2.2, YELLOW, EMBER, 0.8f * life);
        FxKit.loopPuffs(k, 0, gy + 1.0, 0, f.seed + 7, f.count(10, 4), a, 30, 3.5, 0.35, 2.6, 0.4, 1.3,
                SMOKE_DARK, SMOKE_LIGHT, 0.4f * life);
    }

    // 29. INFERNO — um tornado de fogo: sete línguas em espiral sobem estreitando, brasas giram em
    //     volta, fumaça escapa pelo topo e o chão em volta arde; os golpes fazem o vórtice pulsar.
    private static void inferno(FxFrame f, FxCanvas g, FxCanvas k) {
        double a = f.age, gy = f.originGround;
        float life = (float) envelope(a, 0, 8, f.duration - 12, f.duration);
        double pulse = 0;
        for (int i = 0; i < f.hitCount(); i++) pulse = Math.max(pulse, flash(a - f.hit(i), 1.0, 3.5));
        double grow = outCubic(ramp(0, 10, a));
        double height = 7.5 * grow;
        g.groundGlow(0, gy + 0.04, 0, 6.2, EMBER, 0.4f * life, 0.35, f.seed);
        k.disc(0, gy + 0.03, 0, 0, 1, 0, 5.5, SCORCH, SCORCH, 0.45f * life, 0f, 0.2, f.seed);
        g.groundRing(0, gy + 0.05, 0, 6.2, 0.3, ORANGE, 0.35f * life, 0.6, f.seed, a * 0.02);
        for (int t = 0; t < 7; t++) {
            g.begin();
            int pts = 18;
            for (int i = 0; i < pts; i++) {
                double u = i / (double) (pts - 1);
                double ang = t * TAU / 7 + a * 0.32 + u * 5.0;
                double r = lerp(2.6, 0.8, u) * (1 + 0.15 * fbm(f.seed + t, a * 0.2 - u * 2));
                double w = (0.5 * (1 - u) + 0.08) * (1 + 0.3 * pulse);
                g.point(Math.cos(ang) * r, gy + u * height, Math.sin(ang) * r, w, ramp3(WHITE_HOT, ORANGE, RED, u),
                        (float) (life * (0.85 - 0.6 * u) * (0.8 + 0.4 * pulse)));
            }
            g.ribbon();
        }
        g.beam(0, gy, 0, 0, gy + height, 0, 1.6, 0.6, ORANGE, 0.35f * life, 0f);
        for (int e = 0; e < f.count(30, 12); e++) {
            double ph = (a * 0.02 + hash(f.seed, e, 9)) % 1.0;
            double ang = hash(f.seed, e, 10) * TAU + a * 0.35 + ph * 6;
            double r = lerp(3.2, 1.2, ph) + 0.4 * signed(f.seed, e, 11);
            g.glow(Math.cos(ang) * r, gy + ph * height * 1.1, Math.sin(ang) * r, 0.07, YELLOW, EMBER,
                    (float) (life * Math.sin(Math.PI * ph)));
        }
        FxKit.loopPuffs(k, 0, gy + height, 0, f.seed + 5, f.count(12, 4), a, 24, 2.0, 0.35, 2.5, 0.8, 2.0,
                SMOKE_DARK, SMOKE_LIGHT, 0.55f * life);
    }

    // 30. METEOR — o céu se acende e uma rocha em chamas risca o céu na diagonal, com rastro de fogo
    //     e fumaça; o círculo no chão avisa onde vai cair. No golpe: explosão, cogumelo de fumaça,
    //     estilhaços de rocha e cratera queimada.
    private static void meteor(FxFrame f, FxCanvas g, FxCanvas k) {
        double a = f.age, h = f.hit(0), s = a - h, gy = f.originGround;
        double ang = hash(f.seed, 0, 12) * TAU;
        double sx = Math.cos(ang) * 12, sy = gy + 34, sz = Math.sin(ang) * 12;
        double ty = gy + 0.4;
        float warn = (float) envelope(a, 0, 6, h, h + 2);
        g.groundRing(0, gy + 0.05, 0, 9.2, 0.25, RED, 0.45f * warn * (float) (0.6 + 0.4 * Math.sin(a * 0.5)), 0.5, f.seed, 0);
        g.groundGlow(0, gy + 0.04, 0, 3.0, ORANGE, (float) (0.4 * smooth(h - 14, h, a)) * warn, 0.3, f.seed);
        if (s < 0) {
            double u = inQuad(ramp(h - 22, h, a));
            if (a < h - 22) {
                g.glow(sx, sy, sz, 2.5, YELLOW, RED, (float) (0.5 * smooth(0, h - 22, a)));
                return;
            }
            double x = lerp(sx, 0, u), y = lerp(sy, ty, u), z = lerp(sz, 0, u);
            double nx = -sx, ny = ty - sy, nz = -sz;
            double nl = Math.sqrt(nx * nx + ny * ny + nz * nz);
            nx /= nl; ny /= nl; nz /= nl;
            k.shard(x - nx * 0.9, y - ny * 0.9, z - nz * 0.9, x + nx * 0.6, y + ny * 0.6, z + nz * 0.6, 0.75, ROCK, 1f,
                    f.seed);
            g.glow(x + nx * 0.4, y + ny * 0.4, z + nz * 0.4, 1.0, WHITE_HOT, YELLOW, 0.95f);
            g.glow(x, y, z, 2.8, ORANGE, RED, 0.55f);
            FxKit.trail(g, sx, sy, sz, x, y, z, 10, 1.1, YELLOW, RED, 0.85f, f.seed, a, 0.35);
            FxKit.trail(g, sx, sy, sz, x, y, z, 5, 0.45, WHITE_HOT, ORANGE, 0.9f, f.seed + 1, a, 0.1);
            for (int i = 1; i <= f.count(14, 6); i++) {
                double pa = a - i * 1.1;
                if (pa < h - 22) break;
                double pu = inQuad(ramp(h - 22, h, pa));
                double age = i / 14.0;
                k.glow(lerp(sx, 0, pu) + signed(f.seed, i, 13) * 0.4, lerp(sy, ty, pu) + age * 1.2,
                        lerp(sz, 0, pu) + signed(f.seed, i, 14) * 0.4, 0.6 + age * 1.6, SMOKE_DARK, SMOKE_LIGHT,
                        (float) (0.6 * (1 - age)));
            }
            return;
        }
        explosion(f, g, k, 0, ty + 0.5, 0, gy, s, 2.6, f.seed);
        FxKit.shockwave(g, 0, gy, 0, s - 1, 9.6, 16, 0.6, ORANGE, 0.7f, f.seed + 4);
        FxKit.smoke(k, 0, gy + 2.0, 0, f.seed + 5, f.count(12, 5), s - 6, 52, 2.4, 6.5, 1.4, 3.0, SMOKE_DARK, SMOKE_LIGHT,
                0.6f);
        k.sparks(0, ty, 0, f.seed + 6, f.count(22, 8), s, 30, 0.75, 0, 1, 0, 0.55, 0.04, 0.03, 0.16, 1.0, ROCK, ROCK, 1f);
        k.disc(0, gy + 0.035, 0, 0, 1, 0, 3.6, SCORCH, SCORCH, 0.8f * (float) envelope(s, 0, 1, 14, f.duration - h),
                0.15f, 0.25, f.seed + 7);
    }

    // ---- Partículas (cliente) ------------------------------------------------------------------

    public static void tick(FxEmit e, int t) {
        switch (e.ability) {
            case FIREBALL -> {
                if (t < e.hit(0) && t % 2 == 0) {
                    double u = Math.min(1, (t - 1) / (double) Math.max(1, e.hit(0) - 1));
                    u = 0.25 * u + 0.75 * u * u;
                    e.burst(ParticleTypes.SMALL_FLAME, e.dx * u, e.dy * u, e.dz * u, 2, 0.15, 0.02);
                }
                if (t == e.hit(0)) {
                    e.burst(ParticleTypes.FLAME, e.dx, e.dy, e.dz, 14, 0.5, 0.12);
                    e.burst(ParticleTypes.LAVA, e.dx, e.dy, e.dz, 5, 0.3, 0.2);
                    e.groundDust(e.dx, e.dy - 0.6, e.dz, 10, 1.0, 0.2);
                }
                if (t == e.hit(0) + 4) e.burst(ParticleTypes.LARGE_SMOKE, e.dx, e.dy, e.dz, 6, 0.6, 0.05);
            }
            case FLAME_BURST -> {
                if (t == e.hit(0)) e.ring(ParticleTypes.FLAME, 0, 0.2, 0, 0.6, 32, 0.35, 0.04);
                if (t > e.hit(0) && t < e.hit(0) + 30 && t % 3 == 0) e.area(ParticleTypes.SMOKE, 0, 0.3, 0, 4, 3, 0.05);
            }
            case BURNING_GROUND -> {
                if (t < e.duration - 12 && t % 2 == 0) e.area(ParticleTypes.FLAME, 0, 0.1, 0, 4, 2, 0.03);
                if (e.isHit(t)) e.area(ParticleTypes.LAVA, 0, 0.1, 0, 4, 3, 0.1);
            }
            case INFERNO -> {
                if (t < e.duration - 12 && t % 2 == 0) {
                    e.ring(ParticleTypes.FLAME, 0, 0.3 + e.rnd() * 5, 0, 1.2 + e.rnd() * 1.4, 3, 0.05, 0.12);
                }
                if (e.isHit(t)) e.area(ParticleTypes.LARGE_SMOKE, 0, 6.5, 0, 1.5, 2, 0.06);
            }
            case METEOR -> {
                if (t == e.hit(0)) {
                    e.groundDust(0, 0, 0, 50, 3.5, 0.45);
                    e.burst(ParticleTypes.LAVA, 0, 0.6, 0, 14, 1.2, 0.3);
                    e.burst(ParticleTypes.EXPLOSION, 0, 1.0, 0, 3, 1.5, 0.0);
                }
                if (t == e.hit(0) + 5) e.burst(ParticleTypes.CAMPFIRE_COSY_SMOKE, 0, 1.0, 0, 8, 1.5, 0.04);
            }
            default -> { }
        }
    }
}
