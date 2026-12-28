package com.github.ob_yekt.simpleskills.imbuement.vfx;

import com.github.ob_yekt.simpleskills.imbuement.RuneFamily;
import net.minecraft.world.phys.Vec3;

/**
 * Shared toolkit of the rune effects: timing curves, palettes per element, the elemental slash ribbon that
 * follows the blade, ground impacts, custom sparks and the swordsman afterimage. Everything is drawn with
 * {@link RuneVfxDraw} geometry in camera space; nothing here spawns vanilla particles.
 */
public final class RuneFxKit {
    public static final Vec3 UP = new Vec3(0, 1, 0);

    private RuneFxKit() {}

    // ------------------------------------------------------------------ timing

    public static double clamp01(double v) { return Math.max(0.0, Math.min(1.0, v)); }

    public static double easeOut(double t) {
        double k = clamp01(t);
        return 1.0 - (1.0 - k) * (1.0 - k) * (1.0 - k);
    }

    public static double easeIn(double t) {
        double k = clamp01(t);
        return k * k * k;
    }

    public static double smooth(double t) {
        double k = clamp01(t);
        return k * k * (3.0 - 2.0 * k);
    }

    /** 0 to 1 over {@code in} ticks, stays 1, then back to 0 over the last {@code out} ticks of {@code life}. */
    public static float envelope(double age, double in, double out, double life) {
        double a = in <= 0 ? 1.0 : clamp01(age / in);
        double b = out <= 0 ? 1.0 : clamp01((life - age) / out);
        return (float) Math.min(a, b);
    }

    /**
     * 0 when the camera-relative point {@code p} is closer than {@code near} blocks, 1 beyond {@code far}: lets
     * an opaque shape step aside instead of blacking out the screen when the viewer walks or dashes into it.
     */
    public static float nearFade(Vec3 p, double near, double far) {
        return (float) clamp01((p.length() - near) / Math.max(1.0E-3, far - near));
    }

    /**
     * True when the camera stands inside a column of {@code radius} blocks rising {@code height} blocks from
     * {@code base} (camera-relative): the caster seen from their own eyes, inside their own aura.
     */
    public static boolean cameraInside(Vec3 base, double radius, double height) {
        double up = -base.y;
        return base.x * base.x + base.z * base.z < radius * radius && up > -0.5 && up < height;
    }

    /** 1 before {@code start}, then down to 0 over {@code length} ticks. */
    public static float fade(double age, double start, double length) {
        return (float) (1.0 - clamp01((age - start) / length));
    }

    /** Short bright flash at {@code at}: rises in a tick, decays over {@code length}. */
    public static float flash(double age, double at, double length) {
        double t = age - at;
        if (t < -1.0 || t > length) return 0.0F;
        if (t < 0.0) return (float) (1.0 + t);
        return (float) Math.pow(1.0 - t / length, 1.6);
    }

    public static double hash(long seed, int i) {
        long x = seed * 6364136223846793005L + i * 1442695040888963407L;
        x ^= (x >>> 33);
        x *= 0xff51afd7ed558ccdL;
        x ^= (x >>> 33);
        x *= 0xc4ceb9fe1a85ec53L;
        x ^= (x >>> 33);
        return (x >>> 11) / (double) (1L << 53);
    }

    public static Vec3 hashDir(long seed, int i) {
        double u = hash(seed, i * 2) * 2.0 - 1.0;
        double phi = hash(seed, i * 2 + 1) * Math.PI * 2.0;
        double r = Math.sqrt(Math.max(0.0, 1.0 - u * u));
        return new Vec3(r * Math.cos(phi), u, r * Math.sin(phi));
    }

    public static Vec3 flatDir(Vec3 from, Vec3 to) {
        Vec3 d = new Vec3(to.x - from.x, 0, to.z - from.z);
        return d.lengthSqr() < 1.0E-6 ? new Vec3(0, 0, 1) : d.normalize();
    }

    public static Vec3 around(Vec3 c, double r, double ang, double y) {
        return c.add(Math.cos(ang) * r, y, Math.sin(ang) * r);
    }

    public static Vec3 side(Vec3 forward) {
        Vec3 s = new Vec3(-forward.z, 0, forward.x);
        return s.lengthSqr() < 1.0E-6 ? new Vec3(1, 0, 0) : s.normalize();
    }

    // ------------------------------------------------------------------ palettes

