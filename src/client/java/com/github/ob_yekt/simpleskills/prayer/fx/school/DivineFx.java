package com.github.ob_yekt.simpleskills.prayer.fx.school;

import static com.github.ob_yekt.simpleskills.prayer.fx.FxMath.*;

import com.github.ob_yekt.simpleskills.prayer.fx.FxCanvas;
import com.github.ob_yekt.simpleskills.prayer.fx.FxEmit;
import com.github.ob_yekt.simpleskills.prayer.fx.FxFrame;
import com.github.ob_yekt.simpleskills.prayer.fx.FxKit;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleTypes;

/**
 * New Skill — Divino. Luz sagrada é energia que desce e consagra: núcleo branco, corpo dourado,
 * borda âmbar quente; formas verticais (colunas, raios do céu) e selos circulares que assentam.
 */
public final class DivineFx {
    static final int WHITE = 0xFFFFFF, CREAM = 0xFFF6DC, GOLD = 0xFFDD8A, AMBER = 0xFFB347, WARM = 0xF07A22;
    static final int DUST = 0x8A7A62, DUST_LIGHT = 0xC9BBA3;

    private DivineFx() { }

    public static void draw(FxFrame f, FxCanvas g, FxCanvas k) {
        switch (f.ability) {
            case LIGHT_ORB -> lightOrb(f, g);
            case DIVINE_HEALING -> divineHealing(f, g);
            case HOLY_BOLT -> holyBolt(f, g);
            case PURIFICATION -> purification(f, g, k);
            case DIVINE_PROTECTION -> divineProtection(f, g);
            case SANCTUARY -> sanctuary(f, g);
            case DIVINE_SMITE -> divineSmite(f, g, k);
            case RADIANT_NOVA -> radiantNova(f, g);
            case SACRED_HEALING -> sacredHealing(f, g, k);
            case CELESTIAL_WRATH -> celestialWrath(f, g, k);
            case HOLY_CONVERGENCE -> holyConvergence(f, g, k);
            case SPEARS_OF_LIGHT -> spearsOfLight(f, g);
            case ASTRAL_ALIGNMENT -> astralAlignment(f, g, k);
            default -> { }
        }
    }

    // 1. LIGHT_ORB — um pequeno sol se acende sobre a cabeça, três centelhas o orbitam e ele desce
    //    até os olhos, onde se dissolve num lampejo (o buff é visão noturna).
    private static void lightOrb(FxFrame f, FxCanvas g) {
        double a = f.age;
        float life = (float) envelope(a, 0, 5, 24, f.duration);
        FxKit.sigil(g, 0, f.originGround + 0.04, 0, 0.95, ramp(0, 7, a), a * 0.04, GOLD, CREAM, 0.5f * life, f.seed);
        double descend = smooth(18, 28, a);
        double ox = 0, oy = lerp(2.45, 1.62, descend), oz = 0;
        double size = 0.17 * outBack(ramp(1, 9, a)) * (1 - 0.7 * smooth(26, 31, a))
                * (1 + 0.08 * noise(f.seed, a * 0.6));
        float orbA = (float) (1 - smooth(27, 33, a));
        g.orb(ox, oy, oz, size, WHITE, GOLD, orbA);
        g.flare(ox, oy, oz, size * 3.2, a * 0.04, CREAM, AMBER, 0.5f * orbA);
        for (int i = 0; i < 3; i++) {
            double ph = a * 0.22 + i * TAU / 3, tilt = 0.35 * signed(f.seed, i, 1);
            double r = 0.42 * (1 - descend * 0.6);
            double cx = ox + Math.cos(ph) * r, cy = oy + Math.sin(ph * 1.3) * tilt, cz = oz + Math.sin(ph) * r;
            g.begin();
            for (int s = 0; s < 8; s++) {
                double back = ph - s * 0.11;
                double u = 1 - s / 7.0;
                g.point(ox + Math.cos(back) * r, oy + Math.sin(back * 1.3) * tilt, oz + Math.sin(back) * r,
                        0.035 * u, GOLD, (float) (0.8 * u * orbA));
            }
            g.ribbon();
            g.glow(cx, cy, cz, 0.07, WHITE, GOLD, orbA);
        }
        FxKit.impactFlash(g, 0, 1.62, 0, a - 30, 0.55, WHITE, GOLD, f.seed);
    }

    // 2. DIVINE_HEALING — pétalas de luz sobem em espiral ao redor do corpo a partir de um disco
    //    quente no chão e se fecham num pulso suave no peito.
    private static void divineHealing(FxFrame f, FxCanvas g) {
        double a = f.age, gy = f.originGround + 0.03;
        float life = (float) envelope(a, 0, 6, 26, f.duration);
        g.groundGlow(0, gy, 0, 1.25, AMBER, 0.42f * life, 0.25, f.seed);
        g.groundRing(0, gy + 0.02, 0, 1.05 * outBack(ramp(0, 8, a)), 0.05, GOLD, 0.65f * life, 0.35, f.seed, a * 0.05);
        for (int p = 0; p < 5; p++) {
            double start = p * 2.2 + hash(f.seed, p, 2) * 2;
            double grow = smooth(start, start + 14, a);
            if (grow <= 0) continue;
            double base = hash(f.seed, p, 3) * TAU;
            g.begin();
            int pts = 12;
            for (int s = 0; s < pts; s++) {
                double u = s / (double) (pts - 1) * grow;
                double ang = base + u * 2.6;
                double r = 0.62 - 0.32 * u + 0.05 * noise(f.seed + p, a * 0.2 + u * 3);
                double w = 0.11 * Math.sin(Math.PI * Math.min(1, u / Math.max(grow, 0.01))) + 0.01;
                g.point(Math.cos(ang) * r, gy + u * 2.0, Math.sin(ang) * r, w,
                        mixColor(AMBER, CREAM, u), (float) (0.75 * life * (0.4 + 0.6 * u)));
            }
            g.ribbon();
        }
        for (int i = 0; i < f.count(16, 6); i++) {
            double ph = ramp(0, 30, a - hash(f.seed, i, 4) * 12);
            if (ph <= 0 || ph >= 1) continue;
            double ang = hash(f.seed, i, 5) * TAU + ph * 4;
            double r = 0.75 * (1 - ph * 0.5);
            g.glow(Math.cos(ang) * r, gy + ph * 2.2, Math.sin(ang) * r, 0.06, WHITE, GOLD,
                    (float) (Math.sin(Math.PI * ph) * 0.9));
        }
        double pulse = flash(a - 24, 1.5, 5);
        g.glow(0, 1.15, 0, 0.9 + 0.5 * outCubic((a - 24) / 10), CREAM, GOLD, (float) (0.55 * pulse));
    }

