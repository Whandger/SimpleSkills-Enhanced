package com.github.ob_yekt.simpleskills.imbuement;

import com.github.ob_yekt.simpleskills.prayer.PrayerVfxGeometry;
import com.github.ob_yekt.simpleskills.runes.RuneEquipmentVfxRenderer;
import com.github.ob_yekt.simpleskills.runes.RuneVfxPrimitives.ItemGeometryInfo;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4fc;

/**
 * Draws the engraved runes on the five places along the blade, on both faces, written along the blade
 * like letters and as tall as the blade is wide. A ready rune burns in neon light in its element's
 * colour with its element's life around it (embers, snow, sparks, leaves, rays of light...). A rune on
 * cooldown, or one the sword's rarity cannot power, is engraved in light grey.
 */
public final class SwordEngravingRenderer {
    private static final Map<ItemStackRenderState, Pending> PENDING =
            Collections.synchronizedMap(new WeakHashMap<>());

    /** Runes by place (null = empty), which of them are powered, and whether this is an inventory icon. */
    private record Pending(List<RuneType> slots, boolean[] usable, boolean icon) {}

    private SwordEngravingRenderer() {}

    /*
     * Depth layout. The light pass is additive but still writes depth, so two light shapes lying in the same
     * plane fight over each pixel: seen from the side (the held sword) that showed as stripes and torn
     * triangles over the blade. Every light shape is therefore lifted a hair above the one drawn before it,
     * so each always passes the depth test, and the solid letter sits above all of them, so it reads on top
     * whichever pass the game draws first.
     */
    private static final double GLOW_BASE = 0.0010;
    private static final double LIFT_STEP = 0.00006;
    private static final int LIFT_CAP = 120;
    /** Where the solid letter starts: above the highest light shape. */
    private static final double LETTER_BASE = GLOW_BASE + LIFT_STEP * LIFT_CAP + 0.0008;
    private static boolean lifting;
    private static double liftSign;
    private static int liftCount;

    private static void startLift(double side) {
        lifting = true;
        liftSign = side >= 0.0 ? 1.0 : -1.0;
        liftCount = 0;
    }

    private static void stopLift() {
        lifting = false;
    }

    /** Height above the previous light shape for the next one (0 outside the light pass). */
    private static double nextLift() {
        if (!lifting) return 0.0;
        return liftSign * LIFT_STEP * Math.min(LIFT_CAP, liftCount++);
    }

    /** How much busier than a simple three-stroke letter this glyph is (1 for the simple runes). */
    private static double density(RuneType type) {
        return Math.max(1.0, RuneGlyphs.length(type, 1.0, 1.0) / 4.6);
    }

    /** Called when the item model is resolved: remembers the runes of this sword for its render state. */
    public static void capture(ItemStackRenderState state, ItemStack stack, ItemDisplayContext context) {
        if (state == null) return;
        PENDING.remove(state);
        if (!SwordRunes.isEligibleSword(stack) || SwordRunes.engravedCount(stack) <= 0) return;
        List<RuneType> all = new ArrayList<>(SwordRunes.slots(stack));
        boolean[] usable = new boolean[SwordRunes.MAX_SLOTS];
        for (int index : SwordRunes.filledSlots(stack)) usable[index] = true;
        // Inventory icons stay clean; the Rune Table screens draw their own big letters over the sword.
        if (context == ItemDisplayContext.GUI) return;
        boolean icon = false;
        PENDING.put(state, new Pending(all, usable, icon));
    }

    /** Called after the sword model is submitted, with the item's display transform active. */
    public static void submit(ItemStackRenderState state, PoseStack poseStack, SubmitNodeCollector collector) {
        if (state == null) return;
        Pending pending = PENDING.remove(state);
        if (pending == null) return;
        ItemGeometryInfo info = RuneEquipmentVfxRenderer.swordGeometry(state);
        if (info == null) return;
        // Solid pass (normal blending) keeps the letters readable on light blades;
        // the light pass (additive) adds the neon bloom and the element's effects.
        collector.submitCustomGeometry(poseStack, RenderTypes.debugQuads(), (pose, vertices) ->
                draw(pose.pose(), vertices, info, pending, false));
        collector.submitCustomGeometry(poseStack, RenderTypes.lightning(), (pose, vertices) ->
                draw(pose.pose(), vertices, info, pending, true));
    }

    /** Fraction of the blade (from the hilt) at the middle of each of the five places. */
    public static double positionAlong(int index) {
        // Measured on the reference GIF: the first letter sits right above the guard, then one every fifth.
        return -0.055 + index * 0.2;
    }