    /** Colours of an element: hot core, body, outer edge and a dark shade for the solid pass. */
    public record Palette(int core, int main, int edge, int dark) {}

    public static Palette palette(RuneFamily family) {
        return switch (family) {
            case FIRE -> new Palette(0xFFF4C8, 0xFF8A2A, 0xFF3A10, 0x3A0E04);
            case FROST -> new Palette(0xF2FCFF, 0x9FE6FF, 0x3FA8F0, 0x0E3A5A);
            case ARCANE -> new Palette(0xFFE8FF, 0xC86CFF, 0x7A2CFF, 0x1C0636);
            case NATURE -> new Palette(0xF4FFD8, 0x8EE05A, 0x2F9A3A, 0x0F2A0C);
            case LIGHTNING -> new Palette(0xFFFFFF, 0xFFE95A, 0xFFC21A, 0x2A2200);
            case BLOOD -> new Palette(0xFFD6DA, 0xE8283E, 0x8A0618, 0x220003);
            case DIVINE -> new Palette(0xFFFFFF, 0xFFE7A0, 0xFFB84D, 0x3A2A08);
            case VOID -> new Palette(0xF0E4FF, 0x9A5CFF, 0x4A1AA0, 0x07000F);
            case SOUL -> new Palette(0xE8FFFC, 0x58EADC, 0x1F8C9C, 0x02161A);
        };
    }

    // ------------------------------------------------------------------ slash ribbon

    /**
     * The elemental trail of the blade: {@code inner[k]} and {@code outer[k]} are the blade's base and point
     * from the tail ({@code k = 0}) to the head; {@code life[k]} goes from 0 at the tail to 1 at the head.
     * Drawn as a soft halo, a body that brightens towards the edge, and a white-hot cutting edge, plus the
     * element's own signature along the edge.
     */
    public static void slash(RuneVfxDraw d, Vec3[] inner, Vec3[] outer, double[] life, RuneFamily family,
                             float alpha, long seed, double age) {
        int n = inner.length;
        if (n < 2 || alpha <= 0.01F) return;
        Palette pal = palette(family);
        if (!d.glow) {
            if (family == RuneFamily.VOID || family == RuneFamily.BLOOD || family == RuneFamily.SOUL) {
                for (int k = 0; k < n - 1; k++) {
                    float a0 = (float) (life[k] * 0.55 * alpha);
                    float a1 = (float) (life[k + 1] * 0.55 * alpha);
                    Vec3 m0 = lerp(inner[k], outer[k], 0.55);
                    Vec3 m1 = lerp(inner[k + 1], outer[k + 1], 0.55);
                    d.quad(m0, pal.dark(), a0, m1, pal.dark(), a1, outer[k + 1], pal.dark(), a1 * 0.4F, outer[k], pal.dark(), a0 * 0.4F);
                }
            }
            if (family == RuneFamily.FROST) frostShards(d, inner, outer, life, pal, alpha, seed);
            return;
        }
        for (int k = 0; k < n - 1; k++) {
            double l0 = life[k];
            double l1 = life[k + 1];
            float a0 = (float) (Math.pow(l0, 1.4) * alpha);
            float a1 = (float) (Math.pow(l1, 1.4) * alpha);
            Vec3 i0 = inner[k], i1 = inner[k + 1], o0 = outer[k], o1 = outer[k + 1];
            Vec3 h0 = lerp(i0, o0, 1.16), h1 = lerp(i1, o1, 1.16);
            Vec3 m0 = lerp(i0, o0, 0.62), m1 = lerp(i1, o1, 0.62);
            Vec3 e0 = lerp(i0, o0, 0.93), e1 = lerp(i1, o1, 0.93);
            int c0 = RuneVfxDraw.mix(pal.edge(), pal.main(), l0);
            int c1 = RuneVfxDraw.mix(pal.edge(), pal.main(), l1);
            // halo beyond the edge
            d.quad(o0, c0, a0 * 0.45F, o1, c1, a1 * 0.45F, h1, c1, 0.0F, h0, c0, 0.0F);
            // body: transparent near the hilt, brighter towards the edge
            d.quad(i0, c0, 0.0F, i1, c1, 0.0F, m1, c1, a1 * 0.40F, m0, c0, a0 * 0.40F);
            d.quad(m0, c0, a0 * 0.40F, m1, c1, a1 * 0.40F, e1, RuneVfxDraw.hot(c1, 0.3), a1 * 0.85F,
                    e0, RuneVfxDraw.hot(c0, 0.3), a0 * 0.85F);
            // cutting edge, white-hot at the head
            int hot0 = RuneVfxDraw.mix(pal.main(), pal.core(), l0);
            int hot1 = RuneVfxDraw.mix(pal.main(), pal.core(), l1);
            d.quad(e0, hot0, a0, e1, hot1, a1, o1, hot1, a1 * 0.9F, o0, hot0, a0 * 0.9F);
        }
        // the point of the blade flares at the head
        Vec3 head = outer[n - 1];
        d.flare(head, 0.35 + 0.25 * Math.sin(age * 2.1), age * 0.6, pal.core(), alpha * 0.85F);
        switch (family) {
            case FIRE -> fireTongues(d, inner, outer, life, pal, alpha, seed, age);
            case FROST -> frostSparkle(d, outer, life, pal, alpha, seed, age);
            case ARCANE -> arcaneEcho(d, inner, outer, life, pal, alpha, seed, age);
            case NATURE -> leaves(d, inner, outer, life, pal, alpha, seed, age);
            case LIGHTNING -> edgeBolts(d, outer, life, pal, alpha, seed, age);
            case BLOOD -> bloodDrops(d, outer, life, pal, alpha, seed, age);
            case DIVINE -> divineRays(d, inner, outer, life, pal, alpha, seed);
            case VOID -> voidRim(d, inner, outer, life, pal, alpha, seed, age);
            case SOUL -> soulWisps(d, inner, outer, life, pal, alpha, seed, age);
        }
    }

