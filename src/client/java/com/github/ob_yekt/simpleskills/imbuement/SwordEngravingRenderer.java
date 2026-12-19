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
 * Draws engraved runes on the five places along the blade of a sword, on both faces. Each family has
 * its own runic script and colour. A ready rune glows as if hot, flashes on activation, turns cold grey
 * on cooldown and warms back to its colour as the cooldown runs out.
 */
public final class SwordEngravingRenderer {
    private static final Map<ItemStackRenderState, Pending> PENDING =
            Collections.synchronizedMap(new WeakHashMap<>());

    private record Pending(List<RuneType> slots, int count) {}

    private SwordEngravingRenderer() {}

    /** Called when the item model is resolved: remembers the runes of this sword for its render state. */
    public static void capture(ItemStackRenderState state, ItemStack stack) {
        if (state == null) return;
        PENDING.remove(state);
        if (!SwordRunes.isEligibleSword(stack) || SwordRunes.engravedCount(stack) <= 0) return;
        List<RuneType> usable = new java.util.ArrayList<>(Collections.nCopies(SwordRunes.MAX_SLOTS, (RuneType) null));
        List<RuneType> all = SwordRunes.slots(stack);
        for (int index : SwordRunes.filledSlots(stack)) usable.set(index, all.get(index));
        PENDING.put(state, new Pending(usable, SwordRunes.MAX_SLOTS));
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

    /** Fraction of the blade (from the hilt) at the middle of each of the five places. */
    public static double positionAlong(int index) {
        return 0.16 + index * 0.165;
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

        double halfAlong = Math.min(0.042, length * 0.055);
        double halfAcross = halfAlong * 1.45;
        double stroke = Math.max(0.0055, halfAlong * 0.24);
        double time = Util.getMillis() / 1000.0;

        for (int i = 0; i < pending.count() && i < pending.slots().size(); i++) {
            RuneType type = pending.slots().get(i);
            if (type == null) continue; // Only the rune itself is drawn: no sockets, no circles.
            double t = positionAlong(i);
            Vec3 center = new Vec3(start.x + axis.x * length * t, start.y + axis.y * length * t, centerZ);
            Appearance look = appearance(type, time, i);
            double hx = halfAlong * look.scale;
            double hy = halfAcross * look.scale;
            for (double side : new double[]{face, -face}) {
                double lift = side + Math.copySign(0.0008, side);
                double lift2 = side + Math.copySign(0.0016, side);
                for (double[] seg : RuneGlyphs.strokes(type.family())) {
                    for (int k = 0; k + 3 < seg.length; k += 2) {
                        Vec3 a0 = point(center, axis, across, seg[k] * hx, seg[k + 1] * hy, side);
                        Vec3 b0 = point(center, axis, across, seg[k + 2] * hx, seg[k + 3] * hy, side);
                        Vec3 a1 = point(center, axis, across, seg[k] * hx, seg[k + 1] * hy, lift);
                        Vec3 b1 = point(center, axis, across, seg[k + 2] * hx, seg[k + 3] * hy, lift);
                        Vec3 a2 = point(center, axis, across, seg[k] * hx, seg[k + 1] * hy, lift2);
                        Vec3 b2 = point(center, axis, across, seg[k + 2] * hx, seg[k + 3] * hy, lift2);
                        if (glowPass) {
                            if (look.glow > 0.0F) {
                                strip(matrix, out, a1, b1, stroke * 3.4, look.r, look.g, look.b, look.alpha * look.glow * 0.45F);
                                strip(matrix, out, a2, b2, stroke * 1.7, look.r, look.g, look.b, look.alpha * look.glow * 0.6F);
                            }
                            continue;
                        }
                        // Carved groove, the rune's colour, then a white-hot core when the rune is lit.
                        strip(matrix, out, a0, b0, stroke * 1.9, 0.06F, 0.05F, 0.08F, 0.6F + 0.3F * look.alpha);
                        strip(matrix, out, a1, b1, stroke, look.r, look.g, look.b, look.alpha);
                        if (look.heat > 0.0F) {
                            strip(matrix, out, a2, b2, stroke * 0.45,
                                    mix(look.r, 1.0F, 0.75F), mix(look.g, 1.0F, 0.75F), mix(look.b, 1.0F, 0.75F),
                                    look.alpha * look.heat);
                        }
                    }
                }
            }
        }
    }

    /**
     * colour, opacity, halo strength, white-hot core strength and size. Ready runes glow as if hot,
     * runes on cooldown are cold grey and warm back to their colour as the cooldown runs out.
     */
    private record Appearance(float r, float g, float b, float alpha, float glow, float heat, double scale) {}

    private static Appearance appearance(RuneType type, double time, int index) {
        int rgb = type.family().color();
        float r = ((rgb >> 16) & 0xFF) / 255.0F;
        float g = ((rgb >> 8) & 0xFF) / 255.0F;
        float b = (rgb & 0xFF) / 255.0F;

        long activated = RunicClientState.msSinceActivated(type);
        if (activated >= 0L && activated < 520L) {
            float f = 1.0F - activated / 520.0F;
            return new Appearance(mix(r, 1.0F, 0.6F * f), mix(g, 1.0F, 0.6F * f), mix(b, 1.0F, 0.6F * f),
                    1.0F, 0.9F + 0.6F * f, 1.0F, 1.0 + 0.3 * f);
        }
        long remaining = RunicClientState.remainingMs(type);
        if (remaining > 0L) {
            float progress = 1.0F - (float) remaining / (float) Math.max(1L, RunicClientState.totalMs(type));
            float k = progress * progress * progress;
            float grey = 0.46F;
            // A faint ember creeps back into the groove during the last third of the cooldown.
            float ember = Math.max(0.0F, (progress - 0.66F) / 0.34F);
            return new Appearance(mix(grey, r, k), mix(grey, g, k), mix(grey + 0.03F, b, k),
                    0.5F + 0.35F * progress, 0.25F * ember, 0.0F, 1.0);
        }
        long ready = RunicClientState.msSinceReady(type);
        if (ready >= 0L && ready < 800L) {
            float f = 1.0F - ready / 800.0F;
            return new Appearance(mix(r, 1.0F, 0.45F * f), mix(g, 1.0F, 0.45F * f), mix(b, 1.0F, 0.45F * f),
                    1.0F, 0.8F + 0.7F * f, 1.0F, 1.0 + 0.4 * f);
        }
        // Hot and alive: a slow breath plus a quick heat flicker, different for each place on the blade.
        float breath = (float) (0.5 + 0.5 * Math.sin(time * 2.1 + index * 1.7));
        float flicker = (float) (0.5 + 0.5 * Math.sin(time * 11.0 + index * 3.1) * Math.sin(time * 7.3 + index));
        return new Appearance(mix(r, 1.0F, 0.12F * flicker), mix(g, 1.0F, 0.12F * flicker), mix(b, 1.0F, 0.12F * flicker),
                0.95F, 0.55F + 0.3F * breath + 0.15F * flicker, 0.55F + 0.35F * flicker, 1.0);
    }

    private static float mix(float a, float b, float t) {
        return a + (b - a) * Math.max(0.0F, Math.min(1.0F, t));
    }

    private static Vec3 point(Vec3 center, Vec3 axis, Vec3 across, double u, double v, double z) {
        return new Vec3(center.x + axis.x * u + across.x * v, center.y + axis.y * u + across.y * v, center.z + z);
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
