package com.github.ob_yekt.simpleskills.prayer.fx;

import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix4fc;

/**
 * Primitivas de desenho do New Skill, em coordenadas locais da entidade do efeito.
 *
 * Duas camadas: GLOW (aditiva: energia, luz, fogo) e MATTER (translúcida comum: fumaça, sombra,
 * gelo, rocha), cujas cores são escurecidas pela luz do mundo no local. A mesma composição é chamada
 * uma vez por camada; a camada desligada ignora as chamadas, então cada magia descreve tudo num lugar só.
 *
 * Sem alocações por primitiva: pontos e bases ficam em campos/arrays reaproveitados (só a thread de
 * render usa estes objetos). Brilhos e fitas ficam de frente para a câmera e têm borda com alfa zero,
 * o que dá o degradê suave (bloom falso) sem textura.
 */
public final class FxCanvas {
    /** Canvas que não desenha nada (camada que não está sendo emitida nesta passada). */
    public static final FxCanvas OFF = new FxCanvas(null, null, 0, 0, 0, false, 1f);

    private static final double[] COS12 = table(12, true), SIN12 = table(12, false);

    // Polilinha de trabalho (fitas, rastros, raios).
    private static final int MAX_POINTS = 96;
    private final double[] px = new double[MAX_POINTS], py = new double[MAX_POINTS], pz = new double[MAX_POINTS];
    private final double[] pw = new double[MAX_POINTS];
    private final float[] pa = new float[MAX_POINTS];
    private final int[] pc = new int[MAX_POINTS];
    private int count;

    // Raio fractal (separado da polilinha porque o raio é desenhado com ela).
    private final double[] lx = new double[33], ly = new double[33], lz = new double[33];

    private final Matrix4fc m;
    private final VertexConsumer out;
    private final double camX, camY, camZ;
    private final boolean matter;
    private final float lit;
    public final boolean active;
    /** MATTER sem o escurecimento da luz do local: corpo de chama, que emite a própria luz. */
    private boolean emissive;

    // Base de billboard calculada por basisAt().
    private double rX, rY, rZ, uX, uY, uZ;

    private FxCanvas(Matrix4fc m, VertexConsumer out, double camX, double camY, double camZ,
                     boolean matter, float lit) {
        this.m = m;
        this.out = out;
        this.camX = camX;
        this.camY = camY;
        this.camZ = camZ;
        this.matter = matter;
        this.lit = lit;
        this.active = out != null;
    }

    public static FxCanvas glow(Matrix4fc m, VertexConsumer out, FxFrame f) {
        return new FxCanvas(m, out, f.camX, f.camY, f.camZ, false, 1f);
    }

    public static FxCanvas matter(Matrix4fc m, VertexConsumer out, FxFrame f) {
        return new FxCanvas(m, out, f.camX, f.camY, f.camZ, true, f.lit);
    }

    // ---- Vértices ----------------------------------------------------------------------------------

    /** Liga/desliga o modo emissivo da camada MATTER (cor não escurece com a luz do local). */
    public FxCanvas emissive(boolean on) {
        this.emissive = on;
        return this;
    }

    private void v(double x, double y, double z, int c, float a) {
        float k = matter && !emissive ? lit : 1f;
        float alpha = a < 0 ? 0 : (a > 1 ? 1 : a);
        out.addVertex(m, (float) x, (float) y, (float) z)
                .setColor(((c >> 16) & 255) / 255f * k, ((c >> 8) & 255) / 255f * k, (c & 255) / 255f * k, alpha);
    }

    /** Base de billboard em (x,y,z): rX.. = direita, uX.. = cima, perpendiculares à visão. */
    private boolean basisAt(double x, double y, double z) {
        double vx = x - camX, vy = y - camY, vz = z - camZ;
        double len = Math.sqrt(vx * vx + vy * vy + vz * vz);
        if (len < 1.0E-4) return false;
        vx /= len; vy /= len; vz /= len;
        // direita = visão x cima
        double ax = -vz, ay = 0, az = vx;
        double al = Math.sqrt(ax * ax + az * az);
        if (al < 1.0E-4) { ax = 1; az = 0; al = 1; }
        rX = ax / al; rY = ay; rZ = az / al;
        // cima = direita x visão
        uX = rY * vz - rZ * vy;
        uY = rZ * vx - rX * vz;
        uZ = rX * vy - rY * vx;
        return true;
    }

