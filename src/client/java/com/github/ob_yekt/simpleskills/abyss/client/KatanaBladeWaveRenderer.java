package com.github.ob_yekt.simpleskills.abyss.client;

import com.github.ob_yekt.simpleskills.abyss.KatanaBladeWaveEntity;
import com.github.ob_yekt.simpleskills.prayer.PrayerVfxGeometry;
import com.github.ob_yekt.simpleskills.prayer.PrayerVfxPrimitives;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4fc;

import java.util.Random;

/**
 * A crescent of light, built from procedural geometry and drawn additively.
 *
 * <p>Two surfaces make it readable from any angle: a flat crescent in the cutting plane (seen from
 * above or the side) and a curved ribbon standing on its outer edge (seen head-on, as it flies at
 * you). Each has a wide soft glow, a coloured body and a white-hot core. Fading afterimages trail
 * behind it and small star sparks ride its tips.</p>
 */
public final class KatanaBladeWaveRenderer extends EntityRenderer<KatanaBladeWaveEntity, KatanaBladeWaveRenderer.State> {
    private static final int SEGMENTS = 18;
    private static final double RADIUS = 1.65D;
    private static final double ARC = Math.toRadians(72.0D);
    private static final double THICKNESS = 0.6D;
    private static final double RIBBON_HEIGHT = 0.95D;
    private static final int AFTERIMAGES = 4;