    private static void draw(Matrix4fc matrix, VertexConsumer out, ItemGeometryInfo info, Pending pending,
                             boolean glowPass) {
        Vec3 start = info.bladeStart();
        Vec3 tip = info.bladeTip();
        Vec3 axis = new Vec3(tip.x - start.x, tip.y - start.y, 0.0);
        double length = axis.length();
        if (length < 1.0E-4) return;
        axis = axis.scale(1.0 / length);
        Vec3 bladeAxis = axis;
        // Letters lie along the blade as in the reference GIFs: the top of each letter points to the tip and
        // the letters follow one another from the guard to the tip.
        Vec3 letterUp = bladeAxis;
        Vec3 letterRight = new Vec3(bladeAxis.y, -bladeAxis.x, 0.0);
        // Effects use the sprite's own up, so flames and embers rise.
        axis = new Vec3(1.0, 0.0, 0.0);
        Vec3 across = new Vec3(0.0, 1.0, 0.0);
        double centerZ = (info.bounds().minZ() + info.bounds().maxZ()) * 0.5;
        // Every layer sits clearly in front of the blade's face: the old values put the letter inside the
        // item's own surface, so the depth test hid it on and off (the flicker seen in the in-game video).
        double face = Math.max(0.02, info.halfDepth()) + 0.0015;

        // Measured letter by letter on the reference GIF: about 1.75 texels long on the blade, 0.9 wide, with
        // strokes about a sixth of a texel thick.
        double halfWide = Math.min(0.050, length * 0.07);
        double halfTall = halfWide * 1.09;
        double stroke = Math.max(0.008, halfWide * 0.25);
        double time = RunicTime.millis() / 1000.0;

        for (int i = 0; i < SwordRunes.MAX_SLOTS && i < pending.slots().size(); i++) {
            RuneType type = pending.slots().get(i);
            if (type == null) continue; // Only the rune itself is drawn: no sockets, no circles.
            double t = positionAlong(i);
            Vec3 center = new Vec3(start.x + bladeAxis.x * length * t, start.y + bladeAxis.y * length * t, centerZ);
            Appearance look = pending.usable()[i] ? appearance(type, time, i) : engraved();
            // Busy glyphs (Advanced, Masterwork) get a little more room along the blade, thinner lines and a
            // softer, tighter glow: with the simple runes' glow their many strokes melted into one bright blob.
            double dens = density(type);
            double hx = halfWide * look.scale;
            double hy = halfTall * look.scale * Math.min(1.15, Math.sqrt(dens));
            double runeStroke = stroke * Math.max(0.55, Math.min(1.0, Math.sqrt(1.0 / dens)));
            float bloom = (float) Math.pow(dens, -1.25);
            double bloomWidth = Math.pow(dens, -0.5);
            double coreWidth = 0.6 * Math.pow(dens, -0.35);
            float coreAlpha = (float) Math.pow(dens, -0.25);
            for (double side : new double[]{face, -face}) {
                // Seen from the back the sprite is mirrored, so the letter runs the other way there.
                Vec3 ax = side > 0 ? axis : axis.scale(-1.0);
                Vec3 lr = side > 0 ? letterRight : letterRight.scale(-1.0);
                // Light shapes start just off the blade and climb one hair each; the letter sits above them.
                double s3 = side + Math.copySign(GLOW_BASE, side);
                double s0 = side + Math.copySign(LETTER_BASE, side);
                double s1 = side + Math.copySign(LETTER_BASE + 0.0008, side);
                double s2 = side + Math.copySign(LETTER_BASE + 0.0016, side);
                if (glowPass) startLift(side);
                for (double[] seg : RuneGlyphs.strokes(type)) {
                    for (int k = 0; k + 3 < seg.length; k += 2) {
                        Vec3 a0 = point(center, lr, letterUp, seg[k] * hx, seg[k + 1] * hy, s0);
                        Vec3 b0 = point(center, lr, letterUp, seg[k + 2] * hx, seg[k + 3] * hy, s0);
                        // Only the ends of a stroke get a rounded-off cap in the glow: caps at every joint piled
                        // up into bright knots on the busy glyphs.
                        boolean firstPiece = k == 0;
                        boolean lastPiece = k + 4 >= seg.length;
                        Vec3 a1 = point(center, lr, letterUp, seg[k] * hx, seg[k + 1] * hy, s1);
                        Vec3 b1 = point(center, lr, letterUp, seg[k + 2] * hx, seg[k + 3] * hy, s1);
                        Vec3 a2 = point(center, lr, letterUp, seg[k] * hx, seg[k + 1] * hy, s2);
                        Vec3 b2 = point(center, lr, letterUp, seg[k + 2] * hx, seg[k + 3] * hy, s2);
                        if (glowPass) {
                            if (look.glow > 0.0F) {
                                // Neon bloom in three soft layers.
                                Vec3 a3 = point(center, lr, letterUp, seg[k] * hx, seg[k + 1] * hy, s3);
                                Vec3 b3 = point(center, lr, letterUp, seg[k + 2] * hx, seg[k + 3] * hy, s3);
                                float g0 = look.alpha * look.glow * bloom;
                                strip(matrix, out, a3, b3, runeStroke * 6.5 * bloomWidth, look.r, look.g, look.b, g0 * 0.06F, firstPiece, lastPiece);
                                strip(matrix, out, a3, b3, runeStroke * 3.6 * bloomWidth, look.r, look.g, look.b, g0 * 0.14F, firstPiece, lastPiece);
                                strip(matrix, out, a3, b3, runeStroke * 2.0 * bloomWidth, look.r, look.g, look.b, g0 * 0.30F, firstPiece, lastPiece);
                            }
                            continue;
                        }
                        // Thin dark rim (so the letter reads on light blades), the colour, then the hot core.
                        if (look.glow <= 0.0F) {
                            // Only the grey engraving gets a faint groove; lit letters are pure light, as in the GIF.
                            strip(matrix, out, a0, b0, runeStroke * 1.5, 0.05F, 0.04F, 0.06F, 0.3F * look.alpha);
                        }
                        strip(matrix, out, a1, b1, runeStroke, look.r, look.g, look.b, look.alpha);
                        if (look.heat > 0.0F) {
                            // The bright body measured on the reference GIF.
                            int core = type.family().core();
                            strip(matrix, out, a2, b2, runeStroke * coreWidth, ((core >> 16) & 0xFF) / 255.0F,
                                    ((core >> 8) & 0xFF) / 255.0F, (core & 0xFF) / 255.0F, look.alpha * look.heat * coreAlpha);
                        }
                    }
                }
                if (glowPass && look.life > 0.0F && !pending.icon()) {
                    elementLife(matrix, out, type.family(), center, ax, across, s3, side > 0 ? 1.0 : -1.0,
                            hx, hy, stroke, time + i * 1.37, look.life);
                }
                if (glowPass && look.burst > 0.0F) {
                    burst(matrix, out, type.family(), center, ax, across, s3, hx, hy, stroke, time + i, look.burst);
                }
                stopLift();
            }
        }
    }

