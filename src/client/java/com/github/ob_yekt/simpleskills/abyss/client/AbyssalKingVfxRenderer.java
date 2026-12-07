package com.github.ob_yekt.simpleskills.abyss.client;

import com.github.ob_yekt.simpleskills.abyss.AbyssalKingVfxEntity;
import com.github.ob_yekt.simpleskills.abyss.client.vfx.CrimsonColossusVfxPrimitives;
import com.github.ob_yekt.simpleskills.prayer.PrayerImpactFeedback;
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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4fc;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;

/**
 * Procedural effects of the Abyssal Fallen King, drawn additively (lightning render type):
 * space rifts torn into the throne hall, the void aura of his flight, and the landing shockwave.
 */
public final class AbyssalKingVfxRenderer extends EntityRenderer<AbyssalKingVfxEntity, AbyssalKingVfxRenderer.State> {
    private static final double TAU = Math.PI * 2.0D;

    // Hall interior faces relative to the castle center (block-corner coordinates).
    private static final double WEST_FACE = -15.0D;
    private static final double EAST_FACE = 16.0D;
    private static final double NORTH_FACE = -25.0D;
    private static final double SOUTH_FACE = 36.0D;
    private static final double FLOOR_TOP = 1.0D;

    /** Shockwaves that already shook the camera (by entity id). */
    private static final Set<Integer> SHAKEN = new HashSet<>();

