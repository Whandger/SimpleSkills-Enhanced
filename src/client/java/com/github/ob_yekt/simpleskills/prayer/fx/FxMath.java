package com.github.ob_yekt.simpleskills.prayer.fx;

/**
 * Matemática do New Skill: ruído determinístico por semente (cada lançamento é diferente, mas o mesmo
 * lançamento é estável frame a frame, sem tremer), curvas de easing e cores. Tudo sem alocação.
 */
public final class FxMath {
    public static final double TAU = Math.PI * 2.0;

    private FxMath() { }

    // ---- Ruído -------------------------------------------------------------------------------------

    /** splitmix64: mistura rápida e bem distribuída. */
    public static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    /** Valor em [0,1) para (semente, índice, canal). */
    public static double hash(long seed, int index, int channel) {
        long h = mix(seed + 0x9E3779B97F4A7C15L * (index + 1L) + 0xD1B54A32D192ED03L * (channel + 1L));
        return (h >>> 11) * 0x1.0p-53;
    }

    /** Valor em [-1,1). */
    public static double signed(long seed, int index, int channel) {
        return hash(seed, index, channel) * 2.0 - 1.0;
    }

    /** Ruído de valor 1D suave em [-1,1]: para tremulação orgânica (chama, brilho, vento). */
    public static double noise(long seed, double x) {
        double floor = Math.floor(x);
        int i = (int) floor;
        double f = x - floor;
        double u = f * f * (3.0 - 2.0 * f);
        return signed(seed, i, 7) * (1.0 - u) + signed(seed, i + 1, 7) * u;
    }

    /** Duas oitavas de ruído (fBm curto), ainda em [-1,1] aproximadamente. */
    public static double fbm(long seed, double x) {
        return noise(seed, x) * 0.68 + noise(seed ^ 0x5DEECE66DL, x * 2.13 + 17.0) * 0.32;
    }

    // ---- Curvas ------------------------------------------------------------------------------------

    public static double clamp01(double v) {
        return v < 0 ? 0 : (v > 1 ? 1 : v);
    }

    public static double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }

    /** 0..1 entre e0 e e1, com smoothstep. */
    public static double smooth(double e0, double e1, double x) {
        double t = clamp01((x - e0) / (e1 - e0 == 0 ? 1.0E-6 : e1 - e0));
        return t * t * (3 - 2 * t);
    }

    /** 0..1 linear entre e0 e e1. */
    public static double ramp(double e0, double e1, double x) {
        return clamp01((x - e0) / (e1 - e0 == 0 ? 1.0E-6 : e1 - e0));
    }

    public static double outCubic(double t) {
        t = clamp01(t);
        double u = 1 - t;
        return 1 - u * u * u;
    }

    public static double outQuart(double t) {
        t = clamp01(t);
        double u = 1 - t;
        return 1 - u * u * u * u;
    }

    public static double outExpo(double t) {
        t = clamp01(t);
        return t >= 1 ? 1 : 1 - Math.pow(2, -10 * t);
    }

    public static double inCubic(double t) {
        t = clamp01(t);
        return t * t * t;
    }

    public static double inQuad(double t) {
        t = clamp01(t);
        return t * t;
    }

    /** Passa um pouco do alvo e volta: para coisas que "assentam" (selos, cristais). */
    public static double outBack(double t) {
        t = clamp01(t);
        double c1 = 1.70158, c3 = c1 + 1;
        double u = t - 1;
        return 1 + c3 * u * u * u + c1 * u * u;
    }

    /**
     * Envelope de vida: sobe rápido de a até b, segura, e some de c até d com curva desigual
     * (a energia vai embora depressa; o resíduo some devagar).
     */
    public static double envelope(double x, double a, double b, double c, double d) {
        if (x <= a || x >= d) return 0;
        if (x < b) return outCubic((x - a) / (b - a));
        if (x <= c) return 1;
        double u = (x - c) / (d - c);
        return Math.pow(1 - u, 1.6);
    }

    /** Pico de flash: sobe em `rise` ticks e decai exponencialmente. */
    public static double flash(double since, double rise, double decay) {
        if (since < 0) return 0;
        if (since < rise) return since / rise;
        return Math.exp(-(since - rise) / decay);
    }

    // ---- Cor ---------------------------------------------------------------------------------------

    public static int mixColor(int a, int b, double t) {
        t = clamp01(t);
        int r = (int) Math.round(((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * t);
        int g = (int) Math.round(((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * t);
        int bl = (int) Math.round((a & 255) + ((b & 255) - (a & 255)) * t);
        return (r << 16) | (g << 8) | bl;
    }

    /** Rampa de três cores (quente -> corpo -> borda) em t de 0 a 1. */
    public static int ramp3(int hot, int body, int edge, double t) {
        return t < 0.5 ? mixColor(hot, body, t * 2) : mixColor(body, edge, t * 2 - 1);
    }
}
