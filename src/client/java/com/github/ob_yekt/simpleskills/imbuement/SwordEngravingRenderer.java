package com.github.ob_yekt.simpleskills.imbuement;

import com.github.ob_yekt.simpleskills.imbuement.anim.BladeTracker;
import com.github.ob_yekt.simpleskills.imbuement.anim.FirstPersonBlade;
import com.github.ob_yekt.simpleskills.imbuement.anim.RuneMotionClient;
import com.github.ob_yekt.simpleskills.imbuement.anim.ThirdPersonBlade;
import com.github.ob_yekt.simpleskills.imbuement.vfx.RuneBuffsClient;
import com.github.ob_yekt.simpleskills.imbuement.vfx.RuneClock;
import com.github.ob_yekt.simpleskills.imbuement.vfx.RuneGlowRenderType;
import com.github.ob_yekt.simpleskills.runes.RuneEquipmentVfxRenderer;
import com.github.ob_yekt.simpleskills.runes.RuneVfxPrimitives.ItemGeometryInfo;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Util;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;

/**
 * Draws the engraved runes on the five places along the blade, on both faces, written along the blade
 * like letters and sized to sit cleanly inside the blade width. A ready rune burns in luminous chiseled
 * light in its element's colour with soft feathered bloom and its element's life around it (embers, snow,
 * arcs, leaves, rays of light...). A rune on cooldown, or one the sword's rarity cannot power, is engraved
 * in etched steel-grey.
 *
 * <p>While its owner performs a rune technique the blade itself carries the power: it charges with the
 * element's light during the wind-up, flashes on the strike, and under Thunder God lightning crawls along it.
 */
public final class SwordEngravingRenderer {
    private static final Map<ItemStackRenderState, Pending> PENDING =
            Collections.synchronizedMap(new WeakHashMap<>());

    /**
     * Runes by place (null = empty), which of them are powered, whether this is an inventory icon, and the
     * light the blade carries right now (null when its owner is not using a rune).
     */
    private record Pending(String swordId, List<RuneType> slots, boolean[] usable, boolean icon, Aura aura, int owner,
                           ItemDisplayContext context) {}

    /**
     * The power on the blade: {@code charge} of the technique being performed (0..1, in {@code family}'s
     * colours), {@code flash} of its strike, Thunder God's lightning and Nature's Embrace's breath.
     */
    private record Aura(RuneFamily family, float charge, float flash, float thunder, float embrace, double time,
                        int seed) {}

    private SwordEngravingRenderer() {}

    /*
     * Depth layout. The glow pass uses RuneGlowRenderType.GLOW (additive, no depth write), so glow shapes
     * never fight over depth or hide the solid glyph regardless of draw order. Everything therefore hugs the
     * blade surface closely with zero parallax detachment.
     */
    private static final double GROOVE_OFFSET = 0.0000;
    private static final double BODY_OFFSET = 0.0005;
    private static final double CORE_OFFSET = 0.0010;
    private static final double GLOW_OFFSET = 0.0014;
    private static final double AURA_OFFSET = 0.0018;

    /** How much busier than a simple three-stroke letter this glyph is (1 for the simple runes). */
    private static double density(RuneType type) {
        return Math.max(1.0, RuneGlyphs.length(type, 1.0, 1.0) / 4.6);
    }

    /** Called when the item model is resolved: remembers the runes of this sword for its render state. */
    public static void capture(ItemStackRenderState state, ItemStack stack, ItemDisplayContext context,
                               ItemOwner owner) {
        if (state == null) return;
        PENDING.remove(state);
        if (!SwordRunes.isEligibleSword(stack) || SwordRunes.engravedCount(stack) <= 0) return;
        List<RuneType> all = new ArrayList<>(SwordRunes.slots(stack));
        boolean[] usable = new boolean[SwordRunes.MAX_SLOTS];
        for (int index : SwordRunes.filledSlots(stack)) usable[index] = true;
        // Inventory icons stay clean; the Rune Table screens draw their own big letters over the sword.
        if (context == ItemDisplayContext.GUI) return;
        boolean icon = false;
        LivingEntity living = owner == null ? null : owner.asLivingEntity();
        PENDING.put(state, new Pending(SwordRunes.swordId(stack), all, usable, icon, aura(context, owner),
                living == null ? -1 : living.getId(), context));
    }

    /** The light the blade carries for its owner right now, or null. Only the sword in the main hand. */
    private static Aura aura(ItemDisplayContext context, ItemOwner owner) {
        LivingEntity living = owner == null ? null : owner.asLivingEntity();
        if (living == null) return null;
        boolean right = living.getMainArm() == HumanoidArm.RIGHT;
        boolean mainHand = switch (context) {
            case FIRST_PERSON_RIGHT_HAND, THIRD_PERSON_RIGHT_HAND -> right;
            case FIRST_PERSON_LEFT_HAND, THIRD_PERSON_LEFT_HAND -> !right;
            default -> false;
        };
        if (!mainHand) return null;
        int id = living.getId();
        RuneFamily family = null;
        float charge = 0.0F;
        float flash = 0.0F;
        RuneMotionClient.Active active = RuneMotionClient.get(id);
        if (active != null) {
            family = active.type().family();
            double age = active.age();
            int impact = Math.max(1, active.motion().impactTick());
            if (age < impact) {
                charge = (float) smoothStep(age / impact);
            } else {
                double after = age - impact;
                charge = (float) Math.max(0.0, 1.0 - after / 7.0);
                flash = (float) Math.max(0.0, 1.0 - after / 4.0);
            }
            // The marking stance keeps the blade charged for as long as it lasts.
            if (active.motion() == RuneMotion.MARK_STANCE) charge = Math.max(charge, (float) Math.min(1.0, 0.55 + age / 60.0 * 0.45));
        }
        float thunder = 0.0F;
        if (RuneBuffsClient.thunderGod(id)) {
            double age = RuneBuffsClient.thunderGodAge(id);
            double left = RuneBuffsClient.thunderGodLeft(id);
            thunder = (float) Math.min(1.0, Math.max(0.0, age) / 3.0);
            // In its last second the power stutters before it runs out.
            if (left < 20.0) thunder *= (float) (0.45 + 0.55 * Math.abs(Math.sin(left * 1.9)));
        }
        float embrace = RuneBuffsClient.embraceAge(id) >= 0.0 ? 1.0F : 0.0F;
        if (family == null && thunder <= 0.0F && embrace <= 0.0F) return null;
        return new Aura(family, charge, flash, thunder, embrace, RuneClock.now(), id);
    }

    private static double smoothStep(double t) {
        double k = Math.max(0.0, Math.min(1.0, t));
        return k * k * (3.0 - 2.0 * k);
    }

    /** Called after the sword model is submitted, with the item's display transform active. */
    public static void submit(ItemStackRenderState state, PoseStack poseStack, SubmitNodeCollector collector) {
        if (state == null) return;
        Pending pending = PENDING.remove(state);
        if (pending == null) return;
        ItemGeometryInfo info = RuneEquipmentVfxRenderer.swordGeometry(state);
        if (info == null) return;
        track(poseStack, info, pending);
        // Solid pass (normal blending) draws the chiseled groove, vivid body and incandescent core;
        // glow pass (additive, no depth write) adds feathered bloom and elemental life smoothly around it.
        collector.submitCustomGeometry(poseStack, RenderTypes.debugQuads(), (pose, vertices) ->
                draw(pose.pose(), vertices, info, pending, false));
        collector.submitCustomGeometry(poseStack, RuneGlowRenderType.GLOW, (pose, vertices) ->
                draw(pose.pose(), vertices, info, pending, true));
    }