    // 3. HOLY_BOLT — lanças de luz saem da mão em sequência, sobem num arco e mergulham no alvo,
    //    cada uma no tick exato do seu golpe, com estrela de contato e faíscas douradas; depois do
    //    primeiro golpe um halo coroa o alvo.
    private static void holyBolt(FxFrame f, FxCanvas g) {
        double a = f.age;
        double tx = f.dx, ty = f.dy, tz = f.dz, gy = f.destGround;
        int hits = f.hitCount();
        double first = f.hit(0), last = f.hit(hits - 1);
        double len = f.reach();
        // Cada lança nasce na mão, sobe num arco e mergulha no alvo exatamente no tick do golpe.
        // Nada aparece no alvo antes da primeira lança chegar.
        for (int i = 0; i < hits; i++) {
            double h = f.hit(i), s = a - h;
            double travel = Math.max(1.2, Math.min(h, 3.0));
            if (s < -travel || s > 12) continue;
            double launch = s + travel;
            FxKit.impactFlash(g, 0, 0, 0, launch, 0.22, WHITE, GOLD, f.seed + 40 + i);
            double jx = signed(f.seed, i, 6) * 0.3, jz = signed(f.seed, i, 7) * 0.3;
            double ex = tx + jx, ey = ty + signed(f.seed, i, 9) * 0.25, ez = tz + jz;
            double side = signed(f.seed, i, 8) * (0.6 + len * 0.12);
            double sideX = -tz / Math.max(0.1, len) * side, sideZ = tx / Math.max(0.1, len) * side;
            double cx = tx * 0.5 + sideX, cy = Math.max(0, ty) * 0.5 + 1.6 + len * 0.22, cz = tz * 0.5 + sideZ;
            if (s < 0) {
                double u = ramp(0, travel, launch);
                u = 0.35 * u + 0.65 * u * u;
                double hx = FxKit.bez(0, cx, ex, u), hy = FxKit.bez(0, cy, ey, u), hz = FxKit.bez(0, cz, ez, u);
                FxKit.arcTrail(g, 0, 0, 0, cx, cy, cz, ex, ey, ez, Math.max(0, u - 0.4), u, 0.16, WHITE, GOLD, 0.9f);
                g.orb(hx, hy, hz, 0.12, WHITE, GOLD, 1f);
                g.glow(hx, hy, hz, 0.55, GOLD, AMBER, 0.45f);
                continue;
            }
            // rastro fantasma dissolvendo depois do golpe
            float ghost = (float) Math.exp(-s / 2.2);
            FxKit.arcTrail(g, 0, 0, 0, cx, cy, cz, ex, ey, ez, 0.45, 1.0, 0.12 * ghost + 0.02, CREAM, GOLD, 0.6f * ghost);
            FxKit.impactFlash(g, ex, ey, ez, s, 0.45, WHITE, GOLD, f.seed + i);
            g.sparks(ex, ey, ez, f.seed + i * 13L, f.count(7, 3), s, 9, 0.22, 0, 1, 0, 0.85, 0.03, 0.12,
                    0.025, 1.6, WHITE, AMBER, 0.9f);
        }
        // halo que coroa o alvo depois do primeiro golpe
        float haloA = (float) envelope(a, first, first + 2, last + 2, last + 12);
        double hy = ty + 1.6;
        g.ring(tx, hy, tz, 0, 1, 0, 0.75 * outBack(ramp(first, first + 4, a)), 0.06, GOLD, 0.7f * haloA, 0.3, f.seed, a * 0.12);
        g.ring(tx, hy + 0.02, tz, 0, 1, 0, 0.5, 0.03, CREAM, 0.55f * haloA, 0.5, f.seed + 3, -a * 0.2);
        g.glow(tx, hy, tz, 0.8, GOLD, AMBER, 0.22f * haloA);
        double fs = a - first;
        FxKit.shockwave(g, tx, gy, tz, fs, 2.2, 14, 0.18, GOLD, 0.55f, f.seed);
        g.groundGlow(tx, gy + 0.03, tz, 1.4, AMBER, (float) (0.35 * envelope(a, first, first + 2, last, last + 18)),
                0.3, f.seed);
    }

    // 4. PURIFICATION — um anel de luz varre o corpo dos pés à cabeça arrancando fiapos de sombra,
    //    que se desfazem em brasas douradas; termina com uma coroa de luz sobre a cabeça.
    private static void purification(FxFrame f, FxCanvas g, FxCanvas k) {
        double a = f.age, gy = f.originGround;
        double sweep = smooth(3, 30, a);
        double ry = gy + sweep * 2.3;
        float ringA = (float) envelope(a, 2, 5, 30, 36);
        g.ring(0, ry, 0, 0, 1, 0, 0.78, 0.12, GOLD, 0.8f * ringA, 0.35, f.seed, a * 0.1);
        g.ring(0, ry, 0, 0, 1, 0, 0.74, 0.03, WHITE, ringA, 0.2, f.seed + 1, -a * 0.1);
        for (int c = 0; c < 18; c++) {
            double ang = TAU * c / 18 + a * 0.03;
            double len = 0.45 + 0.25 * hash(f.seed, c, 10);
            double x = Math.cos(ang) * 0.76, z = Math.sin(ang) * 0.76;
            g.beam(x, ry - len, z, x, ry, z, 0.04, 0.04, GOLD, 0f, 0.45f * ringA);
        }
        // fiapos de sombra presos ao corpo, liberados quando o anel passa por eles
        for (int i = 0; i < f.count(12, 6); i++) {
            double h = gy + 0.2 + hash(f.seed, i, 11) * 1.8;
            double ang = hash(f.seed, i, 12) * TAU;
            double release = 3 + smooth(gy, gy + 2.3, h) * 27; // tick em que o anel chega
            double s = a - release;
            double px = Math.cos(ang) * 0.32, pz = Math.sin(ang) * 0.32;
            if (s < 0) {
                float wa = (float) (0.55 * ramp(0, 4, a));
                k.glow(px, h, pz, 0.16 + 0.04 * noise(f.seed + i, a * 0.3), 0x1A0B24, 0x2B1838, wa);
                continue;
            }
            double u = ramp(0, 14, s);
            double ox = px + Math.cos(ang) * u * 0.9, oy = h + u * 0.9, oz = pz + Math.sin(ang) * u * 0.9;
            k.glow(ox, oy, oz, 0.16 + u * 0.12, 0x1A0B24, 0x3B2A48, (float) (0.55 * (1 - u)));
            g.sparks(ox, oy, oz, f.seed + i * 7L, 3, s, 10, 0.06, 0, 1, 0, 0.9, -0.004, 0.05, 0.02, 1.4,
                    CREAM, AMBER, (float) (0.8 * (1 - u * 0.5)));
        }
        double crown = envelope(a, 28, 33, 38, f.duration);
        g.glow(0, gy + 2.45, 0, 0.8, CREAM, GOLD, (float) (0.4 * crown));
        g.ring(0, gy + 2.35, 0, 0, 1, 0, 0.32 * outBack(ramp(28, 33, a)), 0.05, WHITE, (float) (0.8 * crown), 0.2,
                f.seed, a * 0.08);
    }

