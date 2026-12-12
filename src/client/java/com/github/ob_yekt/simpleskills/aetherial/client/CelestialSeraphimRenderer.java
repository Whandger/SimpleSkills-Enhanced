package com.github.ob_yekt.simpleskills.aetherial.client;

import com.github.ob_yekt.simpleskills.aetherial.entity.CelestialSeraphimEntity;
import com.github.ob_yekt.simpleskills.prayer.PrayerVfxGeometry;
import com.github.ob_yekt.simpleskills.prayer.PrayerVfxPrimitives;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;

/**
 * Colossal 32-block procedural 3D renderer for the Celestial Seraphim (Ophanim) boss:
 * - 3x3x3 pulsing white-gold Radiant Core (cracks & fissures in death Stage 1, beams in Stage 3)
 * - 3 interlocking Quartz & Gold Ezekiel Rings (15b, 12b, 9b diameter) with #8FD3E8 eyes & real-time player-tracking pupils
 * - 6 Seraphic feathered wings (30-32b total wingspan) with cocoon/burst/droop animations
 * - 9b Solar Halo crown floating 2b above the outer ring (shatters into blocks in death Stage 2)
 * - Astrolabe ground concentric circles & sacred triangles + spiraling Pillars of Creation + Solar Climax & Shockwave Ring
 */
