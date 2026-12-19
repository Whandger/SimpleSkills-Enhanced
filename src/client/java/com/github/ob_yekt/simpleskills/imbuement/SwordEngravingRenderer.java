package com.github.ob_yekt.simpleskills.imbuement;

import com.github.ob_yekt.simpleskills.prayer.PrayerVfxGeometry;
import com.github.ob_yekt.simpleskills.runes.RuneEquipmentVfxRenderer;
import com.github.ob_yekt.simpleskills.runes.RuneVfxPrimitives.ItemGeometryInfo;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4fc;

/**
 * Draws engraved runes along the blade of a sword, on both faces, following the blade's direction.
 * Each family has its own glyph and colour. The glyph glows when ready, flashes on activation,
 * turns grey on cooldown and fades back to its colour as the cooldown runs out.
 */
public final class SwordEngravingRenderer {
    private static final Map<ItemStackRenderState, Pending> PENDING =
            Collections.synchronizedMap(new WeakHashMap<>());

    private record Pending(List<RuneType> slots, int count) {}

    /** Glyph strokes per family in blade-local units: u along the blade, v across it, both in [-1, 1]. */
    private static final double[][][] GLYPHS = new double[RuneFamily.values().length][][];

    static {
        GLYPHS[RuneFamily.FIRE.ordinal()] = new double[][]{
                {-0.8, -0.7, 0.8, 0.0}, {0.8, 0.0, -0.8, 0.7}, {-0.3, 0.0, 0.25, 0.0}};
        GLYPHS[RuneFamily.FROST.ordinal()] = new double[][]{
                {-1.0, 0.0, 1.0, 0.0}, {-0.5, -0.85, 0.5, 0.85}, {-0.5, 0.85, 0.5, -0.85}};
        GLYPHS[RuneFamily.ARCANE.ordinal()] = new double[][]{
                {-1.0, 0.0, 0.0, 0.8}, {0.0, 0.8, 1.0, 0.0}, {1.0, 0.0, 0.0, -0.8}, {0.0, -0.8, -1.0, 0.0},
                {-0.25, 0.0, 0.25, 0.0}};
        GLYPHS[RuneFamily.NATURE.ordinal()] = new double[][]{
                {-1.0, 0.0, 1.0, 0.0}, {0.05, 0.0, 0.9, 0.75}, {0.05, 0.0, 0.9, -0.75}};
        GLYPHS[RuneFamily.LIGHTNING.ordinal()] = new double[][]{
                {-1.0, 0.55, -0.15, -0.4}, {-0.15, -0.4, 0.15, 0.4}, {0.15, 0.4, 1.0, -0.55}};
        GLYPHS[RuneFamily.BLOOD.ordinal()] = new double[][]{
                {-1.0, 0.0, 1.0, 0.0}, {0.35, -0.8, 0.35, 0.8}, {-0.45, -0.5, -0.45, 0.5}};
        GLYPHS[RuneFamily.DIVINE.ordinal()] = new double[][]{
                {-1.0, 0.0, 1.0, 0.0}, {0.0, -0.9, 0.0, 0.9}, {-0.55, -0.55, 0.55, 0.55}, {-0.55, 0.55, 0.55, -0.55}};
        GLYPHS[RuneFamily.VOID.ordinal()] = new double[][]{
                {-0.9, 0.0, -0.45, 0.75}, {-0.45, 0.75, 0.45, 0.75}, {0.45, 0.75, 0.9, 0.0},
                {0.9, 0.0, 0.45, -0.75}, {0.45, -0.75, -0.45, -0.75}, {-0.45, -0.75, -0.9, 0.0},
                {-0.15, 0.0, 0.15, 0.0}};
        GLYPHS[RuneFamily.SOUL.ordinal()] = new double[][]{
                {-1.0, 0.0, -0.5, 0.6}, {-0.5, 0.6, 0.0, 0.0}, {0.0, 0.0, 0.5, -0.6}, {0.5, -0.6, 1.0, 0.0}};
    }

    private SwordEngravingRenderer() {}