    // ---- Brilhos -----------------------------------------------------------------------------------

    /**
     * Brilho macio de frente para a câmera: núcleo na cor core, meio-termo em 1/3 do raio e borda
     * transparente na cor edge. É a peça base de orbes, fagulhas grandes, fogo e fumaça.
     */
    public void glow(double x, double y, double z, double radius, int core, int edge, float a) {
        if (!active || a <= 0.004f || radius <= 0.001) return;
        if (!basisAt(x, y, z)) return;
        int mid = FxMath.mixColor(core, edge, 0.5);
        double ri = radius * 0.34;
        float am = a * 0.42f;
        for (int i = 0; i < 12; i++) {
            int j = (i + 1) % 12;
            double c0 = COS12[i], s0 = SIN12[i], c1 = COS12[j], s1 = SIN12[j];
            double ix0 = x + (rX * c0 + uX * s0) * ri, iy0 = y + (rY * c0 + uY * s0) * ri, iz0 = z + (rZ * c0 + uZ * s0) * ri;
            double ix1 = x + (rX * c1 + uX * s1) * ri, iy1 = y + (rY * c1 + uY * s1) * ri, iz1 = z + (rZ * c1 + uZ * s1) * ri;
            v(x, y, z, core, a);
            v(ix0, iy0, iz0, mid, am);
            v(ix1, iy1, iz1, mid, am);
            v(ix1, iy1, iz1, mid, am);
            double ox0 = x + (rX * c0 + uX * s0) * radius, oy0 = y + (rY * c0 + uY * s0) * radius, oz0 = z + (rZ * c0 + uZ * s0) * radius;
            double ox1 = x + (rX * c1 + uX * s1) * radius, oy1 = y + (rY * c1 + uY * s1) * radius, oz1 = z + (rZ * c1 + uZ * s1) * radius;
            v(ix0, iy0, iz0, mid, am);
            v(ox0, oy0, oz0, edge, 0f);
            v(ox1, oy1, oz1, edge, 0f);
            v(ix1, iy1, iz1, mid, am);
        }
    }

    /** Orbe de energia: halo largo + corpo + ponto quente branco. */
    public void orb(double x, double y, double z, double radius, int hot, int body, float a) {
        glow(x, y, z, radius * 2.6, body, body, a * 0.28f);
        glow(x, y, z, radius * 1.15, FxMath.mixColor(hot, body, 0.35), body, a * 0.8f);
        glow(x, y, z, radius * 0.45, hot, hot, a);
    }

    /** Estrela de lente: brilho + dois riscos finos cruzados que giram com rot (pico de flash). */
    public void flare(double x, double y, double z, double radius, double rot, int core, int edge, float a) {
        if (!active || a <= 0.004f) return;
        glow(x, y, z, radius * 0.55, core, edge, a);
        if (!basisAt(x, y, z)) return;
        for (int k = 0; k < 2; k++) {
            double ang = rot + k * Math.PI * 0.5;
            double len = radius * (k == 0 ? 1.5 : 1.0);
            double dx = (rX * Math.cos(ang) + uX * Math.sin(ang)) * len;
            double dy = (rY * Math.cos(ang) + uY * Math.sin(ang)) * len;
            double dz = (rZ * Math.cos(ang) + uZ * Math.sin(ang)) * len;
            beam(x - dx, y - dy, z - dz, x, y, z, 0.0, radius * 0.06, core, 0f, a * 0.9f);
            beam(x, y, z, x + dx, y + dy, z + dz, radius * 0.06, 0.0, core, a * 0.9f, 0f);
        }
    }

    // ---- Feixes e fitas ----------------------------------------------------------------------------