    public static Vec3 lerp(Vec3 a, Vec3 b, double t) {
        return a.add(b.subtract(a).scale(t));
    }

    private static void fireTongues(RuneVfxDraw d, Vec3[] inner, Vec3[] outer, double[] life, Palette pal,
                                    float alpha, long seed, double age) {
        for (int k = 1; k < outer.length; k += 2) {
            Vec3 out = outer[k].subtract(inner[k]);
            double len = out.length();
            if (len < 1.0E-3) continue;
            Vec3 dir = out.scale(1.0 / len).add(0, 0.35, 0).normalize();
            double flick = 0.6 + 0.4 * Math.sin(age * 3.3 + k * 1.7);
            double h = (0.25 + 0.45 * hash(seed, k)) * flick * life[k];
            float a = (float) (life[k] * alpha);
            d.beam(outer[k], outer[k].add(dir.scale(h)), 0.22, 0.02, pal.core(), a, pal.edge(), 0.0F);
        }
    }

    private static void frostShards(RuneVfxDraw d, Vec3[] inner, Vec3[] outer, double[] life, Palette pal,
                                    float alpha, long seed) {
        for (int k = 1; k < outer.length; k += 3) {
            Vec3 out = outer[k].subtract(inner[k]);
            double len = out.length();
            if (len < 1.0E-3 || life[k] < 0.25) continue;
            Vec3 dir = out.scale(1.0 / len).add(hashDir(seed, k).scale(0.35)).normalize();
            double h = (0.18 + 0.25 * hash(seed, k + 7)) * life[k];
            d.spike(outer[k].subtract(dir.scale(0.05)), outer[k].add(dir.scale(h)), 0.05, pal.main(),
                    (float) (0.85 * alpha * life[k]), 5);
        }
    }

    private static void frostSparkle(RuneVfxDraw d, Vec3[] outer, double[] life, Palette pal, float alpha, long seed,
                                     double age) {
        for (int k = 0; k < outer.length; k += 3) {
            float tw = (float) (0.5 + 0.5 * Math.sin(age * 4.0 + hash(seed, k) * 6.0));
            d.flare(outer[k], 0.12 + 0.08 * tw, age + k, pal.core(), (float) (life[k] * alpha * tw));
        }
    }