    /** Called when the item model is resolved: remembers the runes of this sword for its render state. */
    public static void capture(ItemStackRenderState state, ItemStack stack) {
        if (state == null) return;
        PENDING.remove(state);
        if (!SwordRunes.isEligibleSword(stack)) return;
        int count = SwordRunes.slotCount(stack);
        if (count <= 0) return;
        PENDING.put(state, new Pending(SwordRunes.slots(stack), count));
    }

    /** Called after the sword model is submitted, with the item's display transform active. */
    public static void submit(ItemStackRenderState state, PoseStack poseStack, SubmitNodeCollector collector) {
        if (state == null) return;
        Pending pending = PENDING.remove(state);
        if (pending == null) return;
        ItemGeometryInfo info = RuneEquipmentVfxRenderer.swordGeometry(state);
        if (info == null) return;
        // Matter pass (normal blending) keeps the rune's own colour readable on light blades;
        // the glow pass (additive) only adds the halo around it.
        collector.submitCustomGeometry(poseStack, RenderTypes.debugQuads(), (pose, vertices) ->
                draw(pose.pose(), vertices, info, pending, false));
        collector.submitCustomGeometry(poseStack, RenderTypes.lightning(), (pose, vertices) ->
                draw(pose.pose(), vertices, info, pending, true));
    }

    private static void draw(Matrix4fc matrix, VertexConsumer out, ItemGeometryInfo info, Pending pending,
                             boolean glowPass) {
        Vec3 start = info.bladeStart();
        Vec3 tip = info.bladeTip();
        Vec3 axis = new Vec3(tip.x - start.x, tip.y - start.y, 0.0);
        double length = axis.length();
        if (length < 1.0E-4) return;
        axis = axis.scale(1.0 / length);
        Vec3 across = new Vec3(-axis.y, axis.x, 0.0);
        double centerZ = (info.bounds().minZ() + info.bounds().maxZ()) * 0.5;
        double face = Math.max(0.02, info.halfDepth() - 0.0025);

        int count = pending.count();
        double span = 0.80;
        double slotLength = length * span / count;
        double halfLong = Math.min(0.058, slotLength * 0.40);
        double halfWide = halfLong * 0.78;
        double stroke = Math.max(0.006, halfLong * 0.20);
        double time = Util.getMillis() / 1000.0;

        for (int i = 0; i < count; i++) {
            double t = 0.10 + (i + 0.5) * (span / count);
            Vec3 center = new Vec3(start.x + axis.x * length * t, start.y + axis.y * length * t, centerZ);
            RuneType type = i < pending.slots().size() ? pending.slots().get(i) : null;
            if (type == null) {
                if (!glowPass) drawEmptySocket(matrix, out, center, axis, across, halfLong * 0.35, face);
                continue;
            }
            Appearance look = appearance(type, time);
            double hl = halfLong * look.scale;
            double hw = halfWide * look.scale;
            for (double side : new double[]{face, -face}) {
                double out1 = side + Math.copySign(0.0008, side);
                for (double[] seg : GLYPHS[type.family().ordinal()]) {
                    if (glowPass) {
                        if (look.glow > 0.0F) {
                            Vec3 a = point(center, axis, across, seg[0] * hl, seg[1] * hw, out1);
                            Vec3 b = point(center, axis, across, seg[2] * hl, seg[3] * hw, out1);
                            strip(matrix, out, a, b, stroke * 2.6, look.r, look.g, look.b,
                                    look.alpha * look.glow * 0.6F);
                        }
                        continue;
                    }
                    // Dark carved groove, then the coloured core slightly above it.
                    Vec3 ga = point(center, axis, across, seg[0] * hl, seg[1] * hw, side);
                    Vec3 gb = point(center, axis, across, seg[2] * hl, seg[3] * hw, side);
                    strip(matrix, out, ga, gb, stroke * 1.9, 0.07F, 0.06F, 0.09F, 0.55F + 0.35F * look.alpha);
                    Vec3 a = point(center, axis, across, seg[0] * hl, seg[1] * hw, out1);
                    Vec3 b = point(center, axis, across, seg[2] * hl, seg[3] * hw, out1);
                    strip(matrix, out, a, b, stroke, look.r, look.g, look.b, look.alpha);
                }
            }
        }
    }

    private record Appearance(float r, float g, float b, float alpha, float glow, double scale) {}