    // ------------------------------------------------------------------ looks

    /**
     * Colour, opacity, bloom strength, white-hot core strength, size, how much of the element's life is
     * shown around the letter, and the activation burst.
     */
    private record Appearance(float r, float g, float b, float alpha, float glow, float heat, double scale,
                              float life, float burst) {}

    /** Light grey engraving: cooldown and unpowered runes. */
    private static Appearance engraved() {
        return new Appearance(0.74F, 0.74F, 0.77F, 0.92F, 0.0F, 0.0F, 1.0, 0.0F, 0.0F);
    }

    private static Appearance appearance(RuneType type, double time, int index) {
        int rgb = type.family().color();
        float r = ((rgb >> 16) & 0xFF) / 255.0F;
        float g = ((rgb >> 8) & 0xFF) / 255.0F;
        float b = (rgb & 0xFF) / 255.0F;

        long activated = RunicClientState.msSinceActivated(type);
        if (activated >= 0L && activated < 1100L) {
            float f = 1.0F - activated / 1100.0F;
            return new Appearance(mix(r, 1.0F, 0.3F * f), mix(g, 1.0F, 0.3F * f), mix(b, 1.0F, 0.3F * f),
                    1.0F, 1.0F + 1.2F * f, 1.0F, 1.0 + 0.1 * f, 1.0F, f);
        }
        long remaining = RunicClientState.remainingMs(type);
        if (remaining > 0L) {
            float progress = 1.0F - (float) remaining / (float) Math.max(1L, RunicClientState.totalMs(type));
            // Light grey, warming back to the element's colour in the last fifth of the cooldown.
            float k = Math.max(0.0F, (progress - 0.8F) / 0.2F);
            return new Appearance(mix(0.74F, r, k), mix(0.74F, g, k), mix(0.77F, b, k),
                    0.92F, 0.5F * k, 0.0F, 1.0, 0.0F, 0.0F);
        }
        long ready = RunicClientState.msSinceReady(type);
        if (ready >= 0L && ready < 900L) {
            float f = 1.0F - ready / 900.0F;
            return new Appearance(mix(r, 1.0F, 0.45F * f), mix(g, 1.0F, 0.45F * f), mix(b, 1.0F, 0.45F * f),
                    1.0F, 1.0F + 0.8F * f, 1.0F, 1.0 + 0.3 * f, 1.0F, f * 0.7F);
        }
        // A slow, steady breath only: no fast flicker, as in the reference GIF.
        float breath = (float) (0.5 + 0.5 * Math.sin(time * 1.6 + index * 1.7));
        return new Appearance(r, g, b, 1.0F, 0.9F + 0.1F * breath, 1.0F,
                1.0, 1.0F, 0.0F);
    }

    // ------------------------------------------------------------------ element life

    private static double frac(double v) {
        return v - Math.floor(v);
    }

    private static double hash(int i, int salt) {
        double s = Math.sin(i * 127.1 + salt * 311.7) * 43758.5453;
        return s - Math.floor(s);
    }