    /**
     * Where the blade is drawn: in a swordsman's hand seen from outside, its world position is recorded while
     * a technique runs (the slash trails follow it); in first person at rest, its place is measured.
     */
    private static void track(PoseStack poseStack, ItemGeometryInfo info, Pending pending) {
        double centerZ = (info.bounds().minZ() + info.bounds().maxZ()) * 0.5;
        Matrix4f pose = new Matrix4f(poseStack.last().pose());
        switch (pending.context()) {
            case FIRST_PERSON_RIGHT_HAND, FIRST_PERSON_LEFT_HAND ->
                    FirstPersonBlade.measure(pose, info.bladeStart(), info.bladeTip(), centerZ);
            case THIRD_PERSON_RIGHT_HAND, THIRD_PERSON_LEFT_HAND -> {
                ThirdPersonBlade.measure(pose, info.bladeStart(), info.bladeTip(), centerZ);
                if (pending.aura() == null || pending.owner() < 0) return;
                Vector3f hilt = pose.transformPosition((float) info.bladeStart().x, (float) info.bladeStart().y,
                        (float) centerZ, new Vector3f());
                Vector3f tip = pose.transformPosition((float) info.bladeTip().x, (float) info.bladeTip().y,
                        (float) centerZ, new Vector3f());
                Vec3 cam = Minecraft.getInstance().gameRenderer.mainCamera().position();
                BladeTracker.record(pending.owner(), cam.add(hilt.x, hilt.y, hilt.z), cam.add(tip.x, tip.y, tip.z));
            }
            default -> { }
        }
    }

    /** Fraction of the blade (from the hilt) at the middle of each of the five places. */
    public static double positionAlong(int index) {
        // Sits cleanly along the steel blade from just above the guard up to just before the tip.
        return 0.025 + index * 0.205;
    }

    private static void draw(Matrix4fc matrix, VertexConsumer out, ItemGeometryInfo info, Pending pending,
                             boolean glowPass) {
        Vec3 start = info.bladeStart();
        Vec3 tip = info.bladeTip();
        Vec3 axis = new Vec3(tip.x - start.x, tip.y - start.y, 0.0);
        double length = axis.length();
        if (length < 1.0E-4) return;
        Vec3 bladeAxis = axis.scale(1.0 / length);
        // Letters lie along the blade: the top of each letter points to the tip and
        // the letters follow one another from the guard to the tip.
        Vec3 letterUp = bladeAxis;
        Vec3 letterRight = new Vec3(bladeAxis.y, -bladeAxis.x, 0.0);
        // Effects use the sprite's own up, so flames and embers rise.
        Vec3 spriteRight = new Vec3(1.0, 0.0, 0.0);
        Vec3 spriteUp = new Vec3(0.0, 1.0, 0.0);
        double centerZ = (info.bounds().minZ() + info.bounds().maxZ()) * 0.5;
        // Every layer sits cleanly in front of the blade surface so it never depth-flickers,
        // while staying tight enough to look physically engraved into the blade.
        double face = Math.max(0.02, info.halfDepth()) + 0.0012;

        double halfWide = Math.min(0.047, length * 0.066);
        double halfTall = halfWide * 1.10;
        double stroke = Math.max(0.0065, halfWide * 0.19);
        double time = Util.getMillis() / 1000.0;

        for (int i = 0; i < SwordRunes.MAX_SLOTS && i < pending.slots().size(); i++) {
            RuneType type = pending.slots().get(i);
            if (type == null) continue;
            double t = positionAlong(i);
            Vec3 center = new Vec3(start.x + bladeAxis.x * length * t, start.y + bladeAxis.y * length * t, centerZ);
            String cooldownKey = SwordRunes.cooldownKey(pending.swordId(), i, type);
            Appearance look = pending.usable()[i] ? appearance(type, cooldownKey, time, i) : engraved();
            double dens = density(type);
            double hx = halfWide * look.scale;
            double hy = halfTall * look.scale * Math.min(1.14, Math.sqrt(dens));
            double runeStroke = stroke * Math.max(0.60, Math.min(1.0, Math.sqrt(1.0 / dens)));
            float bloomFactor = (float) Math.pow(dens, -1.10);
            double bloomWidth = Math.pow(dens, -0.45);
            double coreWidth = 0.46 * Math.pow(dens, -0.30);
            float coreAlpha = (float) Math.pow(dens, -0.20);

            float[] bodyRgb = look.glow > 0.0F ? saturate(look.r, look.g, look.b, 0.30F) : new float[]{look.r, look.g, look.b};
            float[] bloomRgb = saturate(look.r, look.g, look.b, 0.68F);

            int coreCol = type.family().core();
            float coreR = mix(((coreCol >> 16) & 0xFF) / 255.0F, 1.0F, 0.72F);
            float coreG = mix(((coreCol >> 8) & 0xFF) / 255.0F, 1.0F, 0.72F);
            float coreB = mix((coreCol & 0xFF) / 255.0F, 1.0F, 0.72F);

            double[][] rawStrokes = RuneGlyphs.strokes(type);

            for (double side : new double[]{face, -face}) {
                // Seen from the back the sprite is mirrored, so the letter runs the other way there.
                Vec3 ax = side > 0 ? spriteRight : spriteRight.scale(-1.0);
                Vec3 lr = side > 0 ? letterRight : letterRight.scale(-1.0);
                double zGroove = side + Math.copySign(GROOVE_OFFSET, side);
                double zBody = side + Math.copySign(BODY_OFFSET, side);
                double zCore = side + Math.copySign(CORE_OFFSET, side);
                double zGlow = side + Math.copySign(GLOW_OFFSET, side);

                if (glowPass) {
                    if (look.glow > 0.0F) {
                        float g0 = look.alpha * look.glow * bloomFactor;
                        // Soft ambient glow pool on the metal right behind the glyph.
                        glowDisc(matrix, out, point(center, ax, spriteUp, 0, 0, zGlow),
                                Math.max(hx, hy) * 1.42, bloomRgb[0], bloomRgb[1], bloomRgb[2], g0 * 0.14F);
                        // Silky feathered neon bloom tightly hugging the carved strokes (zero hard edges).
                        for (double[] seg : rawStrokes) {
                            Vec3[] pts = polylinePoints(seg, center, lr, letterUp, hx, hy, zGlow);
                            if (pts.length < 2) continue;
                            glowPolyline(matrix, out, pts, runeStroke * 4.8 * bloomWidth,
                                    bloomRgb[0], bloomRgb[1], bloomRgb[2], g0 * 0.16F);
                            glowPolyline(matrix, out, pts, runeStroke * 2.5 * bloomWidth,
                                    bloomRgb[0], bloomRgb[1], bloomRgb[2], g0 * 0.42F);
                        }
                    }
                    if (look.life > 0.0F && !pending.icon()) {
                        elementLife(matrix, out, type.family(), center, ax, spriteUp, zGlow, side > 0 ? 1.0 : -1.0,
                                hx, hy, runeStroke, time + i * 1.37, look.life);
                    }
                    if (look.burst > 0.0F) {
                        burst(matrix, out, type.family(), center, ax, spriteUp, zGlow, hx, hy, runeStroke, time + i, look.burst);
                    }
                } else {
                    // Carved dark recess so the rune sits genuinely incised into both light and dark blades.
                    float gr = look.glow > 0.0F ? look.r * 0.14F : 0.05F;
                    float gg = look.glow > 0.0F ? look.g * 0.11F : 0.05F;
                    float gb = look.glow > 0.0F ? look.b * 0.14F : 0.07F;
                    float ga = (look.glow > 0.0F ? 0.62F : 0.58F) * look.alpha;
                    for (double[] seg : rawStrokes) {
                        Vec3[] ptsGroove = polylinePoints(seg, center, lr, letterUp, hx, hy, zGroove);
                        if (ptsGroove.length < 2) continue;
                        chiseledPolyline(matrix, out, ptsGroove, runeStroke * 1.48, gr, gg, gb, ga);
                    }
                    // Vivid elemental body (or cool etched steel on cooldown).
                    for (double[] seg : rawStrokes) {
                        Vec3[] ptsBody = polylinePoints(seg, center, lr, letterUp, hx, hy, zBody);
                        if (ptsBody.length < 2) continue;
                        chiseledPolyline(matrix, out, ptsBody, runeStroke,
                                bodyRgb[0], bodyRgb[1], bodyRgb[2], look.alpha);
                    }
                    // Incandescent white-hot inner spine (or subtle metallic glint when unpowered).
                    for (double[] seg : rawStrokes) {
                        Vec3[] ptsCore = polylinePoints(seg, center, lr, letterUp, hx, hy, zCore);
                        if (ptsCore.length < 2) continue;
                        if (look.heat > 0.0F) {
                            chiseledPolyline(matrix, out, ptsCore, runeStroke * coreWidth,
                                    coreR, coreG, coreB, look.alpha * look.heat * coreAlpha);
                        } else {
                            chiseledPolyline(matrix, out, ptsCore, runeStroke * 0.36,
                                    0.86F, 0.89F, 0.94F, look.alpha * 0.42F);
                        }
                    }
                }
            }
        }
        if (glowPass && pending.aura() != null) {
            for (double side : new double[]{face, -face}) {
                drawAura(matrix, out, pending.aura(), start, tip, centerZ + side + Math.copySign(AURA_OFFSET, side),
                        halfWide);
            }
        }
    }