    /**
     * Feixe de frente para a câmera de A até B, com centro na cor/alfa dados e bordas transparentes.
     * Larguras e alfas por ponta permitem afinar e sumir nas pontas (nada de corte reto).
     */
    public void beam(double ax, double ay, double az, double bx, double by, double bz,
                     double wa, double wb, int color, float aa, float ab) {
        if (!active || (aa <= 0.004f && ab <= 0.004f)) return;
        double dx = bx - ax, dy = by - ay, dz = bz - az;
        double mx = (ax + bx) * 0.5 - camX, my = (ay + by) * 0.5 - camY, mz = (az + bz) * 0.5 - camZ;
        double sx = dy * mz - dz * my, sy = dz * mx - dx * mz, sz = dx * my - dy * mx;
        double sl = Math.sqrt(sx * sx + sy * sy + sz * sz);
        if (sl < 1.0E-7) return;
        sx /= sl; sy /= sl; sz /= sl;
        v(ax + sx * wa, ay + sy * wa, az + sz * wa, color, 0f);
        v(ax, ay, az, color, aa);
        v(bx, by, bz, color, ab);
        v(bx + sx * wb, by + sy * wb, bz + sz * wb, color, 0f);
        v(ax, ay, az, color, aa);
        v(ax - sx * wa, ay - sy * wa, az - sz * wa, color, 0f);
        v(bx - sx * wb, by - sy * wb, bz - sz * wb, color, 0f);
        v(bx, by, bz, color, ab);
    }

    /** Feixe de energia em camadas: halo largo colorido + núcleo fino quente. */
    public void energyBeam(double ax, double ay, double az, double bx, double by, double bz,
                           double width, int hot, int body, float aa, float ab) {
        beam(ax, ay, az, bx, by, bz, width * 3.2, width * 3.2, body, aa * 0.32f, ab * 0.32f);
        beam(ax, ay, az, bx, by, bz, width * 1.3, width * 1.3, body, aa * 0.75f, ab * 0.75f);
        beam(ax, ay, az, bx, by, bz, width * 0.45, width * 0.45, hot, aa, ab);
    }

    /** Começa uma polilinha (rastros, tentáculos, chamas, raios). */
    public FxCanvas begin() {
        count = 0;
        return this;
    }

    /** Adiciona um ponto com largura, alfa e cor próprios. */
    public FxCanvas point(double x, double y, double z, double width, int color, float a) {
        if (count >= MAX_POINTS) return this;
        px[count] = x; py[count] = y; pz[count] = z;
        pw[count] = width; pc[count] = color; pa[count] = a;
        count++;
        return this;
    }

    /** Desenha a polilinha atual como fita de frente para a câmera (largura e alfa por ponto). */
    public void ribbon() {
        if (!active || count < 2) {
            count = 0;
            return;
        }
        double prevSx = 0, prevSy = 0, prevSz = 0;
        for (int i = 0; i < count; i++) {
            int a = Math.max(0, i - 1), b = Math.min(count - 1, i + 1);
            double tx = px[b] - px[a], ty = py[b] - py[a], tz = pz[b] - pz[a];
            double vx = px[i] - camX, vy = py[i] - camY, vz = pz[i] - camZ;
            double sx = ty * vz - tz * vy, sy = tz * vx - tx * vz, sz = tx * vy - ty * vx;
            double sl = Math.sqrt(sx * sx + sy * sy + sz * sz);
            if (sl < 1.0E-7) { sx = prevSx; sy = prevSy; sz = prevSz; }
            else { sx /= sl; sy /= sl; sz /= sl; }
            if (i > 0) {
                int p = i - 1;
                double w0 = pw[p], w1 = pw[i];
                v(px[p] + prevSx * w0, py[p] + prevSy * w0, pz[p] + prevSz * w0, pc[p], 0f);
                v(px[p], py[p], pz[p], pc[p], pa[p]);
                v(px[i], py[i], pz[i], pc[i], pa[i]);
                v(px[i] + sx * w1, py[i] + sy * w1, pz[i] + sz * w1, pc[i], 0f);
                v(px[p], py[p], pz[p], pc[p], pa[p]);
                v(px[p] - prevSx * w0, py[p] - prevSy * w0, pz[p] - prevSz * w0, pc[p], 0f);
                v(px[i] - sx * w1, py[i] - sy * w1, pz[i] - sz * w1, pc[i], 0f);
                v(px[i], py[i], pz[i], pc[i], pa[i]);
            }
            prevSx = sx; prevSy = sy; prevSz = sz;
        }
        count = 0;
    }