    // 5. DIVINE_PROTECTION — uma redoma de luz cresce do chão para cima em faixas, cintila enquanto
    //    o buff vale e se desfaz em centelhas subindo; três halos inclinados orbitam o portador.
    private static void divineProtection(FxFrame f, FxCanvas g) {
        double a = f.age, gy = f.originGround;
        double build = smooth(0, 12, a);
        float life = (float) envelope(a, 0, 8, f.duration - 18, f.duration);
        double cy = gy + 0.95, rx = 1.25, ry = 1.4;
        FxKit.sigil(g, 0, gy + 0.04, 0, 1.45, ramp(0, 8, a), a * 0.03, GOLD, CREAM, 0.6f * life, f.seed);
        // faixas de latitude que aparecem de baixo para cima
        for (int l = 0; l < 6; l++) {
            double lat = -0.75 + l * 0.33;
            double y = cy + Math.sin(lat) * ry;
            double reveal = smooth(l / 6.0, l / 6.0 + 0.25, build);
            double shimmer = 0.55 + 0.45 * Math.sin(a * 0.25 - l * 0.9);
            g.ring(0, y, 0, 0, 1, 0, Math.cos(lat) * rx, 0.05, GOLD, (float) (0.5 * reveal * shimmer * life), 0.5,
                    f.seed + l, a * 0.02 * (l % 2 == 0 ? 1 : -1));
        }
        // meridianos
        for (int m = 0; m < 8; m++) {
            double th = TAU * m / 8 + a * 0.01;
            g.begin();
            for (int s = 0; s <= 10; s++) {
                double lat = -0.75 + 1.75 * s / 10.0;
                double reveal = smooth(s / 10.0 - 0.1, s / 10.0 + 0.1, build);
                g.point(Math.cos(th) * Math.cos(lat) * rx, cy + Math.sin(lat) * ry, Math.sin(th) * Math.cos(lat) * rx,
                        0.035, CREAM, (float) (0.35 * reveal * life));
            }
            g.ribbon();
        }
        // pulso de ativação
        double pulse = flash(a - 11, 1, 4);
        g.glow(0, cy, 0, 2.2, CREAM, GOLD, (float) (0.4 * pulse));
        for (int h = 0; h < 3; h++) {
            double tilt = 0.5 + 0.25 * h;
            double nx = Math.cos(a * 0.03 + h * 2.1) * tilt, nz = Math.sin(a * 0.03 + h * 2.1) * tilt;
            g.ring(0, cy + 0.1 * h, 0, nx, 1, nz, 0.9 + 0.12 * h, 0.03, WHITE, 0.55f * life * (float) build, 0.6,
                    f.seed + 20 + h, a * 0.15);
        }
        double end = a - (f.duration - 18);
        if (end > 0) {
            g.sparks(0, cy, 0, f.seed + 99, f.count(26, 10), end, 16, 0.05, 0, 1, 0, 0.75, -0.003, 0.04, 0.025, 2.2,
                    WHITE, AMBER, 0.85f);
        }
    }

    // 6. SANCTUARY — uma onda consagra o chão até o raio da cura (12 blocos), deixando a borda viva;
    //    no centro um selo gira e oito colunas de luz se erguem ao redor, com motes subindo pela área.
    private static void sanctuary(FxFrame f, FxCanvas g) {
        double a = f.age, gy = f.originGround + 0.05;
        float life = (float) envelope(a, 0, 4, f.duration - 20, f.duration);
        FxKit.shockwave(g, 0, gy, 0, a, 12, 22, 0.55, GOLD, 0.85f, f.seed);
        g.groundRing(0, gy, 0, 12, 0.22, AMBER, 0.32f * life * (float) smooth(14, 22, a), 0.55, f.seed + 5, a * 0.01);
        FxKit.sigil(g, 0, gy, 0, 3.2, ramp(2, 14, a), a * 0.02, GOLD, CREAM, 0.7f * life, f.seed);
        g.groundRing(0, gy, 0, 6.5, 0.08, GOLD, 0.35f * life * (float) smooth(8, 16, a), 0.6, f.seed + 6, -a * 0.015);
        for (int p = 0; p < 8; p++) {
            double ang = TAU * p / 8 + hash(f.seed, 0, 20) * TAU;
            double x = Math.cos(ang) * 8.5, z = Math.sin(ang) * 8.5;
            double start = 6 + p * 1.7;
            double rise = outCubic(ramp(start, start + 8, a));
            float pa = (float) (life * rise * (0.75 + 0.25 * noise(f.seed + p, a * 0.15)));
            double top = gy + 5.5 * rise;
            g.energyBeam(x, gy, z, x, top, z, 0.16, CREAM, GOLD, pa * 0.8f, 0f);
            g.glow(x, gy + 0.1, z, 0.9, GOLD, AMBER, pa * 0.4f);
        }
        int motes = f.count(40, 14);
        for (int i = 0; i < motes; i++) {
            double ph = (a * 0.018 + hash(f.seed, i, 21)) % 1.0;
            double x = FxKit.discX(f.seed, i, 11), z = FxKit.discZ(f.seed, i, 11);
            g.glow(x, gy + ph * 3.0, z, 0.08, WHITE, GOLD, (float) (life * Math.sin(Math.PI * ph) * 0.8));
        }
    }

