package com.github.ob_yekt.simpleskills.prayer.fx.school;

import static com.github.ob_yekt.simpleskills.prayer.fx.FxMath.*;

import com.github.ob_yekt.simpleskills.prayer.fx.FxCanvas;
import com.github.ob_yekt.simpleskills.prayer.fx.FxEmit;
import com.github.ob_yekt.simpleskills.prayer.fx.FxFrame;
import com.github.ob_yekt.simpleskills.prayer.fx.FxKit;
import net.minecraft.core.particles.ParticleTypes;

/**
 * New Skill — Gelo. Gelo é matéria, não luz: cristais facetados e translúcidos iluminados pelo mundo
 * (camada MATTER), com arestas e reflexos finos de luz fria por cima. Geada se espalha como uma
 * frente que avança; névoa fria rola baixa e devagar. Quebrar é rápido e seco.
 */
public final class IceFx {
    static final int WHITE = 0xF4FDFF, PALE = 0xBDF3FF, ICE = 0x5EC8F2, DEEP = 0x1C6FB0;
    static final int ICE_BODY = 0xA6DDF2, ICE_DARK = 0x6FB4D6, FROST = 0xE2F5FF, MIST = 0xCFE2EC;

    private IceFx() { }

    public static void draw(FxFrame f, FxCanvas g, FxCanvas k) {
        switch (f.ability) {
            case ICE_SHARD -> iceShard(f, g, k);
            case FROST_NOVA -> frostNova(f, g, k);
            case ICE_PRISON -> icePrison(f, g, k);
            case BLIZZARD -> blizzard(f, g, k);
            case ABSOLUTE_ZERO -> absoluteZero(f, g, k);
            default -> { }
        }
    }

    /** Cristal: corpo translúcido + aresta de luz fria + brilho que pisca de vez em quando. */
    private static void crystal(FxCanvas g, FxCanvas k, double bx, double by, double bz, double tx, double ty, double tz,
                                double radius, float a, long seed, double age) {
        if (a <= 0.01f) return;
        k.shard(bx, by, bz, tx, ty, tz, radius, ICE_BODY, 0.78f * a, seed);
        g.beam(bx, by, bz, tx, ty, tz, radius * 0.35, 0.0, PALE, 0.35f * a, 0.6f * a);
        double twinkle = Math.max(0, noise(seed, age * 0.15) - 0.55) * 2.2;
        if (twinkle > 0.02) {
            g.flare(lerp(bx, tx, 0.7), lerp(by, ty, 0.7), lerp(bz, tz, 0.7), radius * 1.6, age * 0.03, WHITE, PALE,
                    (float) (twinkle * a));
        }
    }

    /** Estilhaçamento: cacos voando com gravidade, reflexos, e névoa fria. */
    private static void shatter(FxFrame f, FxCanvas g, FxCanvas k, double x, double y, double z, double s, double size,
                                long seed) {
        if (s < 0 || s > 40) return;
        k.sparks(x, y, z, seed, f.count(22, 8), s, 22, 0.32 * size, 0, 1, 0, 0.8, 0.035, 0.05, 0.07 * size, 1.1,
                ICE_BODY, ICE_DARK, 0.9f);
        g.sparks(x, y, z, seed + 1, f.count(14, 6), s, 16, 0.3 * size, 0, 1, 0, 0.85, 0.03, 0.06, 0.02, 1.2, WHITE, ICE,
                0.9f);
        k.puffs(x, y, z, seed + 2, f.count(10, 4), s, 34, 1.4 * size, 0.3, 0.6, 0.3 * size, 1.1 * size, FROST, MIST, 0.5f);
        FxKit.impactFlash(g, x, y, z, s, 0.7 * size, WHITE, ICE, seed);
    }

