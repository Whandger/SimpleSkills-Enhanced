package com.github.ob_yekt.simpleskills.imbuement.vfx;

import com.github.ob_yekt.simpleskills.imbuement.RuneFamily;
import com.github.ob_yekt.simpleskills.imbuement.RuneGlyphs;
import com.github.ob_yekt.simpleskills.imbuement.RuneType;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4fc;

/**
 * Drawing kit for rune effects. Coordinates are relative to the camera (the camera sits at the origin),
 * so camera-facing ribbons only need the point itself. Every quad is emitted with both windings so it
 * shows from either side whatever the render type's culling.
 */
public final class RuneVfxDraw {
    public final Matrix4fc matrix;
    public final VertexConsumer out;
    /** True in the additive (light) pass, false in the solid (matter) pass. */
    public final boolean glow;

    public RuneVfxDraw(Matrix4fc matrix, VertexConsumer out, boolean glow) {
        this.matrix = matrix;
        this.out = out;
        this.glow = glow;
    }

    // ------------------------------------------------------------------ colour helpers

    public static float r(int rgb) { return ((rgb >> 16) & 0xFF) / 255.0F; }
    public static float g(int rgb) { return ((rgb >> 8) & 0xFF) / 255.0F; }
    public static float b(int rgb) { return (rgb & 0xFF) / 255.0F; }

    public static int mix(int a, int b, double t) {
        double k = Math.max(0.0, Math.min(1.0, t));
        int r = (int) Math.round(((a >> 16) & 0xFF) + ((((b >> 16) & 0xFF) - ((a >> 16) & 0xFF)) * k));
        int g = (int) Math.round(((a >> 8) & 0xFF) + ((((b >> 8) & 0xFF) - ((a >> 8) & 0xFF)) * k));
        int bl = (int) Math.round((a & 0xFF) + (((b & 0xFF) - (a & 0xFF)) * k));
        return (r << 16) | (g << 8) | bl;
    }

    public static int hot(int rgb, double heat) {
        return mix(rgb, 0xFFFFFF, heat);
    }

    // ------------------------------------------------------------------ raw geometry

    private void vertex(Vec3 p, int rgb, float alpha) {
        out.addVertex(matrix, (float) p.x, (float) p.y, (float) p.z)
                .setColor(r(rgb), g(rgb), b(rgb), Math.max(0.0F, Math.min(1.0F, alpha)));
    }

    /** Quad with one colour and alpha per corner, both windings. */
    public void quad(Vec3 a, int ca, float aa, Vec3 b, int cb, float ab, Vec3 c, int cc, float ac,
                     Vec3 d, int cd, float ad) {
        if (aa <= 0.002F && ab <= 0.002F && ac <= 0.002F && ad <= 0.002F) return;
        vertex(a, ca, aa); vertex(b, cb, ab); vertex(c, cc, ac); vertex(d, cd, ad);
        vertex(d, cd, ad); vertex(c, cc, ac); vertex(b, cb, ab); vertex(a, ca, aa);
    }