    // 7. DIVINE_SMITE — um selo se fecha sobre o alvo puxando a luz (antecipação), um pilar maciço
    //    cai no tick do golpe, racha o chão em linhas de luz e deixa poeira e brasas.
    private static void divineSmite(FxFrame f, FxCanvas g, FxCanvas k) {
        double a = f.age, h = f.hit(0), s = a - h, gy = f.originGround;
        double sealY = gy + 7.5;
        float charge = (float) envelope(a, 0, 3, h, h + 4);
        double close = smooth(0, h, a);
        g.ring(0, sealY, 0, 0, 1, 0, lerp(1.9, 0.85, close), 0.1, GOLD, 0.8f * charge, 0.35, f.seed, a * (0.1 + close * 0.3));
        g.ring(0, sealY, 0, 0, 1, 0, lerp(1.4, 0.55, close), 0.04, WHITE, 0.7f * charge, 0.5, f.seed + 1, -a * 0.25);
        FxKit.converge(g, 0, sealY, 0, f.seed, f.count(14, 6), close, 3.2, 2.5, 0.05, WHITE, GOLD, 0.9f * charge);
        if (s > -4 && s < 0) {
            g.beam(0, sealY, 0, 0, gy, 0, 0.05, 0.05, GOLD, 0.25f * (float) ramp(-4, 0, s), 0.25f * (float) ramp(-4, 0, s));
        }
        if (s >= -1) {
            double head = s < 0 ? outExpo(s + 1) : 1;
            double bottom = lerp(gy + 14, gy, head);
            double thin = s < 3 ? 1 : Math.exp(-(s - 3) / 4.0);
            double lift = s > 3 ? smooth(3, 14, s) * 6 : 0; // o pilar some de baixo para cima
            g.energyBeam(0, gy + 14, 0, 0, Math.min(gy + 14, bottom + lift), 0, 0.5 * thin + 0.05, WHITE, GOLD,
                    (float) (0.9 * thin), (float) thin);
        }
        if (s >= 0) {
            FxKit.impactFlash(g, 0, gy + 0.4, 0, s, 1.4, WHITE, GOLD, f.seed);
            FxKit.shockwave(g, 0, gy, 0, s, 4.4, 11, 0.45, CREAM, 0.9f, f.seed);
            FxKit.shockwave(g, 0, gy, 0, s - 2, 3.0, 16, 0.2, AMBER, 0.6f, f.seed + 2);
            float crack = (float) envelope(s, 0, 1, 6, 24);
            for (int c = 0; c < 9; c++) {
                double ang = TAU * c / 9 + signed(f.seed, c, 22) * 0.3;
                double len = (1.8 + 1.8 * hash(f.seed, c, 23)) * outQuart(s / 5);
                g.lightning(0, gy + 0.04, 0, Math.cos(ang) * len, gy + 0.04, Math.sin(ang) * len, f.seed + c, 3, 0.22,
                        0.035, WHITE, GOLD, crack * 0.85f, 0, 0);
            }
            g.sparks(0, gy + 0.2, 0, f.seed + 77, f.count(34, 12), s, 22, 0.42, 0, 1, 0, 0.55, 0.035, 0.06, 0.035, 1.8,
                    WHITE, AMBER, 1f);
            g.groundGlow(0, gy + 0.03, 0, 2.6, AMBER, (float) (0.6 * envelope(s, 0, 1, 4, 30)), 0.35, f.seed);
            FxKit.smoke(k, 0, gy + 0.2, 0, f.seed + 5, f.count(12, 5), s, 30, 2.6, 1.4, 0.35, 1.3, DUST, DUST_LIGHT, 0.55f);
        }
    }

    // 8. RADIANT_NOVA — luz é sugada de toda a área para uma estrela no peito (o selo no chão marca
    //    o raio do golpe) e detona numa casca esférica com raios radiais e onda no chão.
    private static void radiantNova(FxFrame f, FxCanvas g) {
        double a = f.age, h = f.hit(0), s = a - h, gy = f.originGround, cy = gy + 1.15;
        double charge = smooth(0, h, a);
        float pre = (float) envelope(a, 0, 3, h, h + 1);
        FxKit.sigil(g, 0, gy + 0.05, 0, 4.2, ramp(0, 8, a), a * 0.05 * (1 + charge * 2), GOLD, CREAM,
                (float) (0.65 * envelope(a, 0, 4, h + 4, h + 30)), f.seed);
        FxKit.converge(g, 0, cy, 0, f.seed, f.count(26, 10), charge, 4.4, 3.0, 0.05, WHITE, GOLD, 0.95f * pre);
        double core = 0.12 + 0.3 * inQuad(charge);
        g.orb(0, cy, 0, core * (1 + 0.1 * noise(f.seed, a * 1.3)), WHITE, GOLD, pre);
        g.flare(0, cy, 0, 0.6 + charge * 1.3, a * 0.12, CREAM, AMBER, 0.6f * pre);
        if (s >= 0) {
            FxKit.impactFlash(g, 0, cy, 0, s, 2.6, WHITE, GOLD, f.seed);
            double u = outQuart(s / 9);
            float shell = (float) Math.pow(Math.max(0, 1 - s / 12), 1.4);
            g.ring(0, cy, 0, 0, 1, 0, 4.6 * u, 0.4, CREAM, shell, 0.35, f.seed, 0);
            g.ring(0, cy, 0, 1, 0.35, 0, 4.4 * u, 0.3, GOLD, shell * 0.7f, 0.5, f.seed + 1, 0);
            g.ring(0, cy, 0, 0.2, 0.3, 1, 4.4 * u, 0.3, GOLD, shell * 0.7f, 0.5, f.seed + 2, 0);
            FxKit.shockwave(g, 0, gy, 0, s, 4.8, 12, 0.6, GOLD, 0.9f, f.seed + 3);
            for (int r = 0; r < 14; r++) {
                double ang = TAU * r / 14 + signed(f.seed, r, 24) * 0.15, el = signed(f.seed, r, 25) * 0.5;
                double len = 4.8 * outCubic(s / 6) * (0.7 + 0.3 * hash(f.seed, r, 26));
                double x = Math.cos(ang) * Math.cos(el), y = Math.sin(el), z = Math.sin(ang) * Math.cos(el);
                double inner = len * 0.35;
                float ra = (float) (0.8 * Math.exp(-s / 4));
                g.beam(x * inner, cy + y * inner, z * inner, x * len, cy + y * len, z * len, 0.08, 0.01, CREAM, ra, 0f);
            }
            g.sparks(0, cy, 0, f.seed + 31, f.count(40, 14), s, 24, 0.38, 0, 0, 0, 1, 0.012, 0.07, 0.03, 2.0,
                    WHITE, AMBER, 1f);
            g.groundGlow(0, gy + 0.03, 0, 4.2, AMBER, (float) (0.45 * envelope(s, 0, 1, 6, 36)), 0.3, f.seed);
        }
    }