    /** Small effects in the element's style around a lit letter, animated by time. */
    private static void elementLife(Matrix4fc m, VertexConsumer out, RuneFamily family, Vec3 center, Vec3 axis,
                                    Vec3 across, double z, double zSign, double hx, double hy, double stroke,
                                    double time, float strength) {
        int rgb = family.color();
        float r = ((rgb >> 16) & 0xFF) / 255.0F;
        float g = ((rgb >> 8) & 0xFF) / 255.0F;
        float b = (rgb & 0xFF) / 255.0F;
        // Soft glow pool behind the letter.
        glowDisc(m, out, point(center, axis, across, 0, 0, z), z, Math.max(hx, hy) * 1.6, r, g, b, 0.10F * strength);
        switch (family) {
            case FIRE -> {
                // Embers rising off the letter and flickering out.
                for (int i = 0; i < 7; i++) {
                    double life = frac(time * (0.7 + hash(i, 1) * 0.5) + hash(i, 2));
                    double u = (hash(i, 3) - 0.5) * 2.0 * hx - life * hx * 1.5;
                    double v = hy * (0.4 + life * 5.0) + Math.sin(time * 4 + i) * hx * 0.25;
                    double size = stroke * (0.9 - life * 0.6);
                    float a = (float) ((1.0 - life) * strength);
                    // Measured on the GIF: embers go from yellow (249,213,68) to orange (213,113,52).
                    float k = (float) life;
                    float rr = mix(0.976F, 0.835F, k), gg = mix(0.835F, 0.443F, k), bb = mix(0.267F, 0.204F, k);
                    Vec3 ep = point(center, axis, across, u, v, z + zSign * 0.003 * life);
                    glowDisc(m, out, ep, z, size * 3.2, rr, gg, bb, 0.35F * a);
                    square(m, out, ep, size, rr, gg, bb, a);
                }
            }
            case FROST -> {
                // Snowflakes drifting around the letter, and a cold mist.
                for (int i = 0; i < 5; i++) {
                    double life = frac(time * (0.25 + hash(i, 4) * 0.2) + hash(i, 5));
                    double ang = hash(i, 6) * Math.PI * 2 + time * 0.6;
                    double rad = hy * (1.1 + life * 1.2);
                    Vec3 p = point(center, axis, across, Math.cos(ang) * rad, Math.sin(ang) * rad, z);
                    float a = (float) (Math.sin(life * Math.PI) * strength);
                    glowDisc(m, out, p, z, stroke * 2.2, 0.61F, 0.78F, 0.81F, 0.3F * a);
                    snowflake(m, out, p, axis, across, stroke * 1.1, 0.77F, 0.99F, 0.98F, a, time + i);
                }
                // Icy mist clinging to the letter, as in the reference.
                for (int i = 0; i < 3; i++) {
                    double ang = time * 0.4 + i * 2.1;
                    Vec3 p = point(center, axis, across, Math.cos(ang) * hy * 0.9, Math.sin(ang) * hy * 0.7 - hy * 0.3, z);
                    glowDisc(m, out, p, z, hy * (1.1 + 0.2 * Math.sin(time + i)), 0.61F, 0.78F, 0.81F, 0.2F * strength);
                }
            }
            case LIGHTNING -> {
                // Arcs crackling off the letter, reshaped about twelve times a second.
                // A crackle about every second that fades out, instead of arcs popping on and off.
                double phase = time * 1.1;
                long tick = (long) Math.floor(phase);
                float fade = (float) Math.max(0.0, 1.0 - (phase - tick) * 2.5);
                for (int arc = 0; arc < 2; arc++) {
                    int seed = (int) (tick * 7 + arc * 131);
                    if (fade <= 0.0F) break;
                    double ang = hash(seed, 7) * Math.PI * 2;
                    Vec3 prev = point(center, axis, across, Math.cos(ang) * hx * 0.6, Math.sin(ang) * hy * 0.6, z);
                    double reach = hy * (0.9 + hash(seed, 8) * 0.8);
                    for (int s = 1; s <= 4; s++) {
                        double tt = s / 4.0;
                        double jag = (hash(seed + s, 9) - 0.5) * hy * 0.7;
                        Vec3 next = point(center, axis, across,
                                Math.cos(ang) * reach * tt - Math.sin(ang) * jag,
                                Math.sin(ang) * reach * tt + Math.cos(ang) * jag, z);
                        // Measured on the GIF: pale yellow arcs (250,243,171) in a soft yellow glow.
                        strip(m, out, prev, next, stroke * 0.9, 0.98F, 0.95F, 0.67F, 0.9F * fade * strength);
                        strip(m, out, prev, next, stroke * 3.2, 0.92F, 0.86F, 0.45F, 0.22F * fade * strength);
                        prev = next;
                    }
                }
            }
            case NATURE -> {
                // Leaves circling the letter.
                for (int i = 0; i < 5; i++) {
                    double ang = time * (0.35 + i * 0.06) + i * Math.PI * 2 / 5;
                    double rad = hy * (2.6 + 0.6 * Math.sin(time * 1.1 + i));
                    Vec3 p = point(center, axis, across, Math.cos(ang) * rad, Math.sin(ang) * rad * 0.9, z);
                    // Measured on the GIF: pale green leaves (114,170,101) lit to (179,248,167).
                    glowDisc(m, out, p, z, stroke * 4.0, 0.45F, 0.67F, 0.40F, 0.35F * strength);
                    leaf(m, out, p, axis, across, stroke * 2.8, time * 1.5 + i, 0.55F, 0.83F, 0.48F, 0.95F * strength);
                }
            }
            case DIVINE -> {
                // Slowly turning rays of light.
                // Long soft beams of golden light behind the blade, as in the reference.
                for (int i = 0; i < 10; i++) {
                    double ang = time * 0.12 + i * Math.PI / 5 + hash(i, 14) * 0.3;
                    double len = hy * (5.0 + 2.0 * Math.sin(time * 0.9 + i * 1.3));
                    // The beams swell and fade over a few seconds, as in the reference.
                    double wave = Math.max(0.0, Math.sin(time * 1.1));
                    float pulse = (float) (wave * wave * (0.7 + 0.3 * Math.sin(time * 1.4 + i * 2.0)));
                    // The beams start at the edge of the letter so they never wash it out.
                    ray(m, out, center, axis, across, z, ang, Math.max(hx, hy) * 1.05, len, stroke * 4.0, 0.88F, 0.82F, 0.54F, 0.24F * pulse * strength);
                }
            }
            case ARCANE, VOID -> {
                // Motes orbiting the letter.
                for (int i = 0; i < 4; i++) {
                    double ang = (family == RuneFamily.VOID ? -1 : 1) * time * 1.6 + i * Math.PI / 2;
                    double rad = hy * (1.3 + 0.15 * Math.sin(time * 3 + i));
                    Vec3 p = point(center, axis, across, Math.cos(ang) * rad * 0.8, Math.sin(ang) * rad, z);
                    square(m, out, p, stroke * 1.1, mix(r, 1.0F, 0.5F), mix(g, 1.0F, 0.5F), mix(b, 1.0F, 0.5F), 0.9F * strength);
                    glowDisc(m, out, p, z, stroke * 2.8, r, g, b, 0.25F * strength);
                }
            }
            case BLOOD -> {
                // Drops running down from the letter.
                for (int i = 0; i < 3; i++) {
                    double life = frac(time * 0.6 + hash(i, 10));
                    double u = (hash(i, 11) - 0.5) * 1.6 * hx;
                    Vec3 p = point(center, axis, across, u, -hy * (0.6 + life * 1.8), z);
                    square(m, out, p, stroke * (1.0 - life * 0.4), 0.85F, 0.05F, 0.12F, (float) ((1 - life) * strength));
                }
            }
            case SOUL -> {
                // Wisps rising and swaying.
                for (int i = 0; i < 4; i++) {
                    double life = frac(time * 0.45 + hash(i, 12));
                    double u = (hash(i, 13) - 0.5) * 2 * hx + Math.sin(time * 3 + i) * hx * 0.4;
                    Vec3 p = point(center, axis, across, u, hy * (0.5 + life * 2.4), z);
                    glowDisc(m, out, p, z, stroke * (2.4 - life), r, g, b, (float) (0.5 * (1 - life) * strength));
                }
            }
        }
    }