    // ---- Anéis e discos no plano -------------------------------------------------------------------

    /**
     * Arco/anel macio num plano de normal (nx,ny,nz): borda interna e externa transparentes, pico no
     * raio. breakup (0..1) quebra o anel com ruído pela semente, para não ficar um círculo perfeito.
     */
    public void arc(double cx, double cy, double cz, double nx, double ny, double nz, double radius,
                    double width, double start, double sweep, int color, float a, double breakup, long seed,
                    double phase) {
        if (!active || a <= 0.004f || radius <= 0.001) return;
        double[] uv = planeBasis(nx, ny, nz);
        int segs = Math.max(8, Math.min(72, (int) (Math.abs(sweep) * radius * 3.2) + 8));
        double prevIx = 0, prevIy = 0, prevIz = 0, prevMx = 0, prevMy = 0, prevMz = 0, prevOx = 0, prevOy = 0, prevOz = 0;
        float prevA = 0;
        for (int i = 0; i <= segs; i++) {
            double t = i / (double) segs;
            double ang = start + sweep * t;
            double c = Math.cos(ang), s = Math.sin(ang);
            double dx = uv[0] * c + uv[3] * s, dy = uv[1] * c + uv[4] * s, dz = uv[2] * c + uv[5] * s;
            double rr = radius * (1 + breakup * 0.06 * FxMath.noise(seed, ang * 2.3 + phase));
            double ri = Math.max(0, rr - width), ro = rr + width;
            float ai = a * (float) (1 - breakup * (0.5 + 0.5 * FxMath.noise(seed ^ 0x55L, ang * 3.1 + phase * 1.7)));
            if (sweep < FxMath.TAU - 1.0E-3) ai *= (float) Math.min(1, Math.min(t, 1 - t) * 6); // pontas afinam
            double ix = cx + dx * ri, iy = cy + dy * ri, iz = cz + dz * ri;
            double mx = cx + dx * rr, my = cy + dy * rr, mz = cz + dz * rr;
            double ox = cx + dx * ro, oy = cy + dy * ro, oz = cz + dz * ro;
            if (i > 0) {
                v(prevIx, prevIy, prevIz, color, 0f);
                v(prevMx, prevMy, prevMz, color, prevA);
                v(mx, my, mz, color, ai);
                v(ix, iy, iz, color, 0f);
                v(prevMx, prevMy, prevMz, color, prevA);
                v(prevOx, prevOy, prevOz, color, 0f);
                v(ox, oy, oz, color, 0f);
                v(mx, my, mz, color, ai);
            }
            prevIx = ix; prevIy = iy; prevIz = iz; prevMx = mx; prevMy = my; prevMz = mz;
            prevOx = ox; prevOy = oy; prevOz = oz; prevA = ai;
        }
    }

    public void ring(double cx, double cy, double cz, double nx, double ny, double nz, double radius,
                     double width, int color, float a, double breakup, long seed, double phase) {
        arc(cx, cy, cz, nx, ny, nz, radius, width, phase, FxMath.TAU, color, a, breakup, seed, phase);
    }

    /** Anel no chão (normal para cima). */
    public void groundRing(double cx, double cy, double cz, double radius, double width, int color, float a,
                           double breakup, long seed, double phase) {
        ring(cx, cy, cz, 0, 1, 0, radius, width, color, a, breakup, seed, phase);
    }