    // ------------------------------------------------------------------ the blade's own light

    private static void drawAura(Matrix4fc m, VertexConsumer out, Aura aura, Vec3 start, Vec3 tip, double z,
                                 double halfWide) {
        Vec3 axis = new Vec3(tip.x - start.x, tip.y - start.y, 0.0);
        double length = axis.length();
        if (length < 1.0E-4) return;
        Vec3 dir = axis.scale(1.0 / length);
        Vec3 across = new Vec3(-dir.y, dir.x, 0.0);
        Vec3 s = new Vec3(start.x, start.y, z);
        Vec3 t = new Vec3(tip.x, tip.y, z);
        double blade = Math.max(0.035, halfWide * 1.4);
        if (aura.family() != null && (aura.charge() > 0.01F || aura.flash() > 0.01F)) {
            int col = aura.family().color();
            int core = aura.family().core();
            float[] rgb = saturate(((col >> 16) & 0xFF) / 255.0F, ((col >> 8) & 0xFF) / 255.0F, (col & 0xFF) / 255.0F, 0.60F);
            float r = rgb[0], g = rgb[1], b = rgb[2];
            float cr = mix(((core >> 16) & 0xFF) / 255.0F, 1.0F, 0.65F);
            float cg = mix(((core >> 8) & 0xFF) / 255.0F, 1.0F, 0.65F);
            float cb = mix((core & 0xFF) / 255.0F, 1.0F, 0.65F);
            float charge = aura.charge();
            // The light climbs from the guard to the tip as the technique winds up.
            double fill = 0.25 + 0.75 * charge;
            int pieces = 8;
            for (int i = 0; i < pieces; i++) {
                double u0 = i / (double) pieces;
                double u1 = (i + 1) / (double) pieces;
                if (u0 > fill) break;
                float k = (float) Math.min(1.0, (fill - u0) / 0.2) * charge;
                Vec3 a = s.add(axis.scale(u0));
                Vec3 e = s.add(axis.scale(Math.min(u1, fill)));
                glowSegment(m, out, a, e, blade * (2.6 + 1.4 * charge), r, g, b, k * 0.28F, i == 0, u1 >= fill);
                glowSegment(m, out, a, e, blade * 1.15, r, g, b, k * 0.50F, i == 0, u1 >= fill);
                glowSegment(m, out, a, e, blade * 0.36, cr, cg, cb, k * 0.85F, i == 0, u1 >= fill);
            }
            Vec3 front = s.add(axis.scale(fill));
            glowDisc(m, out, front, blade * (1.6 + 1.3 * charge), r, g, b, charge * 0.60F);
            if (charge > 0.6F) glowDisc(m, out, t, blade * 2.4 * charge, cr, cg, cb, (charge - 0.6F) * 1.5F);
            if (aura.family() == RuneFamily.LIGHTNING) arcs(m, out, aura, s, axis, across, length, blade, charge);
            float flash = aura.flash();
            if (flash > 0.01F) {
                glowSegment(m, out, s, t, blade * 3.8, 1.0F, 1.0F, 1.0F, flash * 0.40F, true, true);
                glowSegment(m, out, s, t, blade * 1.1, 1.0F, 1.0F, 1.0F, flash * 0.90F, true, true);
                glowDisc(m, out, t, blade * 4.2 * flash + blade, cr, cg, cb, flash);
            }
        }
        if (aura.thunder() > 0.01F) {
            float k = aura.thunder();
            double pulse = 0.75 + 0.25 * Math.sin(aura.time() * 2.3);
            glowSegment(m, out, s, t, blade * 3.0, 1.0F, 0.86F, 0.16F, k * 0.24F * (float) pulse, true, true);
            glowSegment(m, out, s, t, blade * 0.85, 1.0F, 0.96F, 0.68F, k * 0.52F, true, true);
            arcs(m, out, aura, s, axis, across, length, blade, k);
            glowDisc(m, out, t, blade * (1.6 + 0.6 * pulse), 1.0F, 0.97F, 0.75F, k * 0.80F);
        }
        if (aura.embrace() > 0.01F) {
            double breath = 0.5 + 0.5 * Math.sin(aura.time() * 0.25);
            glowSegment(m, out, s, t, blade * 2.4, 0.26F, 0.88F, 0.28F, 0.22F + 0.14F * (float) breath, true, true);
            for (int i = 0; i < 3; i++) {
                double u = frac(aura.time() * 0.02 + i / 3.0);
                Vec3 p = s.add(axis.scale(u)).add(across.scale(Math.sin(aura.time() * 0.3 + i * 2.0) * blade * 1.3));
                leaf(m, out, p, dir, across, blade * 0.82, aura.time() * 0.2 + i, 0.48F, 0.92F, 0.36F,
                        (float) Math.sin(u * Math.PI) * 0.9F);
            }
        }
    }

    /** Lightning crawling along the blade: two jagged arcs and a few that leap off its edges. */
    private static void arcs(Matrix4fc m, VertexConsumer out, Aura aura, Vec3 s, Vec3 axis, Vec3 across,
                             double length, double blade, float strength) {
        if (strength <= 0.01F) return;
        int flicker = (int) Math.floor(aura.time() * 2.5);
        for (int arc = 0; arc < 2; arc++) {
            int seed = aura.seed() * 31 + flicker * 7 + arc * 101;
            Vec3 prev = s.add(across.scale((hash(seed, 0) - 0.5) * blade));
            int segs = 7;
            for (int i = 1; i <= segs; i++) {
                double u = i / (double) segs;
                double off = i == segs ? 0.0 : (hash(seed, i) - 0.5) * blade * 2.0;
                Vec3 next = s.add(axis.scale(u)).add(across.scale(off));
                glowSegment(m, out, prev, next, blade * 0.95, 1.0F, 0.86F, 0.18F, strength * 0.42F, i == 1, i == segs);
                glowSegment(m, out, prev, next, blade * 0.24, 1.0F, 0.99F, 0.90F, strength * 0.95F, i == 1, i == segs);
                prev = next;
            }
        }
        for (int j = 0; j < 3; j++) {
            int seed = aura.seed() * 17 + flicker * 13 + j * 53;
            if (hash(seed, 9) < 0.35) continue;
            double u = 0.15 + 0.8 * hash(seed, 1);
            double sign = hash(seed, 2) > 0.5 ? 1.0 : -1.0;
            Vec3 base = s.add(axis.scale(u)).add(across.scale(sign * blade * 0.5));
            Vec3 mid = base.add(across.scale(sign * blade * (1.1 + hash(seed, 3)))).add(axis.scale((hash(seed, 4) - 0.5) * 0.08 * length));
            Vec3 end = mid.add(across.scale(sign * blade * (0.75 + hash(seed, 5)))).add(axis.scale((hash(seed, 6) - 0.5) * 0.1 * length));
            glowSegment(m, out, base, mid, blade * 0.65, 1.0F, 0.88F, 0.22F, strength * 0.35F, true, false);
            glowSegment(m, out, base, mid, blade * 0.18, 1.0F, 0.98F, 0.86F, strength * 0.90F, true, false);
            glowSegment(m, out, mid, end, blade * 0.45, 1.0F, 0.86F, 0.18F, strength * 0.26F, false, true);
            glowSegment(m, out, mid, end, blade * 0.12, 1.0F, 0.96F, 0.72F, strength * 0.75F, false, true);
        }
    }

    // ------------------------------------------------------------------ looks

    /**
     * Colour, opacity, bloom strength, white-hot core strength, size, how much of the element's life is
     * shown around the letter, and the activation burst.
     */
    private record Appearance(float r, float g, float b, float alpha, float glow, float heat, double scale,
                              float life, float burst) {}