    // 9. SACRED_HEALING — uma coluna de luz desce do céu sobre o curado, com auréola na cabeça,
    //    penas de luz caindo devagar e motes subindo em espiral.
    private static void sacredHealing(FxFrame f, FxCanvas g, FxCanvas k) {
        double a = f.age, gy = f.originGround;
        double head = outExpo(ramp(0, 7, a));
        float life = (float) envelope(a, 0, 4, 42, f.duration);
        double breathe = 1 + 0.08 * Math.sin(a * 0.3);
        double bottom = lerp(gy + 16, gy, head);
        g.beam(0, gy + 16, 0, 0, bottom, 0, 2.2 * breathe, 2.2 * breathe, GOLD, 0f, 0.28f * life);
        g.beam(0, gy + 16, 0, 0, bottom, 0, 0.75 * breathe, 0.75 * breathe, CREAM, 0f, 0.6f * life);
        g.beam(0, gy + 16, 0, 0, bottom, 0, 0.18, 0.18, WHITE, 0f, 0.8f * life);
        g.groundGlow(0, gy + 0.03, 0, 1.6, GOLD, 0.55f * life * (float) head, 0.25, f.seed);
        FxKit.impactFlash(g, 0, gy + 0.3, 0, a - 6, 0.9, WHITE, GOLD, f.seed);
        double halo = outBack(ramp(6, 12, a));
        g.ring(0, gy + 2.25, 0, 0, 1, 0, 0.34 * halo, 0.05, WHITE, 0.9f * life, 0.15, f.seed, a * 0.05);
        g.glow(0, gy + 2.25, 0, 0.6, GOLD, AMBER, 0.3f * life * (float) halo);
        for (int i = 0; i < f.count(10, 4); i++) {
            double start = hash(f.seed, i, 27) * 30;
            double u = ramp(start, start + 30, a);
            if (u <= 0 || u >= 1) continue;
            double x = signed(f.seed, i, 28) * 1.2 + Math.sin(a * 0.15 + i) * 0.35;
            double z = signed(f.seed, i, 29) * 1.2 + Math.cos(a * 0.12 + i) * 0.35;
            double y = gy + 3.2 - u * 3.0;
            double sway = Math.sin(a * 0.25 + i * 1.7) * 0.18;
            float fa = (float) (Math.sin(Math.PI * u) * 0.75);
            k.begin().point(x - 0.12 + sway, y + 0.05, z, 0.04, 0xF8F1E2, fa * 0.6f)
                    .point(x + sway * 0.5, y, z, 0.07, 0xFFFFFF, fa)
                    .point(x + 0.12, y - 0.04, z, 0.02, 0xF8F1E2, fa * 0.4f).ribbon();
            g.glow(x + sway * 0.5, y, z, 0.12, CREAM, GOLD, fa * 0.35f);
        }
        for (int i = 0; i < f.count(18, 6); i++) {
            double ph = (a * 0.025 + hash(f.seed, i, 30)) % 1.0;
            double ang = hash(f.seed, i, 31) * TAU + ph * 5;
            g.glow(Math.cos(ang) * 0.55, gy + ph * 2.4, Math.sin(ang) * 0.55, 0.06, WHITE, GOLD,
                    (float) (life * Math.sin(Math.PI * ph) * 0.9));
        }
    }

    // 10. CELESTIAL_WRATH — um selo serafínico do tamanho da área se abre no céu e dezesseis pilares
    //     caem em pontos espalhados, cada um no tick do seu golpe, com onda e poeira próprias.
    private static void celestialWrath(FxFrame f, FxCanvas g, FxCanvas k) {
        double a = f.age, gy = f.originGround, skyY = gy + 16;
        int hits = f.hitCount();
        double last = f.hit(hits - 1);
        float seal = (float) envelope(a, 0, 12, last + 4, last + 22);
        FxKit.sigil(g, 0, skyY, 0, 9.2, ramp(0, 14, a), a * 0.02, GOLD, CREAM, 0.8f * seal, f.seed);
        g.ring(0, skyY, 0, 0, 1, 0, 6.2, 0.12, CREAM, 0.6f * seal, 0.5, f.seed + 9, -a * 0.03);
        g.glow(0, skyY, 0, 9, GOLD, AMBER, 0.18f * seal);
        g.groundRing(0, gy + 0.05, 0, 9.4, 0.18, AMBER, 0.35f * seal, 0.6, f.seed + 10, 0);
        for (int i = 0; i < hits; i++) {
            double s = a - f.hit(i);
            if (s < -2 || s > 26) continue;
            double x = FxKit.discX(f.seed, i, 8.4), z = FxKit.discZ(f.seed, i, 8.4);
            double head = s < 0 ? outCubic((s + 2) / 2) : 1;
            double thin = s < 1 ? 1 : Math.exp(-(s - 1) / 3.5);
            if (thin > 0.02) {
                g.energyBeam(x, skyY, z, x, lerp(skyY, gy, head), z, 0.3 * thin + 0.03, WHITE, GOLD, 0.5f * (float) thin,
                        (float) thin);
            }
            if (s >= 0) {
                FxKit.impactFlash(g, x, gy + 0.3, z, s, 0.9, WHITE, GOLD, f.seed + i);
                FxKit.shockwave(g, x, gy, z, s, 2.2, 10, 0.25, CREAM, 0.8f, f.seed + i);
                g.sparks(x, gy + 0.1, z, f.seed + i * 17L, f.count(10, 4), s, 16, 0.3, 0, 1, 0, 0.5, 0.035, 0.06,
                        0.03, 1.6, WHITE, AMBER, 0.9f);
                FxKit.smoke(k, x, gy + 0.15, z, f.seed + i * 5L, f.count(5, 2), s, 26, 1.4, 1.0, 0.3, 0.9, DUST,
                        DUST_LIGHT, 0.45f);
            }
        }
    }