    /**
     * Disco macio no plano (decalque de chão, brasa, geada, mancha). Centro com aCenter, borda com
     * aRim e contorno irregular pela semente (rough).
     */
    public void disc(double cx, double cy, double cz, double nx, double ny, double nz, double radius,
                     int center, int rim, float aCenter, float aRim, double rough, long seed) {
        if (!active || radius <= 0.001 || (aCenter <= 0.004f && aRim <= 0.004f)) return;
        double[] uv = planeBasis(nx, ny, nz);
        int segs = radius > 3 ? 40 : 20;
        double prevX = 0, prevY = 0, prevZ = 0;
        for (int i = 0; i <= segs; i++) {
            double ang = FxMath.TAU * i / segs;
            double rr = radius * (1 + rough * FxMath.noise(seed, i % segs * 0.9));
            double c = Math.cos(ang), s = Math.sin(ang);
            double x = cx + (uv[0] * c + uv[3] * s) * rr;
            double y = cy + (uv[1] * c + uv[4] * s) * rr;
            double z = cz + (uv[2] * c + uv[5] * s) * rr;
            if (i > 0) {
                v(cx, cy, cz, center, aCenter);
                v(prevX, prevY, prevZ, rim, aRim);
                v(x, y, z, rim, aRim);
                v(x, y, z, rim, aRim);
            }
            prevX = x; prevY = y; prevZ = z;
        }
    }

    /** Disco no chão com borda que some (glow de chão, geada, queimado). */
    public void groundGlow(double cx, double cy, double cz, double radius, int color, float a, double rough,
                           long seed) {
        disc(cx, cy, cz, 0, 1, 0, radius * 0.55, color, color, a, a * 0.55f, rough * 0.5, seed);
        ring(cx, cy, cz, 0, 1, 0, radius * 0.55 + radius * 0.225, radius * 0.225, color, a * 0.55f,
                rough, seed, 0);
    }

    // ---- Emissores analíticos ----------------------------------------------------------------------
    // Cada partícula é uma função da semente e do tempo: sem estado, sem alocação, mesma imagem em
    // qualquer frame e diferente a cada lançamento.

    /**
     * Faíscas com arrasto e gravidade, desenhadas como riscos na direção da velocidade.
     *
     * @param since   ticks desde a explosão
     * @param life    vida média (ticks)
     * @param speed   velocidade inicial (blocos/tick)
     * @param cone    0 = só na direção (dx,dy,dz); 1 = esfera inteira
     * @param gravity blocos/tick²
     * @param drag    arrasto exponencial por tick (0 = nenhum)
     * @param streak  comprimento do risco em ticks de movimento
     */
    public void sparks(double ox, double oy, double oz, long seed, int n, double since, double life, double speed,
                       double dx, double dy, double dz, double cone, double gravity, double drag,
                       double width, double streak, int hot, int cool, float a) {
        if (!active || since < 0 || a <= 0.004f) return;
        for (int i = 0; i < n; i++) {
            double li = life * (0.55 + 0.6 * FxMath.hash(seed, i, 0));
            double age = since / li;
            if (age >= 1) continue;
            double rx = FxMath.signed(seed, i, 1), ry = FxMath.signed(seed, i, 2), rz = FxMath.signed(seed, i, 3);
            double rl = Math.sqrt(rx * rx + ry * ry + rz * rz) + 1.0E-6;
            double ux = dx * (1 - cone) + rx / rl * cone, uy = dy * (1 - cone) + ry / rl * cone, uz = dz * (1 - cone) + rz / rl * cone;
            double ul = Math.sqrt(ux * ux + uy * uy + uz * uz) + 1.0E-6;
            ux /= ul; uy /= ul; uz /= ul;
            double sp = speed * (0.35 + 0.9 * FxMath.hash(seed, i, 4));
            double dist, vel;
            if (drag > 0) {
                double e = Math.exp(-drag * since);
                dist = sp * (1 - e) / drag;
                vel = sp * e;
            } else {
                dist = sp * since;
                vel = sp;
            }
            double x = ox + ux * dist, y = oy + uy * dist - 0.5 * gravity * since * since, z = oz + uz * dist;
            double vy = uy * vel - gravity * since;
            double vx = ux * vel, vz = uz * vel;
            double len = Math.max(0.03, Math.sqrt(vx * vx + vy * vy + vz * vz) * streak);
            double vl = Math.sqrt(vx * vx + vy * vy + vz * vz) + 1.0E-6;
            float alpha = a * (float) (Math.pow(1 - age, 1.4) * Math.min(1, since * 1.5 + 0.2));
            double w = width * (0.55 + 0.8 * FxMath.hash(seed, i, 5)) * (1 - age * 0.55);
            int color = FxMath.mixColor(hot, cool, age * 1.3);
            beam(x - vx / vl * len, y - vy / vl * len, z - vz / vl * len, x, y, z, w * 0.2, w, color, 0f, alpha);
        }
    }