    private static void arcaneEcho(RuneVfxDraw d, Vec3[] inner, Vec3[] outer, double[] life, Palette pal, float alpha,
                                   long seed, double age) {
        // A second, slightly shifted pink echo of the edge: the cut seems to tear the air.
        Vec3 shift = new Vec3(0, 0.12, 0);
        for (int k = 0; k < outer.length - 1; k++) {
            float a0 = (float) (life[k] * alpha * 0.45);
            float a1 = (float) (life[k + 1] * alpha * 0.45);
            Vec3 e0 = lerp(inner[k], outer[k], 0.9).add(shift), e1 = lerp(inner[k + 1], outer[k + 1], 0.9).add(shift);
            d.quad(e0, 0xFF7BE5, a0, e1, 0xFF7BE5, a1, outer[k + 1].add(shift), 0xFF7BE5, 0.0F, outer[k].add(shift), 0xFF7BE5, 0.0F);
        }
        for (int k = 2; k < outer.length; k += 4) {
            Vec3 at = lerp(inner[k], outer[k], 0.7 + 0.2 * hash(seed, k)).add(0, 0.1 * Math.sin(age + k), 0);
            d.floatingGlyph(at, RuneFamily.ARCANE, 0.12, pal.core(), (float) (life[k] * alpha * 0.8));
        }
    }

    private static void leaves(RuneVfxDraw d, Vec3[] inner, Vec3[] outer, double[] life, Palette pal, float alpha,
                               long seed, double age) {
        for (int k = 1; k < outer.length; k += 2) {
            double fall = (1.0 - life[k]) * 0.6;
            Vec3 at = lerp(inner[k], outer[k], 0.8 + 0.25 * hash(seed, k)).add(0, -fall, 0);
            Vec3 a = hashDir(seed, k + 50).scale(0.09);
            Vec3 b = hashDir(seed, k + 90).scale(0.09);
            d.triangle(at.add(a), pal.main(), (float) (life[k] * alpha), at.subtract(a), pal.edge(), (float) (life[k] * alpha),
                    at.add(b.scale(1.6)), pal.core(), (float) (life[k] * alpha * 0.8));
        }
    }

    private static void edgeBolts(RuneVfxDraw d, Vec3[] outer, double[] life, Palette pal, float alpha, long seed,
                                  double age) {
        long flicker = (long) (age * 1.5);
        for (int k = 0; k + 3 < outer.length; k += 3) {
            float a = (float) (life[k + 3] * alpha);
            d.bolt(outer[k], outer[k + 3], seed + k * 31L + flicker * 977L, 0.16, 0.035, pal.main(), a, 0);
        }
    }

    private static void bloodDrops(RuneVfxDraw d, Vec3[] outer, double[] life, Palette pal, float alpha, long seed,
                                   double age) {
        for (int k = 1; k < outer.length; k += 2) {
            double t = 1.0 - life[k];
            Vec3 at = outer[k].add(0, -1.6 * t * t - 0.05, 0);
            d.beam(at, at.add(0, 0.18 + 0.2 * t, 0), 0.07, 0.02, pal.main(), (float) (life[k] * alpha), pal.edge(), 0.0F);
        }
    }

    private static void divineRays(RuneVfxDraw d, Vec3[] inner, Vec3[] outer, double[] life, Palette pal, float alpha,
                                   long seed) {
        for (int k = 2; k < outer.length; k += 4) {
            Vec3 out = outer[k].subtract(inner[k]);
            if (out.lengthSqr() < 1.0E-6) continue;
            Vec3 dir = out.normalize();
            double len = 0.6 + 0.8 * hash(seed, k);
            d.beam(outer[k], outer[k].add(dir.scale(len)), 0.06, 0.0, pal.core(), (float) (life[k] * alpha * 0.8), pal.edge(), 0.0F);
        }
    }

    private static void voidRim(RuneVfxDraw d, Vec3[] inner, Vec3[] outer, double[] life, Palette pal, float alpha,
                                long seed, double age) {
        for (int k = 0; k < outer.length; k += 3) {
            Vec3 at = lerp(inner[k], outer[k], 0.55);
            d.sprite(at, 0.22, pal.edge(), (float) (life[k] * alpha * 0.35));
        }
    }

    private static void soulWisps(RuneVfxDraw d, Vec3[] inner, Vec3[] outer, double[] life, Palette pal, float alpha,
                                  long seed, double age) {
        for (int k = 0; k + 1 < outer.length; k++) {
            double wave = Math.sin(age * 2.0 + k * 0.7) * 0.12;
            Vec3 a = lerp(inner[k], outer[k], 0.75).add(0, wave, 0);
            Vec3 b = lerp(inner[k + 1], outer[k + 1], 0.75).add(0, Math.sin(age * 2.0 + (k + 1) * 0.7) * 0.12, 0);
            d.beam(a, b, 0.05, pal.core(), (float) (life[k] * alpha * 0.5));
        }
    }