    // 31. ICE_SHARD — uma lança de gelo cristalina corta o ar deixando névoa e cintilações; no alvo
    //     se estilhaça em cacos, solta névoa fria e deixa geada no chão.
    private static void iceShard(FxFrame f, FxCanvas g, FxCanvas k) {
        double a = f.age, h = f.hit(0), s = a - h;
        double len = f.reach() + 1.0E-6;
        double nx = f.dx / len, ny = f.dy / len, nz = f.dz / len;
        if (s < 0) {
            double u = outCubic(ramp(1, h, a)) * 0.35 + ramp(1, h, a) * 0.65;
            double x = f.dx * u, y = f.dy * u, z = f.dz * u;
            double grow = outBack(ramp(0, 4, a));
            crystal(g, k, x - nx * 1.1 * grow, y - ny * 1.1 * grow, z - nz * 1.1 * grow, x + nx * 0.25, y + ny * 0.25,
                    z + nz * 0.25, 0.17 * grow, 1f, f.seed, a);
            g.glow(x, y, z, 0.55, PALE, ICE, 0.45f);
            FxKit.trail(g, 0, 0, 0, x, y, z, 2.2, 0.18, PALE, DEEP, 0.4f, f.seed, a, 0.12);
            for (int i = 1; i <= f.count(9, 4); i++) {
                double pa = a - i * 1.4;
                if (pa < 1) break;
                double pu = outCubic(ramp(1, h, pa)) * 0.35 + ramp(1, h, pa) * 0.65;
                double age = i / 9.0;
                k.glow(f.dx * pu, f.dy * pu - age * 0.15, f.dz * pu, 0.15 + age * 0.4, FROST, MIST, (float) (0.4 * (1 - age)));
                g.glow(f.dx * pu + signed(f.seed, i, 1) * 0.25, f.dy * pu + signed(f.seed, i, 2) * 0.25,
                        f.dz * pu + signed(f.seed, i, 3) * 0.25, 0.04, WHITE, PALE, (float) (0.9 * (1 - age)));
            }
            g.glow(0, 0, 0, 0.4, PALE, ICE, (float) (0.6 * (1 - ramp(0, 5, a))));
            return;
        }
        shatter(f, g, k, f.dx, f.dy, f.dz, s, 1.0, f.seed);
        float frost = (float) envelope(s, 0, 4, 10, f.duration - h);
        k.disc(f.dx, f.destGround + 0.03, f.dz, 0, 1, 0, 1.4 * outCubic(ramp(0, 6, s)), FROST, FROST, 0.55f * frost, 0f,
                0.35, f.seed);
        FxKit.shockwave(g, f.dx, f.destGround, f.dz, s, 1.8, 10, 0.18, PALE, 0.6f, f.seed);
    }

    // 32. FROST_NOVA — a geada se junta nos pés e explode: três ondas de estacas de gelo irrompem
    //     inclinadas para fora até a borda da área, a névoa rola junto e as estacas se quebram no fim.
    private static void frostNova(FxFrame f, FxCanvas g, FxCanvas k) {
        double a = f.age, h = f.hit(0), s = a - h, gy = f.originGround;
        double charge = smooth(0, h, a);
        FxKit.converge(g, 0, gy + 0.6, 0, f.seed, f.count(16, 6), charge, 2.8, 2.0, 0.035, WHITE, ICE,
                (float) (1 - ramp(0, 2, s)));
        double frostR = s < 0 ? 0.6 + charge * 0.8 : lerp(1.4, 4.4, outQuart(s / 8));
        float frostA = (float) envelope(a, 0, h, f.duration - 16, f.duration);
        k.disc(0, gy + 0.03, 0, 0, 1, 0, frostR, FROST, FROST, 0.6f * frostA, 0.25f * frostA, 0.2, f.seed);
        g.groundGlow(0, gy + 0.04, 0, frostR, ICE, 0.22f * frostA, 0.3, f.seed);
        if (s < 0) return;
        FxKit.impactFlash(g, 0, gy + 0.6, 0, s, 1.2, WHITE, ICE, f.seed);
        FxKit.shockwave(g, 0, gy, 0, s, 4.8, 12, 0.45, PALE, 0.85f, f.seed);
        double breakT = 40;
        for (int ring = 0; ring < 3; ring++) {
            int n = NOVA_COUNTS[ring];
            double delay = ring * 2.2;
            for (int i = 0; i < n; i++) {
                long sd = f.seed + ring * 100L + i;
                double ang = TAU * i / n + signed(sd, 0, 4) * 0.2;
                double r = NOVA_RADII[ring] + signed(sd, 0, 5) * 0.3;
                double rise = outBack(ramp(delay, delay + 3, s));
                double hgt = (1.5 - ring * 0.3) * (0.7 + 0.5 * hash(sd, 0, 6)) * rise;
                double sb = s - breakT - hash(sd, 0, 7) * 6;
                float alive = (float) (1 - ramp(0, 1, sb));
                if (hgt < 0.02 || alive <= 0) {
                    if (sb >= 0) shatterSmall(f, g, k, Math.cos(ang) * r, gy + 0.4, Math.sin(ang) * r, sb, sd);
                    continue;
                }
                double lean = 0.55 + 0.2 * ring;
                double bx = Math.cos(ang) * r, bz = Math.sin(ang) * r;
                double tx = Math.cos(ang) * (r + hgt * lean), tz = Math.sin(ang) * (r + hgt * lean);
                crystal(g, k, bx, gy - 0.1, bz, tx, gy + hgt, tz, 0.16 + 0.05 * (2 - ring), alive, sd, a);
            }
        }
        k.puffs(0, gy + 0.3, 0, f.seed + 9, f.count(20, 8), s, 34, 4.6, 0.08, 0.3, 0.4, 1.4, FROST, MIST, 0.45f);
    }