    /**
     * Nuvens macias (fumaça, vapor, bolas de fogo): cada uma sai do centro, abre com desaceleração,
     * sobe e cresce, troca de cor de c0 para c1 e some devagar.
     */
    public void puffs(double ox, double oy, double oz, long seed, int n, double since, double life, double spread,
                      double flatness, double rise, double r0, double r1, int c0, int c1, float a) {
        if (!active || since < 0 || a <= 0.004f) return;
        for (int i = 0; i < n; i++) {
            double li = life * (0.6 + 0.55 * FxMath.hash(seed, i, 10));
            double age = since / li;
            if (age >= 1) continue;
            double rx = FxMath.signed(seed, i, 11), ry = FxMath.signed(seed, i, 12) * flatness, rz = FxMath.signed(seed, i, 13);
            double rl = Math.sqrt(rx * rx + ry * ry + rz * rz) + 1.0E-6;
            double reach = spread * (0.35 + 0.65 * FxMath.hash(seed, i, 14)) * FxMath.outCubic(age * 1.6);
            double x = ox + rx / rl * reach + FxMath.noise(seed + i, since * 0.07) * 0.15;
            double y = oy + ry / rl * reach + rise * age * (0.6 + 0.8 * FxMath.hash(seed, i, 15));
            double z = oz + rz / rl * reach + FxMath.noise(seed - i, since * 0.07) * 0.15;
            double r = FxMath.lerp(r0, r1, FxMath.outCubic(age)) * (0.7 + 0.6 * FxMath.hash(seed, i, 16));
            float alpha = a * (float) (FxMath.smooth(0, 0.08, age) * Math.pow(1 - age, 1.5));
            int c = FxMath.mixColor(c0, c1, FxMath.smooth(0.0, 0.7, age));
            glow(x, y, z, r, c, c, alpha);
        }
    }

    // ---- Raio fractal ------------------------------------------------------------------------------

    /**
     * Raio por deslocamento de ponto médio (2^depth segmentos), com halo, núcleo branco que afina até
     * a ponta e ramificações curtas. A semente define a forma; troque-a para um novo "estalo".
     */
    public void lightning(double ax, double ay, double az, double bx, double by, double bz, long seed, int depth,
                          double jag, double width, int hot, int body, float a, int branches, double branchLen) {
        if (!active || a <= 0.004f) return;
        int n = buildBolt(ax, ay, az, bx, by, bz, seed, Math.min(5, Math.max(1, depth)), jag);
        drawBolt(n, width, hot, body, a);
        if (branches <= 0) return;
        double total = Math.sqrt((bx - ax) * (bx - ax) + (by - ay) * (by - ay) + (bz - az) * (bz - az));
        // Guarda as origens antes de reaproveitar os arrays nas ramificações.
        int b = Math.min(branches, 6);
        double[] starts = BRANCH;
        for (int k = 0; k < b; k++) {
            int idx = 2 + (int) (FxMath.hash(seed, k, 30) * (n - 5));
            int nx = Math.min(n - 1, idx + 1);
            double tx = lx[nx] - lx[idx], ty = ly[nx] - ly[idx], tz = lz[nx] - lz[idx];
            double tl = Math.sqrt(tx * tx + ty * ty + tz * tz) + 1.0E-6;
            double len = total * branchLen * (0.45 + 0.55 * FxMath.hash(seed, k, 31));
            double ex = tx / tl + FxMath.signed(seed, k, 32) * 1.1;
            double ey = ty / tl + FxMath.signed(seed, k, 33) * 0.6;
            double ez = tz / tl + FxMath.signed(seed, k, 34) * 1.1;
            double el = Math.sqrt(ex * ex + ey * ey + ez * ez) + 1.0E-6;
            starts[k * 7] = lx[idx]; starts[k * 7 + 1] = ly[idx]; starts[k * 7 + 2] = lz[idx];
            starts[k * 7 + 3] = lx[idx] + ex / el * len;
            starts[k * 7 + 4] = ly[idx] + ey / el * len;
            starts[k * 7 + 5] = lz[idx] + ez / el * len;
            starts[k * 7 + 6] = idx / (double) (n - 1);
        }
        for (int k = 0; k < b; k++) {
            double along = starts[k * 7 + 6];
            int bn = buildBolt(starts[k * 7], starts[k * 7 + 1], starts[k * 7 + 2],
                    starts[k * 7 + 3], starts[k * 7 + 4], starts[k * 7 + 5], seed * 31 + k, Math.max(1, depth - 1), jag * 1.2);
            drawBolt(bn, width * 0.5 * (1 - along * 0.4), hot, body, a * 0.75f);
        }
    }