    /**
     * The activation as in the reference GIF: the letter flares and its element bursts out of it (a column of
     * flame, a burst of snow crystals and mist, branching lightning, leaves), fading over about a second.
     */
    private static void burst(Matrix4fc m, VertexConsumer out, RuneFamily family, Vec3 center, Vec3 axis, Vec3 across,
                              double z, double hx, double hy, double stroke, double time, float strength) {
        int rgb = family.color();
        float r = ((rgb >> 16) & 0xFF) / 255.0F;
        float g = ((rgb >> 8) & 0xFF) / 255.0F;
        float b = (rgb & 0xFF) / 255.0F;
        double k = 1.0 - strength; // 0 at the press, 1 when it is over
        double swell = Math.sin(Math.min(1.0, k * 1.6) * Math.PI); // grows then dies
        glowDisc(m, out, point(center, axis, across, 0, 0, z), z, hy * (2.2 + k * 1.5), r, g, b, 0.55F * strength);
        switch (family) {
            case FIRE -> {
                // Tongues of flame rising from the letter: red outside, orange, then a yellow-white heart.
                // A big blaze as in the reference: about 3 texels tall and 2 wide at its peak.
                glowDisc(m, out, point(center, axis, across, 0, hy * 0.8, z), z, hy * 2.6 * swell, 0.96F, 0.45F, 0.11F, 0.5F * strength);
                for (int i = 0; i < 7; i++) {
                    double u = (i - 3.0) * hx * 0.45 + Math.sin(time * 9.0 + i * 1.9) * hx * 0.15;
                    double h = hy * (2.6 + 1.4 * hash(i, 31)) * swell * (0.85 + 0.15 * Math.sin(time * 13.0 + i))
                            * (1.0 - Math.abs(i - 3.0) * 0.14);
                    double w = stroke * (4.2 - Math.abs(i - 3.0) * 0.6);
                    Vec3 base = point(center, axis, across, u, -hy * 0.5, z);
                    // Measured on the GIF: orange (245,116,28), yellow (250,202,79), pale core (252,247,175).
                    strip(m, out, base, point(center, axis, across, u * 0.6, -hy * 0.5 + h, z), w, 0.96F, 0.45F, 0.11F, 0.75F * strength);
                    strip(m, out, base, point(center, axis, across, u * 0.6, -hy * 0.5 + h * 0.72, z), w * 0.72, 0.98F, 0.79F, 0.31F, 0.9F * strength);
                    strip(m, out, base, point(center, axis, across, u * 0.6, -hy * 0.5 + h * 0.42, z), w * 0.45, 0.99F, 0.97F, 0.69F, strength);
                }
                for (int i = 0; i < 10; i++) {
                    double life = frac(k * 1.3 + hash(i, 32));
                    Vec3 p = point(center, axis, across, (hash(i, 33) - 0.5) * hx * 3.0 - life * hx * 0.8,
                            hy * (0.3 + life * 3.2), z);
                    float age = (float) life;
                    square(m, out, p, stroke * (1.0 - life * 0.5), mix(0.976F, 0.835F, age), mix(0.835F, 0.443F, age),
                            mix(0.267F, 0.204F, age), (float) ((1.0 - life) * strength));
                }
            }
            case FROST -> {
                // Snow crystals bursting out, then a cold mist that lingers.
                for (int i = 0; i < 10; i++) {
                    double ang = i * Math.PI * 2 / 10 + hash(i, 34) * 0.5;
                    double rad = hy * (0.6 + k * (1.6 + hash(i, 35) * 1.2));
                    Vec3 p = point(center, axis, across, Math.cos(ang) * rad, Math.sin(ang) * rad, z);
                    // Measured on the GIF: cyan crystals (162,243,247) with a pale centre (197,252,251).
                    glowDisc(m, out, p, z, stroke * 3.0, 0.64F, 0.95F, 0.97F, (float) (0.4 * strength));
                    snowflake(m, out, p, axis, across, stroke * (1.4 + hash(i, 36)), 0.77F, 0.99F, 0.98F,
                            (float) (strength * 0.95), time * 2.0 + i);
                }
                for (int i = 0; i < 4; i++) {
                    double ang = i * 1.7 + time * 0.3;
                    Vec3 p = point(center, axis, across, Math.cos(ang) * hy * 1.4, Math.sin(ang) * hy * 1.1, z);
                    glowDisc(m, out, p, z, hy * (1.0 + k), 0.61F, 0.78F, 0.81F, (float) (0.26 * Math.min(1.0, k * 3.0) * strength));
                }
            }
            case LIGHTNING -> {
                // Branching arcs crackling out of the letter, reshaped many times a second.
                long tick = (long) Math.floor(time * 20.0);
                for (int arc = 0; arc < 5; arc++) {
                    int seed = (int) (tick * 13 + arc * 71);
                    double ang = arc * Math.PI * 2 / 5 + hash(seed, 37) * 0.8;
                    double reach = hy * (1.4 + 1.6 * hash(seed, 38)) * (0.6 + 0.4 * swell);
                    Vec3 prev = center.add(0, 0, z);
                    for (int sgm = 1; sgm <= 4; sgm++) {
                        double t = sgm / 4.0;
                        double jag = (hash(seed + sgm, 39) - 0.5) * hy * 0.8;
                        Vec3 next = point(center, axis, across, Math.cos(ang) * reach * t - Math.sin(ang) * jag,
                                Math.sin(ang) * reach * t + Math.cos(ang) * jag, z);
                        // Measured on the GIF: (248,251,175) arcs in a (236,225,127) glow.
                        strip(m, out, prev, next, stroke * 0.8, 0.97F, 0.98F, 0.69F, strength);
                        strip(m, out, prev, next, stroke * 3.0, 0.93F, 0.88F, 0.5F, 0.35F * strength);
                        prev = next;
                    }
                }
            }
            case NATURE -> {
                for (int i = 0; i < 9; i++) {
                    double ang = i * Math.PI * 2 / 9 + hash(i, 40);
                    double rad = hy * (0.5 + k * (1.5 + hash(i, 41)));
                    Vec3 p = point(center, axis, across, Math.cos(ang) * rad, Math.sin(ang) * rad - k * hy * 0.5, z);
                    // Measured on the GIF: mint green (139,236,149) and (180,249,171).
                    glowDisc(m, out, p, z, stroke * 3.5, 0.55F, 0.93F, 0.58F, 0.4F * strength);
                    leaf(m, out, p, axis, across, stroke * 2.2, time * 3.0 + i, 0.55F, 0.93F, 0.58F, strength);
                }
                for (int i = 0; i < 8; i++) {
                    Vec3 p = point(center, axis, across, (hash(i, 42) - 0.5) * hy * 2.4, (hash(i, 43) - 0.5) * hy * 2.4, z);
                    square(m, out, p, stroke * 0.9, 0.71F, 0.98F, 0.67F, (float) (strength * (0.5 + 0.5 * Math.sin(time * 12 + i))));
                }
            }
            default -> {
                for (int i = 0; i < 10; i++) {
                    double ang = i * Math.PI / 5 + 0.3;
                    ray(m, out, center, axis, across, z, ang, hy * (0.7 + k), hy * (1.5 + k * 2.0), hy * 0.1,
                            mix(r, 1.0F, 0.5F), mix(g, 1.0F, 0.5F), mix(b, 1.0F, 0.5F), strength);
                }
            }
        }
    }