    private static final int[] NOVA_COUNTS = {8, 12, 16};
    private static final double[] NOVA_RADII = {1.3, 2.5, 3.7};

    private static void shatterSmall(FxFrame f, FxCanvas g, FxCanvas k, double x, double y, double z, double s, long sd) {
        if (s > 16) return;
        k.sparks(x, y, z, sd, 4, s, 14, 0.16, 0, 1, 0, 0.8, 0.035, 0.04, 0.05, 1.0, ICE_BODY, ICE_DARK, 0.85f);
        g.sparks(x, y, z, sd + 1, 3, s, 10, 0.14, 0, 1, 0, 0.9, 0.03, 0.05, 0.015, 1.0, WHITE, ICE, 0.8f);
    }

    // 33. ICE_PRISON — estacas de gelo sobem do chão em volta da vítima e se curvam até as pontas se
    //     tocarem sobre a cabeça, fechando a gaiola; a geada sobe pelo chão e no fim tudo se quebra.
    private static void icePrison(FxFrame f, FxCanvas g, FxCanvas k) {
        double a = f.age, h = f.hit(0), s = a - h;
        double tx = f.dx, tz = f.dz, gy = f.destGround, top = f.dy + 1.4;
        double breakT = h + 17;
        double sb = a - breakT;
        if (a < 3) {
            double u = outCubic(ramp(0, 3, a));
            g.energyBeam(0, 0, 0, tx * u, f.dy * u, tz * u, 0.05, WHITE, ICE, 0.2f, 0.8f);
        }
        // a geada e as estacas só nascem quando o raio de gelo toca o alvo (a = 3)
        if (a >= 3) FxKit.impactFlash(g, tx, f.dy, tz, a - 3, 0.35, WHITE, ICE, f.seed + 5);
        float frost = (float) envelope(a, 3, 9, breakT, f.duration);
        k.disc(tx, gy + 0.03, tz, 0, 1, 0, 1.7 * outCubic(ramp(3, 11, a)), FROST, FROST, 0.6f * frost, 0.15f * frost,
                0.3, f.seed);
        int stakes = 8;
        double close = outBack(ramp(3, Math.max(h, 4), a));
        for (int i = 0; i < stakes; i++) {
            long sd = f.seed + i;
            double ang = TAU * i / stakes + signed(sd, 0, 8) * 0.12;
            double r = 1.0 + signed(sd, 0, 9) * 0.1;
            double bx = tx + Math.cos(ang) * r, bz = tz + Math.sin(ang) * r;
            double tipR = lerp(r * 1.1, 0.12, close);
            double tipY = lerp(gy + 0.3, top, close);
            double ex = tx + Math.cos(ang) * tipR, ez = tz + Math.sin(ang) * tipR;
            float alive = (float) (1 - ramp(0, 1, sb - hash(sd, 0, 10) * 3));
            if (alive <= 0) {
                shatterSmall(f, g, k, (bx + ex) * 0.5, (gy + tipY) * 0.5, (bz + ez) * 0.5, sb - hash(sd, 0, 10) * 3 - 1, sd);
                continue;
            }
            crystal(g, k, bx, gy - 0.05, bz, ex, tipY, ez, 0.17, alive * (float) ramp(3, 5, a), sd, a);
        }
        if (s >= 0) {
            FxKit.impactFlash(g, tx, top, tz, s, 0.6, WHITE, ICE, f.seed);
            g.ring(tx, f.dy, tz, 0, 1, 0, 0.95, 0.12, PALE, (float) (0.5 * envelope(s, 0, 2, 14, 18)), 0.5, f.seed, a * 0.05);
            k.puffs(tx, gy + 0.3, tz, f.seed + 3, f.count(8, 3), s, 26, 1.3, 0.2, 0.4, 0.3, 0.9, FROST, MIST, 0.4f);
        }
        if (sb >= 0) FxKit.impactFlash(g, tx, f.dy, tz, sb, 0.6, WHITE, ICE, f.seed + 1);
    }