    // ------------------------------------------------------------------ sparks

    /**
     * Custom sparks: short glowing streaks thrown from {@code origin}, each with its own direction, speed
     * and delay. Stateless, so they cost nothing between frames.
     *
     * @param bias direction added to every spark (for directional bursts); zero for a sphere
     */
    public static void sparks(RuneVfxDraw d, Vec3 origin, double age, long seed, int count, double speed,
                              double gravity, double life, Vec3 bias, int color, int hot, double width, float alpha) {
        if (!d.glow || alpha <= 0.01F) return;
        for (int i = 0; i < count; i++) {
            double delay = hash(seed, i + 300) * life * 0.25;
            double t = age - delay;
            double lt = life * (0.6 + 0.4 * hash(seed, i + 500));
            if (t <= 0.0 || t >= lt) continue;
            Vec3 dir = hashDir(seed, i).add(bias).normalize();
            double v = speed * (0.35 + 0.65 * hash(seed, i + 700));
            double drag = 1.0 - Math.exp(-t * 0.35);
            Vec3 pos = origin.add(dir.scale(v * drag / 0.35)).add(0, -gravity * t * t * 0.5, 0);
            Vec3 vel = dir.scale(v * Math.exp(-t * 0.35)).add(0, -gravity * t, 0);
            Vec3 tail = pos.subtract(vel.scale(1.6));
            float k = (float) (1.0 - t / lt);
            d.beam(tail, pos, width * 0.4, width, color, 0.0F, hot, alpha * k);
        }
    }

    // ------------------------------------------------------------------ ground

    /** Glowing cracks running out from {@code center} on the ground. */
    public static void cracks(RuneVfxDraw d, Vec3 center, double radius, int count, long seed, int color, int hot,
                              float alpha, double grow) {
        if (!d.glow || alpha <= 0.01F) return;
        for (int i = 0; i < count; i++) {
            double ang = i * Math.PI * 2 / count + (hash(seed, i) - 0.5) * 0.5;
            double len = radius * (0.55 + 0.5 * hash(seed, i + 20)) * clamp01(grow);
            Vec3 prev = center.add(0, 0.04, 0);
            int segs = 4;
            for (int s = 1; s <= segs; s++) {
                double t = s / (double) segs;
                double a = ang + (hash(seed, i * 7 + s) - 0.5) * 0.5;
                Vec3 pt = around(center, len * t, a, 0.04);
                double w = 0.16 * (1.0 - t * 0.7);
                d.flatLine(prev, pt, UP, w * 2.6, color, alpha * 0.35F);
                d.flatLine(prev, pt, UP, w, hot, alpha);
                // small branch
                if (s == 2 && hash(seed, i + 90) > 0.45) {
                    Vec3 br = around(pt, len * 0.25, a + (hash(seed, i + 91) > 0.5 ? 0.7 : -0.7), 0.0);
                    d.flatLine(pt, br, UP, w * 0.6, hot, alpha * 0.8F);
                }
                prev = pt;
            }
        }
    }

    /** Expanding ring on the ground with a short wall rising from it. */
    public static void shockwave(RuneVfxDraw d, Vec3 center, double radius, double width, double height, int color,
                                 int hot, float alpha) {
        if (!d.glow || alpha <= 0.01F || radius <= 0.01) return;
        d.softRing(center.add(0, 0.06, 0), radius, width, 64, hot, alpha);
        d.ring(center.add(0, 0.05, 0), Math.max(0.0, radius - width * 2.2), radius, 64, color, 0.0F, alpha * 0.35F);
        if (height > 0.01) d.wall(center, radius, height, 56, color, alpha * 0.55F, 0.0F);
    }

    /** Chunks of rock (or ice) thrown out of the ground, falling back. Solid pass only. */
    public static void debris(RuneVfxDraw d, Vec3 center, double age, long seed, int count, double speed, int color,
                              double life) {
        if (d.glow) return;
        for (int i = 0; i < count; i++) {
            double t = age - hash(seed, i + 40) * 1.5;
            if (t <= 0.0 || t > life) continue;
            double ang = hash(seed, i) * Math.PI * 2;
            double out = speed * (0.4 + 0.6 * hash(seed, i + 10));
            double up = speed * (0.6 + 0.8 * hash(seed, i + 20));
            double y = up * t - 0.08 * t * t;
            if (y < -0.1) continue;
            Vec3 pos = around(center, out * t, ang, Math.max(0.0, y));
            double size = 0.06 + 0.1 * hash(seed, i + 30);
            float a = (float) clamp01((life - t) / 4.0);
            cube(d, pos, size, t * (1.0 + hash(seed, i + 60) * 2.0), RuneVfxDraw.mix(color, 0x000000, hash(seed, i + 70) * 0.35), a);
        }
    }