    /** Etched steel-grey engraving: cooldown and unpowered runes. */
    private static Appearance engraved() {
        return new Appearance(0.62F, 0.65F, 0.70F, 0.90F, 0.0F, 0.0F, 1.0, 0.0F, 0.0F);
    }

    private static Appearance appearance(RuneType type, String cooldownKey, double time, int index) {
        int rgb = type.family().color();
        float r = ((rgb >> 16) & 0xFF) / 255.0F;
        float g = ((rgb >> 8) & 0xFF) / 255.0F;
        float b = (rgb & 0xFF) / 255.0F;

        long activated = RunicClientState.msSinceActivated(cooldownKey);
        if (activated >= 0L && activated < 1100L) {
            float f = 1.0F - activated / 1100.0F;
            return new Appearance(mix(r, 1.0F, 0.30F * f), mix(g, 1.0F, 0.30F * f), mix(b, 1.0F, 0.30F * f),
                    1.0F, 1.0F + 1.15F * f, 1.0F, 1.0 + 0.09 * f, 1.0F, f);
        }
        long remaining = RunicClientState.remainingMs(cooldownKey);
        if (remaining > 0L) {
            float progress = 1.0F - (float) remaining / (float) Math.max(1L, RunicClientState.totalMs(cooldownKey));
            // Etched steel-grey, warming back to the element's colour in the last fifth of the cooldown.
            float k = Math.max(0.0F, (progress - 0.8F) / 0.2F);
            return new Appearance(mix(0.62F, r, k), mix(0.65F, g, k), mix(0.70F, b, k),
                    0.90F + 0.10F * k, 0.55F * k, 0.45F * k, 1.0, 0.0F, 0.0F);
        }
        long ready = RunicClientState.msSinceReady(cooldownKey);
        if (ready >= 0L && ready < 900L) {
            float f = 1.0F - ready / 900.0F;
            return new Appearance(mix(r, 1.0F, 0.45F * f), mix(g, 1.0F, 0.45F * f), mix(b, 1.0F, 0.45F * f),
                    1.0F, 1.0F + 0.75F * f, 1.0F, 1.0 + 0.22 * f, 1.0F, f * 0.65F);
        }
        // Slow, organic breathing pulse staggered gently along the blade.
        float breath = (float) (0.5 + 0.5 * Math.sin(time * 1.6 + index * 1.7));
        return new Appearance(r, g, b, 1.0F, 0.86F + 0.18F * breath, 0.92F + 0.08F * breath,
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

    /** Delicate elemental life around a lit glyph, animated smoothly with feathered primitives. */
    private static void elementLife(Matrix4fc m, VertexConsumer out, RuneFamily family, Vec3 center, Vec3 axis,
                                    Vec3 across, double z, double zSign, double hx, double hy, double stroke,
                                    double time, float strength) {
        int rgb = family.color();
        float[] sat = saturate(((rgb >> 16) & 0xFF) / 255.0F, ((rgb >> 8) & 0xFF) / 255.0F, (rgb & 0xFF) / 255.0F, 0.65F);
        float r = sat[0], g = sat[1], b = sat[2];
        switch (family) {
            case FIRE -> {
                // Embers drifting gently upward off the rune and glowing out.
                for (int i = 0; i < 6; i++) {
                    double life = frac(time * (0.65 + hash(i, 1) * 0.45) + hash(i, 2));
                    double u = (hash(i, 3) - 0.5) * 1.7 * hx - life * hx * 1.1;
                    double v = hy * (0.35 + life * 3.6) + Math.sin(time * 4.0 + i) * hx * 0.22;
                    double size = stroke * (0.85 - life * 0.55);
                    float a = (float) (Math.sin(Math.min(1.0, life * 4.0) * Math.PI * 0.5) * (1.0 - life) * strength);
                    float k = (float) life;
                    float rr = mix(1.00F, 0.92F, k), gg = mix(0.86F, 0.34F, k), bb = mix(0.24F, 0.06F, k);
                    Vec3 ep = point(center, axis, across, u, v, z + zSign * 0.0008 * life);
                    glowDisc(m, out, ep, size * 3.0, rr, gg, bb, 0.36F * a);
                    spark(m, out, ep, axis, across, size * 1.1, 1.0F, mix(0.96F, 0.62F, k), mix(0.65F, 0.16F, k), a * 0.92F);
                }
            }
            case FROST -> {
                // Crystalline snowflakes drifting around the glyph, with a delicate icy shimmer.
                for (int i = 0; i < 4; i++) {
                    double life = frac(time * (0.24 + hash(i, 4) * 0.18) + hash(i, 5));
                    double ang = hash(i, 6) * Math.PI * 2 + time * 0.55;
                    double rad = hy * (1.05 + life * 0.95);
                    Vec3 p = point(center, axis, across, Math.cos(ang) * rad, Math.sin(ang) * rad, z);
                    float a = (float) (Math.sin(life * Math.PI) * strength);
                    glowDisc(m, out, p, stroke * 2.4, 0.35F, 0.88F, 0.98F, 0.30F * a);
                    snowflake(m, out, p, axis, across, stroke * 1.05, 0.84F, 0.99F, 1.00F, a * 0.92F, time + i);
                }
                for (int i = 0; i < 3; i++) {
                    double ang = time * 0.38 + i * 2.1;
                    Vec3 p = point(center, axis, across, Math.cos(ang) * hy * 0.78, Math.sin(ang) * hy * 0.62 - hy * 0.25, z);
                    glowDisc(m, out, p, hy * (0.95 + 0.18 * Math.sin(time + i)), 0.36F, 0.84F, 0.96F, 0.16F * strength);
                }
            }
            case LIGHTNING -> {
                // Fine crackling filaments arcing cleanly off the glyph edge (never obscuring the letter).
                double phase = time * 1.35;
                long tick = (long) Math.floor(phase);
                float fade = (float) Math.max(0.0, 1.0 - (phase - tick) * 2.3);
                if (fade > 0.01F) {
                    for (int arc = 0; arc < 2; arc++) {
                        int seed = (int) (tick * 7 + arc * 131);
                        double ang = hash(seed, 7) * Math.PI * 2;
                        double cosA = Math.cos(ang), sinA = Math.sin(ang);
                        Vec3 prev = point(center, axis, across, cosA * hx * 0.78, sinA * hy * 0.78, z);
                        double reach = hy * (0.75 + hash(seed, 8) * 0.75);
                        int steps = 4;
                        for (int s = 1; s <= steps; s++) {
                            double tt = s / (double) steps;
                            double jag = (hash(seed + s, 9) - 0.5) * hy * 0.45 * Math.sin(tt * Math.PI);
                            Vec3 next = point(center, axis, across,
                                    cosA * (hx * 0.78 + reach * tt) - sinA * jag,
                                    sinA * (hy * 0.78 + reach * tt) + cosA * jag, z);
                            double taper = 1.0 - 0.55 * tt;
                            glowSegment(m, out, prev, next, stroke * 1.65 * taper,
                                    1.00F, 0.86F, 0.14F, 0.34F * fade * strength, s == 1, s == steps);
                            glowSegment(m, out, prev, next, stroke * 0.42 * taper,
                                    1.00F, 0.99F, 0.84F, 0.92F * fade * strength, s == 1, s == steps);
                            prev = next;
                        }
                    }
                }
                // Subtle electric glint sparks twinkling near the rune perimeter.
                for (int i = 0; i < 2; i++) {
                    double twinkle = Math.max(0.0, Math.sin(time * 4.8 + i * 3.1));
                    if (twinkle < 0.25) continue;
                    double ang = hash((int) Math.floor(time * 0.8) + i * 19, 21) * Math.PI * 2;
                    double rad = hy * (1.05 + 0.35 * hash(i, 22));
                    Vec3 sp = point(center, axis, across, Math.cos(ang) * rad, Math.sin(ang) * rad, z);
                    float a = (float) ((twinkle - 0.25) / 0.75 * strength);
                    glowDisc(m, out, sp, stroke * 1.9, 1.00F, 0.86F, 0.16F, 0.30F * a);
                    spark(m, out, sp, axis, across, stroke * 0.85, 1.00F, 0.99F, 0.88F, 0.90F * a);
                }
            }
            case NATURE -> {
                // Graceful leaves circling tightly around the letter.
                for (int i = 0; i < 4; i++) {
                    double ang = time * (0.38 + i * 0.06) + i * Math.PI * 0.5;
                    double rad = hy * (1.85 + 0.40 * Math.sin(time * 1.1 + i));
                    Vec3 p = point(center, axis, across, Math.cos(ang) * rad, Math.sin(ang) * rad * 0.88, z);
                    glowDisc(m, out, p, stroke * 3.0, 0.26F, 0.86F, 0.28F, 0.30F * strength);
                    leaf(m, out, p, axis, across, stroke * 2.1, time * 1.4 + i, 0.48F, 0.90F, 0.42F, 0.92F * strength);
                }
            }
            case DIVINE -> {
                // Softly feathered golden sunbeams radiating gently from behind the rune.
                for (int i = 0; i < 8; i++) {
                    double ang = time * 0.12 + i * Math.PI / 4.0 + hash(i, 14) * 0.25;
                    double len = hy * (3.2 + 1.4 * Math.sin(time * 0.9 + i * 1.3));
                    double wave = Math.max(0.0, Math.sin(time * 1.1));
                    float pulse = (float) (wave * wave * (0.65 + 0.35 * Math.sin(time * 1.4 + i * 2.0)));
                    featheredRay(m, out, center, axis, across, z, ang, Math.max(hx, hy) * 0.85, len, stroke * 2.6,
                            1.00F, 0.88F, 0.36F, 0.26F * pulse * strength);
                }
            }
            case ARCANE, VOID -> {
                // Luminous star-motes orbiting the rune.
                for (int i = 0; i < 4; i++) {
                    double ang = (family == RuneFamily.VOID ? -1 : 1) * time * 1.5 + i * Math.PI * 0.5;
                    double rad = hy * (1.22 + 0.14 * Math.sin(time * 3.0 + i));
                    Vec3 p = point(center, axis, across, Math.cos(ang) * rad * 0.82, Math.sin(ang) * rad, z);
                    glowDisc(m, out, p, stroke * 2.6, r, g, b, 0.34F * strength);
                    spark(m, out, p, axis, across, stroke * 1.05, mix(r, 1.0F, 0.65F), mix(g, 1.0F, 0.65F), mix(b, 1.0F, 0.65F), 0.92F * strength);
                }
            }
            case BLOOD -> {
                // Sleek crimson droplets drifting down from the rune.
                for (int i = 0; i < 3; i++) {
                    double life = frac(time * 0.58 + hash(i, 10));
                    double u = (hash(i, 11) - 0.5) * 1.5 * hx;
                    Vec3 p = point(center, axis, across, u, -hy * (0.55 + life * 1.65), z);
                    float a = (float) (Math.sin(Math.min(1.0, life * 4.0) * Math.PI * 0.5) * (1.0 - life) * strength);
                    double sz = stroke * (1.05 - life * 0.38);
                    glowDisc(m, out, p, sz * 2.4, 0.96F, 0.08F, 0.16F, 0.32F * a);
                    teardrop(m, out, p, axis, across, sz, 0.95F, 0.14F, 0.22F, 0.95F * a);
                }
            }
            case SOUL -> {
                // Ethereal wisps rising and swaying gently.
                for (int i = 0; i < 4; i++) {
                    double life = frac(time * 0.45 + hash(i, 12));
                    double u = (hash(i, 13) - 0.5) * 1.8 * hx + Math.sin(time * 2.8 + i) * hx * 0.35;
                    Vec3 p = point(center, axis, across, u, hy * (0.45 + life * 2.2), z);
                    float a = (float) (Math.sin(life * Math.PI) * strength);
                    glowDisc(m, out, p, stroke * (2.6 - life * 0.9), r, g, b, 0.45F * a);
                    spark(m, out, p, axis, across, stroke * (0.85 - life * 0.35), 0.78F, 1.00F, 0.96F, 0.85F * a);
                }
            }
        }
    }

    /**
     * Activation flare: the letter swells and releases a clean, feathered elemental burst fading over ~1 second.
     */
    private static void burst(Matrix4fc m, VertexConsumer out, RuneFamily family, Vec3 center, Vec3 axis, Vec3 across,
                              double z, double hx, double hy, double stroke, double time, float strength) {
        int rgb = family.color();
        float[] sat = saturate(((rgb >> 16) & 0xFF) / 255.0F, ((rgb >> 8) & 0xFF) / 255.0F, (rgb & 0xFF) / 255.0F, 0.65F);
        float r = sat[0], g = sat[1], b = sat[2];
        double k = 1.0 - strength;
        double swell = Math.sin(Math.min(1.0, k * 1.6) * Math.PI);
        glowDisc(m, out, point(center, axis, across, 0, 0, z), hy * (2.0 + k * 1.4), r, g, b, 0.50F * strength);
        switch (family) {
            case FIRE -> {
                // Feathered tongues of flame leaping up from the rune.
                glowDisc(m, out, point(center, axis, across, 0, hy * 0.75, z), hy * 2.4 * swell, 1.00F, 0.45F, 0.08F, 0.48F * strength);
                for (int i = 0; i < 6; i++) {
                    double offset = i - 2.5;
                    double u = offset * hx * 0.45 + Math.sin(time * 9.0 + i * 1.9) * hx * 0.14;
                    double h = hy * (2.4 + 1.2 * hash(i, 31)) * swell * (0.85 + 0.15 * Math.sin(time * 13.0 + i))
                            * (1.0 - Math.abs(offset) * 0.15);
                    double w = stroke * (3.6 - Math.abs(offset) * 0.55);
                    Vec3 base = point(center, axis, across, u, -hy * 0.45, z);
                    glowSegment(m, out, base, point(center, axis, across, u * 0.55, -hy * 0.45 + h, z),
                            w, 1.00F, 0.44F, 0.08F, 0.62F * strength, true, true);
                    glowSegment(m, out, base, point(center, axis, across, u * 0.55, -hy * 0.45 + h * 0.72, z),
                            w * 0.65, 1.00F, 0.78F, 0.24F, 0.80F * strength, true, true);
                    glowSegment(m, out, base, point(center, axis, across, u * 0.55, -hy * 0.45 + h * 0.42, z),
                            w * 0.35, 1.00F, 0.97F, 0.72F, 0.92F * strength, true, true);
                }
                for (int i = 0; i < 8; i++) {
                    double life = frac(k * 1.3 + hash(i, 32));
                    Vec3 p = point(center, axis, across, (hash(i, 33) - 0.5) * hx * 2.6 - life * hx * 0.7,
                            hy * (0.3 + life * 2.9), z);
                    float age = (float) life;
                    spark(m, out, p, axis, across, stroke * (1.1 - life * 0.55),
                            1.00F, mix(0.88F, 0.40F, age), mix(0.32F, 0.08F, age), (float) ((1.0 - life) * strength));
                }
            }
            case FROST -> {
                for (int i = 0; i < 8; i++) {
                    double ang = i * Math.PI * 2 / 8 + hash(i, 34) * 0.45;
                    double rad = hy * (0.6 + k * (1.5 + hash(i, 35) * 1.1));
                    Vec3 p = point(center, axis, across, Math.cos(ang) * rad, Math.sin(ang) * rad, z);
                    glowDisc(m, out, p, stroke * 2.8, 0.42F, 0.94F, 1.00F, 0.38F * strength);
                    snowflake(m, out, p, axis, across, stroke * (1.25 + hash(i, 36) * 0.7), 0.84F, 0.99F, 1.00F,
                            strength * 0.95F, time * 2.0 + i);
                }
                for (int i = 0; i < 4; i++) {
                    double ang = i * 1.7 + time * 0.3;
                    Vec3 p = point(center, axis, across, Math.cos(ang) * hy * 1.25, Math.sin(ang) * hy * 1.0, z);
                    glowDisc(m, out, p, hy * (0.95 + k * 0.85), 0.38F, 0.86F, 0.96F, (float) (0.22 * Math.min(1.0, k * 3.0) * strength));
                }
            }
            case LIGHTNING -> {
                long tick = (long) Math.floor(time * 18.0);
                for (int arc = 0; arc < 5; arc++) {
                    int seed = (int) (tick * 13 + arc * 71);
                    double ang = arc * Math.PI * 2 / 5 + hash(seed, 37) * 0.75;
                    double reach = hy * (1.3 + 1.4 * hash(seed, 38)) * (0.6 + 0.4 * swell);
                    Vec3 prev = point(center, axis, across, 0, 0, z);
                    for (int sgm = 1; sgm <= 4; sgm++) {
                        double t = sgm / 4.0;
                        double jag = (hash(seed + sgm, 39) - 0.5) * hy * 0.65;
                        Vec3 next = point(center, axis, across, Math.cos(ang) * reach * t - Math.sin(ang) * jag,
                                Math.sin(ang) * reach * t + Math.cos(ang) * jag, z);
                        double taper = 1.0 - 0.45 * t;
                        glowSegment(m, out, prev, next, stroke * 2.4 * taper, 1.00F, 0.86F, 0.16F, 0.40F * strength, sgm == 1, sgm == 4);
                        glowSegment(m, out, prev, next, stroke * 0.58 * taper, 1.00F, 0.99F, 0.84F, 0.98F * strength, sgm == 1, sgm == 4);
                        prev = next;
                    }
                }
            }
            case NATURE -> {
                for (int i = 0; i < 8; i++) {
                    double ang = i * Math.PI * 2 / 8 + hash(i, 40);
                    double rad = hy * (0.5 + k * (1.4 + hash(i, 41)));
                    Vec3 p = point(center, axis, across, Math.cos(ang) * rad, Math.sin(ang) * rad - k * hy * 0.45, z);
                    glowDisc(m, out, p, stroke * 3.0, 0.30F, 0.92F, 0.38F, 0.38F * strength);
                    leaf(m, out, p, axis, across, stroke * 2.0, time * 2.8 + i, 0.50F, 0.94F, 0.48F, strength);
                }
                for (int i = 0; i < 6; i++) {
                    Vec3 p = point(center, axis, across, (hash(i, 42) - 0.5) * hy * 2.2, (hash(i, 43) - 0.5) * hy * 2.2, z);
                    spark(m, out, p, axis, across, stroke * 0.95, 0.72F, 1.00F, 0.68F,
                            (float) (strength * (0.5 + 0.5 * Math.sin(time * 12 + i))));
                }
            }
            default -> {
                for (int i = 0; i < 8; i++) {
                    double ang = i * Math.PI / 4.0 + 0.3;
                    featheredRay(m, out, center, axis, across, z, ang, hy * (0.55 + k * 0.7), hy * (1.4 + k * 1.6),
                            stroke * 2.2, mix(r, 1.0F, 0.45F), mix(g, 1.0F, 0.45F), mix(b, 1.0F, 0.45F), 0.72F * strength);
                }
            }
        }
    }

    // ------------------------------------------------------------------ primitives (item space)

    private static float clamp01(float v) {
        return Math.max(0.0F, Math.min(1.0F, v));
    }

    private static float mix(float a, float b, float t) {
        return a + (b - a) * clamp01(t);
    }

    /** Boosts colour vibrancy so additive glow stays rich on dark blades instead of washing out grey. */
    private static float[] saturate(float r, float g, float b, float amount) {
        float max = Math.max(r, Math.max(g, b));
        float min = Math.min(r, Math.min(g, b));
        if (max <= 1.0E-4F || max - min <= 1.0E-4F) return new float[]{r, g, b};
        float targetMax = Math.min(1.0F, max * (1.0F + 0.10F * amount));
        float floor = min * amount;
        float span = Math.max(1.0E-4F, max - floor);
        return new float[]{
                clamp01((r - floor) / span * targetMax),
                clamp01((g - floor) / span * targetMax),
                clamp01((b - floor) / span * targetMax)
        };
    }

    private static Vec3 point(Vec3 center, Vec3 axis, Vec3 across, double u, double v, double z) {
        return new Vec3(center.x + axis.x * u + across.x * v, center.y + axis.y * u + across.y * v, center.z + z);
    }

    /** Maps a glyph polyline into item-space points on the given z plane, dropping duplicate neighbours. */
    private static Vec3[] polylinePoints(double[] seg, Vec3 center, Vec3 axisX, Vec3 axisY,
                                         double hx, double hy, double z) {
        int rawCount = seg.length / 2;
        if (rawCount < 2) return new Vec3[0];
        List<Vec3> pts = new ArrayList<>(rawCount);
        for (int k = 0; k + 1 < seg.length; k += 2) {
            Vec3 p = point(center, axisX, axisY, seg[k] * hx, seg[k + 1] * hy, z);
            if (pts.isEmpty()) {
                pts.add(p);
            } else {
                Vec3 prev = pts.get(pts.size() - 1);
                double dx = p.x - prev.x;
                double dy = p.y - prev.y;
                if (dx * dx + dy * dy > 1.0E-12) pts.add(p);
            }
        }
        return pts.toArray(Vec3[]::new);
    }

    /**
     * Draws a solid carved rune polyline with cleanly mitered corners (no protruding rectangular ears)
     * and tapered chiseled tips at open stroke ends.
     */
    private static void chiseledPolyline(Matrix4fc m, VertexConsumer out, Vec3[] pts, double width,
                                         float r, float g, float b, float alpha) {
        int n = pts.length;
        if (n < 2 || width <= 0.0 || alpha <= 0.005F) return;
        float a = clamp01(alpha);
        double hw = width * 0.5;
        boolean closed = n >= 4 && dist2DSqr(pts[0], pts[n - 1]) < 1.0E-10;
        int segCount = n - 1;

        double[] ux = new double[segCount];
        double[] uy = new double[segCount];
        for (int i = 0; i < segCount; i++) {
            double dx = pts[i + 1].x - pts[i].x;
            double dy = pts[i + 1].y - pts[i].y;
            double len = Math.sqrt(dx * dx + dy * dy);
            if (len < 1.0E-6) continue;
            ux[i] = dx / len;
            uy[i] = dy / len;
            double nx = -uy[i] * hw;
            double ny = ux[i] * hw;
            Vec3 pA = pts[i];
            Vec3 pB = pts[i + 1];
            quadSolid2(m, out,
                    new Vec3(pA.x + nx, pA.y + ny, pA.z),
                    new Vec3(pB.x + nx, pB.y + ny, pB.z),
                    new Vec3(pB.x - nx, pB.y - ny, pB.z),
                    new Vec3(pA.x - nx, pA.y - ny, pA.z), r, g, b, a);
        }

        // Tapered chisel tips on open ends.
        if (!closed) {
            chiselCap(m, out, pts[0], -ux[0], -uy[0], hw, r, g, b, a);
            chiselCap(m, out, pts[n - 1], ux[segCount - 1], uy[segCount - 1], hw, r, g, b, a);
        }

        // Crisp clamped miter joins at interior vertices (and closing vertex for closed loops).
        for (int i = 0; i < segCount - 1; i++) {
            miterJoin(m, out, pts[i + 1], ux[i], uy[i], ux[i + 1], uy[i + 1], hw, r, g, b, a);
        }
        if (closed) {
            miterJoin(m, out, pts[0], ux[segCount - 1], uy[segCount - 1], ux[0], uy[0], hw, r, g, b, a);
        }
    }

    private static void chiselCap(Matrix4fc m, VertexConsumer out, Vec3 p, double dirX, double dirY,
                                  double hw, float r, float g, float b, float a) {
        if (dirX * dirX + dirY * dirY < 1.0E-8) return;
        double nx = -dirY * hw;
        double ny = dirX * hw;
        double tipLen = hw * 0.72;
        Vec3 left = new Vec3(p.x + nx, p.y + ny, p.z);
        Vec3 right = new Vec3(p.x - nx, p.y - ny, p.z);
        Vec3 tip = new Vec3(p.x + dirX * tipLen, p.y + dirY * tipLen, p.z);
        triGrad2(m, out, left, a, tip, a, right, a, r, g, b);
    }

    private static void miterJoin(Matrix4fc m, VertexConsumer out, Vec3 j,
                                  double u1x, double u1y, double u2x, double u2y,
                                  double hw, float r, float g, float b, float a) {
        double cross = u1x * u2y - u1y * u2x;
        if (Math.abs(cross) < 1.0E-4) return;
        double n1x = -u1y, n1y = u1x;
        double n2x = -u2y, n2y = u2x;
        double o1x = cross > 0 ? -n1x : n1x;
        double o1y = cross > 0 ? -n1y : n1y;
        double o2x = cross > 0 ? -n2x : n2x;
        double o2y = cross > 0 ? -n2y : n2y;
        double bx = o1x + o2x;
        double by = o1y + o2y;
        double blen = Math.sqrt(bx * bx + by * by);
        if (blen < 1.0E-4) {
            chiselCap(m, out, j, u1x, u1y, hw, r, g, b, a);
            return;
        }
        bx /= blen;
        by /= blen;
        double cosHalf = Math.max(0.15, o1x * bx + o1y * by);
        double miterLen = Math.min(hw / cosHalf, hw * 1.48);
        Vec3 p1 = new Vec3(j.x + o1x * hw, j.y + o1y * hw, j.z);
        Vec3 pm = new Vec3(j.x + bx * miterLen, j.y + by * miterLen, j.z);
        Vec3 p2 = new Vec3(j.x + o2x * hw, j.y + o2y * hw, j.z);
        quadSolid2(m, out, j, p1, pm, p2, r, g, b, a);
    }

    /**
     * Draws a silky 2-band Gaussian-feathered additive glow along an entire polyline, with seamless
     * rounded end-caps and exterior corner fans (zero hard edges, zero overlap knots).
     */
    private static void glowPolyline(Matrix4fc m, VertexConsumer out, Vec3[] pts, double width,
                                     float r, float g, float b, float alpha) {
        int n = pts.length;
        if (n < 2 || width <= 0.0 || alpha <= 0.004F) return;
        float a0 = clamp01(alpha);
        float a1 = a0 * 0.36F;
        double rOuter = width * 0.5;
        double rInner = rOuter * 0.36;
        boolean closed = n >= 4 && dist2DSqr(pts[0], pts[n - 1]) < 1.0E-10;
        int segCount = n - 1;

        double[] ux = new double[segCount];
        double[] uy = new double[segCount];
        for (int i = 0; i < segCount; i++) {
            double dx = pts[i + 1].x - pts[i].x;
            double dy = pts[i + 1].y - pts[i].y;
            double len = Math.sqrt(dx * dx + dy * dy);
            if (len < 1.0E-6) continue;
            ux[i] = dx / len;
            uy[i] = dy / len;
            glowBody(m, out, pts[i], pts[i + 1], -uy[i], ux[i], rInner, rOuter, r, g, b, a0, a1);
        }

        if (!closed) {
            double n0x = -uy[0], n0y = ux[0];
            glowArcFan(m, out, pts[0], Math.atan2(n0y, n0x), Math.PI, 4, rInner, rOuter, r, g, b, a0, a1);
            double nLx = -uy[segCount - 1], nLy = ux[segCount - 1];
            glowArcFan(m, out, pts[n - 1], Math.atan2(-nLy, -nLx), Math.PI, 4, rInner, rOuter, r, g, b, a0, a1);
        }

        for (int i = 0; i < segCount - 1; i++) {
            glowCornerFan(m, out, pts[i + 1], ux[i], uy[i], ux[i + 1], uy[i + 1], rInner, rOuter, r, g, b, a0, a1);
        }
        if (closed) {
            glowCornerFan(m, out, pts[0], ux[segCount - 1], uy[segCount - 1], ux[0], uy[0], rInner, rOuter, r, g, b, a0, a1);
        }
    }

    /** Single feathered glow segment (used by blade aura, lightning arcs, flame bursts). */
    private static void glowSegment(Matrix4fc m, VertexConsumer out, Vec3 pA, Vec3 pB, double width,
                                    float r, float g, float b, float alpha, boolean capA, boolean capB) {
        if (width <= 0.0 || alpha <= 0.004F) return;
        double dx = pB.x - pA.x;
        double dy = pB.y - pA.y;
        double len = Math.sqrt(dx * dx + dy * dy);
        if (len < 1.0E-6) return;
        float a0 = clamp01(alpha);
        float a1 = a0 * 0.36F;
        double rOuter = width * 0.5;
        double rInner = rOuter * 0.36;
        double nx = -dy / len;
        double ny = dx / len;
        glowBody(m, out, pA, pB, nx, ny, rInner, rOuter, r, g, b, a0, a1);
        if (capA) glowArcFan(m, out, pA, Math.atan2(ny, nx), Math.PI, 4, rInner, rOuter, r, g, b, a0, a1);
        if (capB) glowArcFan(m, out, pB, Math.atan2(-ny, -nx), Math.PI, 4, rInner, rOuter, r, g, b, a0, a1);
    }

    private static void glowBody(Matrix4fc m, VertexConsumer out, Vec3 pA, Vec3 pB, double nx, double ny,
                                 double rInner, double rOuter, float r, float g, float b, float a0, float a1) {
        Vec3 aL1 = new Vec3(pA.x + nx * rInner, pA.y + ny * rInner, pA.z);
        Vec3 bL1 = new Vec3(pB.x + nx * rInner, pB.y + ny * rInner, pB.z);
        Vec3 aL2 = new Vec3(pA.x + nx * rOuter, pA.y + ny * rOuter, pA.z);
        Vec3 bL2 = new Vec3(pB.x + nx * rOuter, pB.y + ny * rOuter, pB.z);
        Vec3 aR1 = new Vec3(pA.x - nx * rInner, pA.y - ny * rInner, pA.z);
        Vec3 bR1 = new Vec3(pB.x - nx * rInner, pB.y - ny * rInner, pB.z);
        Vec3 aR2 = new Vec3(pA.x - nx * rOuter, pA.y - ny * rOuter, pA.z);
        Vec3 bR2 = new Vec3(pB.x - nx * rOuter, pB.y - ny * rOuter, pB.z);
        quadGrad2(m, out, pA, a0, pB, a0, bL1, a1, aL1, a1, r, g, b);
        quadGrad2(m, out, aL1, a1, bL1, a1, bL2, 0.0F, aL2, 0.0F, r, g, b);
        quadGrad2(m, out, pA, a0, pB, a0, bR1, a1, aR1, a1, r, g, b);
        quadGrad2(m, out, aR1, a1, bR1, a1, bR2, 0.0F, aR2, 0.0F, r, g, b);
    }

    private static void glowCornerFan(Matrix4fc m, VertexConsumer out, Vec3 j,
                                      double u1x, double u1y, double u2x, double u2y,
                                      double rInner, double rOuter, float r, float g, float b, float a0, float a1) {
        double dot = Math.max(-1.0, Math.min(1.0, u1x * u2x + u1y * u2y));
        double theta = Math.acos(dot);
        if (theta < 0.05) return;
        double cross = u1x * u2y - u1y * u2x;
        double n1x = -u1y, n1y = u1x;
        double o1x = cross >= 0 ? -n1x : n1x;
        double o1y = cross >= 0 ? -n1y : n1y;
        double startAng = Math.atan2(o1y, o1x);
        double sweep = cross >= 0 ? theta : -theta;
        int steps = Math.max(2, (int) Math.ceil(theta / (Math.PI / 4.0)));
        glowArcFan(m, out, j, startAng, sweep, steps, rInner, rOuter, r, g, b, a0, a1);
    }

    private static void glowArcFan(Matrix4fc m, VertexConsumer out, Vec3 c, double startAng, double sweep, int steps,
                                   double rInner, double rOuter, float r, float g, float b, float a0, float a1) {
        for (int s = 0; s < steps; s++) {
            double ang0 = startAng + sweep * (s / (double) steps);
            double ang1 = startAng + sweep * ((s + 1) / (double) steps);
            double c0 = Math.cos(ang0), s0 = Math.sin(ang0);
            double c1 = Math.cos(ang1), s1 = Math.sin(ang1);
            Vec3 i0 = new Vec3(c.x + c0 * rInner, c.y + s0 * rInner, c.z);
            Vec3 i1 = new Vec3(c.x + c1 * rInner, c.y + s1 * rInner, c.z);
            Vec3 o0 = new Vec3(c.x + c0 * rOuter, c.y + s0 * rOuter, c.z);
            Vec3 o1 = new Vec3(c.x + c1 * rOuter, c.y + s1 * rOuter, c.z);
            triGrad2(m, out, c, a0, i0, a1, i1, a1, r, g, b);
            quadGrad2(m, out, i0, a1, i1, a1, o1, 0.0F, o0, 0.0F, r, g, b);
        }
    }

    /** Soft 2-band Gaussian round glow on the blade plane: bright centre fading smoothly to zero at the edge. */
    private static void glowDisc(Matrix4fc m, VertexConsumer out, Vec3 c, double radius,
                                 float r, float g, float b, float alpha) {
        if (alpha <= 0.004F || radius <= 0.0) return;
        float a0 = clamp01(alpha);
        float a1 = a0 * 0.36F;
        double rInner = radius * 0.38;
        glowArcFan(m, out, c, 0.0, Math.PI * 2.0, 12, rInner, radius, r, g, b, a0, a1);
    }

    /** Crisp 4-pointed diamond spark fading smoothly at its points. */
    private static void spark(Matrix4fc m, VertexConsumer out, Vec3 p, Vec3 axis, Vec3 across, double size,
                              float r, float g, float b, float alpha) {
        if (alpha <= 0.005F || size <= 0.0) return;
        float a = clamp01(alpha);
        double major = size * 1.15;
        double minor = size * 0.32;
        Vec3 right = new Vec3(axis.x * major, axis.y * major, 0.0);
        Vec3 up = new Vec3(across.x * major, across.y * major, 0.0);
        Vec3 rMin = new Vec3(axis.x * minor, axis.y * minor, 0.0);
        Vec3 uMin = new Vec3(across.x * minor, across.y * minor, 0.0);
        // Horizontal star blade
        triGrad2(m, out, p.add(uMin), a, p.add(right), 0.0F, p.subtract(uMin), a, r, g, b);
        triGrad2(m, out, p.add(uMin), a, p.subtract(right), 0.0F, p.subtract(uMin), a, r, g, b);
        // Vertical star blade
        triGrad2(m, out, p.add(rMin), a, p.add(up), 0.0F, p.subtract(rMin), a, r, g, b);
        triGrad2(m, out, p.add(rMin), a, p.subtract(up), 0.0F, p.subtract(rMin), a, r, g, b);
    }

    /** Sleek pointed teardrop for Blood runes. */
    private static void teardrop(Matrix4fc m, VertexConsumer out, Vec3 p, Vec3 axis, Vec3 across, double size,
                                 float r, float g, float b, float alpha) {
        if (alpha <= 0.005F || size <= 0.0) return;
        float a = clamp01(alpha);
        Vec3 top = p.add(across.scale(size * 1.35));
        Vec3 bot = p.subtract(across.scale(size * 0.85));
        Vec3 left = p.subtract(axis.scale(size * 0.55));
        Vec3 right = p.add(axis.scale(size * 0.55));
        quadGrad2(m, out, top, a * 0.25F, right, a, bot, a, left, a, r, g, b);
    }

    private static void snowflake(Matrix4fc m, VertexConsumer out, Vec3 p, Vec3 axis, Vec3 across, double size,
                                  float r, float g, float b, float a, double spin) {
        if (a <= 0.005F || size <= 0.0) return;
        for (int k = 0; k < 3; k++) {
            double ang = spin * 0.5 + k * Math.PI / 3.0;
            Vec3 d = new Vec3(axis.x * Math.cos(ang) + across.x * Math.sin(ang),
                    axis.y * Math.cos(ang) + across.y * Math.sin(ang), 0.0).scale(size);
            glowSegment(m, out, p.subtract(d), p.add(d), size * 0.24, r, g, b, a, true, true);
        }
    }

    private static void leaf(Matrix4fc m, VertexConsumer out, Vec3 p, Vec3 axis, Vec3 across, double size, double spin,
                             float r, float g, float b, float a) {
        if (a <= 0.005F || size <= 0.0) return;
        float al = clamp01(a);
        double c = Math.cos(spin);
        double s = Math.sin(spin);
        Vec3 d1 = new Vec3(axis.x * c + across.x * s, axis.y * c + across.y * s, 0.0).scale(size);
        Vec3 d2 = new Vec3(-axis.x * s + across.x * c, -axis.y * s + across.y * c, 0.0).scale(size * 0.42);
        quadGrad2(m, out, p.subtract(d1), al * 0.45F, p.add(d2), al * 0.85F,
                p.add(d1), al * 0.45F, p.subtract(d2), al * 0.85F, r, g, b);
        glowSegment(m, out, p.subtract(d1.scale(0.85)), p.add(d1.scale(0.85)), size * 0.16,
                0.76F, 1.00F, 0.72F, al * 0.85F, true, true);
    }

    /** Softly feathered light beam: bright centre spine fading to zero at both side edges, base and tip. */
    private static void featheredRay(Matrix4fc m, VertexConsumer out, Vec3 center, Vec3 axis, Vec3 across, double z,
                                     double ang, double inner, double length, double width,
                                     float r, float g, float b, float alpha) {
        if (alpha <= 0.004F || length <= 0.0 || width <= 0.0) return;
        float a = clamp01(alpha);
        double c = Math.cos(ang);
        double s = Math.sin(ang);
        double midDist = inner + length * 0.18;
        Vec3 base = point(center, axis, across, c * inner, s * inner, z);
        Vec3 spine = point(center, axis, across, c * midDist, s * midDist, z);
        Vec3 tip = point(center, axis, across, c * (inner + length), s * (inner + length), z);
        double wHalf = width * 0.5;
        Vec3 sideL = point(center, axis, across, c * midDist - s * wHalf, s * midDist + c * wHalf, z);
        Vec3 sideR = point(center, axis, across, c * midDist + s * wHalf, s * midDist - c * wHalf, z);
        // Inner ramp (smooth entry from base -> bright spine)
        triGrad2(m, out, base, 0.0F, spine, a, sideL, 0.0F, r, g, b);
        triGrad2(m, out, base, 0.0F, spine, a, sideR, 0.0F, r, g, b);
        // Outer tapered tail (bright spine -> zero at outer tip and side edges)
        triGrad2(m, out, spine, a, tip, 0.0F, sideL, 0.0F, r, g, b);
        triGrad2(m, out, spine, a, tip, 0.0F, sideR, 0.0F, r, g, b);
    }

    private static double dist2DSqr(Vec3 a, Vec3 b) {
        double dx = a.x - b.x;
        double dy = a.y - b.y;
        return dx * dx + dy * dy;
    }

    private static void quadSolid2(Matrix4fc m, VertexConsumer out, Vec3 p1, Vec3 p2, Vec3 p3, Vec3 p4,
                                   float r, float g, float b, float a) {
        quadGrad2(m, out, p1, a, p2, a, p3, a, p4, a, r, g, b);
    }

    private static void quadGrad2(Matrix4fc m, VertexConsumer out,
                                  Vec3 p1, float a1, Vec3 p2, float a2, Vec3 p3, float a3, Vec3 p4, float a4,
                                  float r, float g, float b) {
        if (a1 <= 0.002F && a2 <= 0.002F && a3 <= 0.002F && a4 <= 0.002F) return;
        out.addVertex(m, (float) p1.x, (float) p1.y, (float) p1.z).setColor(r, g, b, a1);
        out.addVertex(m, (float) p2.x, (float) p2.y, (float) p2.z).setColor(r, g, b, a2);
        out.addVertex(m, (float) p3.x, (float) p3.y, (float) p3.z).setColor(r, g, b, a3);
        out.addVertex(m, (float) p4.x, (float) p4.y, (float) p4.z).setColor(r, g, b, a4);
        out.addVertex(m, (float) p4.x, (float) p4.y, (float) p4.z).setColor(r, g, b, a4);
        out.addVertex(m, (float) p3.x, (float) p3.y, (float) p3.z).setColor(r, g, b, a3);
        out.addVertex(m, (float) p2.x, (float) p2.y, (float) p2.z).setColor(r, g, b, a2);
        out.addVertex(m, (float) p1.x, (float) p1.y, (float) p1.z).setColor(r, g, b, a1);
    }

    private static void triGrad2(Matrix4fc m, VertexConsumer out,
                                 Vec3 p1, float a1, Vec3 p2, float a2, Vec3 p3, float a3,
                                 float r, float g, float b) {
        quadGrad2(m, out, p1, a1, p2, a2, p3, a3, p3, a3, r, g, b);
    }
}