    // 34. BLIZZARD — uma cobertura baixa de nuvens cobre a área, neve fustigada pelo vento risca o ar
    //     na diagonal, a geada toma o chão e, a cada golpe, uma estaca de gelo despenca.
    private static void blizzard(FxFrame f, FxCanvas g, FxCanvas k) {
        double a = f.age, gy = f.originGround, cy = gy + 7.5;
        float life = (float) envelope(a, 0, 10, f.duration - 14, f.duration);
        double windAng = hash(f.seed, 0, 11) * TAU;
        double wx = Math.cos(windAng), wz = Math.sin(windAng);
        for (int i = 0; i < f.count(20, 10); i++) {
            double x = FxKit.discX(f.seed, i, 7) + wx * a * 0.03, z = FxKit.discZ(f.seed, i, 7) + wz * a * 0.03;
            double r = (2.0 + 1.2 * hash(f.seed, i, 12)) * outCubic(ramp(0, 10, a - hash(f.seed, i, 13) * 5));
            k.glow(x, cy + signed(f.seed, i, 14) * 0.5, z, r, 0x8E9BA6, 0xC4CED6, 0.6f * life);
        }
        int flakes = f.count(90, 30);
        for (int i = 0; i < flakes; i++) {
            double ph = (a * (0.022 + 0.01 * hash(f.seed, i, 15)) + hash(f.seed, i, 16)) % 1.0;
            double x0 = FxKit.discX(f.seed, i + 200, 6.8), z0 = FxKit.discZ(f.seed, i + 200, 6.8);
            double drift = ph * 3.0;
            double x = x0 + wx * (drift - 1.5), z = z0 + wz * (drift - 1.5);
            double y = lerp(cy - 0.5, gy, ph);
            double sl = 0.35;
            float fa = life * (float) (Math.min(1, ph * 6) * Math.min(1, (1 - ph) * 6) * 0.8);
            k.beam(x - wx * sl, y + sl * 0.8, z - wz * sl, x, y, z, 0.012, 0.03, 0xF6FBFF, 0f, fa);
        }
        for (int gust = 0; gust < 3; gust++) {
            double ph = (a * 0.025 + gust / 3.0) % 1.0;
            double off = lerp(-6, 6, ph);
            double side = signed(f.seed, gust, 17) * 3;
            double y = gy + 0.6 + gust * 0.5;
            k.begin();
            for (int i = 0; i <= 10; i++) {
                double u = i / 10.0;
                double along = off - 3 + u * 3;
                double x = wx * along - wz * side + noise(f.seed + gust, u * 3 + a * 0.05) * 0.3;
                double z = wz * along + wx * side;
                k.point(x, y + Math.sin(u * 4 + a * 0.1) * 0.25, z, 0.45 * Math.sin(Math.PI * u), 0xF2F7FB,
                        (float) (0.22 * life * Math.sin(Math.PI * u) * Math.sin(Math.PI * ph)));
            }
            k.ribbon();
        }
        double frostR = 6.3 * outCubic(ramp(4, 24, a));
        k.disc(0, gy + 0.03, 0, 0, 1, 0, frostR, FROST, FROST, 0.5f * life, 0.15f * life, 0.15, f.seed);
        for (int i = 0; i < f.hitCount(); i++) {
            double s = a - f.hit(i);
            if (s < -5 || s > 26) continue;
            long sd = f.seed + i * 53L;
            double x = FxKit.discX(sd, 0, 5.5), z = FxKit.discZ(sd, 0, 5.5);
            if (s < 0) {
                double u = inQuad((s + 5) / 5);
                double y = lerp(cy, gy + 0.2, u);
                crystal(g, k, x - wx * 0.3, y + 1.3, z - wz * 0.3, x, y, z, 0.2, 1f, sd, a);
                continue;
            }
            float stuck = (float) (1 - ramp(10, 16, s));
            crystal(g, k, x - wx * 0.3, gy + 1.1, z - wz * 0.3, x, gy - 0.1, z, 0.2, stuck, sd, a);
            shatter(f, g, k, x, gy + 0.2, z, s, 0.7, sd);
        }
    }