    // ------------------------------------------------------------------ primitives (item space)

    private static float mix(float a, float b, float t) {
        return a + (b - a) * Math.max(0.0F, Math.min(1.0F, t));
    }

    private static Vec3 point(Vec3 center, Vec3 axis, Vec3 across, double u, double v, double z) {
        return new Vec3(center.x + axis.x * u + across.x * v, center.y + axis.y * u + across.y * v, center.z + z);
    }

    private static void square(Matrix4fc m, VertexConsumer out, Vec3 p, double size, float r, float g, float b, float a) {
        if (a <= 0.01F || size <= 0) return;
        double h = size * 0.5;
        quad2(m, out, new Vec3(p.x - h, p.y - h, p.z), new Vec3(p.x + h, p.y - h, p.z),
                new Vec3(p.x + h, p.y + h, p.z), new Vec3(p.x - h, p.y + h, p.z), r, g, b, a);
    }

    /** Soft round glow on the blade plane: bright centre fading to nothing at the edge. */
    private static void glowDisc(Matrix4fc m, VertexConsumer out, Vec3 c, double z, double radius,
                                 float r, float g, float b, float alpha) {
        if (alpha <= 0.01F || radius <= 0) return;
        double dz = nextLift();
        Vec3 center = new Vec3(c.x, c.y, c.z + dz);
        int seg = 12;
        for (int i = 0; i < seg; i++) {
            double a0 = i * Math.PI * 2 / seg;
            double a1 = (i + 1) * Math.PI * 2 / seg;
            Vec3 e0 = new Vec3(center.x + Math.cos(a0) * radius, center.y + Math.sin(a0) * radius, center.z);
            Vec3 e1 = new Vec3(center.x + Math.cos(a1) * radius, center.y + Math.sin(a1) * radius, center.z);
            vertexFan(m, out, center, e0, e1, r, g, b, alpha);
        }
    }

