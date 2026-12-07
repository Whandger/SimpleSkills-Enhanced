package com.github.ob_yekt.simpleskills.prayer.fx;

import static com.github.ob_yekt.simpleskills.prayer.fx.FxMath.*;

/**
 * Peças compostas do New Skill, reaproveitadas entre as escolas: flash de impacto, onda de choque,
 * fumaça, convergência de energia, selo rúnico, rastro de projétil. Cada magia monta a própria
 * identidade com cor, escala e tempo; estas peças só evitam repetir a mesma matemática.
 */
public final class FxKit {
    private FxKit() { }

    /**
     * Flash de contato: sobe em menos de um tick, decai rápido e deixa uma estrela de lente girando.
     * size ~ raio do pico em blocos.
     */
    public static void impactFlash(FxCanvas g, double x, double y, double z, double since, double size,
                                   int hot, int body, long seed) {
        if (since < 0 || since > 18) return;
        double f = flash(since, 0.6, 2.6);
        double grow = 0.75 + 0.5 * outExpo(since / 5.0);
        g.glow(x, y, z, size * 2.4 * grow, body, body, (float) (0.38 * f));
        g.glow(x, y, z, size * 0.9 * grow, hot, body, (float) (0.95 * f));
        g.flare(x, y, z, size * 1.6 * (1.0 + since * 0.04), hash(seed, 0, 90) * TAU + since * 0.05,
                hot, body, (float) (0.85 * flash(since, 0.4, 1.8)));
    }

    /** Onda de choque no chão: abre com desaceleração forte e afina enquanto some. */
    public static void shockwave(FxCanvas g, double x, double y, double z, double since, double radius, double life,
                                 double width, int color, float a, long seed) {
        if (since < 0 || since > life) return;
        double u = since / life;
        double r = radius * outQuart(u);
        g.groundRing(x, y + 0.06, z, r, width * (1 - 0.6 * u) + 0.02, color,
                (float) (a * Math.pow(1 - u, 1.3)), 0.45, seed, since * 0.02);
    }

    /** Coluna de fumaça/poeira (camada MATTER): escura no início, clareando e subindo. */
    public static void smoke(FxCanvas k, double x, double y, double z, long seed, int n, double since, double life,
                             double spread, double rise, double r0, double r1, int dark, int light, float a) {
        k.puffs(x, y, z, seed, n, since, life, spread, 0.35, rise, r0, r1, dark, light, a);
    }

    /**
     * Energia convergindo: n faíscas começam numa casca de raio R e espiralam até o centro, cada
     * uma com atraso próprio. progress 0..1 é a fase global da carga.
     */
    public static void converge(FxCanvas g, double x, double y, double z, long seed, int n, double progress,
                                double radius, double swirl, double width, int hot, int body, float a) {
        if (progress <= 0 || progress >= 1.25) return;
        for (int i = 0; i < n; i++) {
            double delay = hash(seed, i, 60) * 0.45;
            double p = ramp(delay, delay + 0.55, progress);
            if (p <= 0 || p >= 1) continue;
            double theta = hash(seed, i, 61) * TAU + swirl * p;
            double phi = Math.acos(signed(seed, i, 62) * 0.85);
            double rr = radius * (1 - inCubic(p)) + 0.05;
            double px = x + Math.sin(phi) * Math.cos(theta) * rr;
            double py = y + Math.cos(phi) * rr * 0.8;
            double pz = z + Math.sin(phi) * Math.sin(theta) * rr;
            // ponto um pouco atrás no caminho, para o risco seguir a curva
            double pb = Math.max(0, p - 0.08);
            double tb = hash(seed, i, 61) * TAU + swirl * pb;
            double rb = radius * (1 - inCubic(pb)) + 0.05;
            double bx = x + Math.sin(phi) * Math.cos(tb) * rb;
            double by = y + Math.cos(phi) * rb * 0.8;
            double bz = z + Math.sin(phi) * Math.sin(tb) * rb;
            float alpha = a * (float) (smooth(0, 0.15, p) * (0.55 + 0.45 * p));
            g.beam(bx, by, bz, px, py, pz, width * 0.2, width, body, 0f, alpha);
            g.glow(px, py, pz, width * 2.2, hot, body, alpha * 0.8f);
        }
    }