    private static final double[] BRANCH = new double[6 * 7];

    private int buildBolt(double ax, double ay, double az, double bx, double by, double bz, long seed, int depth,
                          double jag) {
        int n = (1 << depth) + 1;
        lx[0] = ax; ly[0] = ay; lz[0] = az;
        lx[n - 1] = bx; ly[n - 1] = by; lz[n - 1] = bz;
        int step = n - 1;
        int salt = 0;
        while (step > 1) {
            int half = step / 2;
            for (int i = 0; i + step < n; i += step) {
                int j = i + step, mid = i + half;
                double dx = lx[j] - lx[i], dy = ly[j] - ly[i], dz = lz[j] - lz[i];
                double len = Math.sqrt(dx * dx + dy * dy + dz * dz) + 1.0E-6;
                double ox = FxMath.signed(seed, salt, 40), oy = FxMath.signed(seed, salt, 41), oz = FxMath.signed(seed, salt, 42);
                salt++;
                double dot = (ox * dx + oy * dy + oz * dz) / len;
                ox -= dot * dx / len; oy -= dot * dy / len; oz -= dot * dz / len;
                double off = jag * len * 0.5;
                lx[mid] = (lx[i] + lx[j]) * 0.5 + ox * off;
                ly[mid] = (ly[i] + ly[j]) * 0.5 + oy * off;
                lz[mid] = (lz[i] + lz[j]) * 0.5 + oz * off;
            }
            step = half;
        }
        return n;
    }

    private void drawBolt(int n, double width, int hot, int body, float a) {
        begin();
        for (int i = 0; i < n; i++) {
            double t = i / (double) (n - 1);
            float end = (float) Math.min(1, (1 - t) * 8 + 0.35);
            point(lx[i], ly[i], lz[i], width * 4.5 * (1 - t * 0.35), body, a * 0.22f * end);
        }
        ribbon();
        begin();
        for (int i = 0; i < n; i++) {
            double t = i / (double) (n - 1);
            point(lx[i], ly[i], lz[i], width * 1.4 * (1 - t * 0.4), body, a * 0.7f);
        }
        ribbon();
        begin();
        for (int i = 0; i < n; i++) {
            double t = i / (double) (n - 1);
            point(lx[i], ly[i], lz[i], width * 0.5 * (1 - t * 0.5), hot, a);
        }
        ribbon();
    }

    // ---- Matéria sólida ----------------------------------------------------------------------------

