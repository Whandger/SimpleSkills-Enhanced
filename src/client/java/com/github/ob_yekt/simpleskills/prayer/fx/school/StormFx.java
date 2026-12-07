package com.github.ob_yekt.simpleskills.prayer.fx.school;

import static com.github.ob_yekt.simpleskills.prayer.fx.FxMath.*;

import com.github.ob_yekt.simpleskills.prayer.fx.FxCanvas;
import com.github.ob_yekt.simpleskills.prayer.fx.FxEmit;
import com.github.ob_yekt.simpleskills.prayer.fx.FxFrame;
import com.github.ob_yekt.simpleskills.prayer.fx.FxKit;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleTypes;

/**
 * New Skill — Tempestade. Eletricidade é instantânea: nada de projétil voando; o raio aparece
 * inteiro, pisca de novo (re-descarga com outra forma) e deixa o ar e o chão marcados. Núcleo branco,
 * corpo azul elétrico, halo violeta; nuvens são matéria escura iluminada por dentro.
 */
public final class StormFx {
    static final int WHITE = 0xF4FBFF, ARC = 0xA8E4FF, BLUE = 0x4FA8FF, DEEP = 0x2D4BFF, VIOLET = 0x9C7BFF;
    static final int CLOUD = 0x1A1F2B, CLOUD_LIGHT = 0x3A4458, SCORCH = 0x15110D;

    private StormFx() { }

    public static void draw(FxFrame f, FxCanvas g, FxCanvas k) {
        switch (f.ability) {
            case SPARK -> arcStrike(f, g, k, 0.035, 3, 0.75f);
            case CHAIN_LIGHTNING -> arcStrike(f, g, k, 0.05, 4, 1f);
            case LIGHTNING_BOLT -> lightningBolt(f, g, k);
            case THUNDERSTORM -> thunderstorm(f, g, k);
            case STORM_JUDGMENT -> stormJudgment(f, g, k);
            default -> { }
        }
    }

    /** Re-descargas: cada uma tem forma própria e um flash curto. */
    private static final double[] RESTRIKES = {0, 2.5, 6.0};

    // 21/23. SPARK e CHAIN_LIGHTNING — arco instantâneo da mão ao alvo, com duas re-descargas de
    //        forma diferente, arcos rastejando pelo corpo do alvo e um estouro de faíscas.
    //        As conexões do Chain Lightning (entidades curtas) usam a mesma composição.
    private static void arcStrike(FxFrame f, FxCanvas g, FxCanvas k, double width, int branches, float power) {
        double a = f.age;
        double tx = f.dx, ty = f.dy, tz = f.dz;
        double len = f.reach();
        for (int r = 0; r < RESTRIKES.length; r++) {
            double s = a - RESTRIKES[r] - hash(f.seed, r, 1) * 1.2;
            if (s < 0 || s > 7) continue;
            float fa = (float) (flash(s, 0.25, 1.8) * (r == 0 ? 1 : 0.75)) * power;
            g.lightning(0, 0, 0, tx, ty, tz, f.seed + r * 7919L, len > 6 ? 5 : 4, 0.22, width, WHITE, BLUE, fa,
                    branches, 0.3);
        }
        float life = (float) (1 - smooth(4, 14, a));
        g.glow(0, 0, 0, 0.5, ARC, BLUE, 0.6f * life * power);
        g.glow(tx, ty, tz, 0.9, ARC, BLUE, 0.55f * life * power);
        FxKit.impactFlash(g, tx, ty, tz, a, 0.55 * power, WHITE, BLUE, f.seed);
        g.sparks(tx, ty, tz, f.seed + 3, f.count(16, 6), a, 12, 0.3, 0, 0, 0, 1, 0.04, 0.1, 0.022, 1.3, WHITE, BLUE, power);
        // arcos curtos rastejando pelo alvo (a forma muda a cada 2 ticks: crepitar, sem piscar)
        float crawl = (float) envelope(a, 0, 1, 8, 16);
        for (int c = 0; c < 3; c++) {
            long sd = f.seed + c * 31L + (long) (a / 2);
            double ax = tx + signed(sd, 0, 2) * 0.45, ay = ty + signed(sd, 0, 3) * 0.7, az = tz + signed(sd, 0, 4) * 0.45;
            double bx = tx + signed(sd, 0, 5) * 0.45, by = ty + signed(sd, 0, 6) * 0.7, bz = tz + signed(sd, 0, 7) * 0.45;
            g.lightning(ax, ay, az, bx, by, bz, sd, 2, 0.4, 0.015, WHITE, ARC, crawl * 0.8f * power, 0, 0);
        }
    }