    // 35. ABSOLUTE_ZERO — um cristal monumental se forma sobre a área puxando o calor (brasas quentes
    //     correm até ele e esfriam); no golpe ele se parte e a onda de frio congela até a borda,
    //     erguendo um anel de estacas.
    private static void absoluteZero(FxFrame f, FxCanvas g, FxCanvas k) {
        double a = f.age, h = f.hit(0), s = a - h, gy = f.originGround, cy = gy + 5.0;
        double form = smooth(0, h, a);
        float telegraph = (float) envelope(a, 0, 10, h, h + 4);
        g.groundRing(0, gy + 0.05, 0, 9.2, 0.25, ICE, 0.45f * telegraph, 0.5, f.seed, a * 0.01);
        FxKit.sigil(g, 0, gy + 0.05, 0, 3.5, ramp(0, 14, a), a * 0.02, ICE, PALE, 0.6f * telegraph, f.seed);
        if (s < 0) {
            FxKit.converge(g, 0, cy, 0, f.seed, f.count(14, 6), ramp(0, h * 0.6, a), 9.0, 2.5, 0.05, 0xFFE2B0, 0xFF8A3A,
                    0.8f);
            FxKit.converge(g, 0, cy, 0, f.seed + 1, f.count(14, 6), ramp(h * 0.4, h, a), 9.0, 2.5, 0.05, WHITE, ICE, 0.9f);
            double grow = outBack(form);
            double pulse = 0.5 + 0.5 * Math.sin(a * (0.2 + form * 0.6));
            crystal(g, k, 0, cy - 2.2 * grow, 0, 0, cy + 2.6 * grow, 0, 0.8 * grow + 0.02, 1f, f.seed, a);
            for (int c = 0; c < 5; c++) {
                double ang = TAU * c / 5 + 0.4;
                double l = (1.4 + 0.6 * hash(f.seed, c, 18)) * outBack(ramp(h * 0.2 + c * 3, h * 0.6 + c * 3, a));
                crystal(g, k, 0, cy - 0.6, 0, Math.cos(ang) * l * 0.8, cy + l * 0.9, Math.sin(ang) * l * 0.8, 0.35 * l / 2,
                        1f, f.seed + 10 + c, a);
            }
            g.glow(0, cy, 0, 1.5 + 1.5 * form, PALE, ICE, (float) ((0.25 + 0.35 * pulse) * form));
            k.disc(0, gy + 0.03, 0, 0, 1, 0, 2.5 * form, FROST, FROST, 0.5f, 0.1f, 0.2, f.seed);
            return;
        }
        shatter(f, g, k, 0, cy, 0, s, 3.0, f.seed);
        FxKit.impactFlash(g, 0, cy, 0, s, 3.0, WHITE, ICE, f.seed + 5);
        FxKit.shockwave(g, 0, gy, 0, s, 9.8, 14, 0.8, PALE, 0.9f, f.seed);
        double frostR = lerp(2.5, 9.6, outQuart(s / 10));
        float frostA = (float) envelope(s, 0, 2, f.duration - h - 12, f.duration - h);
        k.disc(0, gy + 0.03, 0, 0, 1, 0, frostR, FROST, FROST, 0.6f * frostA, 0.3f * frostA, 0.15, f.seed);
        g.groundGlow(0, gy + 0.04, 0, frostR, ICE, 0.25f * frostA, 0.3, f.seed);
        int n = f.count(18, 10);
        for (int i = 0; i < n; i++) {
            long sd = f.seed + 300 + i;
            double ang = TAU * i / n + signed(sd, 0, 19) * 0.15;
            double r = 8.3 + signed(sd, 0, 20) * 0.6;
            double rise = outBack(ramp(4 + hash(sd, 0, 21) * 3, 8 + hash(sd, 0, 21) * 3, s));
            double hgt = (1.6 + 1.0 * hash(sd, 0, 22)) * rise;
            if (hgt < 0.02) continue;
            double bx = Math.cos(ang) * r, bz = Math.sin(ang) * r;
            crystal(g, k, bx, gy - 0.1, bz, Math.cos(ang) * (r - hgt * 0.35), gy + hgt, Math.sin(ang) * (r - hgt * 0.35),
                    0.25, frostA, sd, a);
        }
        k.puffs(0, gy + 0.4, 0, f.seed + 6, f.count(24, 10), s, 40, 9.5, 0.06, 0.4, 0.6, 2.0, FROST, MIST, 0.5f);
    }