    /**
     * Selo rúnico no plano horizontal: anel principal, anel interno em sentido contrário, marcas
     * radiais irregulares e arcos que giram. reveal 0..1 abre o selo do centro para fora.
     */
    public static void sigil(FxCanvas g, double x, double y, double z, double radius, double reveal, double rot,
                             int color, int accent, float a, long seed) {
        if (a <= 0.004f || reveal <= 0) return;
        double r = radius * outBack(reveal);
        g.groundRing(x, y, z, r, radius * 0.035, color, a, 0.25, seed, rot);
        g.groundRing(x, y, z, r * 0.78, radius * 0.02, accent, a * 0.75f, 0.4, seed + 1, -rot * 1.4);
        for (int i = 0; i < 3; i++) {
            double start = rot * (i % 2 == 0 ? 1.6 : -1.1) + i * TAU / 3;
            g.arc(x, y, z, 0, 1, 0, r * (0.52 + 0.06 * i), radius * 0.018, start, 1.4 + 0.5 * hash(seed, i, 70),
                    color, a * 0.85f, 0.2, seed + 7 + i, rot);
        }
        int marks = 18;
        for (int i = 0; i < marks; i++) {
            double ang = rot * 0.5 + TAU * i / marks + signed(seed, i, 71) * 0.05;
            double inner = r * (i % 3 == 0 ? 0.80 : 0.86), outer = r * (i % 3 == 0 ? 0.98 : 0.93);
            float ma = a * (float) (0.45 + 0.4 * hash(seed, i, 72));
            g.beam(x + Math.cos(ang) * inner, y, z + Math.sin(ang) * inner,
                    x + Math.cos(ang) * outer, y, z + Math.sin(ang) * outer,
                    radius * 0.012, radius * 0.012, accent, ma, ma * 0.5f);
        }
        g.disc(x, y - 0.01, z, 0, 1, 0, r, color, color, a * 0.12f, 0f, 0.05, seed);
    }

    /**
     * Rastro de projétil: fita que afina da cabeça para a cauda, com leve ondulação pelo ruído.
     * (sx,sy,sz) origem, (ex,ey,ez) cabeça atual, length em blocos atrás da cabeça.
     */
    public static void trail(FxCanvas g, double sx, double sy, double sz, double ex, double ey, double ez,
                             double length, double width, int head, int tail, float a, long seed, double age,
                             double wobble) {
        double tx = ex - sx, ty = ey - sy, tz = ez - sz;
        double total = Math.sqrt(tx * tx + ty * ty + tz * tz);
        if (total < 0.05) return;
        double len = Math.min(length, total);
        double nx = tx / total, ny = ty / total, nz = tz / total;
        double[] uv = perp(nx, ny, nz);
        int pts = 14;
        g.begin();
        for (int i = 0; i < pts; i++) {
            double u = i / (double) (pts - 1); // 0 cauda, 1 cabeça
            double back = len * (1 - u);
            double w1 = noise(seed, age * 0.35 + u * 3.0) * wobble * (1 - u);
            double w2 = noise(seed ^ 0x77L, age * 0.35 + u * 3.0) * wobble * (1 - u);
            double x = ex - nx * back + uv[0] * w1 + uv[3] * w2;
            double y = ey - ny * back + uv[1] * w1 + uv[4] * w2;
            double z = ez - nz * back + uv[2] * w1 + uv[5] * w2;
            g.point(x, y, z, width * (0.15 + 0.85 * u), mixColor(tail, head, u), (float) (a * Math.pow(u, 1.4)));
        }
        g.ribbon();
    }