    // 11. HOLY_CONVERGENCE — seis feixes dourados giram em cone estreitando até fundirem-se num
    //     laser sagrado concentrado de núcleo branco, fitas helicoidais e clarões no impacto.
    private static void holyConvergence(FxFrame f, FxCanvas g, FxCanvas k) {
        double a = f.age;
        float life = (float) envelope(a, 0, 2, f.duration - 8, f.duration);
        if (life <= 0.01f) return;

        double dx = f.dx, dy = f.dy, dz = f.dz;
        double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 0.25) { dx = 0; dy = 0; dz = 16; len = 16; }
        double dirX = dx / len, dirY = dy / len, dirZ = dz / len;

        // Orthonormal basis perpendicular to beam axis
        double ux = Math.abs(dirY) > 0.92 ? 1 : 0, uy = Math.abs(dirY) > 0.92 ? 0 : 1, uz = 0;
        double rx = dirY * uz - dirZ * uy;
        double ry = dirZ * ux - dirX * uz;
        double rz = dirX * uy - dirY * ux;
        double rl = Math.sqrt(rx * rx + ry * ry + rz * rz);
        if (rl < 1.0E-5) { rx = 1; ry = 0; rz = 0; rl = 1; }
        rx /= rl; ry /= rl; rz /= rl;
        double vx = ry * dirZ - rz * dirY;
        double vy = rz * dirX - rx * dirZ;
        double vz = rx * dirY - ry * dirX;

        double converge = smooth(0, 24, a);
        double fire = smooth(22.5, 26.5, a) * (1 - smooth(54, f.duration, a));

        // Casting sigil & flare at origin
        g.ring(0, 0, 0, dirX, dirY, dirZ, 0.42 + 0.28 * (1 - converge) + 0.16 * fire, 0.04,
                GOLD, 0.85f * life, 0.4, f.seed, a * 0.14);
        g.flare(0, 0, 0, 0.65 + 0.55 * converge + 0.35 * fire, a * 0.08, WHITE, GOLD, 0.85f * life);

        // Phase 1: 6 volumetric spinning cone beams converging to center
        double coneW = 1 - smooth(24, 28, a);
        if (coneW > 0.01) {
            double open = Math.pow(1 - converge, 1.45);
            double r0 = 0.34 * open + 0.05;
            double r1 = Math.min(11.0, (0.35 + len * 0.14) * open + 0.06);
            double spin = a * (0.16 + 0.22 * converge);
            float ca = (float) (smooth(0, 4, a) * coneW * life);

            g.ring(dx, dy, dz, dirX, dirY, dirZ, Math.max(0.22, r1), 0.04, CREAM, 0.7f * ca, 0.35, f.seed + 5, -spin);
            for (int i = 0; i < 6; i++) {
                double ang = spin + i * TAU / 6.0;
                double cs = Math.cos(ang), sn = Math.sin(ang);
                double nx = rx * cs + vx * sn, ny = ry * cs + vy * sn, nz = rz * cs + vz * sn;
                g.energyBeam(nx * r0, ny * r0, nz * r0,
                        dx + nx * r1, dy + ny * r1, dz + nz * r1,
                        0.048 + 0.022 * converge, WHITE, GOLD, 0.9f * ca, 0.75f * ca);
            }
        }

        // Convergence snap flash
        if (a >= 23 && a <= 34) {
            FxKit.impactFlash(g, 0, 0, 0, a - 24, 0.95, WHITE, GOLD, f.seed + 30);
            FxKit.impactFlash(g, dx, dy, dz, a - 24, 1.45, WHITE, AMBER, f.seed + 31);
        }