    // ---- Partículas (cliente) ------------------------------------------------------------------

    public static void tick(FxEmit e, int t) {
        switch (e.ability) {
            case ICE_SHARD -> {
                if (t == e.hit(0)) {
                    e.burst(ParticleTypes.ITEM_SNOWBALL, e.dx, e.dy, e.dz, 10, 0.3, 0.15);
                    e.burst(ParticleTypes.SNOWFLAKE, e.dx, e.dy, e.dz, 10, 0.4, 0.06);
                }
            }
            case FROST_NOVA -> {
                if (t == e.hit(0)) {
                    e.ring(ParticleTypes.SNOWFLAKE, 0, 0.3, 0, 0.8, 30, 0.3, 0.02);
                    e.groundDust(0, 0, 0, 16, 2.0, 0.2);
                }
                if (t == e.hit(0) + 40) e.area(ParticleTypes.ITEM_SNOWBALL, 0, 0.6, 0, 4, 16, 0.15);
            }
            case ICE_PRISON -> {
                if (t == e.hit(0)) e.burst(ParticleTypes.SNOWFLAKE, e.dx, e.dy, e.dz, 14, 0.7, 0.04);
                if (t == e.hit(0) + 17) e.burst(ParticleTypes.ITEM_SNOWBALL, e.dx, e.dy, e.dz, 14, 0.6, 0.15);
            }
            case BLIZZARD -> {
                if (t < e.duration - 14) e.area(ParticleTypes.SNOWFLAKE, 0, 5 + e.rnd() * 2, 0, 6.5, 4, -0.08);
            }
            case ABSOLUTE_ZERO -> {
                if (t < e.hit(0) && t % 3 == 0) e.area(ParticleTypes.SNOWFLAKE, 0, 0.2, 0, 9, 3, 0.05);
                if (t == e.hit(0)) {
                    e.ring(ParticleTypes.SNOWFLAKE, 0, 0.4, 0, 1.5, 48, 0.55, 0.03);
                    e.burst(ParticleTypes.ITEM_SNOWBALL, 0, 5.0, 0, 30, 1.5, 0.35);
                }
            }
            default -> { }
        }
    }
}