    // 22. LIGHTNING_BOLT — a mão crepita enquanto a carga se acumula; pouco antes do golpe uma célula
    //     de nuvem escura se forma sobre o alvo, um líder fraco desce e no tick do golpe o raio
    //     principal cai do céu, re-descarrega duas vezes e deixa o chão queimado.
    private static void lightningBolt(FxFrame f, FxCanvas g, FxCanvas k) {
        double a = f.age, h = f.hit(0), s = a - h;
        double tx = f.dx, ty = f.dy, tz = f.dz, gy = f.destGround, skyY = ty + 13;
        double arrive = Math.max(1.0, h - 3);
        float pre = (float) envelope(a, 0, 3, h, h + 2);
        for (int c = 0; c < 2; c++) {
            long sd = f.seed + c * 13L + (long) (a / 2);
            g.lightning(f.hx, f.hy, f.hz, f.hx + signed(sd, 0, 1) * 0.5, f.hy + signed(sd, 0, 2) * 0.5,
                    f.hz + signed(sd, 0, 3) * 0.5, sd, 2, 0.45, 0.012, WHITE, ARC, pre * 0.8f, 0, 0);
        }
        g.glow(f.hx, f.hy, f.hz, 0.35, ARC, BLUE, 0.6f * pre);
        // a nuvem só se forma pouco antes do golpe e se desfaz depois dele
        float cloud = (float) envelope(a, arrive - 0.5, h + 1, h + 6, f.duration);
        for (int i = 0; i < f.count(10, 5); i++) {
            double x = tx + signed(f.seed, i, 4) * 2.2, z = tz + signed(f.seed, i, 5) * 2.2;
            double y = skyY + signed(f.seed, i, 6) * 0.4;
            double r = (1.2 + 0.8 * hash(f.seed, i, 7)) * outCubic(ramp(arrive - 0.5, h + 2, a - i * 0.15));
            k.glow(x, y, z, r, CLOUD, CLOUD_LIGHT, 0.7f * cloud);
            double inner = Math.max(flash(a - arrive - hash(f.seed, i, 8) * 3, 0.3, 1.2), flash(s, 0.2, 2.5));
            g.glow(x, y - 0.2, z, r * 0.8, ARC, DEEP, (float) (0.35 * inner * cloud));
        }
        if (s > -1.5 && s < 0) {
            double u = ramp(-1.5, 0, s);
            g.lightning(tx, skyY, tz, tx, lerp(skyY, ty, u), tz, f.seed + (long) (a * 1.5), 3, 0.3, 0.02, ARC, BLUE, 0.4f, 0, 0);
        }
        if (s < 0) return;
        for (int r = 0; r < RESTRIKES.length; r++) {
            double rs = s - RESTRIKES[r];
            if (rs < 0 || rs > 8) continue;
            float fa = (float) flash(rs, 0.2, r == 0 ? 2.6 : 1.6);
            g.lightning(tx + signed(f.seed, r, 9) * 0.8, skyY, tz + signed(f.seed, r, 10) * 0.8, tx, ty, tz,
                    f.seed + r * 104729L, 5, 0.2, 0.12, WHITE, BLUE, fa, 4, 0.28);
        }
        FxKit.impactFlash(g, tx, ty, tz, s, 1.6, WHITE, BLUE, f.seed);
        g.glow(tx, skyY, tz, 4, ARC, DEEP, (float) (0.5 * flash(s, 0.3, 3)));
        FxKit.shockwave(g, tx, gy, tz, s, 3.0, 10, 0.35, ARC, 0.85f, f.seed);
        k.disc(tx, gy + 0.03, tz, 0, 1, 0, 1.3, SCORCH, SCORCH, 0.75f * (float) envelope(s, 0, 1, 6, f.duration - h),
                0f, 0.3, f.seed);
        g.groundGlow(tx, gy + 0.04, tz, 1.4, BLUE, (float) (0.5 * Math.exp(-s / 4)), 0.4, f.seed);
        g.sparks(tx, ty, tz, f.seed + 11, f.count(26, 10), s, 14, 0.4, 0, 1, 0, 0.8, 0.03, 0.08, 0.025, 1.4, WHITE, BLUE, 1f);
        FxKit.smoke(k, tx, gy + 0.1, tz, f.seed + 12, f.count(6, 3), s, 22, 0.8, 1.2, 0.2, 0.7, 0x2A2A2E, 0x55555C, 0.4f);
    }