    /** A small spinning cube (debris, ice chunk). */
    public static void cube(RuneVfxDraw d, Vec3 c, double s, double spin, int color, float alpha) {
        Vec3 x = new Vec3(Math.cos(spin), Math.sin(spin * 0.7) * 0.3, Math.sin(spin)).normalize().scale(s);
        Vec3 y = new Vec3(-Math.sin(spin) * 0.3, 1.0, Math.cos(spin) * 0.3).normalize();
        Vec3 z = x.normalize().cross(y).normalize().scale(s);
        y = y.scale(s);
        box(d, c, x, y, z, color, alpha);
    }

    /** Box centred on {@code c} with half axes {@code x}, {@code y}, {@code z}; faces shaded by direction. */
    public static void box(RuneVfxDraw d, Vec3 c, Vec3 x, Vec3 y, Vec3 z, int color, float alpha) {
        Vec3[] corners = new Vec3[8];
        for (int i = 0; i < 8; i++) {
            corners[i] = c.add(x.scale((i & 1) == 0 ? -1 : 1)).add(y.scale((i & 2) == 0 ? -1 : 1)).add(z.scale((i & 4) == 0 ? -1 : 1));
        }
        int top = RuneVfxDraw.hot(color, 0.15);
        int sideA = color;
        int sideB = RuneVfxDraw.mix(color, 0x000000, 0.25);
        int bottom = RuneVfxDraw.mix(color, 0x000000, 0.45);
        d.quad(corners[2], corners[3], corners[7], corners[6], top, alpha);
        d.quad(corners[0], corners[1], corners[5], corners[4], bottom, alpha);
        d.quad(corners[0], corners[2], corners[6], corners[4], sideA, alpha);
        d.quad(corners[1], corners[3], corners[7], corners[5], sideA, alpha);
        d.quad(corners[0], corners[1], corners[3], corners[2], sideB, alpha);
        d.quad(corners[4], corners[5], corners[7], corners[6], sideB, alpha);
    }

    // ------------------------------------------------------------------ afterimage