    public KatanaBladeWaveRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0F;
    }

    @Override
    public boolean shouldRender(KatanaBladeWaveEntity entity, Frustum frustum, double x, double y, double z,
                                float partialTick) {
        return true;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(KatanaBladeWaveEntity entity, State state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.age = entity.life() + partialTick;
        state.direction = entity.direction();
        state.roll = entity.roll();
        state.hostile = entity.isHostileWave();
        state.seed = entity.getId() * 0x9E3779B97F4A7C15L;
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector,
                       net.minecraft.client.renderer.state.level.CameraRenderState camera) {
        collector.submitCustomGeometry(pose, RenderTypes.lightning(), (matrix, out) ->
                drawWave(matrix.pose(), out, state));
    }

    // ------------------------------------------------------------------------------------------

    /** Local frame: f = flight direction, s = cutting side axis (rolled), u = normal of the cut. */
    private record Frame(Vec3 f, Vec3 s, Vec3 u) {
        Vec3 at(Vec3 origin, double side, double forward, double up) {
            return origin.add(this.s.scale(side)).add(this.f.scale(forward)).add(this.u.scale(up));
        }
    }

    private static void drawWave(Matrix4fc m, VertexConsumer out, State state) {
        Vec3 f = PrayerVfxPrimitives.safeNormalize(state.direction, new Vec3(0, 0, 1));
        Vec3 flatSide = PrayerVfxPrimitives.safeNormalize(f.cross(PrayerVfxPrimitives.UP), new Vec3(1, 0, 0));
        Vec3 flatUp = PrayerVfxPrimitives.safeNormalize(flatSide.cross(f), PrayerVfxPrimitives.UP);
        double c = Math.cos(state.roll);
        double sn = Math.sin(state.roll);
        Vec3 s = flatSide.scale(c).add(flatUp.scale(sn));
        Vec3 u = flatUp.scale(c).subtract(flatSide.scale(sn));
        Frame frame = new Frame(f, s, u);

        float fadeIn = (float) PrayerVfxPrimitives.smooth(0.0D, 2.0D, state.age);
        float fadeOut = 1.0F - (float) PrayerVfxPrimitives.smooth(KatanaBladeWaveEntity.MAX_LIFE - 7,
                KatanaBladeWaveEntity.MAX_LIFE, state.age);
        float alpha = fadeIn * fadeOut;
        if (alpha <= 0.01F) return;
        double grow = 0.55D + 0.45D * PrayerVfxPrimitives.smooth(0.0D, 4.0D, state.age);
        float flicker = 0.88F + 0.12F * (float) Math.sin(state.age * 2.7D);

        float er = state.hostile ? 0.55F : 1.0F;
        float eg = state.hostile ? 0.38F : 0.80F;
        float eb = state.hostile ? 1.0F : 0.32F;

        // Afterimages first (behind), then the blade itself.
        for (int k = AFTERIMAGES; k >= 1; k--) {
            double back = k * 0.55D * Math.min(1.0D, state.age / 3.0D);
            float a = alpha * 0.22F / k;
            Vec3 origin = f.scale(-back);
            crescent(m, out, frame, origin, grow * (1.0D - k * 0.06D), THICKNESS * 0.8D, er, eg, eb, a);
            ribbon(m, out, frame, origin, grow * (1.0D - k * 0.06D), RIBBON_HEIGHT * 0.7D, er, eg, eb, a * 0.8F);
        }

        Vec3 o = Vec3.ZERO;
        // Wide soft glow.
        crescent(m, out, frame, o.add(f.scale(-0.1D)), grow * 1.08D, THICKNESS * 2.1D, er, eg, eb, alpha * 0.22F * flicker);
        ribbon(m, out, frame, o, grow * 1.04D, RIBBON_HEIGHT * 2.0D, er, eg, eb, alpha * 0.18F * flicker);
        // Coloured body.
        crescent(m, out, frame, o, grow, THICKNESS, er, eg, eb, alpha * 0.6F);
        ribbon(m, out, frame, o, grow, RIBBON_HEIGHT, er, eg, eb, alpha * 0.55F);
        // White-hot core hugging the cutting edge.
        crescent(m, out, frame, o.add(f.scale(0.02D)), grow, THICKNESS * 0.32D, 1.0F, 0.97F, 0.9F, alpha * 0.95F);
        ribbon(m, out, frame, o.add(f.scale(0.02D)), grow, RIBBON_HEIGHT * 0.28D, 1.0F, 0.98F, 0.94F, alpha * 0.95F);

        // Sparks: a star at each tip and a few motes shed from the edge.
        double r = RADIUS * grow;
        for (int side = -1; side <= 1; side += 2) {
            double ang = side * ARC * 0.96D;
            Vec3 tip = frame.at(o, Math.sin(ang) * r, Math.cos(ang) * r - r * 0.55D, 0.0D);
            PrayerVfxPrimitives.starburst(m, out, tip, f, 0.28D * flicker, alpha * 0.8F, er, eg, eb);
        }
        PrayerVfxPrimitives.starburst(m, out, frame.at(o, 0.0D, r * 0.45D, 0.0D), f, 0.45D * flicker,
                alpha * 0.7F, 1.0F, 0.97F, 0.9F);
        Random random = new Random(state.seed + (long) Math.floor(state.age));
        for (int i = 0; i < 7; i++) {
            double ang = (random.nextDouble() * 2.0D - 1.0D) * ARC;
            double drift = random.nextDouble() * 0.9D;
            Vec3 p = frame.at(o, Math.sin(ang) * r, Math.cos(ang) * r - r * 0.55D - drift,
                    (random.nextDouble() - 0.5D) * RIBBON_HEIGHT);
            PrayerVfxGeometry.taperedTube(m, out, p, p.add(f.scale(-0.35D)), 0.03D, 0.0D,
                    1.0F, 0.96F, 0.85F, alpha * 0.75F);
        }
    }

    /** Point on the outer arc: centred so the arc's middle bulges forward of the origin. */
    private static Vec3 arcPoint(Frame frame, Vec3 origin, double radius, double angle, double inset, double up) {
        double rr = radius - inset;
        return frame.at(origin, Math.sin(angle) * rr, Math.cos(angle) * rr - radius * 0.55D, up);
    }

    /** Tapers to nothing at both tips. */
    private static double taper(double angle) {
        return Math.cos(angle / ARC * (Math.PI / 2.0D));
    }

    /** Flat crescent in the cutting plane: outer arc to a tapered inner arc. */
    private static void crescent(Matrix4fc m, VertexConsumer out, Frame frame, Vec3 origin, double scale,
                                 double thickness, float r, float g, float b, float alpha) {
        if (alpha <= 0.005F) return;
        double radius = RADIUS * scale;
        for (int i = 0; i < SEGMENTS; i++) {
            double a0 = -ARC + 2.0D * ARC * i / SEGMENTS;
            double a1 = -ARC + 2.0D * ARC * (i + 1) / SEGMENTS;
            Vec3 o0 = arcPoint(frame, origin, radius, a0, 0.0D, 0.0D);
            Vec3 o1 = arcPoint(frame, origin, radius, a1, 0.0D, 0.0D);
            Vec3 i0 = arcPoint(frame, origin, radius, a0, thickness * scale * taper(a0), 0.0D);
            Vec3 i1 = arcPoint(frame, origin, radius, a1, thickness * scale * taper(a1), 0.0D);
            doubleQuad(m, out, o0, o1, i1, i0, r, g, b, alpha);
        }
    }

    /** Curved band standing on the outer arc, tallest in the middle: the face you see head-on. */
    private static void ribbon(Matrix4fc m, VertexConsumer out, Frame frame, Vec3 origin, double scale,
                               double height, float r, float g, float b, float alpha) {
        if (alpha <= 0.005F) return;
        double radius = RADIUS * scale;
        for (int i = 0; i < SEGMENTS; i++) {
            double a0 = -ARC + 2.0D * ARC * i / SEGMENTS;
            double a1 = -ARC + 2.0D * ARC * (i + 1) / SEGMENTS;
            double h0 = height * scale * 0.5D * taper(a0);
            double h1 = height * scale * 0.5D * taper(a1);
            Vec3 t0 = arcPoint(frame, origin, radius, a0, 0.0D, h0);
            Vec3 t1 = arcPoint(frame, origin, radius, a1, 0.0D, h1);
            Vec3 b0 = arcPoint(frame, origin, radius, a0, 0.0D, -h0);
            Vec3 b1 = arcPoint(frame, origin, radius, a1, 0.0D, -h1);
            doubleQuad(m, out, t0, t1, b1, b0, r, g, b, alpha);
        }
    }

    private static void doubleQuad(Matrix4fc m, VertexConsumer out, Vec3 a, Vec3 b, Vec3 c, Vec3 d,
                                   float r, float g, float bl, float alpha) {
        PrayerVfxGeometry.quad(m, out, a, b, c, d, r, g, bl, alpha);
        PrayerVfxGeometry.quad(m, out, d, c, b, a, r, g, bl, alpha);
    }

    public static final class State extends EntityRenderState {
        float age;
        Vec3 direction = new Vec3(0, 0, 1);
        float roll;
        boolean hostile;
        long seed;
    }
}