        // Phase 2: Concentrated central radiant Holy laser + helical ribbons + impact burst
        if (fire > 0.01) {
            double pulse = 1 + 0.12 * Math.sin(a * 2.1);
            g.energyBeam(0, 0, 0, dx, dy, dz, 0.22 * fire * pulse, WHITE, GOLD, (float) (0.98 * fire * life),
                    (float) (0.92 * fire * life));
            g.energyBeam(0, 0, 0, dx, dy, dz, 0.36 * fire * pulse, CREAM, AMBER, (float) (0.38 * fire * life),
                    (float) (0.45 * fire * life));

            // 3 luminous helical ribbons wrapping the 80-block central beam
            for (int s = 0; s < 3; s++) {
                double base = s * TAU / 3.0 - a * 0.38;
                g.begin();
                int pts = 30;
                for (int p = 0; p < pts; p++) {
                    double u = p / (double) (pts - 1);
                    double ang = base + u * TAU * 5.5;
                    double rad = 0.30 * fire * Math.sin(u * Math.PI);
                    double cs = Math.cos(ang), sn = Math.sin(ang);
                    g.point(dirX * (u * len) + (rx * cs + vx * sn) * rad,
                            dirY * (u * len) + (ry * cs + vy * sn) * rad,
                            dirZ * (u * len) + (rz * cs + vz * sn) * rad,
                            0.055 * fire, mixColor(CREAM, AMBER, u), (float) (0.82 * fire * life));
                }
                g.ribbon();
            }

            // Sliding energy rings across the 80-block beam
            int rings = Math.min(18, Math.max(4, (int) (len / 4.5)));
            for (int r = 0; r < rings; r++) {
                double u = ((r / (double) rings) + a * 0.045) % 1.0;
                g.ring(dirX * (u * len), dirY * (u * len), dirZ * (u * len),
                        dirX, dirY, dirZ, (0.24 + 0.24 * Math.sin(u * Math.PI)) * fire, 0.04,
                        CREAM, (float) (0.72 * fire * life), 0.3, f.seed + 50 + r, a * 0.2);
            }

            // Target impact flare & radiant sparks
            g.flare(dx, dy, dz, 1.35 * fire * pulse, -a * 0.12, WHITE, GOLD, (float) (0.92 * fire * life));
            g.glow(dx, dy, dz, 1.15 * fire, WHITE, AMBER, (float) (0.55 * fire * life));
            g.sparks(dx, dy, dz, f.seed + 90L, f.count(12, 5), a - 24, 34, 0.35, -dirX, -dirY, -dirZ,
                    0.9, 0.035, 0.06, 0.01, 1.2, WHITE, GOLD, (float) (0.85 * fire * life));
        }
    }

    // 12. SPEARS_OF_LIGHT — auréola seráfica atrás do conjurador com selos que pulsam enquanto as
    //     lanças físicas surgem a cada 0.1s e disparam a cada 0.2s.
    private static void spearsOfLight(FxFrame f, FxCanvas g) {
        double a = f.age, gy = f.originGround + 0.04;
        float life = (float) envelope(a, 0, 5, f.duration - 10, f.duration);
        if (life <= 0.01f) return;

        FxKit.sigil(g, 0, gy, 0, 1.55, ramp(0, 10, a), a * 0.05, GOLD, CREAM, 0.65f * life, f.seed);
        g.ring(0, 2.05, 0, 0, 1, 0, 1.45, 0.055, CREAM, 0.8f * life, 0.45, f.seed + 11, a * 0.11);
        g.ring(0, 2.05, 0, 0, 1, 0, 1.05, 0.035, AMBER, 0.6f * life, 0.35, f.seed + 12, -a * 0.16);
        for (int i = 0; i < 8; i++) {
            double ang = a * 0.09 + i * TAU / 8.0;
            double x = Math.cos(ang) * 1.45, z = Math.sin(ang) * 1.45;
            double y = 2.05 + Math.sin(a * 0.24 + i) * 0.18;
            float p = (float) (0.45 + 0.55 * Math.sin(a * 1.5 + i * 0.8)) * life;
            g.flare(x, y, z, 0.36, a * 0.1 + i, WHITE, GOLD, 0.85f * p);
        }
    }

    // 13. ASTRAL_ALIGNMENT — três anéis astrolábio no céu + geometria sagrada no chão ->
    //     6 pilares espirais de criação -> raio solar central + anel expansivo no chão.
    private static void astralAlignment(FxFrame f, FxCanvas g, FxCanvas k) {
        double a = f.age, gy = f.originGround + 0.05, skyY = 14.0;
        float life = (float) envelope(a, 0, 5, f.duration - 10, f.duration);
        if (life <= 0.01f) return;

        double align = smooth(0, 32, a);
        g.ring(0, skyY, 0, 0, 1, 0, 7.6 * align, 0.14, GOLD, 0.85f * life, 0.45, f.seed + 1, a * 0.05);
        g.ring(0, skyY, 0, 0, 1, 0, 5.4 * align, 0.11, CREAM, 0.80f * life, 0.40, f.seed + 2, -a * 0.06);
        g.ring(0, skyY, 0, 0, 1, 0, 3.3 * align, 0.09, WHITE, 0.85f * life, 0.35, f.seed + 3, a * 0.08);
        g.flare(0, skyY, 0, 2.2 * align, a * 0.04, WHITE, GOLD, 0.75f * life);

        FxKit.sigil(g, 0, gy, 0, 9.8 * align, align, a * 0.025, GOLD, CREAM, 0.72f * life, f.seed + 5);
        g.groundRing(0, gy + 0.03, 0, 5.6 * align, 0.12, CREAM, 0.65f * life, 0.35, f.seed + 6, -a * 0.03);

        double pillarEnv = smooth(32, 38, a) * (1 - smooth(88, 96, a));
        if (pillarEnv > 0.02) {
            for (int i = 0; i < 6; i++) {
                double ang = a * 0.075 + i * TAU / 6.0;
                double rad = (i % 2 == 0) ? 7.4 : 4.8;
                double tx = Math.cos(ang) * rad, tz = Math.sin(ang) * rad;
                double bx = tx * 1.15, bz = tz * 1.15;
                g.energyBeam(tx, skyY, tz, bx, gy, bz, 0.38 * pillarEnv, WHITE, GOLD,
                        (float) (0.92 * pillarEnv * life), (float) (0.85 * pillarEnv * life));
                g.groundRing(bx, gy + 0.04, bz, 1.35, 0.09, 0x8FD3E8, (float) (0.8 * pillarEnv * life),
                        0.3, f.seed + 20 + i, a * 0.14);
            }
        }

        if (a >= 90) {
            double s = a - 92;
            float beamA = (float) envelope(a, 90, 93, 102, f.duration);
            g.energyBeam(0, skyY, 0, 0, gy, 0, 1.35 * beamA + 0.15, WHITE, GOLD, beamA, beamA);
            FxKit.impactFlash(g, 0, gy + 0.4, 0, s, 2.4, WHITE, AMBER, f.seed + 77);
            FxKit.shockwave(g, 0, gy + 0.2, 0, s, 14.0, 20, 0.45, CREAM, 0.95f, f.seed + 78);
            FxKit.smoke(k, 0, gy + 0.25, 0, f.seed + 79, f.count(12, 4), s, 22, 3.2, 1.4, 0.4, 1.1, DUST, DUST_LIGHT, 0.4f);
        }
    }

    // ---- Partículas (cliente) ------------------------------------------------------------------

    public static void tick(FxEmit e, int t) {
        switch (e.ability) {
            case LIGHT_ORB -> {
                if (t == 2) e.ring(ParticleTypes.END_ROD, 0, 0.1, 0, 0.9, 8, 0.0, 0.02);
                if (t == 30) e.burst(ParticleTypes.END_ROD, 0, 1.62, 0, 8, 0.2, 0.06);
            }
            case DIVINE_HEALING -> {
                if (t < 28 && t % 2 == 0) e.ring(ParticleTypes.END_ROD, 0, 0.1, 0, 0.7, 1, 0.0, 0.05);
                if (t == 24) e.burst(FxEmit.dust(0xFFD27A, 1.2f), 0, 1.1, 0, 10, 0.5, 0.05);
            }
            case HOLY_BOLT -> {
                if (e.isHit(t)) {
                    e.burst(ParticleTypes.END_ROD, e.dx, e.dy, e.dz, 3, 0.2, 0.12);
                    e.burst(ParticleTypes.FIREWORK, e.dx, e.dy, e.dz, 2, 0.15, 0.08);
                }
            }
            case PURIFICATION -> {
                if (t >= 3 && t <= 30 && t % 3 == 0) {
                    double y = (t - 3) / 27.0 * 2.3;
                    e.ring(ParticleTypes.END_ROD, 0, y, 0, 0.8, 3, 0.01, 0.01);
                    e.burst(ParticleTypes.SMOKE, 0, y, 0, 2, 0.3, 0.03);
                }
            }
            case DIVINE_PROTECTION -> {
                if (t < e.duration - 18 && t % 5 == 0) e.ring(ParticleTypes.END_ROD, 0, 0.95, 0, 1.3, 2, 0.0, 0.01);
                if (t == e.duration - 18) e.burst(ParticleTypes.WAX_ON, 0, 1.0, 0, 12, 0.9, 0.05);
            }
            case SANCTUARY -> {
                if (t < e.duration - 20 && t % 2 == 0) e.area(ParticleTypes.END_ROD, 0, 0.1, 0, 11, 3, 0.04);
                if (t == 4) e.ring(FxEmit.dust(0xFFD27A, 1.5f), 0, 0.15, 0, 3.0, 24, 0.25, 0.0);
            }
            case DIVINE_SMITE -> {
                if (t == e.hit(0)) {
                    e.groundDust(0, 0, 0, 26, 1.8, 0.25);
                    e.burst(ParticleTypes.END_ROD, 0, 0.5, 0, 14, 0.5, 0.25);
                    e.at(ColorParticleOption.create(ParticleTypes.FLASH, 0xFFFFF0C0), 0, 0.6, 0, 0, 0, 0);
                }
            }
            case RADIANT_NOVA -> {
                if (t == e.hit(0)) {
                    e.ring(ParticleTypes.END_ROD, 0, 1.1, 0, 0.5, 28, 0.38, 0.05);
                    e.at(ColorParticleOption.create(ParticleTypes.FLASH, 0xFFFFF0C0), 0, 1.1, 0, 0, 0, 0);
                    e.burst(ParticleTypes.FIREWORK, 0, 1.1, 0, 10, 0.4, 0.2);
                }
            }
            case SACRED_HEALING -> {
                if (t < 40 && t % 2 == 0) e.ring(ParticleTypes.END_ROD, 0, 0.1 + e.rnd() * 2, 0, 0.55, 1, 0.0, 0.03);
                if (t == 7) e.burst(FxEmit.dust(0xFFE7A8, 1.4f), 0, 0.3, 0, 12, 0.6, 0.06);
            }
            case CELESTIAL_WRATH -> {
                for (int i = 0; i < e.hitCount(); i++) {
                    if (e.hit(i) != t) continue;
                    double x = FxKit.discX(e.seed, i, 8.4), z = FxKit.discZ(e.seed, i, 8.4);
                    e.groundDust(x, 0, z, 8, 0.9, 0.2);
                    e.burst(ParticleTypes.END_ROD, x, 0.4, z, 5, 0.3, 0.18);
                }
            }
            case HOLY_CONVERGENCE -> {
                if (t < 24 && t % 2 == 0) {
                    e.burst(ParticleTypes.END_ROD, 0, 0, 0, 2, 0.4, 0.06);
                    e.burst(FxEmit.dust(0xFFE99A, 1.1f), e.dx, e.dy, e.dz, 2, 0.9 * (1.0 - t / 24.0), 0.04);
                } else if (t == 24) {
                    e.at(ColorParticleOption.create(ParticleTypes.FLASH, 0xFFFFF5C2), e.dx, e.dy, e.dz, 0, 0, 0);
                    e.burst(ParticleTypes.END_ROD, e.dx, e.dy, e.dz, 12, 0.45, 0.22);
                    e.burst(ParticleTypes.FIREWORK, e.dx, e.dy, e.dz, 6, 0.35, 0.16);
                } else if (t > 24 && t <= 58 && t % 2 == 0) {
                    double frac = e.rnd();
                    e.at(ParticleTypes.END_ROD, e.dx * frac, e.dy * frac, e.dz * frac,
                            e.rs() * 0.04, e.rs() * 0.04, e.rs() * 0.04);
                    e.burst(FxEmit.dust(0xFFF0B0, 1.25f), e.dx, e.dy, e.dz, 3, 0.35, 0.10);
                }
            }
            case SPEARS_OF_LIGHT -> {
                if (t < e.duration - 6 && t % 2 == 0) {
                    e.ring(ParticleTypes.END_ROD, 0, 2.0, 0, 1.35, 2, 0.02, 0.04);
                }
                if (t == 2) {
                    e.burst(FxEmit.dust(0xFFE07A, 1.3f), 0, 1.8, 0, 10, 0.9, 0.07);
                }
            }
            case ASTRAL_ALIGNMENT -> {
                if (t >= 34 && t <= 90 && t % 3 == 0) {
                    e.ring(ParticleTypes.SOUL_FIRE_FLAME, 0, 0.2, 0, 7.5, 6, 0.02, 0.05);
                    e.ring(ParticleTypes.END_ROD, 0, 0.4, 0, 5.2, 4, 0.01, 0.08);
                }
                if (t == 94) {
                    e.at(ColorParticleOption.create(ParticleTypes.FLASH, 0xFFFFF5C2), 0, 0.8, 0, 0, 0, 0);
                    e.ring(ParticleTypes.END_ROD, 0, 0.4, 0, 1.2, 32, 0.52, 0.08);
                    e.groundDust(0, 0, 0, 24, 3.2, 0.26);
                }
            }
            default -> { }
        }
    }
}