    private static void vertexFan(Matrix4fc m, VertexConsumer out, Vec3 c, Vec3 e0, Vec3 e1,
                                  float r, float g, float b, float alpha) {
        float a = Math.max(0.0F, Math.min(1.0F, alpha));
        out.addVertex(m, (float) c.x, (float) c.y, (float) c.z).setColor(r, g, b, a);
        out.addVertex(m, (float) e0.x, (float) e0.y, (float) e0.z).setColor(r, g, b, 0.0F);
        out.addVertex(m, (float) e1.x, (float) e1.y, (float) e1.z).setColor(r, g, b, 0.0F);
        out.addVertex(m, (float) e1.x, (float) e1.y, (float) e1.z).setColor(r, g, b, 0.0F);
        out.addVertex(m, (float) e1.x, (float) e1.y, (float) e1.z).setColor(r, g, b, 0.0F);
        out.addVertex(m, (float) e1.x, (float) e1.y, (float) e1.z).setColor(r, g, b, 0.0F);
        out.addVertex(m, (float) e0.x, (float) e0.y, (float) e0.z).setColor(r, g, b, 0.0F);
        out.addVertex(m, (float) c.x, (float) c.y, (float) c.z).setColor(r, g, b, a);
    }

    private static void snowflake(Matrix4fc m, VertexConsumer out, Vec3 p, Vec3 axis, Vec3 across, double size,
                                  float r, float g, float b, float a, double spin) {
        for (int k = 0; k < 3; k++) {
            double ang = spin * 0.5 + k * Math.PI / 3;
            Vec3 d = new Vec3(axis.x * Math.cos(ang) + across.x * Math.sin(ang),
                    axis.y * Math.cos(ang) + across.y * Math.sin(ang), 0).scale(size);
            strip(m, out, p.subtract(d), p.add(d), size * 0.22, r, g, b, a);
        }
    }