public final class CelestialSeraphimRenderer
        extends EntityRenderer<CelestialSeraphimEntity, CelestialSeraphimRenderer.State> {

    private static final float[] QUARTZ = {0.95F, 0.94F, 0.90F};
    private static final float[] GOLD = {0.95F, 0.78F, 0.25F};
    private static final float[] GOLD_HI = {1.00F, 0.92F, 0.55F};
    private static final float[] WHITE = {0.98F, 0.98F, 0.96F};
    private static final float[] FEATHER_SH = {0.82F, 0.85F, 0.90F};
    private static final float[] EYE_CYAN = {0.56F, 0.83F, 0.91F}; // #8FD3E8
    private static final float[] EYE_DARK = {0.10F, 0.12F, 0.16F};

    public CelestialSeraphimRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0F;
    }

    @Override
    public boolean shouldRender(CelestialSeraphimEntity entity, Frustum frustum, double x, double y, double z,
                                float partialTick) {
        return true; // Monumental 32-block boss + Astrolabe arena VFX must never frustum-cull
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(CelestialSeraphimEntity entity, State state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.bossState = entity.bossState();
        state.stateTick = entity.stateTick();
        state.phase = entity.phase();
        state.activeEyes = entity.activeEyesMask();
        state.coreExposed = entity.isCoreExposed();
        state.age = entity.tickCount + partialTick;
        state.partialTick = partialTick;
        state.attackParam = entity.attackParam();
        state.worldPos = entity.getPosition(partialTick);
        state.arenaCenter = entity.arenaCenter();
        state.starCenter = entity.starCenter();
        state.floorLocalY = state.arenaCenter.y - state.worldPos.y;
        var player = Minecraft.getInstance().player;
        state.playerOffset = player != null
                ? player.getEyePosition(partialTick).subtract(state.worldPos)
                : new Vec3(0.0, 0.0, 20.0);
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        // 1. Solid architectural pass (Quartz & Gold rings, 6 Seraphic wings, Solar Halo, Core lattice, Eyes & Pupils)
        collector.submitCustomGeometry(pose, RenderTypes.debugQuads(), (matrix, out) ->
                drawSolidArchitecture(matrix.pose(), out, state));

        // 2. Luminous additive VFX pass (Radiant Core aura, glowing eyes, Astrolabe telegraphs/pillars/shockwave, death rays)
        collector.submitCustomGeometry(pose, RenderTypes.lightning(), (matrix, out) ->
                drawLuminousVfx(matrix.pose(), out, state));
    }

    // =========================================================================
    // SOLID 3D ARCHITECTURE PASS
    // =========================================================================
    private static void drawSolidArchitecture(Matrix4fc m, VertexConsumer out, State s) {
        boolean dying = s.bossState == CelestialSeraphimEntity.STATE_DYING;
        float dt = dying ? s.stateTick + s.partialTick : 0.0F;
        float dissolveAlpha = dying && dt > 100.0F ? Mth.clamp(1.0F - (dt - 100.0F) / 14.0F, 0.0F, 1.0F) : 1.0F;
        if (dissolveAlpha <= 0.02F) return;

        Vec3 coreCenter = new Vec3(0.0D, CelestialSeraphimEntity.CORE_LOCAL_Y, 0.0D);
        // Stage 1 violent core vibration
        Vec3 jitter = (dying && dt >= 10.0F && dt <= 34.0F)
                ? new Vec3(Math.sin(dt * 4.7) * 0.22, Math.cos(dt * 5.3) * 0.22, Math.sin(dt * 6.1) * 0.22)
                : Vec3.ZERO;

        // 1. 3x3x3 Radiant Core carved golden frame
        float coreSpin = dying && dt > 70.0F ? (dt - 70.0F) * (dt - 70.0F) * 0.015F : s.age * 0.055F;
        Matrix3f coreRot = new Matrix3f().rotationYXZ(coreSpin, coreSpin * 0.7F, 0.0F);
        drawBox(m, out, coreCenter.add(jitter), coreRot, 2.95, 2.95, 2.95,
                s.coreExposed ? GOLD_HI : GOLD, dissolveAlpha);
        drawBox(m, out, coreCenter.add(jitter), coreRot, 2.25, 2.25, 2.25, WHITE, dissolveAlpha);

        // 2. Three Interlocking Octagonal Ezekiel Rings (15b, 12b, 9b diameters)
        float[] oE = new float[3], mE = new float[3], iE = new float[3];
        CelestialSeraphimEntity.computeRingEulerAngles(s.bossState, s.stateTick, s.phase, s.age, oE, mE, iE);

        double drift = dying && dt > 30.0F ? Mth.clamp((dt - 30.0F) / 40.0F, 0.0F, 1.0F) : 0.0D;
        drawEzekielRing(m, out, s, coreCenter.add(drift * 4.2, -drift * 2.5, 0), oE,
                CelestialSeraphimEntity.OUTER_RING_R, 1.50, 16, 0, 3, dissolveAlpha);
        drawEzekielRing(m, out, s, coreCenter.add(-drift * 3.8, -drift * 3.5, drift * 2.5), mE,
                CelestialSeraphimEntity.MIDDLE_RING_R, 1.35, 16, 3, 3, dissolveAlpha);
        drawEzekielRing(m, out, s, coreCenter.add(0, -drift * 4.5, -drift * 3.6), iE,
                CelestialSeraphimEntity.INNER_RING_R, 1.20, 12, 6, 2, dissolveAlpha);

        // 3. Six Monumental Seraphic Wings (30-32 blocks total wingspan!)
        drawSixSeraphicWings(m, out, s, coreCenter, dissolveAlpha);

        // 4. Solar Halo Crown (9b diameter floating 2b above the outer ring -> y = 21.5)
        drawSolarHalo(m, out, s, coreCenter.add(0.0D, CelestialSeraphimEntity.OUTER_RING_R + 2.2D, 0.0D),
                dissolveAlpha, drift);
    }

    private static void drawEzekielRing(Matrix4fc m, VertexConsumer out, State s, Vec3 center,
                                        float[] euler, double radius, double thickness, int segs,
                                        int eyeStartIdx, int eyeSlots, float alpha) {
        Matrix3f rot = new Matrix3f().rotationYXZ(euler[1], euler[0], euler[2]);
        double chord = (2.0D * Math.PI * radius / segs) * 1.04D;

        for (int i = 0; i < segs; i++) {
            double ang = i * (Math.PI * 2.0D / segs);
            Vector3f p = new Vector3f((float) (Math.cos(ang) * radius), 0.0F, (float) (Math.sin(ang) * radius));
            rot.transform(p);
            Vec3 segPos = center.add(p.x, p.y, p.z);
            Matrix3f segRot = new Matrix3f(rot).rotateY((float) (-ang));

            // Carved Celestial Quartz ring body
            drawBox(m, out, segPos, segRot, thickness * 0.85, thickness * 0.82, chord, QUARTZ, alpha);
            // Upper & Lower Polished Gold rims
            Vector3f upOff = new Vector3f(0.0F, (float) (thickness * 0.48), 0.0F);
            rot.transform(upOff);
            drawBox(m, out, segPos.add(upOff.x, upOff.y, upOff.z), segRot,
                    thickness * 0.98, thickness * 0.24, chord * 1.02, GOLD, alpha);
            drawBox(m, out, segPos.subtract(upOff.x, upOff.y, upOff.z), segRot,
                    thickness * 0.98, thickness * 0.24, chord * 1.02, GOLD, alpha);

            // Eyes embedded on outer ring faces (#8FD3E8 sclera + real-time player-tracking pupil!)
            if ((i % 2) == 0) {
                int eyeBitIndex = eyeStartIdx + ((i / 2) % eyeSlots);
                boolean lit = (s.activeEyes & (1 << eyeBitIndex)) != 0;
                boolean astrolabe = s.bossState == CelestialSeraphimEntity.STATE_ASTROLABE_CHARGE
                        || s.bossState == CelestialSeraphimEntity.STATE_ASTROLABE_FIRE;
                boolean dyingWhite = s.bossState == CelestialSeraphimEntity.STATE_DYING
                        && s.stateTick >= 10 && s.stateTick <= 28 && lit;

                float[] scleraCol = !lit ? EYE_DARK
                        : (dyingWhite ? WHITE : (astrolabe ? GOLD_HI : EYE_CYAN));

                Vector3f outNorm = new Vector3f((float) Math.cos(ang), 0.0F, (float) Math.sin(ang));
                rot.transform(outNorm);
                Vec3 eyeFace = segPos.add(outNorm.x * (thickness * 0.50), outNorm.y * (thickness * 0.50),
                        outNorm.z * (thickness * 0.50));
                // 1.2x1.2 golden eyelid bezel & sclera
                drawBox(m, out, eyeFace, segRot, 0.24, 1.15, 1.15, scleraCol, alpha);

                // Real-time player-tracking slit pupil!
                if (lit && !dyingWhite) {
                    Vec3 toPlayer = s.playerOffset.subtract(eyeFace);
                    double len = toPlayer.length();
                    Vector3f tangent = new Vector3f((float) -Math.sin(ang), 0.0F, (float) Math.cos(ang));
                    Vector3f ringUp = new Vector3f(0.0F, 1.0F, 0.0F);
                    rot.transform(tangent);
                    rot.transform(ringUp);
                    double lookU = len > 0.1 ? Mth.clamp(toPlayer.dot(new Vec3(tangent.x, tangent.y, tangent.z)) / len, -1.0, 1.0) * 0.26 : 0.0;
                    double lookV = len > 0.1 ? Mth.clamp(toPlayer.dot(new Vec3(ringUp.x, ringUp.y, ringUp.z)) / len, -1.0, 1.0) * 0.22 : 0.0;
                    Vec3 pupilPos = eyeFace
                            .add(outNorm.x * 0.15, outNorm.y * 0.15, outNorm.z * 0.15)
                            .add(tangent.x * lookU, tangent.y * lookU, tangent.z * lookU)
                            .add(ringUp.x * lookV, ringUp.y * lookV, ringUp.z * lookV);
                    drawBox(m, out, pupilPos, segRot, 0.12, 0.62, 0.24, EYE_DARK, alpha);
                }
            }
        }
    }

    private static void drawSixSeraphicWings(Matrix4fc m, VertexConsumer out, State s, Vec3 center, float alpha) {
        boolean dying = s.bossState == CelestialSeraphimEntity.STATE_DYING;
        float dt = dying ? s.stateTick + s.partialTick : 0.0F;
        float droop = dying && dt > 30.0F ? Mth.clamp((dt - 30.0F) / 30.0F, 0.0F, 1.0F) : 0.0F;

        // Cocoon -> Burst Open animation during Astrolabe Charge!
        float cocoon = 0.0F;
        if (s.bossState == CelestialSeraphimEntity.STATE_ASTROLABE_CHARGE) {
            float ct = s.stateTick + s.partialTick;
            cocoon = ct < 35.0F ? Mth.sin((ct / 35.0F) * Mth.HALF_PI) : Math.max(0.0F, 1.0F - (ct - 35.0F) / 7.0F);
        }

        float flapSpeed = s.phase >= 2 ? 0.22F : 0.13F;
        // 3 pairs: upper raised (+0.52 rad), central open (0.0 rad), lower angled (-0.55 rad)
        double[] baseElevations = {0.52D, 0.02D, -0.52D};
        double[] lengths = {13.5D, 14.5D, 12.2D};

        for (int pair = 0; pair < 3; pair++) {
            float beat = dying ? 0.0F : Mth.sin(s.age * flapSpeed - pair * 0.55F) * 0.24F;
            double elev = baseElevations[pair] + beat - droop * 0.95D;
            double sweepForward = cocoon * 1.25D - (1.0D - cocoon) * 0.18D;

            for (int side : new int[]{-1, 1}) {
                // Anchor near the edge of the rings (~3.4 blocks out) and extend 13-14 blocks -> 30-32b total wingspan!
                Vec3 rootPos = center.add(side * 3.2D, (1 - pair) * 2.2D, -1.6D);
                Matrix3f wingRot = new Matrix3f()
                        .rotateY((float) (side * sweepForward))
                        .rotateZ((float) (side * elev));

                double totalLen = lengths[pair];
                int feathers = 8;
                // Golden leading bone ridge
                drawBox(m, out, transformLocal(rootPos, wingRot, side * totalLen * 0.5D, 0.65D, 0.0D),
                        wingRot, totalLen, 0.55D, 0.55D, GOLD_HI, alpha);

                // Layered white flight feathers with gleaming golden tips
                for (int f = 0; f < feathers; f++) {
                    double frac = (f + 0.5D) / feathers;
                    double fx = side * (frac * totalLen);
                    double fLen = (2.6D + Math.sin(frac * Math.PI) * 3.2D) * (1.0D - frac * 0.18D);
                    double fy = -fLen * 0.45D + 0.35D;
                    float[] fCol = (f & 1) == 0 ? WHITE : FEATHER_SH;
                    drawBox(m, out, transformLocal(rootPos, wingRot, fx, fy, 0.0D),
                            wingRot, (totalLen / feathers) * 0.88D, fLen, 0.34D, fCol, alpha);
                    // Golden feather tip
                    drawBox(m, out, transformLocal(rootPos, wingRot, fx, fy - fLen * 0.52D, 0.0D),
                            wingRot, (totalLen / feathers) * 0.78D, 0.75D, 0.36D, GOLD, alpha);
                }
            }
        }
    }

    private static void drawSolarHalo(Matrix4fc m, VertexConsumer out, State s, Vec3 center,
                                      float alpha, double drift) {
        double radius = 4.5D; // 9 blocks diameter
        boolean charged = s.bossState == CelestialSeraphimEntity.STATE_ASTROLABE_CHARGE
                || s.bossState == CelestialSeraphimEntity.STATE_ASTROLABE_FIRE
                || s.bossState == CelestialSeraphimEntity.STATE_EYE_BEAMS;
        float spin = -s.age * (charged ? 0.12F : 0.04F); // Counter-rotates relative to the Core!
        int spokes = 12;

        for (int i = 0; i < spokes; i++) {
            double ang = spin + i * (Math.PI * 2.0D / spokes);
            double r = radius + drift * (3.5D + (i % 3) * 2.0D);
            double yOff = drift * (2.5D - (i % 4) * 1.4D);
            Vec3 seg = center.add(Math.cos(ang) * r, yOff, Math.sin(ang) * r);
            Matrix3f rot = new Matrix3f().rotateY((float) -ang).rotateX((float) (drift * (i + 1)));

            // Ring block + outward sunbeam spike
            drawBox(m, out, seg, rot, 0.75, 0.55, 2.35, GOLD, alpha);
            Vec3 spike = center.add(Math.cos(ang) * (r + 1.35D), yOff, Math.sin(ang) * (r + 1.35D));
            drawBox(m, out, spike, rot, (i % 2 == 0) ? 2.1 : 1.2, 0.36, 0.38, GOLD_HI, alpha);
        }
    }

    // =========================================================================
    // LUMINOUS ADDITIVE VFX PASS (Core Aura, Astrolabe Pillars & Ground Sigil, Death Rays)
    // =========================================================================
    private static void drawLuminousVfx(Matrix4fc m, VertexConsumer out, State s) {
        Vec3 coreCenter = new Vec3(0.0D, CelestialSeraphimEntity.CORE_LOCAL_Y, 0.0D);
        boolean dying = s.bossState == CelestialSeraphimEntity.STATE_DYING;
        float dt = dying ? s.stateTick + s.partialTick : 0.0F;

        // Pulsing radiant Core halo
        if (!dying || dt < 106.0F) {
            float coreIntensity = s.coreExposed ? 1.0F : 0.65F;
            double r = (s.coreExposed ? 3.2D : 2.3D) + Math.sin(s.age * 0.25) * 0.35;
            PrayerVfxPrimitives.starburst(m, out, coreCenter, PrayerVfxPrimitives.UP, r * 1.4,
                    0.85F * coreIntensity, 1.0F, 0.96F, 0.72F);
            PrayerVfxPrimitives.ringPlane(m, out, coreCenter, PrayerVfxPrimitives.UP, r,
                    0.08, s.age * 0.09, 1.0F, 0.88F, 0.42F, 0.72F * coreIntensity);
        }

        // Astrolabe Ground Geometry Telegraph (Concentric Circles & Sacred Triangles) + Pillars of Creation!
        if (s.bossState == CelestialSeraphimEntity.STATE_ASTROLABE_CHARGE
                || s.bossState == CelestialSeraphimEntity.STATE_ASTROLABE_FIRE) {
            drawAstrolabeVfx(m, out, s, coreCenter);
        } else if (s.bossState == CelestialSeraphimEntity.STATE_SPIN_EYE_LASERS) {
            drawSpinEyeLasersVfx(m, out, s, coreCenter);
        } else if (s.bossState == CelestialSeraphimEntity.STATE_SWEEPING_PILLARS) {
            drawSweepingPillarsVfx(m, out, s);
        } else if (s.bossState == CelestialSeraphimEntity.STATE_PRISMATIC_STARFALL) {
            drawPrismaticStarfallVfx(m, out, s, coreCenter);
        }

        // Death Cinematic Stage 3 (3.5s-5.0s / ticks 70..100): Ender-Dragon-style Celestial Light Beams!
        if (dying && dt >= 70.0F && dt <= 108.0F) {
            float rayP = Mth.clamp((dt - 70.0F) / 30.0F, 0.0F, 1.0F);
            float rayFade = dt > 100.0F ? Mth.clamp(1.0F - (dt - 100.0F) / 8.0F, 0.0F, 1.0F) : 1.0F;
            int rays = 16;
            for (int i = 0; i < rays; i++) {
                double phi = Math.acos(1.0 - 2.0 * ((i + 0.5) / rays));
                double theta = i * 2.399963 + dt * 0.045;
                Vec3 dir = new Vec3(Math.sin(phi) * Math.cos(theta), Math.cos(phi), Math.sin(phi) * Math.sin(theta));
                double len = (6.0 + rayP * 28.0) * (0.75 + 0.25 * Math.sin(i * 3.1 + dt * 0.2));
                boolean blueRay = (i % 3 == 0);
                float cr = blueRay ? 0.56F : 1.00F;
                float cg = blueRay ? 0.85F : 0.90F;
                float cb = blueRay ? 0.98F : 0.48F;
                PrayerVfxGeometry.taperedTube(m, out, coreCenter, coreCenter.add(dir.scale(len)),
                        0.12, 1.15 * rayP + 0.25, cr, cg, cb, 0.78F * rayP * rayFade);
                PrayerVfxGeometry.taperedTube(m, out, coreCenter, coreCenter.add(dir.scale(len * 0.85)),
                        0.06, 0.35 * rayP + 0.08, 1.0F, 1.0F, 0.95F, 0.92F * rayP * rayFade);
            }
        }

        // Death Cinematic Stage 4 (5.0s-6.0s / ticks 100..120): Harmless Golden Expanding Shockwave Flash!
        if (dying && dt >= 100.0F) {
            float p = Mth.clamp((dt - 100.0F) / 20.0F, 0.0F, 1.0F);
            float fade = (1.0F - p) * (1.0F - p);
            PrayerVfxPrimitives.ringPlane(m, out, coreCenter, PrayerVfxPrimitives.UP,
                    2.0 + p * 54.0, 0.55 * (1.0 - p * 0.5), dt * 0.1,
                    1.0F, 0.92F, 0.52F, 0.95F * fade);
            PrayerVfxPrimitives.starburst(m, out, coreCenter, PrayerVfxPrimitives.UP,
                    4.0 + p * 18.0, fade, 1.0F, 0.98F, 0.85F);
        }
    }

    private static void drawAstrolabeVfx(Matrix4fc m, VertexConsumer out, State s, Vec3 coreCenter) {
        double gy = s.floorLocalY + 0.12D;
        Vec3 groundCenter = new Vec3(0.0D, gy, 0.0D);
        boolean firing = s.bossState == CelestialSeraphimEntity.STATE_ASTROLABE_FIRE;
        float t = s.stateTick + s.partialTick;
        float appear = firing ? 1.0F : Mth.clamp(t / 24.0F, 0.0F, 1.0F);

        // Concentric golden astronomical circles on the arena floor
        double[] radii = {12.0D, 20.4D, 25.5D, 36.0D};
        for (int i = 0; i < radii.length; i++) {
            PrayerVfxPrimitives.ringPlane(m, out, groundCenter, PrayerVfxPrimitives.UP,
                    radii[i], 0.14D, (i % 2 == 0 ? 1 : -1) * s.age * 0.025D,
                    1.0F, 0.88F, 0.36F, 0.78F * appear);
        }

        // Two counter-rotating inscribed sacred golden equilateral triangles on the floor
        for (int tri = 0; tri < 2; tri++) {
            double rot = (tri == 0 ? 1 : -1) * s.age * 0.02D + tri * (Math.PI / 3.0D);
            double R = 25.5D;
            for (int k = 0; k < 3; k++) {
                double a0 = rot + k * (Math.PI * 2.0D / 3.0D);
                double a1 = rot + ((k + 1) % 3) * (Math.PI * 2.0D / 3.0D);
                Vec3 p0 = new Vec3(Math.cos(a0) * R, gy, Math.sin(a0) * R);
                Vec3 p1 = new Vec3(Math.cos(a1) * R, gy, Math.sin(a1) * R);
                PrayerVfxGeometry.taperedTube(m, out, p0, p1, 0.14D, 0.14D,
                        1.0F, 0.92F, 0.50F, 0.72F * appear);
            }
        }

        if (!firing) return;

        // 8 Spiraling Pillars of Creation descending from the 8 aligned ring eyes!
        float[] oE = new float[3], mE = new float[3], iE = new float[3];
        CelestialSeraphimEntity.computeRingEulerAngles(s.bossState, s.stateTick, s.phase, s.age, oE, mE, iE);
        float pillarFade = t < 64.0F ? 1.0F : Mth.clamp(1.0F - (t - 64.0F) / 10.0F, 0.0F, 1.0F);
        if (pillarFade > 0.02F) {
            for (int e = 0; e < CelestialSeraphimEntity.EYE_COUNT; e++) {
                double rad = e < 3 ? CelestialSeraphimEntity.OUTER_RING_R
                        : (e < 6 ? CelestialSeraphimEntity.MIDDLE_RING_R : CelestialSeraphimEntity.INNER_RING_R);
                double la = e < 3 ? e * (Math.PI * 2.0 / 3.0)
                        : (e < 6 ? (e - 3) * (Math.PI * 2.0 / 3.0) + Math.PI / 3.0 : (e - 6) * Math.PI + Math.PI * 0.5);
                float[] eu = e < 3 ? oE : (e < 6 ? mE : iE);
                Vector3f local = new Vector3f((float) (Math.cos(la) * rad), 0.0F, (float) (Math.sin(la) * rad));
                new Matrix3f().rotationYXZ(eu[1], eu[0], eu[2]).transform(local);
                Vec3 top = coreCenter.add(local.x, local.y, local.z);
                Vec3 bot = new Vec3(local.x * 3.4, gy, local.z * 3.4);

                PrayerVfxGeometry.taperedTube(m, out, top, bot, 0.42, 1.35, 1.0F, 0.86F, 0.34F, 0.52F * pillarFade);
                PrayerVfxGeometry.taperedTube(m, out, top, bot, 0.16, 0.52, 1.0F, 1.0F, 0.94F, 0.92F * pillarFade);
                PrayerVfxPrimitives.ringPlane(m, out, bot, PrayerVfxPrimitives.UP, 2.2, 0.10, s.age * 0.2 + e,
                        0.45F, 0.85F, 1.0F, 0.78F * pillarFade);
            }
        }

        // Climax of the Core (ticks 60..80): Colossal Central Solar Beam + Ground-Hugging Expanding Shockwave Ring!
        if (t >= 58.0F) {
            float cf = Mth.clamp((t - 58.0F) / 22.0F, 0.0F, 1.0F);
            float beamA = Mth.clamp(1.0F - Math.max(0.0F, (t - 70.0F) / 10.0F), 0.0F, 1.0F);
            PrayerVfxGeometry.taperedTube(m, out, coreCenter, groundCenter, 2.2, 4.4, 1.0F, 0.82F, 0.24F, 0.55F * beamA);
            PrayerVfxGeometry.taperedTube(m, out, coreCenter, groundCenter, 1.0, 2.0, 1.0F, 1.0F, 0.95F, 0.98F * beamA);

            double shockR = Math.max(1.0, (t - 60.0F) * 3.9D);
            float shockA = Mth.clamp(1.0F - cf * 0.75F, 0.0F, 1.0F);
            PrayerVfxPrimitives.ringPlane(m, out, groundCenter.add(0, 0.45, 0), PrayerVfxPrimitives.UP,
                    shockR, 0.65D, s.age * 0.1, 1.0F, 0.90F, 0.42F, 0.92F * shockA);
            PrayerVfxPrimitives.ringPlane(m, out, groundCenter.add(0, 0.95, 0), PrayerVfxPrimitives.UP,
                    shockR * 0.98, 0.28D, -s.age * 0.12, 1.0F, 1.0F, 0.92F, 0.95F * shockA);
        }
    }

    /** Rapidly spinning rings firing blazing cyan-gold lasers angled straight down across player height! */
    private static void drawSpinEyeLasersVfx(Matrix4fc m, VertexConsumer out, State s, Vec3 coreCenter) {
        float t = s.stateTick + s.partialTick;
        float fire = PrayerVfxPrimitives.fade(t, CelestialSeraphimEntity.SPIN_LASER_TICKS, 8, 8);
        if (fire <= 0.01F) return;

        float[] oE = new float[3], mE = new float[3], iE = new float[3];
        CelestialSeraphimEntity.computeRingEulerAngles(s.bossState, s.stateTick, s.phase, s.age, oE, mE, iE);
        double floorLocalY = s.floorLocalY;

        for (int e = 0; e < CelestialSeraphimEntity.EYE_COUNT; e++) {
            if ((s.activeEyes & (1 << e)) == 0) continue;
            double rad = e < 3 ? CelestialSeraphimEntity.OUTER_RING_R
                    : (e < 6 ? CelestialSeraphimEntity.MIDDLE_RING_R : CelestialSeraphimEntity.INNER_RING_R);
            double la = e < 3 ? e * (Math.PI * 2.0 / 3.0)
                    : (e < 6 ? (e - 3) * (Math.PI * 2.0 / 3.0) + Math.PI / 3.0 : (e - 6) * Math.PI + Math.PI * 0.5);
            float[] eu = e < 3 ? oE : (e < 6 ? mE : iE);
            Vector3f local = new Vector3f((float) (Math.cos(la) * rad), 0.0F, (float) (Math.sin(la) * rad));
            new Matrix3f().rotationYXZ(eu[1], eu[0], eu[2]).transform(local);

            Vec3 eyePos = coreCenter.add(local.x, local.y, local.z);
            Vec3 dir = CelestialSeraphimEntity.computeSpinLaserDir(eyePos, coreCenter, floorLocalY);
            Vec3 end = eyePos.add(dir.scale(68.0D));

            PrayerVfxGeometry.taperedTube(m, out, eyePos, end, 0.36, 0.62, 0.56F, 0.85F, 0.96F, 0.52F * fire);
            PrayerVfxGeometry.taperedTube(m, out, eyePos, end, 0.16, 0.26, 1.00F, 0.94F, 0.55F, 0.88F * fire);
            PrayerVfxGeometry.taperedTube(m, out, eyePos, end, 0.06, 0.10, 1.00F, 1.00F, 0.98F, 0.98F * fire);
            PrayerVfxPrimitives.starburst(m, out, eyePos, dir, 1.15, 0.90F * fire, 0.60F, 0.90F, 1.0F);
        }
    }

    /** 4 sequential directional waves of grounded Light Pillars matching exact server damage positions! */
    private static void drawSweepingPillarsVfx(Matrix4fc m, VertexConsumer out, State s) {
        float t = s.stateTick + s.partialTick;
        int waveLen = 32;
        int wave = Math.min(3, Math.max(0, (int) ((t - 1.0F) / waveLen)));
        float waveTick = (t - 1.0F) - wave * waveLen;
        if (waveTick < 0.0F) return;

        float fade = PrayerVfxPrimitives.fade(waveTick, waveLen, 4, 4);
        if (fade <= 0.01F) return;

        double frac = Mth.clamp((waveTick - 4.0D) / 26.0D, 0.0D, 1.0D);
        for (int i = 0; i < 9; i++) {
            Vec3 worldPos = CelestialSeraphimEntity.computeSweepingPillarWorldPos(
                    s.arenaCenter, s.attackParam, wave, frac, i);
            Vec3 bot = worldPos.subtract(s.worldPos).add(0.0D, 0.08D, 0.0D);
            Vec3 top = bot.add(0.0D, 34.0D, 0.0D);

            PrayerVfxGeometry.taperedTube(m, out, bot, top, 2.25, 1.55, 1.00F, 0.84F, 0.28F, 0.46F * fade);
            PrayerVfxGeometry.taperedTube(m, out, bot, top, 0.92, 0.65, 1.00F, 0.98F, 0.82F, 0.94F * fade);
            PrayerVfxPrimitives.ringPlane(m, out, bot, PrayerVfxPrimitives.UP, 2.65D, 0.22D, s.age * 0.18D + i,
                    1.00F, 0.92F, 0.50F, 0.92F * fade);
        }
    }

    /** 12 falling prismatic celestial stars targeting near the player right on the arena floor! */
    private static void drawPrismaticStarfallVfx(Matrix4fc m, VertexConsumer out, State s, Vec3 coreCenter) {
        float t = s.stateTick + s.partialTick;
        float[][] starPalette = {
                {1.00F, 0.88F, 0.35F}, {0.42F, 0.88F, 1.00F}, {1.00F, 0.55F, 0.88F},
                {0.62F, 1.00F, 0.72F}, {0.72F, 0.58F, 1.00F}, {1.00F, 0.72F, 0.36F}
        };

        for (int i = 0; i < 12; i++) {
            int impactTick = 20 + i * 4;
            int startTick = impactTick - 18;
            if (t < startTick || t > impactTick + 10) continue;

            Vec3 off = CelestialSeraphimEntity.prismaticStarOffset(s.attackParam, i);
            Vec3 groundPt = s.starCenter.add(off.x, 0.12D, off.z).subtract(s.worldPos);
            float[] col = starPalette[i % starPalette.length];

            if (t < impactTick) {
                // Crisp ground star-sigil right on floorY + streaking star comet descending onto the target!
                double p = (t - startTick) / 18.0D;
                PrayerVfxPrimitives.ringPlane(m, out, groundPt, PrayerVfxPrimitives.UP,
                        3.5D * (1.0D - p * 0.28D), 0.16D, s.age * 0.25D + i,
                        col[0], col[1], col[2], (float) (0.85D * Math.min(1.0, p * 2.5)));
                PrayerVfxPrimitives.starburst(m, out, groundPt.add(0, 0.08, 0), PrayerVfxPrimitives.UP,
                        1.4D + p * 1.2D, (float) (0.55D * p), col[0], col[1], col[2]);

                Vec3 skyStart = groundPt.add(Math.cos(i * 1.7) * 12.0D, 38.0D, Math.sin(i * 1.7) * 12.0D);
                Vec3 starPos = skyStart.lerp(groundPt, p * p);
                Vec3 tailPos = skyStart.lerp(groundPt, Math.max(0.0, p * p - 0.18D));
                PrayerVfxGeometry.taperedTube(m, out, tailPos, starPos, 0.14, 0.55, col[0], col[1], col[2], 0.92F);
                PrayerVfxPrimitives.starburst(m, out, starPos, PrayerVfxPrimitives.UP, 1.85D, 1.0F, 1.0F, 1.0F, 0.96F);
            } else {
                // Crisp Prismatic Starburst right on the ground!
                float bp = (t - impactTick) / 10.0F;
                float ba = (1.0F - bp) * (1.0F - bp);
                PrayerVfxPrimitives.starburst(m, out, groundPt.add(0, 0.5, 0), PrayerVfxPrimitives.UP,
                        1.8D + bp * 4.4D, ba, col[0], col[1], col[2]);
                PrayerVfxPrimitives.ringPlane(m, out, groundPt.add(0, 0.18, 0), PrayerVfxPrimitives.UP,
                        0.8D + bp * 4.2D, 0.22D, s.age * 0.2D + i, 1.0F, 0.96F, 0.80F, 0.92F * ba);
            }
        }
    }

    // =========================================================================
    // ORIENTED 3D BOX HELPER (shaded faces for crisp Minecraft voxel look)
    // =========================================================================
    private static Vec3 transformLocal(Vec3 origin, Matrix3f rot, double lx, double ly, double lz) {
        Vector3f v = new Vector3f((float) lx, (float) ly, (float) lz);
        rot.transform(v);
        return origin.add(v.x, v.y, v.z);
    }

    private static void drawBox(Matrix4fc m, VertexConsumer out, Vec3 center, Matrix3f rot,
                                double sx, double sy, double sz, float[] rgb, float alpha) {
        float hx = (float) (sx * 0.5D), hy = (float) (sy * 0.5D), hz = (float) (sz * 0.5D);
        Vec3[] c = new Vec3[8];
        float[][] corners = {
                {-hx, -hy, -hz}, {hx, -hy, -hz}, {hx, hy, -hz}, {-hx, hy, -hz},
                {-hx, -hy,  hz}, {hx, -hy,  hz}, {hx, hy,  hz}, {-hx, hy,  hz}
        };
        for (int i = 0; i < 8; i++) {
            Vector3f v = new Vector3f(corners[i][0], corners[i][1], corners[i][2]);
            rot.transform(v);
            c[i] = center.add(v.x, v.y, v.z);
        }
        // 6 faces with subtle Minecraft-style directional shading
        quad(m, out, c[3], c[2], c[6], c[7], rgb, 1.00F, alpha); // Top
        quad(m, out, c[4], c[5], c[1], c[0], rgb, 0.68F, alpha); // Bottom
        quad(m, out, c[0], c[1], c[2], c[3], rgb, 0.86F, alpha); // North
        quad(m, out, c[5], c[4], c[7], c[6], rgb, 0.86F, alpha); // South
        quad(m, out, c[1], c[5], c[6], c[2], rgb, 0.78F, alpha); // East
        quad(m, out, c[4], c[0], c[3], c[7], rgb, 0.78F, alpha); // West
    }

    private static void quad(Matrix4fc m, VertexConsumer out, Vec3 a, Vec3 b, Vec3 c, Vec3 d,
                             float[] rgb, float shade, float alpha) {
        float r = rgb[0] * shade, g = rgb[1] * shade, bl = rgb[2] * shade;
        out.addVertex(m, (float) a.x, (float) a.y, (float) a.z).setColor(r, g, bl, alpha);
        out.addVertex(m, (float) b.x, (float) b.y, (float) b.z).setColor(r, g, bl, alpha);
        out.addVertex(m, (float) c.x, (float) c.y, (float) c.z).setColor(r, g, bl, alpha);
        out.addVertex(m, (float) d.x, (float) d.y, (float) d.z).setColor(r, g, bl, alpha);
    }

    public static final class State extends EntityRenderState {
        public int bossState;
        public int stateTick;
        public int phase = 1;
        public int activeEyes = 0xFF;
        public boolean coreExposed;
        public float age;
        public float partialTick;
        public int attackParam;
        public Vec3 worldPos = Vec3.ZERO;
        public Vec3 arenaCenter = Vec3.ZERO;
        public Vec3 starCenter = Vec3.ZERO;
        public double floorLocalY = -16.0D;
        public Vec3 playerOffset = new Vec3(0.0, 0.0, 20.0);
    }
}