    public AbyssalKingVfxRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0F;
    }

    @Override
    public boolean shouldRender(AbyssalKingVfxEntity entity, Frustum frustum, double x, double y, double z,
                                float partialTick) {
        return true;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(AbyssalKingVfxEntity entity, State state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.kind = entity.kind();
        state.age = entity.life() + partialTick;
        state.duration = entity.duration();
        state.seed = entity.blockPosition().asLong();
        state.ownerOffset = Vec3.ZERO;
        state.param = entity.param();
        state.detail = detail(state.distanceToCameraSq);
        state.ground = -1.0D;
        int kind = state.kind;
        if (kind == AbyssalKingVfxEntity.KIND_FLIGHT || kind == AbyssalKingVfxEntity.KIND_CHARGE
                || kind == AbyssalKingVfxEntity.KIND_ASCENSION) {
            Entity owner = entity.level().getEntity(entity.ownerId());
            if (owner != null) {
                Vec3 ownerPos = owner.getPosition(partialTick);
                state.ownerOffset = ownerPos.subtract(entity.getPosition(partialTick));
                if (kind == AbyssalKingVfxEntity.KIND_ASCENSION) state.ground = groundBelow(entity, ownerPos);
            }
        }
        if (kind == AbyssalKingVfxEntity.KIND_BURST && SHAKEN.add(entity.getId())) {
            PrayerImpactFeedback.triggerCue(entity.position(), 9.0F, 1500L, 320L);
            if (SHAKEN.size() > 64) SHAKEN.clear();
        }
        if (state.kind == AbyssalKingVfxEntity.KIND_SHOCKWAVE && SHAKEN.add(entity.getId())) {
            PrayerImpactFeedback.triggerCue(entity.position(), 5.5F, 750L, 160L);
            if (SHAKEN.size() > 64) SHAKEN.clear();
        }
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector,
                       net.minecraft.client.renderer.state.level.CameraRenderState camera) {
        collector.submitCustomGeometry(pose, RenderTypes.lightning(), (matrix, out) -> {
            Matrix4fc m = matrix.pose();
            switch (state.kind) {
                case AbyssalKingVfxEntity.KIND_RIFTS -> drawHallRifts(m, out, state.seed, state.age);
                case AbyssalKingVfxEntity.KIND_FLIGHT -> drawFlightAura(m, out, state.ownerOffset, state.age, state.duration);
                case AbyssalKingVfxEntity.KIND_SHOCKWAVE -> drawShockwave(m, out, state.age, state.duration);
                case AbyssalKingVfxEntity.KIND_CHARGE -> drawCharge(m, out, state.ownerOffset, state.age, state.duration, state.detail);
                case AbyssalKingVfxEntity.KIND_BURST -> drawBurst(m, out, state.age, state.duration, state.detail);
                case AbyssalKingVfxEntity.KIND_ASCENSION -> drawAscension(m, out, state);
                case AbyssalKingVfxEntity.KIND_STEP -> drawStep(m, out, state.age, state.duration);
                default -> { }
            }
        });
    }

    // ==========================================================================================
    // Space rifts
    // ==========================================================================================

    /** A plane on which rifts are drawn: origin, in-plane axes and the normal facing the hall. */
    private record Face(Vec3 origin, Vec3 u, Vec3 v, Vec3 normal, double uMin, double uMax, double vMin, double vMax,
                        int count) { }

    private static final Face[] FACES = {
            // West wall: u along +z, v up, normal +x.
            new Face(new Vec3(WEST_FACE, 0.0D, 0.0D), new Vec3(0, 0, 1), new Vec3(0, 1, 0), new Vec3(1, 0, 0),
                    NORTH_FACE + 2.0D, SOUTH_FACE - 2.0D, 2.5D, 24.0D, 11),
            // East wall: normal -x.
            new Face(new Vec3(EAST_FACE, 0.0D, 0.0D), new Vec3(0, 0, 1), new Vec3(0, 1, 0), new Vec3(-1, 0, 0),
                    NORTH_FACE + 2.0D, SOUTH_FACE - 2.0D, 2.5D, 24.0D, 11),
            // North wall (behind the throne): u along +x, normal +z.
            new Face(new Vec3(0.0D, 0.0D, NORTH_FACE), new Vec3(1, 0, 0), new Vec3(0, 1, 0), new Vec3(0, 0, 1),
                    WEST_FACE + 2.0D, EAST_FACE - 2.0D, 3.0D, 26.0D, 6),
            // South wall (sealed portal): normal -z.
            new Face(new Vec3(0.0D, 0.0D, SOUTH_FACE), new Vec3(1, 0, 0), new Vec3(0, 1, 0), new Vec3(0, 0, -1),
                    WEST_FACE + 2.0D, EAST_FACE - 2.0D, 2.0D, 26.0D, 7),
            // Floor: u along x, v along z, normal up.
            new Face(new Vec3(0.0D, FLOOR_TOP, 0.0D), new Vec3(1, 0, 0), new Vec3(0, 0, 1), new Vec3(0, 1, 0),
                    WEST_FACE + 1.5D, EAST_FACE - 1.5D, NORTH_FACE + 4.0D, SOUTH_FACE - 2.0D, 16),
    };

    private static void drawHallRifts(Matrix4fc m, VertexConsumer out, long seed, float age) {
        Random random = new Random(seed * 31L + 0x5EA1L);
        int index = 0;
        for (Face face : FACES) {
            for (int i = 0; i < face.count; i++) {
                double cu = face.uMin + random.nextDouble() * (face.uMax - face.uMin);
                double cv = face.vMin + random.nextDouble() * (face.vMax - face.vMin);
                double angle = random.nextDouble() * Math.PI;
                double length = 2.6D + random.nextDouble() * 4.8D;
                long riftSeed = random.nextLong();
                // Rifts tear open one after another while the hall is being sealed.
                double open = PrayerVfxPrimitives.smooth(index * 0.9D, index * 0.9D + 18.0D, age);
                index++;
                if (open <= 0.01D) continue;
                drawRift(m, out, face, cu, cv, angle, length, riftSeed, age, open);
            }
        }
    }

    private static Vec3 onFace(Face face, double u, double v, double lift) {
        return face.origin.add(face.u.scale(u)).add(face.v.scale(v)).add(face.normal.scale(lift));
    }

    /** One rift: a jagged tear of void light with branches and motes drifting out of it. */
    private static void drawRift(Matrix4fc m, VertexConsumer out, Face face, double cu, double cv,
                                 double angle, double length, long seed, float age, double open) {
        Random random = new Random(seed);
        double du = Math.cos(angle);
        double dv = Math.sin(angle);
        double half = length * 0.5D * open;
        int segments = 7 + random.nextInt(4);

        double[] pu = new double[segments + 1];
        double[] pv = new double[segments + 1];
        for (int i = 0; i <= segments; i++) {
            double t = -1.0D + 2.0D * i / segments;
            double wobble = (i == 0 || i == segments) ? 0.0D : (random.nextDouble() * 2.0D - 1.0D) * 0.55D;
            pu[i] = cu + du * half * t - dv * wobble;
            pv[i] = cv + dv * half * t + du * wobble;
        }

        float pulse = (float) (0.72D + 0.28D * Math.sin(age * 0.16D + seed % 17));
        float alpha = (float) open * pulse;
        // Width swells in the middle like a wound in space.
        for (int i = 0; i < segments; i++) {
            double mid = 1.0D - Math.abs((i + 0.5D) / segments * 2.0D - 1.0D);
            double width = (0.12D + 0.32D * mid) * open;
            Vec3 a = onFace(face, pu[i], pv[i], 0.035D);
            Vec3 b = onFace(face, pu[i + 1], pv[i + 1], 0.035D);
            band(m, out, face, a, b, width * 3.2D, 0.32F, 0.05F, 0.62F, 0.22F * alpha);   // outer haze
            band(m, out, face, a, b, width * 1.6D, 0.62F, 0.16F, 0.98F, 0.55F * alpha);   // violet edge
            band(m, out, face, a, b, width * 0.75D, 0.92F, 0.45F, 1.00F, 0.80F * alpha);  // magenta glow
            band(m, out, face, a, b, width * 0.22D, 1.00F, 0.94F, 1.00F, 0.95F * alpha);  // white core
        }

        // Branches.
        int branches = 2 + random.nextInt(3);
        for (int k = 0; k < branches; k++) {
            int from = 1 + random.nextInt(segments - 1);
            double bAngle = angle + (random.nextBoolean() ? 1 : -1) * (0.6D + random.nextDouble() * 0.7D);
            double bLength = (0.8D + random.nextDouble() * 1.6D) * open;
            double eu = pu[from] + Math.cos(bAngle) * bLength;
            double ev = pv[from] + Math.sin(bAngle) * bLength;
            double mu = (pu[from] + eu) * 0.5D + (random.nextDouble() - 0.5D) * 0.4D;
            double mv = (pv[from] + ev) * 0.5D + (random.nextDouble() - 0.5D) * 0.4D;
            Vec3 a = onFace(face, pu[from], pv[from], 0.033D);
            Vec3 b = onFace(face, mu, mv, 0.033D);
            Vec3 c = onFace(face, eu, ev, 0.033D);
            band(m, out, face, a, b, 0.20D * open, 0.62F, 0.16F, 0.98F, 0.45F * alpha);
            band(m, out, face, b, c, 0.10D * open, 0.62F, 0.16F, 0.98F, 0.35F * alpha);
            band(m, out, face, a, b, 0.05D * open, 1.00F, 0.90F, 1.00F, 0.80F * alpha);
        }

        // Void motes leaking out of the tear and fading as they drift into the hall.
        for (int k = 0; k < 5; k++) {
            double cycle = 40.0D + k * 7.0D;
            double t = ((age + (seed & 1023) + k * 13.0D) % cycle) / cycle;
            int along = (int) (random.nextDouble() * segments);
            double u = pu[along] + (random.nextDouble() - 0.5D) * 0.6D;
            double v = pv[along] + (random.nextDouble() - 0.5D) * 0.6D + t * 0.6D;
            Vec3 p = onFace(face, u, v, 0.1D + t * 1.6D);
            double size = 0.07D * (1.0D - t) * open;
            CrimsonColossusVfxPrimitives.drawEnergyOrb(m, out, p, size,
                    0.80F, 0.40F, 1.00F, (float) (0.85D * (1.0D - t)) * alpha);
        }

        // A star of light where the tear is widest.
        if (open > 0.6D) {
            Vec3 heart = onFace(face, cu, cv, 0.05D);
            PrayerVfxPrimitives.starburst(m, out, heart, face.normal, 0.55D * pulse, 0.55F * alpha, 0.85F, 0.55F, 1.0F);
        }
    }

    /** A flat strip from a to b lying on the face, drawn double-sided. */
    private static void band(Matrix4fc m, VertexConsumer out, Face face, Vec3 a, Vec3 b, double width,
                             float r, float g, float bl, float alpha) {
        if (alpha <= 0.005F) return;
        Vec3 dir = b.subtract(a);
        if (dir.lengthSqr() < 1.0E-6D) return;
        Vec3 side = dir.cross(face.normal);
        if (side.lengthSqr() < 1.0E-6D) return;
        side = side.normalize().scale(width * 0.5D);
        CrimsonColossusVfxPrimitives.addDoubleQuad(m, out, a.subtract(side), a.add(side), b.add(side), b.subtract(side),
                r, g, bl, alpha);
    }

    // ==========================================================================================
    // Flight aura
    // ==========================================================================================

    private static void drawFlightAura(Matrix4fc m, VertexConsumer out, Vec3 owner, float age, int duration) {
        float fade = PrayerVfxPrimitives.fade(age, Math.max(1, duration), 8, 12);
        if (fade <= 0.01F) return;
        Vec3 chest = owner.add(0.0D, 1.6D, 0.0D);

        // Rune sigil spinning under his feet and a second one tilted above his crown.
        PrayerVfxPrimitives.circleSigil(m, out, owner.add(0.0D, -0.3D, 0.0D), 2.4D, age * 0.06D,
                0.9F * fade, 0.66F, 0.20F, 1.0F);
        PrayerVfxPrimitives.runeHalo(m, out, owner.add(0.0D, -0.32D, 0.0D), 1.5D, -age * 0.09D,
                0.8F * fade, 0.95F, 0.55F, 1.0F);
        PrayerVfxPrimitives.ringPlane(m, out, owner.add(0.0D, 2.75D, 0.0D), PrayerVfxPrimitives.UP, 0.55D, 0.03D,
                age * 0.2D, 0.95F, 0.7F, 1.0F, 0.85F * fade);

        // Void wings: six tapered blades on each side, beating slowly.
        double beat = Math.sin(age * 0.22D) * 0.35D;
        for (int side = -1; side <= 1; side += 2) {
            for (int k = 0; k < 6; k++) {
                double spread = 0.25D + k * 0.22D + beat * (0.4D + k * 0.1D);
                double reach = 2.9D - k * 0.25D;
                Vec3 root = chest.add(side * 0.25D, 0.1D, 0.0D);
                Vec3 tip = root.add(side * Math.cos(spread) * reach, Math.sin(spread) * reach - 0.4D,
                        -0.45D - k * 0.05D);
                PrayerVfxGeometry.taperedTube(m, out, root, tip, 0.16D, 0.01D, 0.40F, 0.08F, 0.75F, 0.40F * fade);
                PrayerVfxGeometry.taperedTube(m, out, root, tip, 0.06D, 0.004D, 0.92F, 0.60F, 1.00F, 0.85F * fade);
            }
        }

        // Orbiting void orbs.
        for (int k = 0; k < 6; k++) {
            double ang = age * 0.18D + k * TAU / 6.0D;
            double h = 1.2D + 0.6D * Math.sin(age * 0.11D + k);
            Vec3 p = owner.add(Math.cos(ang) * 1.7D, h, Math.sin(ang) * 1.7D);
            CrimsonColossusVfxPrimitives.drawEnergyOrb(m, out, p, 0.18D, 0.70F, 0.25F, 1.0F, 0.85F * fade);
            CrimsonColossusVfxPrimitives.drawEnergyOrb(m, out, p, 0.08D, 1.0F, 0.95F, 1.0F, 0.95F * fade);
        }

        // Faint column of void light linking him to the ground.
        PrayerVfxGeometry.taperedTube(m, out, owner.add(0.0D, -0.3D, 0.0D), owner.add(0.0D, -9.0D, 0.0D),
                0.35D, 0.02D, 0.45F, 0.10F, 0.85F, 0.18F * fade);
    }

    // ==========================================================================================
    // Landing shockwave
    // ==========================================================================================

    private static void drawShockwave(Matrix4fc m, VertexConsumer out, float age, int duration) {
        float fade = PrayerVfxPrimitives.fade(age, Math.max(1, duration), 0, 14);
        if (fade <= 0.01F) return;
        Vec3 c = new Vec3(0.0D, 0.05D, 0.0D);

        double spread = 1.0D - Math.pow(1.0D - Math.min(1.0D, age / 20.0D), 3.0D);
        double front = 0.5D + 11.5D * spread;

        // Blinding core flash and the starburst.
        double flash = 1.0D - PrayerVfxPrimitives.smooth(0.0D, 7.0D, age);
        if (flash > 0.01D) {
            CrimsonColossusVfxPrimitives.drawEnergyOrb(m, out, c.add(0.0D, 1.0D, 0.0D), 1.0D + 3.0D * (1.0D - flash),
                    1.0F, 0.90F, 1.0F, (float) (0.9D * flash));
            PrayerVfxPrimitives.starburst(m, out, c.add(0.0D, 0.2D, 0.0D), PrayerVfxPrimitives.UP,
                    3.5D + 4.0D * (1.0D - flash), (float) flash, 0.9F, 0.6F, 1.0F);
        }

        // Crater stain and three rings: front, bright lip, trailing wake.
        CrimsonColossusVfxPrimitives.drawShockwaveRing(m, out, c, 0.1D, front * 0.96D, 0.01D, 48,
                0.30F, 0.05F, 0.55F, 0.35F * fade);
        CrimsonColossusVfxPrimitives.drawShockwaveRing(m, out, c, Math.max(0.05D, front - 1.1D), front, 0.05D, 64,
                0.62F, 0.16F, 1.0F, 0.9F * fade);
        CrimsonColossusVfxPrimitives.drawShockwaveRing(m, out, c, Math.max(0.02D, front - 0.2D), front + 0.05D, 0.08D, 64,
                1.0F, 0.85F, 1.0F, 0.95F * fade);
        double wake = front * 0.6D;
        CrimsonColossusVfxPrimitives.drawShockwaveRing(m, out, c, Math.max(0.02D, wake - 0.5D), wake, 0.04D, 48,
                0.80F, 0.30F, 1.0F, 0.5F * fade);
        // A wall of void light riding the front.
        CrimsonColossusVfxPrimitives.drawShockwaveWall(m, out, c, front, 2.2D * (1.0D - spread * 0.6D), 48,
                0.62F, 0.16F, 1.0F, 0.35F * fade);

        // Radial tears in the floor out to the front.
        for (int i = 0; i < 14; i++) {
            double ang = i * TAU / 14.0D + Math.sin(i * 5.3D) * 0.2D;
            double reach = Math.min(front, 9.0D) * (0.55D + 0.45D * ((i * 7) % 5) / 4.0D);
            Vec3 prev = c;
            int segs = 6;
            for (int s = 1; s <= segs; s++) {
                double t = s / (double) segs;
                double jitter = (CrimsonColossusVfxPrimitives.rnd(i * 31 + s) - 0.5D) * 0.6D;
                Vec3 next = c.add(Math.cos(ang) * reach * t - Math.sin(ang) * jitter, 0.03D,
                        Math.sin(ang) * reach * t + Math.cos(ang) * jitter);
                PrayerVfxGeometry.taperedTube(m, out, prev, next, 0.16D * (1.0D - t * 0.6D), 0.05D,
                        0.55F, 0.12F, 0.95F, 0.55F * fade);
                PrayerVfxGeometry.tube(m, out, prev, next, 0.04D, 1.0F, 0.9F, 1.0F, 0.9F * fade);
                prev = next;
            }
        }

        // Void pillars erupting where the front passes, then sinking.
        for (int i = 0; i < 12; i++) {
            double spot = 2.5D + 8.0D * CrimsonColossusVfxPrimitives.rnd(i * 17 + 3);
            double ang = i * TAU / 12.0D + 0.26D;
            double reachAt = 20.0D * (1.0D - Math.cbrt(Math.max(0.0D, 1.0D - (spot - 0.5D) / 11.5D)));
            double rise = PrayerVfxPrimitives.smooth(reachAt, reachAt + 3.0D, age)
                    * (1.0D - PrayerVfxPrimitives.smooth(reachAt + 10.0D, reachAt + 20.0D, age));
            if (rise < 0.02D) continue;
            Vec3 base = c.add(Math.cos(ang) * spot, 0.0D, Math.sin(ang) * spot);
            Vec3 top = base.add(0.0D, 6.5D * rise, 0.0D);
            CrimsonColossusVfxPrimitives.drawBeamSegment(m, out, base, top, 0.55D * rise, 0.05D,
                    0.45F, 0.10F, 0.90F, 0.35F * (float) rise * fade);
            CrimsonColossusVfxPrimitives.drawBeamSegment(m, out, base, top, 0.18D * rise, 0.02D,
                    1.0F, 0.85F, 1.0F, 0.85F * (float) rise * fade);
            PrayerVfxPrimitives.crystal(m, out, base.add(0.0D, 0.6D * rise, 0.0D),
                    new Vec3(Math.cos(ang) * 0.3D, 1.0D, Math.sin(ang) * 0.3D), 1.5D * rise, 0.3D * rise,
                    0.55F, 0.20F, 0.95F, 0.85F * (float) rise * fade);
        }

        // Lightning crackling along the front.
        if (front > 1.0D) {
            for (int i = 0; i < 16; i++) {
                double ang = i * TAU / 16.0D + age * 0.05D;
                Vec3 a = c.add(Math.cos(ang) * front, 0.2D, Math.sin(ang) * front);
                Vec3 b = c.add(Math.cos(ang + 0.25D) * front * 0.8D, 1.2D, Math.sin(ang + 0.25D) * front * 0.8D);
                Vec3 prev = a;
                for (int s = 1; s <= 4; s++) {
                    double t = s / 4.0D;
                    Vec3 next = a.lerp(b, t).add(
                            (CrimsonColossusVfxPrimitives.rnd(i * 13 + s + (int) age) - 0.5D) * 0.5D,
                            (CrimsonColossusVfxPrimitives.rnd(i * 29 + s + (int) age) - 0.5D) * 0.4D,
                            (CrimsonColossusVfxPrimitives.rnd(i * 37 + s + (int) age) - 0.5D) * 0.5D);
                    PrayerVfxGeometry.tube(m, out, prev, next, 0.03D, 0.95F, 0.80F, 1.0F, 0.85F * fade);
                    prev = next;
                }
            }
        }

        // Debris orbs thrown up behind the front.
        for (int k = 0; k < 18; k++) {
            double ang = k * TAU / 18.0D + k * 0.37D;
            double r = Math.max(0.2D, front - 0.8D - (k % 3) * 0.7D);
            double lift = Math.max(0.0D, Math.sin(Math.min(Math.PI, age * 0.18D + k * 0.2D))) * 2.2D;
            Vec3 p = c.add(Math.cos(ang) * r, 0.2D + lift, Math.sin(ang) * r);
            CrimsonColossusVfxPrimitives.drawEnergyOrb(m, out, p, 0.14D, 0.75F, 0.35F, 1.0F, 0.7F * fade);
        }
    }

    // ==========================================================================================
    // Awakening: charge, blast, ascension aura and the steps of his walk through the air
    // ==========================================================================================

    private static final float VR = 0.62F;
    private static final float VG = 0.16F;
    private static final float VB = 1.0F;

    private static long detailSampleAt = 0L;
    private static double fpsFactor = 1.0D;

    /**
     * Scales the effect counts to the machine: the player's particle setting, the current frame
     * rate (sampled twice a second, with hysteresis) and the distance to the camera. Full detail
     * on capable machines; weak ones keep the same shapes with fewer elements.
     */
    private static double detail(double distanceSq) {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        long now = net.minecraft.util.Util.getMillis();
        if (now - detailSampleAt > 500L) {
            detailSampleAt = now;
            int fps = mc.getFps();
            if (fps < 28) fpsFactor = Math.max(0.45D, fpsFactor - 0.15D);
            else if (fps > 50) fpsFactor = Math.min(1.0D, fpsFactor + 0.1D);
        }
        double setting = switch (mc.options.particles().get()) {
            case ALL -> 1.0D;
            case DECREASED -> 0.65D;
            default -> 0.4D;
        };
        double distance = distanceSq > 48.0D * 48.0D ? 0.6D : distanceSq > 28.0D * 28.0D ? 0.8D : 1.0D;
        return Math.max(0.3D, setting * fpsFactor * distance);
    }

    private static int count(int full, double detail) {
        return Math.max(1, (int) Math.round(full * detail));
    }

    /** Feet-to-floor distance under the owner (client blocks), up to 14 blocks. */
    private static double groundBelow(AbyssalKingVfxEntity entity, Vec3 feet) {
        var level = entity.level();
        net.minecraft.core.BlockPos.MutableBlockPos pos = new net.minecraft.core.BlockPos.MutableBlockPos();
        int x = (int) Math.floor(feet.x);
        int z = (int) Math.floor(feet.z);
        int top = (int) Math.floor(feet.y + 0.01D);
        for (int y = top; y >= top - 14; y--) {
            pos.set(x, y, z);
            var shape = level.getBlockState(pos).getCollisionShape(level, pos);
            if (!shape.isEmpty()) {
                double surface = y + shape.max(net.minecraft.core.Direction.Axis.Y);
                if (surface <= feet.y + 0.01D) return feet.y - surface;
            }
        }
        return -1.0D;
    }

    /** Void energy converging on the seated King: spiralling motes, a growing core, arcs, a final flash. */
    private static void drawCharge(Matrix4fc m, VertexConsumer out, Vec3 owner, float age, int duration, double detail) {
        float life = Math.max(1, duration);
        double t = Math.min(1.0D, age / life);
        float fade = PrayerVfxPrimitives.fade(age, (int) life, 4, 3);
        if (fade <= 0.01F) return;
        Vec3 core = owner.add(0.0D, 1.5D, 0.0D);
        double grow = PrayerVfxPrimitives.smooth(0.0D, 1.0D, t);

        // Converging spiral streams.
        int streams = count(28, detail);
        for (int k = 0; k < streams; k++) {
            double cycle = 22.0D + (k % 5) * 3.0D;
            double phase = ((age + k * 5.3D) % cycle) / cycle;
            double radius = (5.5D - 1.5D * grow) * (1.0D - phase);
            double ang = k * 2.39996D + phase * 4.5D + age * 0.05D;
            double h = (CrimsonColossusVfxPrimitives.rnd(k * 7) - 0.5D) * 4.0D * (1.0D - phase);
            Vec3 p = core.add(Math.cos(ang) * radius, h, Math.sin(ang) * radius);
            double ang2 = ang - 0.35D;
            double radius2 = radius + 0.6D;
            Vec3 tail = core.add(Math.cos(ang2) * radius2, h * 1.08D, Math.sin(ang2) * radius2);
            float a = (float) (fade * Math.sin(phase * Math.PI) * (0.5D + 0.5D * grow));
            PrayerVfxGeometry.taperedTube(m, out, p, tail, 0.07D, 0.0D, VR, VG, VB, 0.55F * a);
            CrimsonColossusVfxPrimitives.drawEnergyOrb(m, out, p, 0.07D, 0.95F, 0.75F, 1.0F, 0.9F * a);
        }

        // Swelling aura and core.
        double coreRadius = 0.3D + 0.9D * grow + 0.08D * Math.sin(age * 0.9D);
        CrimsonColossusVfxPrimitives.drawEnergyOrb(m, out, core, coreRadius * 2.4D, 0.35F, 0.06F, 0.7F, 0.22F * fade);
        CrimsonColossusVfxPrimitives.drawEnergyOrb(m, out, core, coreRadius, VR, VG, VB, 0.6F * fade);
        CrimsonColossusVfxPrimitives.drawEnergyOrb(m, out, core, coreRadius * 0.45D, 1.0F, 0.92F, 1.0F, 0.85F * fade);
        PrayerVfxGeometry.ellipsoid(m, out, owner.add(0.0D, 1.3D, 0.0D), new Vec3(1.2D + grow, 1.9D + grow, 1.2D + grow),
                count(8, detail) + 3, count(14, detail) + 4, 0.45F, 0.10F, 0.85F, 0.12F * fade * (float) grow, age * 0.04D);

        // Tilted orbit rings tightening around him.
        for (int i = 0; i < 3; i++) {
            Vec3 normal = new Vec3(Math.sin(i * 2.1D + age * 0.02D) * 0.6D, 1.0D, Math.cos(i * 2.1D) * 0.6D).normalize();
            PrayerVfxPrimitives.ringPlane(m, out, core, normal, 2.6D - 1.0D * grow + i * 0.25D, 0.035D,
                    age * (0.12D + i * 0.05D), 0.85F, 0.5F, 1.0F, 0.6F * fade * (float) grow);
        }

        // Arcs crawling over his body.
        int arcs = 1 + (int) (grow * 5.0D * detail);
        for (int i = 0; i < arcs; i++) {
            long seed = (long) Math.floor(age / 2.0D) * 31L + i * 977L;
            double a1 = CrimsonColossusVfxPrimitives.rnd((int) (seed & 0x7FFFFFFF)) * TAU;
            double a2 = a1 + 1.0D + CrimsonColossusVfxPrimitives.rnd((int) ((seed >> 3) & 0x7FFFFFFF)) * 2.0D;
            Vec3 from = owner.add(Math.cos(a1) * 0.8D, 0.4D + i * 0.35D, Math.sin(a1) * 0.8D);
            Vec3 to = owner.add(Math.cos(a2) * 1.6D, 1.0D + (i % 3) * 0.7D, Math.sin(a2) * 1.6D);
            arc(m, out, from, to, seed, 0.35D, 0.8F * fade);
        }

        // Final flash just before the blast.
        double flash = PrayerVfxPrimitives.smooth(0.82D, 1.0D, t);
        if (flash > 0.01D) {
            CrimsonColossusVfxPrimitives.drawEnergyOrb(m, out, core, 1.0D + 2.5D * flash, 1.0F, 0.9F, 1.0F, (float) (0.7D * flash));
            PrayerVfxPrimitives.starburst(m, out, core, PrayerVfxPrimitives.UP, 2.0D + 3.0D * flash, (float) flash,
                    0.95F, 0.7F, 1.0F);
        }
    }

    /** The awakening blast sweeping the hall: flash, rings, a shock wall, rays and an expanding dome. */
    private static void drawBurst(Matrix4fc m, VertexConsumer out, float age, int duration, double detail) {
        float fade = PrayerVfxPrimitives.fade(age, Math.max(1, duration), 0, 18);
        if (fade <= 0.01F) return;
        Vec3 c = Vec3.ZERO;
        double spread = 1.0D - Math.pow(1.0D - Math.min(1.0D, age / 30.0D), 3.0D);
        double front = 0.8D + 31.0D * spread;

        double flash = 1.0D - PrayerVfxPrimitives.smooth(0.0D, 9.0D, age);
        if (flash > 0.01D) {
            CrimsonColossusVfxPrimitives.drawEnergyOrb(m, out, c, 1.5D + 6.0D * (1.0D - flash), 1.0F, 0.92F, 1.0F,
                    (float) (0.95D * flash));
            CrimsonColossusVfxPrimitives.drawEnergyOrb(m, out, c, 4.0D + 10.0D * (1.0D - flash), VR, VG, VB,
                    (float) (0.35D * flash));
            PrayerVfxPrimitives.starburst(m, out, c, PrayerVfxPrimitives.UP, 6.0D + 8.0D * (1.0D - flash), (float) flash,
                    0.95F, 0.7F, 1.0F);
        }

        // Expanding wire dome of void.
        double dome = 1.0D + 26.0D * spread;
        PrayerVfxGeometry.wireSphere(m, out, c, dome, Math.max(8, count(18, detail)), age * 0.03D, 0.7F, 0.3F, 1.0F, 0.35F * fade * (float) (1.0D - spread * 0.7D), 0.06D);

        // Three rings racing over the floor (the blast is centered on his chest, about 1.6 above it).
        Vec3 floor = c.add(0.0D, -1.5D, 0.0D);
        int sides = Math.max(24, count(72, detail));
        for (int i = 0; i < 3; i++) {
            double ringFront = front * (1.0D - i * 0.22D);
            float a = fade * (1.0F - i * 0.25F);
            CrimsonColossusVfxPrimitives.drawShockwaveRing(m, out, floor, Math.max(0.05D, ringFront - 1.6D), ringFront,
                    0.06D + i * 0.02D, sides, VR, VG, VB, 0.85F * a);
            CrimsonColossusVfxPrimitives.drawShockwaveRing(m, out, floor, Math.max(0.02D, ringFront - 0.3D),
                    ringFront + 0.05D, 0.09D + i * 0.02D, sides, 1.0F, 0.85F, 1.0F, 0.9F * a);
        }
        CrimsonColossusVfxPrimitives.drawShockwaveWall(m, out, floor, front, 5.0D * (1.0D - spread * 0.5D), sides,
                VR, VG, VB, 0.4F * fade);
        // A horizontal ring at chest height: the "distortion" crossing the hall.
        PrayerVfxPrimitives.ringPlane(m, out, c, PrayerVfxPrimitives.UP, front * 0.9D, 0.25D, age * 0.02D,
                0.85F, 0.55F, 1.0F, 0.45F * fade);

        // Rays of void light.
        int rays = count(20, detail);
        for (int i = 0; i < rays; i++) {
            double ang = i * TAU / rays + CrimsonColossusVfxPrimitives.rnd(i * 13) * 0.2D;
            double tilt = (CrimsonColossusVfxPrimitives.rnd(i * 29) - 0.3D) * 0.9D;
            Vec3 dir = new Vec3(Math.cos(ang), tilt, Math.sin(ang)).normalize();
            double len = front * (0.5D + 0.4D * CrimsonColossusVfxPrimitives.rnd(i * 41));
            Vec3 tip = c.add(dir.scale(len));
            Vec3 root = c.add(dir.scale(len * 0.35D));
            PrayerVfxGeometry.taperedTube(m, out, root, tip, 0.35D, 0.0D, 0.45F, 0.10F, 0.9F, 0.35F * fade);
            PrayerVfxGeometry.taperedTube(m, out, root, tip, 0.1D, 0.0D, 1.0F, 0.9F, 1.0F, 0.7F * fade);
        }

        // Shards thrown out with the wave.
        int shards = count(26, detail);
        for (int k = 0; k < shards; k++) {
            double ang = k * TAU / shards + k * 0.41D;
            double r = Math.max(0.5D, front - 1.0D - (k % 4) * 1.2D);
            double lift = Math.sin(Math.min(Math.PI, age * 0.12D + k * 0.15D)) * 3.0D;
            Vec3 p = floor.add(Math.cos(ang) * r, 0.5D + lift, Math.sin(ang) * r);
            PrayerVfxPrimitives.crystal(m, out, p, new Vec3(Math.cos(ang), 0.6D, Math.sin(ang)), 0.7D, 0.18D,
                    0.6F, 0.25F, 1.0F, 0.8F * fade);
        }

        // Lightning along the front.
        int bolts = count(18, detail);
        for (int i = 0; i < bolts; i++) {
            double ang = i * TAU / bolts + age * 0.03D;
            Vec3 a = floor.add(Math.cos(ang) * front, 0.3D, Math.sin(ang) * front);
            Vec3 b = floor.add(Math.cos(ang + 0.2D) * front * 0.85D, 3.0D, Math.sin(ang + 0.2D) * front * 0.85D);
            arc(m, out, a, b, (long) Math.floor(age) * 17L + i, 0.5D, 0.75F * fade);
        }
    }

    /**
     * The levitation aura. Intensity (param 0..100) grows while he rises and while the hall is
     * rebuilt; {@link AbyssalKingVfxEntity#PARAM_WALKING} adds ripples and trails for his walk.
     */
    private static void drawAscension(Matrix4fc m, VertexConsumer out, State state) {
        float age = state.age;
        double detail = state.detail;
        double intensity = Math.max(0.15D, Math.min(1.0D, (state.param % AbyssalKingVfxEntity.PARAM_WALKING) / 100.0D));
        float fadeIn = (float) PrayerVfxPrimitives.smooth(0.0D, 12.0D, age);
        float k = fadeIn * (float) intensity;
        if (k <= 0.01F) return;
        Vec3 feet = state.ownerOffset;
        Vec3 chest = feet.add(0.0D, 1.6D, 0.0D);
        double pulse = 0.5D + 0.5D * Math.sin(age * 0.25D);

        // Energy rising from the floor to him.
        if (state.ground > 0.4D) {
            Vec3 ground = feet.add(0.0D, -state.ground + 0.04D, 0.0D);
            int streams = count(9, detail);
            for (int i = 0; i < streams; i++) {
                double cycle = 26.0D;
                double phase = ((age + i * 2.9D) % cycle) / cycle;
                double ang = i * TAU / streams + age * 0.02D;
                double radius = (2.6D + intensity) * (1.0D - phase * 0.75D);
                double h = state.ground * phase;
                Vec3 p = ground.add(Math.cos(ang) * radius, h, Math.sin(ang) * radius);
                Vec3 tail = ground.add(Math.cos(ang - 0.15D) * (radius + 0.25D), Math.max(0.0D, h - 0.9D),
                        Math.sin(ang - 0.15D) * (radius + 0.25D));
                float a = (float) Math.sin(phase * Math.PI) * k;
                PrayerVfxGeometry.taperedTube(m, out, p, tail, 0.08D, 0.0D, VR, VG, VB, 0.6F * a);
                CrimsonColossusVfxPrimitives.drawEnergyOrb(m, out, p, 0.06D, 1.0F, 0.85F, 1.0F, 0.85F * a);
            }
            PrayerVfxGeometry.taperedTube(m, out, ground, feet, 0.9D * intensity, 0.2D, 0.40F, 0.08F, 0.8F, 0.12F * k);
        }

        // Aura: flame-like petals of void licking upward around him.
        int petals = Math.max(5, count(12, detail));
        for (int i = 0; i < petals; i++) {
            double ang = i * TAU / petals + Math.sin(age * 0.05D + i) * 0.2D;
            double flick = 0.7D + 0.3D * Math.sin(age * 0.33D + i * 1.7D);
            double radius = 0.75D + 0.2D * Math.sin(age * 0.1D + i);
            Vec3 base = feet.add(Math.cos(ang) * radius, 0.1D, Math.sin(ang) * radius);
            Vec3 tip = base.add(Math.cos(ang) * 0.2D, (1.8D + 1.4D * intensity) * flick, Math.sin(ang) * 0.2D);
            PrayerVfxGeometry.taperedTube(m, out, base, tip, 0.28D, 0.0D, 0.40F, 0.07F, 0.85F, 0.30F * k);
            PrayerVfxGeometry.taperedTube(m, out, base, base.lerp(tip, 0.7D), 0.1D, 0.0D, 0.9F, 0.6F, 1.0F, 0.55F * k);
        }
        PrayerVfxGeometry.ellipsoid(m, out, feet.add(0.0D, 1.35D, 0.0D),
                new Vec3(1.15D + 0.15D * pulse, 1.85D + 0.15D * pulse, 1.15D + 0.15D * pulse),
                count(8, detail) + 3, count(14, detail) + 4, 0.45F, 0.10F, 0.85F, 0.14F * k, age * 0.05D);

        // Three tilted orbits of motes with trails.
        for (int ring = 0; ring < 3; ring++) {
            double tiltA = ring * 2.094D + 0.4D;
            Vec3 normal = new Vec3(Math.sin(tiltA) * 0.55D, 1.0D, Math.cos(tiltA) * 0.55D).normalize();
            Vec3 u = PrayerVfxPrimitives.safeNormalize(normal.cross(new Vec3(1.0D, 0.0D, 0.0D)), new Vec3(0, 0, 1));
            Vec3 v = normal.cross(u);
            double radius = 1.6D + ring * 0.45D;
            double speed = 0.09D + ring * 0.03D;
            int motes = Math.max(2, count(5, detail));
            for (int j = 0; j < motes; j++) {
                double a = age * speed + j * TAU / motes;
                Vec3 p = chest.add(u.scale(Math.cos(a) * radius)).add(v.scale(Math.sin(a) * radius));
                Vec3 prev = chest.add(u.scale(Math.cos(a - 0.45D) * radius)).add(v.scale(Math.sin(a - 0.45D) * radius));
                PrayerVfxGeometry.taperedTube(m, out, p, prev, 0.06D, 0.0D, 0.8F, 0.4F, 1.0F, 0.6F * k);
                CrimsonColossusVfxPrimitives.drawEnergyOrb(m, out, p, 0.1D, 1.0F, 0.9F, 1.0F, 0.9F * k);
            }
            PrayerVfxPrimitives.ringPlane(m, out, chest, normal, radius, 0.012D, age * speed, 0.7F, 0.35F, 1.0F, 0.3F * k);
        }

        // Levitating fragments drifting around him.
        int fragments = count(8, detail);
        for (int i = 0; i < fragments; i++) {
            double ang = i * TAU / fragments + age * 0.03D;
            double r = 2.6D + 0.5D * Math.sin(i * 1.3D);
            double h = 0.3D + (i % 4) * 0.7D + 0.25D * Math.sin(age * 0.07D + i);
            Vec3 p = feet.add(Math.cos(ang) * r, h, Math.sin(ang) * r);
            Vec3 axis = new Vec3(Math.sin(age * 0.05D + i), 1.0D, Math.cos(age * 0.04D + i));
            PrayerVfxPrimitives.crystal(m, out, p, axis, 0.45D, 0.14D, 0.55F, 0.22F, 0.95F, 0.75F * k);
        }

        // Pulses and distortion rings expanding from him.
        for (int i = 0; i < 2; i++) {
            double cycle = 34.0D;
            double phase = ((age + i * 17.0D) % cycle) / cycle;
            double r = 0.8D + 5.5D * phase;
            float a = (float) (1.0D - phase) * k;
            PrayerVfxPrimitives.ringPlane(m, out, chest.add(0.0D, -0.6D, 0.0D), PrayerVfxPrimitives.UP, r, 0.08D,
                    age * 0.05D, 0.8F, 0.45F, 1.0F, 0.55F * a);
            if (detail > 0.55D) {
                PrayerVfxGeometry.wireSphere(m, out, chest, 0.6D + 2.5D * phase, 12, age * 0.04D, 0.7F, 0.3F, 1.0F,
                        0.18F * a, 0.025D);
            }
        }

        // Purple arcs between the aura and the orbits.
        int arcs = 1 + (int) (intensity * 4.0D * detail);
        for (int i = 0; i < arcs; i++) {
            long seed = (long) Math.floor(age / 3.0D) * 53L + i * 211L;
            double a1 = CrimsonColossusVfxPrimitives.rnd((int) (seed & 0x7FFFFFFF)) * TAU;
            Vec3 from = chest.add(Math.cos(a1) * 0.5D, (i % 3) * 0.5D - 0.6D, Math.sin(a1) * 0.5D);
            Vec3 to = chest.add(Math.cos(a1 + 0.9D) * 2.2D, (i % 2) * 1.0D - 0.3D, Math.sin(a1 + 0.9D) * 2.2D);
            arc(m, out, from, to, seed, 0.3D, 0.75F * k);
        }

        // Crown halo.
        PrayerVfxPrimitives.ringPlane(m, out, feet.add(0.0D, 3.0D, 0.0D), PrayerVfxPrimitives.UP, 0.6D, 0.03D,
                age * 0.2D, 0.95F, 0.7F, 1.0F, 0.85F * k);
    }

    /** A rune ripple left where his foot touched the air. */
    private static void drawStep(Matrix4fc m, VertexConsumer out, float age, int duration) {
        float fade = PrayerVfxPrimitives.fade(age, Math.max(1, duration), 1, 12);
        if (fade <= 0.01F) return;
        double t = Math.min(1.0D, age / Math.max(1.0D, duration));
        Vec3 c = new Vec3(0.0D, -0.12D, 0.0D);
        PrayerVfxPrimitives.circleSigil(m, out, c, 0.9D + 0.6D * t, age * 0.1D, 0.9F * fade, VR, VG, VB);
        PrayerVfxPrimitives.runeHalo(m, out, c.add(0.0D, -0.01D, 0.0D), 0.7D + 0.4D * t, -age * 0.12D, 0.8F * fade,
                0.95F, 0.6F, 1.0F);
        double r = 0.4D + 3.2D * t;
        CrimsonColossusVfxPrimitives.drawShockwaveRing(m, out, c, Math.max(0.02D, r - 0.25D), r, 0.0D, 40,
                0.85F, 0.5F, 1.0F, 0.7F * fade);
        PrayerVfxPrimitives.starburst(m, out, c, PrayerVfxPrimitives.UP, 0.8D * (1.0D - t), fade, 0.95F, 0.7F, 1.0F);
    }

    /** A jagged violet arc with a white core. */
    private static void arc(Matrix4fc m, VertexConsumer out, Vec3 from, Vec3 to, long seed, double amplitude, float alpha) {
        if (alpha <= 0.01F) return;
        java.util.List<Vec3> points = PrayerVfxPrimitives.jagged(from, to, 7, seed, amplitude);
        for (int i = 0; i + 1 < points.size(); i++) {
            Vec3 a = points.get(i);
            Vec3 b = points.get(i + 1);
            PrayerVfxGeometry.tube(m, out, a, b, 0.07D, 0.55F, 0.15F, 0.95F, 0.4F * alpha);
            PrayerVfxGeometry.tube(m, out, a, b, 0.022D, 1.0F, 0.9F, 1.0F, 0.95F * alpha);
        }
    }

    public static final class State extends EntityRenderState {
        int kind;
        float age;
        int duration;
        long seed;
        Vec3 ownerOffset = Vec3.ZERO;
        int param;
        /** Distance from the owner's feet down to the floor; -1 when none within reach. */
        double ground = -1.0D;
        /** Level of detail 0.3..1: particle setting, frame rate and distance. */
        double detail = 1.0D;
    }
}