    /**
     * A ghost of the swordsman: a body made of the player model's proportions, leaning into the dash with the
     * sword trailing, in light. Drawn in the additive pass with a brighter outline of the limbs.
     *
     * @param yawDeg   facing, Minecraft yaw
     * @param run      0..1 phase of the running stride
     * @param slashing true for the cut pose (sword swept out to the side) instead of the dash pose
     */
    public static void afterimage(RuneVfxDraw d, Vec3 feet, double yawDeg, double height, double run, boolean slashing,
                                  int color, int core, float alpha) {
        if (!d.glow || alpha <= 0.01F) return;
        double rad = Math.toRadians(yawDeg);
        Vec3 fwd = new Vec3(-Math.sin(rad), 0, Math.cos(rad));
        Vec3 right = new Vec3(-fwd.z, 0, fwd.x);
        double s = height / 1.8;
        double lean = slashing ? 0.25 : 0.5;
        double px = 1.0 / 16.0 * s;
        // A ghost, not a statue: a faint body with a bright rim, fading towards the feet.
        float fill = alpha * 0.12F;
        float rim = alpha * 0.7F;
        double edge = 0.018 * s;
        // legs
        double stride = Math.sin(run * Math.PI * 2) * 0.6;
        ghostLimb(d, feet.add(right.scale(-2 * px)), fwd, 12 * px, 2 * px, stride, color, core, fill * 0.6F, rim * 0.45F, edge);
        ghostLimb(d, feet.add(right.scale(2 * px)), fwd, 12 * px, 2 * px, -stride, color, core, fill * 0.6F, rim * 0.45F, edge);
        // body
        Vec3 hip = feet.add(0, 12 * px, 0);
        Vec3 chest = feet.add(0, 24 * px, 0).add(fwd.scale(Math.sin(lean) * 12 * px));
        Vec3 bodyC = hip.add(chest).scale(0.5);
        Vec3 bodyUp = chest.subtract(hip).normalize();
        Vec3 bodyF = right.cross(bodyUp).normalize().scale(-1);
        ghostBox(d, bodyC, right.scale(4 * px), bodyUp.scale(6 * px), bodyF.scale(2 * px), color, core, fill, rim * 0.8F, edge);
        // head
        Vec3 head = chest.add(bodyUp.scale(4 * px));
        ghostBox(d, head, right.scale(4 * px), bodyUp.scale(4 * px), bodyF.scale(4 * px), color, core, fill, rim, edge);
        // arms and sword
        Vec3 shoulderR = chest.add(right.scale(6 * px)).subtract(bodyUp.scale(2 * px));
        Vec3 shoulderL = chest.add(right.scale(-6 * px)).subtract(bodyUp.scale(2 * px));
        Vec3 swordArm = slashing ? right.scale(0.85).add(fwd.scale(0.5)).normalize()
                : fwd.scale(-0.8).add(0, -0.45, 0).add(right.scale(0.25)).normalize();
        Vec3 offArm = fwd.scale(0.6).add(0, -0.6, 0).normalize();
        Vec3 handR = shoulderR.add(swordArm.scale(10 * px));
        Vec3 handL = shoulderL.add(offArm.scale(10 * px));
        ghostSegment(d, shoulderR, handR, 2 * px, color, core, fill, rim * 0.8F, edge);
        ghostSegment(d, shoulderL, handL, 2 * px, color, core, fill, rim * 0.6F, edge);
        Vec3 blade = slashing ? right.scale(0.9).add(fwd.scale(0.35)).add(0, 0.1, 0).normalize()
                : fwd.scale(-1.0).add(0, 0.15, 0).normalize();
        Vec3 tip = handR.add(blade.scale(1.05 * s));
        d.beam(handR, tip, 0.07 * s, 0.02 * s, core, alpha, color, alpha * 0.6F);
        d.beam(handR, tip, 0.24 * s, 0.08 * s, color, alpha * 0.25F, color, 0.0F);
    }

    /** A box drawn as a ghost: faint faces and bright edges. */
    private static void ghostBox(RuneVfxDraw d, Vec3 c, Vec3 x, Vec3 y, Vec3 z, int color, int core, float fill,
                                 float rim, double edge) {
        if (fill > 0.005F) box(d, c, x, y, z, color, fill);
        if (rim <= 0.01F) return;
        Vec3[] k = new Vec3[8];
        for (int i = 0; i < 8; i++) {
            k[i] = c.add(x.scale((i & 1) == 0 ? -1 : 1)).add(y.scale((i & 2) == 0 ? -1 : 1)).add(z.scale((i & 4) == 0 ? -1 : 1));
        }
        int hot = RuneVfxDraw.mix(color, core, 0.3);
        for (int i = 0; i < 8; i++) {
            for (int bit = 1; bit <= 4; bit <<= 1) {
                if ((i & bit) != 0) continue;
                // The upper edges are brighter: the ghost fades towards the ground.
                float a = rim * ((i & 2) != 0 || bit == 2 ? 1.0F : 0.6F);
                d.beam(k[i], k[i | bit], edge, hot, a);
            }
        }
    }

    private static void ghostSegment(RuneVfxDraw d, Vec3 from, Vec3 to, double half, int color, int core, float fill,
                                     float rim, double edge) {
        Vec3 axis = to.subtract(from);
        double len = axis.length();
        if (len < 1.0E-4) return;
        Vec3 dir = axis.scale(1.0 / len);
        Vec3 a = dir.cross(Math.abs(dir.y) < 0.9 ? UP : new Vec3(1, 0, 0)).normalize().scale(half);
        Vec3 b = dir.cross(a.normalize()).normalize().scale(half);
        ghostBox(d, from.add(axis.scale(0.5)), a, dir.scale(len * 0.5), b, color, core, fill, rim, edge);
    }

    private static void ghostLimb(RuneVfxDraw d, Vec3 top, Vec3 fwd, double length, double half, double swing,
                                  int color, int core, float fill, float rim, double edge) {
        Vec3 hip = top.add(0, length, 0);
        Vec3 dir = new Vec3(0, -Math.cos(swing), 0).add(fwd.scale(Math.sin(swing))).normalize();
        ghostSegment(d, hip, hip.add(dir.scale(length)), half, color, core, fill, rim, edge);
    }

}