    // 24. THUNDERSTORM — uma célula de tempestade cobre a área, piscando por dentro, e dez raios
    //     caem em pontos espalhados, cada um no tick do seu golpe; no fim a nuvem se dissipa.
    private static void thunderstorm(FxFrame f, FxCanvas g, FxCanvas k) {
        double a = f.age, gy = f.originGround, cy = gy + 13;
        float cloud = (float) envelope(a, 0, 10, f.duration - 18, f.duration);
        double drift = a * 0.004;
        int puffs = f.count(26, 12);
        for (int i = 0; i < puffs; i++) {
            double x0 = FxKit.discX(f.seed, i, 10), z0 = FxKit.discZ(f.seed, i, 10);
            double c = Math.cos(drift), sn = Math.sin(drift);
            double x = x0 * c - z0 * sn, z = x0 * sn + z0 * c;
            double y = cy + signed(f.seed, i, 12) * 0.7;
            double disperse = smooth(f.duration - 20, f.duration, a) * 3;
            double r = (2.0 + 1.4 * hash(f.seed, i, 13)) * outCubic(ramp(0, 10, a - hash(f.seed, i, 14) * 4));
            k.glow(x * (1 + disperse * 0.1), y + disperse * 0.5, z * (1 + disperse * 0.1), r, CLOUD, CLOUD_LIGHT,
                    0.72f * cloud);
            double inner = flash(a - 3 - hash(f.seed, i, 15) * (f.duration - 20), 0.3, 1.5);
            for (int hIdx = 0; hIdx < f.hitCount(); hIdx++) {
                double hs = a - f.hit(hIdx);
                if (hs > -1 && hs < 6) {
                    double bx = FxKit.discX(f.seed, 100 + hIdx, 8.5), bz = FxKit.discZ(f.seed, 100 + hIdx, 8.5);
                    double d2 = (bx - x) * (bx - x) + (bz - z) * (bz - z);
                    inner = Math.max(inner, flash(hs, 0.2, 2.0) * Math.exp(-d2 / 30));
                }
            }
            g.glow(x, y - 0.4, z, r * 0.9, ARC, DEEP, (float) (0.4 * inner * cloud));
        }
        for (int i = 0; i < f.hitCount(); i++) {
            double s = a - f.hit(i);
            if (s < -1 || s > 30) continue;
            double x = FxKit.discX(f.seed, 100 + i, 8.5), z = FxKit.discZ(f.seed, 100 + i, 8.5);
            if (s < 0) {
                g.lightning(x * 0.7, cy - 0.5, z * 0.7, x, lerp(cy, gy, s + 1), z, f.seed + i * 3L, 3, 0.3, 0.02, ARC,
                        BLUE, 0.3f, 0, 0);
                continue;
            }
            for (int r = 0; r < 2; r++) {
                double rs = s - r * 2.5;
                if (rs < 0 || rs > 7) continue;
                g.lightning(x * 0.7, cy - 0.5, z * 0.7, x, gy, z, f.seed + i * 977L + r, 5, 0.22, 0.09, WHITE, BLUE,
                        (float) flash(rs, 0.2, 2.0), 3, 0.25);
            }
            FxKit.impactFlash(g, x, gy + 0.3, z, s, 1.1, WHITE, BLUE, f.seed + i);
            FxKit.shockwave(g, x, gy, z, s, 2.2, 9, 0.25, ARC, 0.75f, f.seed + i);
            k.disc(x, gy + 0.03, z, 0, 1, 0, 1.0, SCORCH, SCORCH, 0.7f * (float) envelope(s, 0, 1, 14, 30), 0f, 0.3,
                    f.seed + i);
            g.sparks(x, gy + 0.1, z, f.seed + i * 7L, f.count(12, 5), s, 12, 0.32, 0, 1, 0, 0.7, 0.035, 0.08, 0.022,
                    1.3, WHITE, BLUE, 0.9f);
        }
    }