    private static void leaf(Matrix4fc m, VertexConsumer out, Vec3 p, Vec3 axis, Vec3 across, double size, double spin,
                             float r, float g, float b, float a) {
        double c = Math.cos(spin);
        double s = Math.sin(spin);
        Vec3 d1 = new Vec3(axis.x * c + across.x * s, axis.y * c + across.y * s, 0).scale(size);
        Vec3 d2 = new Vec3(-axis.x * s + across.x * c, -axis.y * s + across.y * c, 0).scale(size * 0.45);
        quad2(m, out, p.subtract(d1), p.add(d2), p.add(d1), p.subtract(d2), r, g, b, a);
        strip(m, out, p.subtract(d1), p.add(d1), size * 0.12, 0.70F, 0.97F, 0.65F, a * 0.8F);
    }

    /** Tapering ray from {@code inner} to {@code inner + length} at angle {@code ang} around the letter. */
    private static void ray(Matrix4fc m, VertexConsumer out, Vec3 center, Vec3 axis, Vec3 across, double z,
                            double ang, double inner, double length, double width, float r, float g, float b, float a) {
        double c = Math.cos(ang);
        double s = Math.sin(ang);
        z += nextLift();
        Vec3 a0 = point(center, axis, across, c * inner - s * width, s * inner + c * width, z);
        Vec3 a1 = point(center, axis, across, c * inner + s * width, s * inner - c * width, z);
        Vec3 tip = point(center, axis, across, c * (inner + length), s * (inner + length), z);
        float al = Math.max(0.0F, Math.min(1.0F, a));
        out.addVertex(m, (float) a0.x, (float) a0.y, (float) a0.z).setColor(r, g, b, al);
        out.addVertex(m, (float) a1.x, (float) a1.y, (float) a1.z).setColor(r, g, b, al);
        out.addVertex(m, (float) tip.x, (float) tip.y, (float) tip.z).setColor(r, g, b, 0.0F);
        out.addVertex(m, (float) tip.x, (float) tip.y, (float) tip.z).setColor(r, g, b, 0.0F);
        out.addVertex(m, (float) tip.x, (float) tip.y, (float) tip.z).setColor(r, g, b, 0.0F);
        out.addVertex(m, (float) tip.x, (float) tip.y, (float) tip.z).setColor(r, g, b, 0.0F);
        out.addVertex(m, (float) a1.x, (float) a1.y, (float) a1.z).setColor(r, g, b, al);
        out.addVertex(m, (float) a0.x, (float) a0.y, (float) a0.z).setColor(r, g, b, al);
    }

    private static void quad2(Matrix4fc m, VertexConsumer out, Vec3 p1, Vec3 p2, Vec3 p3, Vec3 p4,
                              float r, float g, float b, float a) {
        float clamped = Math.max(0.0F, Math.min(1.0F, a));
        double dz = nextLift();
        if (dz != 0.0) {
            p1 = p1.add(0, 0, dz);
            p2 = p2.add(0, 0, dz);
            p3 = p3.add(0, 0, dz);
            p4 = p4.add(0, 0, dz);
        }
        PrayerVfxGeometry.quad(m, out, p1, p2, p3, p4, r, g, b, clamped);
        PrayerVfxGeometry.quad(m, out, p4, p3, p2, p1, r, g, b, clamped);
    }

    /** A flat stroke on the blade face, drawn with both windings so it shows from either side. */
    private static void strip(Matrix4fc matrix, VertexConsumer out, Vec3 a, Vec3 b, double width,
                              float r, float g, float blue, float alpha) {
        strip(matrix, out, a, b, width, r, g, blue, alpha, true, true);
    }

    /** As above; {@code capA}/{@code capB} say whether the stroke runs on past each end by half its width. */
    private static void strip(Matrix4fc matrix, VertexConsumer out, Vec3 a, Vec3 b, double width,
                              float r, float g, float blue, float alpha, boolean capA, boolean capB) {
        double dx = b.x - a.x;
        double dy = b.y - a.y;
        double len = Math.sqrt(dx * dx + dy * dy);
        if (len < 1.0E-6 || alpha <= 0.005F) return;
        double nx = -dy / len * width * 0.5;
        double ny = dx / len * width * 0.5;
        double ex = dx / len * width * 0.5;
        double ey = dy / len * width * 0.5;
        double ea = capA ? 1.0 : 0.0;
        double eb = capB ? 1.0 : 0.0;
        Vec3 p1 = new Vec3(a.x - ex * ea + nx, a.y - ey * ea + ny, a.z);
        Vec3 p2 = new Vec3(b.x + ex * eb + nx, b.y + ey * eb + ny, b.z);
        Vec3 p3 = new Vec3(b.x + ex * eb - nx, b.y + ey * eb - ny, b.z);
        Vec3 p4 = new Vec3(a.x - ex * ea - nx, a.y - ey * ea - ny, a.z);
        quad2(matrix, out, p1, p2, p3, p4, r, g, blue, alpha);
    }
}