    public void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int rgb, float alpha) {
        quad(a, rgb, alpha, b, rgb, alpha, c, rgb, alpha, d, rgb, alpha);
    }

    public void triangle(Vec3 a, int ca, float aa, Vec3 b, int cb, float ab, Vec3 c, int cc, float ac) {
        quad(a, ca, aa, b, cb, ab, c, cc, ac, c, cc, ac);
    }

    // ------------------------------------------------------------------ ribbons

    private static Vec3 side(Vec3 a, Vec3 b) {
        Vec3 dir = b.subtract(a);
        Vec3 mid = a.add(b).scale(0.5);
        Vec3 s = dir.cross(mid);
        if (s.lengthSqr() < 1.0E-10) s = dir.cross(new Vec3(0, 1, 0));
        if (s.lengthSqr() < 1.0E-10) s = new Vec3(1, 0, 0);
        return s.normalize();
    }

    /** Camera-facing strip from a to b with a soft edge: bright core, transparent rims. */
    public void beam(Vec3 a, Vec3 b, double widthA, double widthB, int colA, float alphaA, int colB, float alphaB) {
        Vec3 s = side(a, b);
        Vec3 ha = s.scale(widthA * 0.5);
        Vec3 hb = s.scale(widthB * 0.5);
        Vec3 qa = ha.scale(0.35);
        Vec3 qb = hb.scale(0.35);
        // core
        quad(a.add(qa), colA, alphaA, b.add(qb), colB, alphaB, b.subtract(qb), colB, alphaB, a.subtract(qa), colA, alphaA);
        // soft rims
        quad(a.add(ha), colA, 0.0F, b.add(hb), colB, 0.0F, b.add(qb), colB, alphaB, a.add(qa), colA, alphaA);
        quad(a.subtract(qa), colA, alphaA, b.subtract(qb), colB, alphaB, b.subtract(hb), colB, 0.0F, a.subtract(ha), colA, 0.0F);
    }

    public void beam(Vec3 a, Vec3 b, double width, int rgb, float alpha) {
        beam(a, b, width, width, rgb, alpha, rgb, alpha);
    }

    /** Glowing line: wide faint halo, then a hot thin core. */
    public void glowLine(Vec3 a, Vec3 b, double width, int rgb, float alpha) {
        beam(a, b, width * 3.2, rgb, alpha * 0.35F);
        beam(a, b, width, hot(rgb, 0.35), alpha);
        beam(a, b, width * 0.35, hot(rgb, 0.85), alpha);
    }

    /** Camera-facing trail through the points, tapering from head (last point) to tail. */
    public void trail(List<Vec3> points, double width, int rgb, float alpha) {
        int n = points.size();
        if (n < 2) return;
        for (int i = 0; i < n - 1; i++) {
            double t0 = i / (double) (n - 1);
            double t1 = (i + 1) / (double) (n - 1);
            beam(points.get(i), points.get(i + 1), width * t0, width * t1,
                    hot(rgb, t0 * 0.5), (float) (alpha * t0), hot(rgb, t1 * 0.5), (float) (alpha * t1));
        }
    }

    // ------------------------------------------------------------------ billboards

    private static Vec3[] basis(Vec3 p) {
        Vec3 f = p.lengthSqr() < 1.0E-8 ? new Vec3(0, 0, 1) : p.normalize();
        Vec3 right = f.cross(new Vec3(0, 1, 0));
        if (right.lengthSqr() < 1.0E-6) right = new Vec3(1, 0, 0);
        right = right.normalize();
        Vec3 up = right.cross(f).normalize();
        return new Vec3[]{right, up};
    }

    /** Soft round glow facing the camera. */
    public void sprite(Vec3 p, double size, int rgb, float alpha) {
        alpha *= glare(p);
        if (alpha <= 0.004F) return;
        spriteRaw(p, size, rgb, alpha);
    }

    /**
     * A billboard right in front of the eye covers the whole screen (the caster's own strike flash in first
     * person, a burst the camera walks into); within a block and a half it gives way.
     */
    private static float glare(Vec3 p) {
        return RuneFxKit.nearFade(p, 0.35, 1.5);
    }

    private void spriteRaw(Vec3 p, double size, int rgb, float alpha) {
        Vec3[] bs = basis(p);
        int seg = 12;
        for (int i = 0; i < seg; i++) {
            double a0 = i * Math.PI * 2 / seg;
            double a1 = (i + 1) * Math.PI * 2 / seg;
            Vec3 e0 = p.add(bs[0].scale(Math.cos(a0) * size)).add(bs[1].scale(Math.sin(a0) * size));
            Vec3 e1 = p.add(bs[0].scale(Math.cos(a1) * size)).add(bs[1].scale(Math.sin(a1) * size));
            triangle(p, hot(rgb, 0.6), alpha, e0, rgb, 0.0F, e1, rgb, 0.0F);
        }
    }

    /** Four-pointed star flare facing the camera. */
    public void flare(Vec3 p, double size, double rotation, int rgb, float alpha) {
        alpha *= glare(p);
        if (alpha <= 0.004F) return;
        Vec3[] bs = basis(p);
        spriteRaw(p, size * 0.55, rgb, alpha * 0.8F);
        for (int i = 0; i < 4; i++) {
            double ang = rotation + i * Math.PI / 2;
            Vec3 dir = bs[0].scale(Math.cos(ang)).add(bs[1].scale(Math.sin(ang)));
            Vec3 perp = bs[0].scale(Math.cos(ang + Math.PI / 2)).add(bs[1].scale(Math.sin(ang + Math.PI / 2)));
            double len = size * (i % 2 == 0 ? 1.6 : 1.1);
            Vec3 tip = p.add(dir.scale(len));
            Vec3 w = perp.scale(size * 0.09);
            triangle(p.add(w), hot(rgb, 0.8), alpha, tip, rgb, 0.0F, p.subtract(w), hot(rgb, 0.8), alpha);
        }
    }

    // ------------------------------------------------------------------ ground shapes

    /** Flat ring on the ground (horizontal annulus) with an alpha gradient across its width. */
    public void ring(Vec3 center, double inner, double outer, int seg, int rgb, float alphaIn, float alphaOut) {
        if (outer <= 0.0) return;
        inner = Math.max(0.0, inner);
        for (int i = 0; i < seg; i++) {
            double a0 = i * Math.PI * 2 / seg;
            double a1 = (i + 1) * Math.PI * 2 / seg;
            double c0 = Math.cos(a0), s0 = Math.sin(a0), c1 = Math.cos(a1), s1 = Math.sin(a1);
            quad(center.add(c0 * inner, 0, s0 * inner), rgb, alphaIn,
                    center.add(c1 * inner, 0, s1 * inner), rgb, alphaIn,
                    center.add(c1 * outer, 0, s1 * outer), rgb, alphaOut,
                    center.add(c0 * outer, 0, s0 * outer), rgb, alphaOut);
        }
    }

    /** Ring with a bright line in the middle that fades to both sides. */
    public void softRing(Vec3 center, double radius, double width, int seg, int rgb, float alpha) {
        ring(center, radius - width * 0.5, radius, seg, hot(rgb, 0.3), 0.0F, alpha);
        ring(center, radius, radius + width * 0.5, seg, hot(rgb, 0.3), alpha, 0.0F);
    }

    /** Filled disc, bright in the middle. */
    public void disc(Vec3 center, double radius, int seg, int rgb, float alphaCenter, float alphaEdge) {
        ring(center, 0.0, radius, seg, rgb, alphaCenter, alphaEdge);
    }

    /** Vertical cylinder wall (shockwave, pillar of light), fading towards the top. */
    public void wall(Vec3 center, double radius, double height, int seg, int rgb, float alphaBottom, float alphaTop) {
        for (int i = 0; i < seg; i++) {
            double a0 = i * Math.PI * 2 / seg;
            double a1 = (i + 1) * Math.PI * 2 / seg;
            Vec3 p0 = center.add(Math.cos(a0) * radius, 0, Math.sin(a0) * radius);
            Vec3 p1 = center.add(Math.cos(a1) * radius, 0, Math.sin(a1) * radius);
            quad(p0, rgb, alphaBottom, p1, rgb, alphaBottom, p1.add(0, height, 0), rgb, alphaTop,
                    p0.add(0, height, 0), rgb, alphaTop);
        }
    }

    // ------------------------------------------------------------------ flat strokes and glyphs

    /** Flat stroke lying in the plane spanned by its direction and {@code normal}. */
    public void flatLine(Vec3 a, Vec3 b, Vec3 normal, double width, int rgb, float alpha) {
        Vec3 dir = b.subtract(a);
        Vec3 s = dir.cross(normal);
        if (s.lengthSqr() < 1.0E-10) return;
        s = s.normalize().scale(width * 0.5);
        Vec3 e = dir.normalize().scale(width * 0.5);
        quad(a.subtract(e).add(s), b.add(e).add(s), b.add(e).subtract(s), a.subtract(e).subtract(s), rgb, alpha);
    }

    /** A rune glyph drawn flat in the plane (axisX, axisY) around {@code center}. */
    public void glyph(Vec3 center, Vec3 axisX, Vec3 axisY, RuneFamily family, double halfX, double halfY,
                      double width, int rgb, float alpha) {
        glyph(center, axisX, axisY, RuneGlyphs.strokes(family), halfX, halfY, width, rgb, alpha);
    }

    /** The glyph of one rune, drawn flat in the plane (axisX, axisY) around {@code center}. */
    public void glyph(Vec3 center, Vec3 axisX, Vec3 axisY, RuneType type, double halfX, double halfY,
                      double width, int rgb, float alpha) {
        glyph(center, axisX, axisY, RuneGlyphs.strokes(type), halfX, halfY, width * RuneGlyphs.lineScale(type), rgb, alpha);
    }

    private void glyph(Vec3 center, Vec3 axisX, Vec3 axisY, double[][] strokes, double halfX, double halfY,
                       double width, int rgb, float alpha) {
        Vec3 normal = axisX.cross(axisY);
        if (normal.lengthSqr() < 1.0E-10) return;
        normal = normal.normalize();
        for (double[] stroke : strokes) {
            for (int i = 0; i + 3 < stroke.length; i += 2) {
                Vec3 a = center.add(axisX.scale(stroke[i] * halfX)).add(axisY.scale(stroke[i + 1] * halfY));
                Vec3 b = center.add(axisX.scale(stroke[i + 2] * halfX)).add(axisY.scale(stroke[i + 3] * halfY));
                if (glow) flatLine(a, b, normal, width * 3.0, rgb, alpha * 0.3F);
                flatLine(a, b, normal, width, hot(rgb, glow ? 0.55 : 0.0), alpha);
            }
        }
    }

    /** Camera-facing glyph of one rune floating at a point. */
    public void floatingGlyph(Vec3 p, RuneType type, double size, int rgb, float alpha) {
        Vec3[] bs = basis(p);
        glyph(p, bs[0], bs[1], type, size * 0.6, size, size * 0.12, rgb, alpha);
    }

    /** Camera-facing glyph floating at a point. */
    public void floatingGlyph(Vec3 p, RuneFamily family, double size, int rgb, float alpha) {
        Vec3[] bs = basis(p);
        glyph(p, bs[0], bs[1], family, size * 0.6, size, size * 0.12, rgb, alpha);
    }

    /**
     * Magic circle on the ground: double outer ring, ticks, a rotating star, six small glyphs around and the
     * family glyph in the middle. {@code open} grows from 0 to 1 while the circle is drawn in.
     */
    public void sigil(Vec3 center, double radius, double rotation, RuneFamily family, int rgb, float alpha, double open) {
        sigil(center, radius, rotation, family, null, rgb, alpha, open);
    }

    /** As above, with the rune's own glyph in the middle. */
    public void sigil(Vec3 center, double radius, double rotation, RuneType type, int rgb, float alpha, double open) {
        sigil(center, radius, rotation, type.family(), type, rgb, alpha, open);
    }

    private void sigil(Vec3 center, double radius, double rotation, RuneFamily family, RuneType type, int rgb,
                       float alpha, double open) {
        if (!glow || alpha <= 0.01F) return;
        double k = Math.max(0.0, Math.min(1.0, open));
        Vec3 c = center.add(0, 0.03, 0);
        int seg = 64;
        int shown = (int) Math.ceil(seg * k);
        double r1 = radius;
        double r2 = radius * 0.86;
        double lw = Math.max(0.05, radius * 0.035);
        for (int i = 0; i < shown; i++) {
            double a0 = rotation + i * Math.PI * 2 / seg;
            double a1 = rotation + (i + 1) * Math.PI * 2 / seg;
            flatLine(point(c, r1, a0), point(c, r1, a1), new Vec3(0, 1, 0), lw, hot(rgb, 0.4), alpha);
            flatLine(point(c, r2, -a0), point(c, r2, -a1), new Vec3(0, 1, 0), lw * 0.7, rgb, alpha * 0.9F);
        }
        ring(c, r1 - lw * 3, r1 + lw * 3, seg, rgb, 0.0F, alpha * 0.18F * (float) k);
        // ticks between the rings
        for (int i = 0; i < 24 && i < shown / 2 + 1; i++) {
            double ang = rotation + i * Math.PI * 2 / 24;
            flatLine(point(c, r2 + lw, ang), point(c, r1 - lw, ang), new Vec3(0, 1, 0), lw * 0.6, rgb, alpha * 0.8F);
        }
        if (k < 0.35) return;
        float inner = (float) Math.min(1.0, (k - 0.35) / 0.4) * alpha;
        // rotating hexagram
        double rs = radius * 0.78;
        for (int tri = 0; tri < 2; tri++) {
            for (int i = 0; i < 3; i++) {
                double a0 = -rotation * 1.6 + tri * Math.PI / 3 + i * Math.PI * 2 / 3;
                double a1 = -rotation * 1.6 + tri * Math.PI / 3 + (i + 1) * Math.PI * 2 / 3;
                flatLine(point(c, rs, a0), point(c, rs, a1), new Vec3(0, 1, 0), lw * 0.8, rgb, inner * 0.85F);
            }
        }
        // six small glyphs on the ring band
        for (int i = 0; i < 6; i++) {
            double ang = rotation + i * Math.PI / 3 + Math.PI / 6;
            Vec3 at = point(c, (r1 + r2) * 0.5, ang);
            Vec3 tangent = new Vec3(-Math.sin(ang), 0, Math.cos(ang));
            Vec3 outward = new Vec3(Math.cos(ang), 0, Math.sin(ang));
            glyph(at, tangent, outward, family, radius * 0.045, radius * 0.06, lw * 0.55, rgb, inner);
        }
        // central glyph
        Vec3 ax = new Vec3(Math.cos(rotation * 0.5), 0, Math.sin(rotation * 0.5));
        Vec3 ay = new Vec3(-Math.sin(rotation * 0.5), 0, Math.cos(rotation * 0.5));
        if (type != null) {
            glyph(c.add(0, 0.01, 0), ax, ay, type, radius * 0.26, radius * 0.38, lw * 1.3, rgb, inner);
        } else {
            glyph(c.add(0, 0.01, 0), ax, ay, family, radius * 0.26, radius * 0.38, lw * 1.3, rgb, inner);
        }
        disc(c, radius * 0.5, 24, rgb, inner * 0.22F, 0.0F);
    }

    private static Vec3 point(Vec3 c, double r, double ang) {
        return c.add(Math.cos(ang) * r, 0, Math.sin(ang) * r);
    }

    // ------------------------------------------------------------------ lightning

    /** Jagged lightning between two points with branches; the shape changes with {@code seed}. */
    public void bolt(Vec3 a, Vec3 b, long seed, double jitter, double width, int rgb, float alpha, int branches) {
        java.util.Random random = new java.util.Random(seed);
        Vec3 diff = b.subtract(a);
        double len = diff.length();
        if (len < 1.0E-3) return;
        int segments = Math.max(4, (int) (len * 2.5));
        Vec3 dir = diff.scale(1.0 / len);
        Vec3 p1 = dir.cross(new Vec3(0, 1, 0));
        if (p1.lengthSqr() < 1.0E-6) p1 = new Vec3(1, 0, 0);
        p1 = p1.normalize();
        Vec3 p2 = dir.cross(p1).normalize();
        Vec3 prev = a;
        for (int i = 1; i <= segments; i++) {
            double t = i / (double) segments;
            Vec3 base = a.add(diff.scale(t));
            double amp = i == segments ? 0.0 : jitter * Math.sin(Math.PI * t) * (0.5 + random.nextDouble());
            Vec3 next = base.add(p1.scale((random.nextDouble() - 0.5) * 2 * amp))
                    .add(p2.scale((random.nextDouble() - 0.5) * 2 * amp));
            glowLine(prev, next, width, rgb, alpha);
            if (branches > 0 && random.nextDouble() < 0.28 && i < segments - 1) {
                Vec3 out = dir.scale(0.6).add(p1.scale(random.nextDouble() - 0.5)).add(p2.scale(random.nextDouble() - 0.5));
                Vec3 end = next.add(out.normalize().scale(len * (0.12 + random.nextDouble() * 0.15)));
                bolt(next, end, random.nextLong(), jitter * 0.5, width * 0.55, rgb, alpha * 0.75F, branches - 1);
            }
            prev = next;
        }
    }

    // ------------------------------------------------------------------ solids

    /** Pointed crystal or thorn from base to tip (solid pass) with a light edge (glow pass). */
    public void spike(Vec3 base, Vec3 tip, double radius, int rgb, float alpha, int sides) {
        Vec3 axis = tip.subtract(base);
        double len = axis.length();
        if (len < 1.0E-4 || radius <= 0.0) return;
        axis = axis.scale(1.0 / len);
        Vec3 a = axis.cross(Math.abs(axis.y) < 0.9 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0)).normalize();
        Vec3 bb = axis.cross(a).normalize();
        for (int i = 0; i < sides; i++) {
            double a0 = i * Math.PI * 2 / sides;
            double a1 = (i + 1) * Math.PI * 2 / sides;
            Vec3 v0 = base.add(a.scale(Math.cos(a0) * radius)).add(bb.scale(Math.sin(a0) * radius));
            Vec3 v1 = base.add(a.scale(Math.cos(a1) * radius)).add(bb.scale(Math.sin(a1) * radius));
            double shade = 0.65 + 0.35 * (0.5 + 0.5 * Math.cos(a0 - 0.8));
            int col = glow ? hot(rgb, 0.5) : mix(0x000000, rgb, shade);
            float al = glow ? alpha * 0.35F : alpha;
            triangle(v0, col, al, v1, col, al, tip, glow ? hot(rgb, 0.9) : hot(rgb, 0.3), glow ? alpha * 0.6F : alpha);
        }
    }

    /** Sphere made of quads; with {@code glow} it becomes a light shell. */
    public void sphere(Vec3 center, double radius, int rgb, float alpha, int lat, int lon) {
        Vec3[][] rings = new Vec3[lat + 1][lon];
        for (int i = 0; i <= lat; i++) {
            double phi = -Math.PI / 2 + Math.PI * i / lat;
            for (int j = 0; j < lon; j++) {
                double theta = Math.PI * 2 * j / lon;
                rings[i][j] = center.add(Math.cos(phi) * Math.cos(theta) * radius, Math.sin(phi) * radius,
                        Math.cos(phi) * Math.sin(theta) * radius);
            }
        }
        for (int i = 0; i < lat; i++) {
            for (int j = 0; j < lon; j++) {
                int k = (j + 1) % lon;
                // Edge-on faces glow brighter, like a soap bubble rim.
                Vec3 mid = rings[i][j].add(rings[i + 1][k]).scale(0.5);
                Vec3 normal = mid.subtract(center).normalize();
                Vec3 view = mid.lengthSqr() < 1.0E-8 ? new Vec3(0, 0, 1) : mid.normalize();
                double rim = 1.0 - Math.abs(normal.dot(view));
                float al = glow ? (float) (alpha * (0.25 + 0.75 * rim * rim)) : alpha;
                int col = glow ? hot(rgb, rim * 0.4) : mix(0x000000, rgb, 0.55 + 0.45 * (0.5 + 0.5 * normal.y));
                quad(rings[i][j], rings[i][k], rings[i + 1][k], rings[i + 1][j], col, al);
            }
        }
    }

    /** Crescent arc (sword wave) facing up, from angle a0 to a1 around {@code center}. */
    public void crescent(Vec3 center, Vec3 forward, double radius, double thickness, double halfAngle,
                         int rgb, float alpha) {
        crescent(center, forward, radius, thickness, halfAngle, rgb, hot(rgb, 0.7), alpha);
    }

    /** A crescent whose body fades from {@code rgb} inside to {@code edge} on its leading rim. */
    public void crescent(Vec3 center, Vec3 forward, double radius, double thickness, double halfAngle,
                         int rgb, int edge, float alpha) {
        crescent(center, forward, radius, thickness, halfAngle, rgb, 0.0F, edge, alpha);
    }

    /** As above, with the inner side of the body at {@code innerAlpha} instead of fully clear. */
    public void crescent(Vec3 center, Vec3 forward, double radius, double thickness, double halfAngle,
                         int rgb, float innerAlpha, int edge, float alpha) {
        crescent(center, forward, 0.0, radius, thickness, halfAngle, rgb, innerAlpha, edge, alpha);
    }

    /**
     * As above, with the crescent's plane rolled by {@code roll} radians about its direction of travel: a
     * diagonal cut that still reads as a curve when seen from the side, where a flat one is only a line.
     */
    public void crescent(Vec3 center, Vec3 forward, double roll, double radius, double thickness, double halfAngle,
                         int rgb, float innerAlpha, int edge, float alpha) {
        Vec3 f = new Vec3(forward.x, 0, forward.z);
        if (f.lengthSqr() < 1.0E-6) return;
        f = f.normalize();
        Vec3 s = new Vec3(-f.z, 0, f.x);
        if (roll != 0.0) s = s.scale(Math.cos(roll)).add(0, Math.sin(roll), 0);
        int seg = 18;
        for (int i = 0; i < seg; i++) {
            double t0 = -halfAngle + 2 * halfAngle * i / seg;
            double t1 = -halfAngle + 2 * halfAngle * (i + 1) / seg;
            double w0 = thickness * Math.cos(t0 / halfAngle * Math.PI / 2);
            double w1 = thickness * Math.cos(t1 / halfAngle * Math.PI / 2);
            Vec3 d0 = f.scale(Math.cos(t0)).add(s.scale(Math.sin(t0)));
            Vec3 d1 = f.scale(Math.cos(t1)).add(s.scale(Math.sin(t1)));
            Vec3 o0 = center.add(d0.scale(radius));
            Vec3 o1 = center.add(d1.scale(radius));
            Vec3 i0 = center.add(d0.scale(radius - w0));
            Vec3 i1 = center.add(d1.scale(radius - w1));
            quad(i0, rgb, innerAlpha, i1, rgb, innerAlpha, o1, edge, alpha, o0, edge, alpha);
            Vec3 e0 = center.add(d0.scale(radius + w0 * 0.25));
            Vec3 e1 = center.add(d1.scale(radius + w1 * 0.25));
            quad(o0, edge, alpha, o1, edge, alpha, e1, rgb, 0.0F, e0, rgb, 0.0F);
        }
    }
}