    // 25. STORM_JUDGMENT — um selo elétrico se abre no céu e carrega com arcos que correm pelos anéis;
    //     o veredito é um único raio colossal que, ao tocar o chão, se divide em arcos até a borda.
    private static void stormJudgment(FxFrame f, FxCanvas g, FxCanvas k) {
        double a = f.age, h = f.hit(0), s = a - h, gy = f.originGround, sy = gy + 12;
        double charge = smooth(0, h, a);
        float seal = (float) envelope(a, 0, 10, h + 2, h + 16);
        FxKit.sigil(g, 0, sy, 0, 5.2, ramp(0, 10, a), a * (0.02 + charge * 0.08), BLUE, ARC, 0.85f * seal, f.seed);
        g.glow(0, sy, 0, 5, BLUE, DEEP, 0.22f * seal);
        g.groundRing(0, gy + 0.05, 0, 9.4, 0.2, BLUE, 0.4f * (float) envelope(a, 0, 8, h + 10, h + 30), 0.55, f.seed, 0);
        int arcs = 2 + (int) (charge * 5);
        for (int c = 0; c < arcs; c++) {
            long sd = f.seed + c * 17L + (long) (a / 1.5);
            double a0 = hash(sd, 0, 1) * TAU, a1 = a0 + 0.6 + hash(sd, 0, 2) * 1.2;
            double r = 5.2 * (0.55 + 0.45 * hash(sd, 0, 3));
            g.lightning(Math.cos(a0) * r, sy, Math.sin(a0) * r, Math.cos(a1) * r, sy, Math.sin(a1) * r, sd, 3, 0.3,
                    0.025, WHITE, BLUE, seal * 0.8f, 0, 0);
        }
        FxKit.converge(g, 0, sy, 0, f.seed, f.count(16, 6), charge, 5.0, 2.0, 0.05, WHITE, BLUE, 0.9f * seal);
        g.orb(0, sy, 0, 0.15 + 0.45 * inQuad(charge), WHITE, BLUE, seal);
        if (s < 0) return;
        for (int r = 0; r < RESTRIKES.length; r++) {
            double rs = s - RESTRIKES[r];
            if (rs < 0 || rs > 9) continue;
            g.lightning(0, sy, 0, 0, gy, 0, f.seed + 31 + r, 5, 0.16, 0.3, WHITE, BLUE,
                    (float) flash(rs, 0.2, r == 0 ? 3.2 : 1.8), 6, 0.35);
        }
        float ground = (float) envelope(s, 0, 1, 8, 26);
        for (int c = 0; c < 9; c++) {
            double ang = TAU * c / 9 + signed(f.seed, c, 4) * 0.25;
            double len = 9.0 * outQuart(s / 5) * (0.75 + 0.25 * hash(f.seed, c, 5));
            g.lightning(0, gy + 0.05, 0, Math.cos(ang) * len, gy + 0.05, Math.sin(ang) * len,
                    f.seed + c * 11L + (long) (s / 3), 4, 0.2, 0.06, WHITE, BLUE, ground, 2, 0.3);
        }
        FxKit.impactFlash(g, 0, gy + 0.6, 0, s, 3.2, WHITE, BLUE, f.seed);
        FxKit.shockwave(g, 0, gy, 0, s, 9.6, 14, 0.8, ARC, 0.9f, f.seed);
        FxKit.shockwave(g, 0, gy, 0, s - 3, 7.0, 18, 0.35, VIOLET, 0.6f, f.seed + 1);
        k.disc(0, gy + 0.03, 0, 0, 1, 0, 3.2, SCORCH, SCORCH, 0.75f * (float) envelope(s, 0, 1, 20, f.duration - h),
                0f, 0.3, f.seed);
        g.sparks(0, gy + 0.3, 0, f.seed + 41, f.count(50, 16), s, 22, 0.55, 0, 1, 0, 0.7, 0.03, 0.06, 0.03, 1.5,
                WHITE, BLUE, 1f);
        FxKit.smoke(k, 0, gy + 0.2, 0, f.seed + 42, f.count(14, 6), s, 36, 3.5, 2.0, 0.4, 1.6, 0x26262C, 0x4E4E56, 0.5f);
    }