    /**
     * Cristal/espinho facetado (gelo, estaca, rocha, monólito) de base até ponta. As faces recebem
     * sombreamento por uma luz fixa vinda de cima, o que dá volume na camada MATTER.
     */
    public void shard(double bx, double by, double bz, double tx, double ty, double tz, double radius,
                      int color, float a, long seed) {
        if (!active || a <= 0.004f || radius <= 0.001) return;
        double ax = tx - bx, ay = ty - by, az = tz - bz;
        double len = Math.sqrt(ax * ax + ay * ay + az * az);
        if (len < 1.0E-4) return;
        double[] uv = planeBasis(ax / len, ay / len, az / len);
        int sides = 5;
        double rot = FxMath.hash(seed, 0, 50) * FxMath.TAU;
        // anel do "ombro" a 22% da altura: base estreita, corpo largo, ponta afiada
        double sx = bx + ax * 0.22, sy = by + ay * 0.22, sz = bz + az * 0.22;
        for (int i = 0; i < sides; i++) {
            double a0 = rot + FxMath.TAU * i / sides, a1 = rot + FxMath.TAU * (i + 1) / sides;
            double r0 = radius * (0.8 + 0.4 * FxMath.hash(seed, i, 51));
            double r1 = radius * (0.8 + 0.4 * FxMath.hash(seed, (i + 1) % sides, 51));
            double c0 = Math.cos(a0), s0 = Math.sin(a0), c1 = Math.cos(a1), s1 = Math.sin(a1);
            double p0x = sx + (uv[0] * c0 + uv[3] * s0) * r0, p0y = sy + (uv[1] * c0 + uv[4] * s0) * r0, p0z = sz + (uv[2] * c0 + uv[5] * s0) * r0;
            double p1x = sx + (uv[0] * c1 + uv[3] * s1) * r1, p1y = sy + (uv[1] * c1 + uv[4] * s1) * r1, p1z = sz + (uv[2] * c1 + uv[5] * s1) * r1;
            // normal aproximada da face, iluminada por uma luz de cima/lado
            double nx = (uv[0] * (c0 + c1) + uv[3] * (s0 + s1)) * 0.5;
            double ny = (uv[1] * (c0 + c1) + uv[4] * (s0 + s1)) * 0.5 + 0.3;
            double nz = (uv[2] * (c0 + c1) + uv[5] * (s0 + s1)) * 0.5;
            double nl = Math.sqrt(nx * nx + ny * ny + nz * nz) + 1.0E-6;
            double light = 0.55 + 0.45 * Math.max(0, (nx * 0.35 + ny * 0.85 + nz * 0.4) / nl);
            int lit = FxMath.mixColor(0x000000, color, light);
            int dark = FxMath.mixColor(0x000000, color, light * 0.72);
            v(p0x, p0y, p0z, lit, a);
            v(p1x, p1y, p1z, lit, a);
            v(tx, ty, tz, FxMath.mixColor(lit, 0xFFFFFF, 0.25), a);
            v(tx, ty, tz, FxMath.mixColor(lit, 0xFFFFFF, 0.25), a);
            v(p1x, p1y, p1z, dark, a);
            v(p0x, p0y, p0z, dark, a);
            v(bx, by, bz, dark, a * 0.9f);
            v(bx, by, bz, dark, a * 0.9f);
        }
    }

    // ---- Utilidades --------------------------------------------------------------------------------

    /** Base ortonormal {ux,uy,uz, vx,vy,vz} de um plano com a normal dada (reaproveitada). */
    private double[] planeBasis(double nx, double ny, double nz) {
        double nl = Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (nl < 1.0E-6) { nx = 0; ny = 1; nz = 0; nl = 1; }
        nx /= nl; ny /= nl; nz /= nl;
        double rx, ry, rz;
        if (Math.abs(ny) < 0.92) { rx = 0; ry = 1; rz = 0; } else { rx = 1; ry = 0; rz = 0; }
        double ux = ny * rz - nz * ry, uy = nz * rx - nx * rz, uz = nx * ry - ny * rx;
        double ul = Math.sqrt(ux * ux + uy * uy + uz * uz);
        ux /= ul; uy /= ul; uz /= ul;
        double vx = ny * uz - nz * uy, vy = nz * ux - nx * uz, vz = nx * uy - ny * ux;
        PLANE[0] = ux; PLANE[1] = uy; PLANE[2] = uz; PLANE[3] = vx; PLANE[4] = vy; PLANE[5] = vz;
        return PLANE;
    }

    private static final double[] PLANE = new double[6];

    private static double[] table(int n, boolean cos) {
        double[] t = new double[n];
        for (int i = 0; i < n; i++) t[i] = cos ? Math.cos(FxMath.TAU * i / n) : Math.sin(FxMath.TAU * i / n);
        return t;
    }
}