    /**
     * Emissão contínua de faíscas para efeitos que duram: duas gerações defasadas em meio período,
     * cada uma com semente nova por ciclo e vida menor que o período (nada é cortado ainda visível).
     */
    public static void loopSparks(FxCanvas g, double x, double y, double z, long seed, int n, double age, double period,
                                  double speed, double dx, double dy, double dz, double cone, double gravity, double drag,
                                  double width, double streak, int hot, int cool, float a) {
        for (int gen = 0; gen < 2; gen++) {
            double ph = age + gen * period * 0.5;
            long sd = seed + (long) Math.floor(ph / period) * 7919L + gen * 131L;
            g.sparks(x, y, z, sd, Math.max(1, n / 2), ph % period, period * 0.85, speed, dx, dy, dz, cone, gravity,
                    drag, width, streak, hot, cool, a);
        }
    }

    /** Mesma ideia de {@link #loopSparks} para fumaça/névoa contínua. */
    public static void loopPuffs(FxCanvas k, double x, double y, double z, long seed, int n, double age, double period,
                                 double spread, double flatness, double rise, double r0, double r1, int c0, int c1,
                                 float a) {
        for (int gen = 0; gen < 2; gen++) {
            double ph = age + gen * period * 0.5;
            long sd = seed + (long) Math.floor(ph / period) * 7919L + gen * 131L;
            k.puffs(x, y, z, sd, Math.max(1, n / 2), ph % period, period * 0.85, spread, flatness, rise, r0, r1, c0,
                    c1, a);
        }
    }

    /** Curva de Bézier quadrática num eixo: a início, c controle, b fim. */
    public static double bez(double a, double c, double b, double u) {
        double v = 1 - u;
        return v * v * a + 2 * u * v * c + u * u * b;
    }

    /**
     * Fita ao longo de uma Bézier quadrática (A, C, B) entre u0 e u1: afina e esfria do u1 (cabeça)
     * para o u0 (cauda). Serve de rastro para projéteis que fazem arco.
     */
    public static void arcTrail(FxCanvas g, double ax, double ay, double az, double cx, double cy, double cz,
                                double bx, double by, double bz, double u0, double u1, double width,
                                int head, int tail, float a) {
        if (u1 - u0 < 1.0E-3 || a <= 0.004f) return;
        int pts = 12;
        g.begin();
        for (int i = 0; i < pts; i++) {
            double k = i / (double) (pts - 1);
            double u = lerp(u0, u1, k);
            g.point(bez(ax, cx, bx, u), bez(ay, cy, by, u), bez(az, cz, bz, u), width * (0.15 + 0.85 * k),
                    mixColor(tail, head, k), (float) (a * Math.pow(k, 1.3)));
        }
        g.ribbon();
    }

    /** Vetores perpendiculares a uma direção unitária {ux,uy,uz,vx,vy,vz}. */
    public static double[] perp(double nx, double ny, double nz) {
        double rx, ry, rz;
        if (Math.abs(ny) < 0.92) { rx = 0; ry = 1; rz = 0; } else { rx = 1; ry = 0; rz = 0; }
        double ux = ny * rz - nz * ry, uy = nz * rx - nx * rz, uz = nx * ry - ny * rx;
        double ul = Math.sqrt(ux * ux + uy * uy + uz * uz) + 1.0E-9;
        ux /= ul; uy /= ul; uz /= ul;
        PERP[0] = ux; PERP[1] = uy; PERP[2] = uz;
        PERP[3] = ny * uz - nz * uy; PERP[4] = nz * ux - nx * uz; PERP[5] = nx * uy - ny * ux;
        return PERP;
    }

    private static final double[] PERP = new double[6];

    /** Ponto num disco de raio r pela semente (distribuição uniforme na área). */
    public static double discX(long seed, int i, double r) {
        return Math.cos(hash(seed, i, 80) * TAU) * Math.sqrt(hash(seed, i, 81)) * r;
    }

    public static double discZ(long seed, int i, double r) {
        return Math.sin(hash(seed, i, 80) * TAU) * Math.sqrt(hash(seed, i, 81)) * r;
    }
}