    private static Appearance appearance(RuneType type, double time) {
        int rgb = type.family().color();
        float r = ((rgb >> 16) & 0xFF) / 255.0F;
        float g = ((rgb >> 8) & 0xFF) / 255.0F;
        float b = (rgb & 0xFF) / 255.0F;

        long activated = RunicClientState.msSinceActivated(type);
        if (activated >= 0L && activated < 450L) {
            float f = 1.0F - activated / 450.0F;
            return new Appearance(mix(r, 1.0F, 0.55F * f), mix(g, 1.0F, 0.55F * f), mix(b, 1.0F, 0.55F * f),
                    1.0F, 0.7F, 1.0 + 0.25 * f);
        }
        long remaining = RunicClientState.remainingMs(type);
        if (remaining > 0L) {
            float progress = 1.0F - (float) remaining / (float) Math.max(1L, RunicClientState.totalMs(type));
            float k = progress * progress;
            float grey = 0.52F;
            return new Appearance(mix(grey, r, k), mix(grey, g, k), mix(grey + 0.04F, b, k),
                    0.28F + 0.34F * progress, 0.0F, 1.0);
        }
        long ready = RunicClientState.msSinceReady(type);
        if (ready >= 0L && ready < 700L) {
            float f = 1.0F - ready / 700.0F;
            return new Appearance(mix(r, 1.0F, 0.35F * f), mix(g, 1.0F, 0.35F * f), mix(b, 1.0F, 0.35F * f),
                    1.0F, 0.45F + 0.4F * f, 1.0 + 0.35 * f);
        }
        float pulse = (float) (0.5 + 0.5 * Math.sin(time * 2.4 + type.ordinal()));
        return new Appearance(r, g, b, 0.78F + 0.14F * pulse, 0.18F + 0.14F * pulse, 1.0);
    }

    private static float mix(float a, float b, float t) {
        return a + (b - a) * Math.max(0.0F, Math.min(1.0F, t));
    }

    private static Vec3 point(Vec3 center, Vec3 axis, Vec3 across, double u, double v, double z) {
        return new Vec3(center.x + axis.x * u + across.x * v, center.y + axis.y * u + across.y * v, center.z + z);
    }

    private static void drawEmptySocket(Matrix4fc matrix, VertexConsumer out, Vec3 center, Vec3 axis, Vec3 across,
                                        double size, double face) {
        for (double side : new double[]{face, -face}) {
            Vec3 a = point(center, axis, across, -size, 0.0, side);
            Vec3 b = point(center, axis, across, 0.0, size, side);
            Vec3 c = point(center, axis, across, size, 0.0, side);
            Vec3 d = point(center, axis, across, 0.0, -size, side);
            PrayerVfxGeometry.quad(matrix, out, a, b, c, d, 0.55F, 0.55F, 0.6F, 0.22F);
            PrayerVfxGeometry.quad(matrix, out, d, c, b, a, 0.55F, 0.55F, 0.6F, 0.22F);
        }
    }

    /** A flat stroke on the blade face, drawn with both windings so it shows from either side. */
    private static void strip(Matrix4fc matrix, VertexConsumer out, Vec3 a, Vec3 b, double width,
                              float r, float g, float blue, float alpha) {
        double dx = b.x - a.x;
        double dy = b.y - a.y;
        double len = Math.sqrt(dx * dx + dy * dy);
        if (len < 1.0E-6) return;
        double nx = -dy / len * width * 0.5;
        double ny = dx / len * width * 0.5;
        double ex = dx / len * width * 0.5;
        double ey = dy / len * width * 0.5;
        Vec3 p1 = new Vec3(a.x - ex + nx, a.y - ey + ny, a.z);
        Vec3 p2 = new Vec3(b.x + ex + nx, b.y + ey + ny, b.z);
        Vec3 p3 = new Vec3(b.x + ex - nx, b.y + ey - ny, b.z);
        Vec3 p4 = new Vec3(a.x - ex - nx, a.y - ey - ny, a.z);
        float clamped = Math.max(0.0F, Math.min(1.0F, alpha));
        PrayerVfxGeometry.quad(matrix, out, p1, p2, p3, p4, r, g, blue, clamped);
        PrayerVfxGeometry.quad(matrix, out, p4, p3, p2, p1, r, g, blue, clamped);
    }
}