    // ---- Partículas (cliente) ------------------------------------------------------------------

    public static void tick(FxEmit e, int t) {
        switch (e.ability) {
            case SPARK, CHAIN_LIGHTNING -> {
                if (t == 0) e.burst(ParticleTypes.ELECTRIC_SPARK, e.dx, e.dy, e.dz, 10, 0.3, 0.25);
                if (t == 3) e.burst(ParticleTypes.ELECTRIC_SPARK, e.dx, e.dy, e.dz, 5, 0.4, 0.15);
            }
            case LIGHTNING_BOLT -> {
                if (t < e.hit(0) && t % 2 == 0) e.burst(ParticleTypes.ELECTRIC_SPARK, e.hx, e.hy, e.hz, 2, 0.15, 0.1);
                if (t == e.hit(0)) {
                    e.burst(ParticleTypes.ELECTRIC_SPARK, e.dx, e.dy, e.dz, 24, 0.6, 0.4);
                    e.groundDust(e.dx, e.dy - 0.9, e.dz, 14, 1.0, 0.25);
                    e.at(ColorParticleOption.create(ParticleTypes.FLASH, 0xFFD8F0FF), e.dx, e.dy, e.dz, 0, 0, 0);
                }
                if (t == e.hit(0) + 3) e.burst(ParticleTypes.SMOKE, e.dx, e.dy - 0.6, e.dz, 6, 0.5, 0.04);
            }
            case THUNDERSTORM -> {
                for (int i = 0; i < e.hitCount(); i++) {
                    if (e.hit(i) != t) continue;
                    double x = FxKit.discX(e.seed, 100 + i, 8.5), z = FxKit.discZ(e.seed, 100 + i, 8.5);
                    e.burst(ParticleTypes.ELECTRIC_SPARK, x, 0.3, z, 14, 0.5, 0.35);
                    e.groundDust(x, 0, z, 8, 0.8, 0.2);
                }
            }
            case STORM_JUDGMENT -> {
                if (t == e.hit(0)) {
                    e.ring(ParticleTypes.ELECTRIC_SPARK, 0, 0.2, 0, 1.0, 40, 0.6, 0.15);
                    e.groundDust(0, 0, 0, 40, 3.0, 0.35);
                    e.at(ColorParticleOption.create(ParticleTypes.FLASH, 0xFFD8F0FF), 0, 1.0, 0, 0, 0, 0);
                }
            }
            default -> { }
        }
    }
}
