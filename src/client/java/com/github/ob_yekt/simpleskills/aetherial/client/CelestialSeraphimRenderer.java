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
        state.diveStart = entity.diveStart();
        state.diveEnd = entity.diveEnd();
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
    /** Phase III "Supernova" palette: warm gold parts burn rose-white (set per draw, read by quad()). */
    private static float supernovaTint = 0.0F;

    /** 0..1 ring/halo assembly during the intro descent. */
    private static float introAssembly(State s) {
        if (s.bossState != CelestialSeraphimEntity.STATE_INTRO) return 1.0F;
        float a = Mth.clamp((s.stateTick + s.partialTick) / (float) CelestialSeraphimEntity.INTRO_BURST_TICK, 0.0F, 1.0F);
        return a * a * (3.0F - 2.0F * a);
    }

    private static void drawSolidArchitecture(Matrix4fc m, VertexConsumer out, State s) {
        supernovaTint = s.phase >= 3 ? 0.42F + 0.12F * Mth.sin(s.age * 0.2F) : 0.0F;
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
        float asm = introAssembly(s);
        if (asm < 1.0F) {
            // Intro: rings fly in from far out while spinning into place
            float extra = (1.0F - asm) * 7.0F;
            oE[1] += extra; mE[1] -= extra * 1.2F; iE[1] += extra * 1.5F;
            oE[0] += extra * 0.4F; iE[2] -= extra * 0.5F;
        }
        double ringScale = asm < 1.0F ? 0.15D + 0.85D * asm : 1.0D;
        drawEzekielRing(m, out, s, coreCenter.add(drift * 4.2, -drift * 2.5, 0), oE,
                CelestialSeraphimEntity.OUTER_RING_R * ringScale, 1.50, 16, 0, 3, dissolveAlpha);
        drawEzekielRing(m, out, s, coreCenter.add(-drift * 3.8, -drift * 3.5, drift * 2.5), mE,
                CelestialSeraphimEntity.MIDDLE_RING_R * ringScale, 1.35, 16, 3, 3, dissolveAlpha);
        drawEzekielRing(m, out, s, coreCenter.add(0, -drift * 4.5, -drift * 3.6), iE,
                CelestialSeraphimEntity.INNER_RING_R * ringScale, 1.20, 12, 6, 2, dissolveAlpha);

        // 3. Six Monumental Seraphic Wings (30-32 blocks total wingspan!)
        drawSixSeraphicWings(m, out, s, coreCenter, dissolveAlpha);

        // 4. Solar Halo Crown (9b diameter floating 2b above the outer ring -> y = 21.5)
        if (asm > 0.55F) {
            drawSolarHalo(m, out, s, coreCenter.add(0.0D, CelestialSeraphimEntity.OUTER_RING_R + 2.2D, 0.0D),
                    dissolveAlpha, drift);
        }
        supernovaTint = 0.0F;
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
        float ct = s.stateTick + s.partialTick;
        if (s.bossState == CelestialSeraphimEntity.STATE_ASTROLABE_CHARGE) {
            cocoon = ct < 35.0F ? Mth.sin((ct / 35.0F) * Mth.HALF_PI) : Math.max(0.0F, 1.0F - (ct - 35.0F) / 7.0F);
        } else if (s.bossState == CelestialSeraphimEntity.STATE_INTRO) {
            float burst = CelestialSeraphimEntity.INTRO_BURST_TICK;
            cocoon = ct < burst ? 1.0F : Math.max(0.0F, 1.0F - (ct - burst) / 5.0F);
        } else if (s.bossState == CelestialSeraphimEntity.STATE_PHASE_SHIFT) {
            float nova = CelestialSeraphimEntity.PHASE_SHIFT_NOVA_TICK;
            cocoon = ct < nova ? Mth.clamp(ct / 18.0F, 0.0F, 1.0F) : Math.max(0.0F, 1.0F - (ct - nova) / 4.0F);
        }
        // Seraphic Dive: wings sweep back like a stooping falcon during the dash
        float fold = 0.0F;
        if (s.bossState == CelestialSeraphimEntity.STATE_SERAPHIC_DIVE) {
            int tele = CelestialSeraphimEntity.diveTelegraphTicks(s.phase);
            float dashEnd = tele + CelestialSeraphimEntity.DIVE_DASH_TICKS;
            if (ct <= tele) fold = Mth.clamp(ct / tele, 0.0F, 1.0F) * 0.6F;
            else if (ct <= dashEnd) fold = 1.0F;
            else fold = Math.max(0.0F, 1.0F - (ct - dashEnd) / 6.0F) * 0.3F;
        }

        float flapSpeed = s.phase >= 3 ? 0.3F : (s.phase >= 2 ? 0.22F : 0.13F);
        // 3 pairs: upper raised (+0.52 rad), central open (0.0 rad), lower angled (-0.55 rad)
        double[] baseElevations = {0.52D, 0.02D, -0.52D};
        double[] lengths = {13.5D, 14.5D, 12.2D};

        for (int pair = 0; pair < 3; pair++) {
            float beat = dying ? 0.0F : Mth.sin(s.age * flapSpeed - pair * 0.55F) * 0.24F;
            double elev = (baseElevations[pair] + beat) * (1.0D - fold * 0.7D) - droop * 0.95D;
            double sweepForward = cocoon * 1.25D - (1.0D - cocoon) * 0.18D - fold * 1.05D;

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

        boolean shattered = s.phase >= 3 && s.bossState != CelestialSeraphimEntity.STATE_DYING;
        for (int i = 0; i < spokes; i++) {
            if (shattered && i % 3 == 1) continue; // Phase III: the crown is cracked, fragments orbit loose
            double ang = spin + i * (Math.PI * 2.0D / spokes);
            double r = radius + drift * (3.5D + (i % 3) * 2.0D);
            double yOff = drift * (2.5D - (i % 4) * 1.4D);
            if (shattered) {
                r += 0.6D + 0.5D * Math.sin(s.age * 0.15D + i * 1.7D);
                yOff += 0.45D * Math.sin(s.age * 0.21D + i * 2.3D);
            }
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
        } else if (s.bossState == CelestialSeraphimEntity.STATE_INTRO) {
            drawIntroVfx(m, out, s, coreCenter);
        } else if (s.bossState == CelestialSeraphimEntity.STATE_PHASE_SHIFT) {
            drawPhaseShiftVfx(m, out, s, coreCenter);
        } else if (s.bossState == CelestialSeraphimEntity.STATE_SERAPHIC_DIVE) {
            drawSeraphicDiveVfx(m, out, s, coreCenter);
        } else if (s.bossState == CelestialSeraphimEntity.STATE_JUDGMENT_CROSS) {
            drawJudgmentCrossVfx(m, out, s, coreCenter);
        } else if (s.bossState == CelestialSeraphimEntity.STATE_FINAL_LIGHT) {
            drawFinalLightVfx(m, out, s, coreCenter);
        }
        if (!dying) {
            drawEyeGlow(m, out, s, coreCenter);
        }
        if (s.bossState == CelestialSeraphimEntity.STATE_STUNNED
                || (s.bossState == CelestialSeraphimEntity.STATE_SERAPHIC_DIVE && s.coreExposed)) {
            drawDazedHalo(m, out, s, coreCenter);
        }
        if (s.phase >= 3 && !dying) {
            drawSupernovaAura(m, out, s, coreCenter);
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
    // NEW ENCOUNTER VFX: Intro, Phase Shift, Seraphic Dive, Judgment Cross, Final Light
    // =========================================================================
    private static Vec3 eyeLocal(int e, float[] oE, float[] mE, float[] iE, Vec3 coreCenter) {
        double rad = e < 3 ? CelestialSeraphimEntity.OUTER_RING_R
                : (e < 6 ? CelestialSeraphimEntity.MIDDLE_RING_R : CelestialSeraphimEntity.INNER_RING_R);
        double la = e < 3 ? e * (Math.PI * 2.0 / 3.0)
                : (e < 6 ? (e - 3) * (Math.PI * 2.0 / 3.0) + Math.PI / 3.0 : (e - 6) * Math.PI + Math.PI * 0.5);
        float[] eu = e < 3 ? oE : (e < 6 ? mE : iE);
        Vector3f local = new Vector3f((float) (Math.cos(la) * rad), 0.0F, (float) (Math.sin(la) * rad));
        new Matrix3f().rotationYXZ(eu[1], eu[0], eu[2]).transform(local);
        return coreCenter.add(local.x, local.y, local.z);
    }

    /** Every lit eye glows; in Final Light they blaze red-gold to show they are the target. */
    private static void drawEyeGlow(Matrix4fc m, VertexConsumer out, State s, Vec3 coreCenter) {
        if (s.bossState == CelestialSeraphimEntity.STATE_INTRO && s.stateTick < CelestialSeraphimEntity.INTRO_BURST_TICK) return;
        float[] oE = new float[3], mE = new float[3], iE = new float[3];
        CelestialSeraphimEntity.computeRingEulerAngles(s.bossState, s.stateTick, s.phase, s.age, oE, mE, iE);
        boolean finalLight = s.bossState == CelestialSeraphimEntity.STATE_FINAL_LIGHT;
        for (int e = 0; e < CelestialSeraphimEntity.EYE_COUNT; e++) {
            if ((s.activeEyes & (1 << e)) == 0) continue;
            Vec3 p = eyeLocal(e, oE, mE, iE, coreCenter);
            float pulse = 0.55F + 0.45F * Mth.sin(s.age * (finalLight ? 0.6F : 0.18F) + e * 0.8F);
            if (finalLight) {
                PrayerVfxPrimitives.starburst(m, out, p, PrayerVfxPrimitives.UP, 2.4 + pulse, 0.95F, 1.0F, 0.45F, 0.3F);
                PrayerVfxPrimitives.ringPlane(m, out, p, s.playerOffset.subtract(p), 1.6 + pulse * 0.6, 0.09,
                        s.age * 0.3, 1.0F, 0.85F, 0.4F, 0.9F);
            } else {
                float r = s.phase >= 3 ? 1.0F : 0.56F, g = s.phase >= 3 ? 0.62F : 0.85F, b = s.phase >= 3 ? 0.55F : 0.96F;
                PrayerVfxPrimitives.starburst(m, out, p, PrayerVfxPrimitives.UP, 1.1 + pulse * 0.5, 0.55F * pulse, r, g, b);
            }
        }
    }

    /** Intro: a column of light from the heavens carries the boss down; wing-burst flash and ground ring. */
    private static void drawIntroVfx(Matrix4fc m, VertexConsumer out, State s, Vec3 coreCenter) {
        float t = s.stateTick + s.partialTick;
        float burst = CelestialSeraphimEntity.INTRO_BURST_TICK;
        Vec3 sky = coreCenter.add(0.0D, 70.0D, 0.0D);
        Vec3 ground = new Vec3(0.0D, s.floorLocalY + 0.1D, 0.0D);
        float colA = t < burst ? Mth.clamp(t / 10.0F, 0.0F, 1.0F) : Math.max(0.0F, 1.0F - (t - burst) / 12.0F);
        if (colA > 0.01F) {
            PrayerVfxGeometry.taperedTube(m, out, sky, ground, 5.5, 3.2, 1.0F, 0.86F, 0.42F, 0.32F * colA);
            PrayerVfxGeometry.taperedTube(m, out, sky, ground, 2.0, 1.2, 1.0F, 1.0F, 0.94F, 0.75F * colA);
            for (int k = 0; k < 4; k++) {
                double y = ((t * 0.9 + k * 9.0) % 36.0);
                PrayerVfxPrimitives.ringPlane(m, out, coreCenter.add(0, 18 - y, 0), PrayerVfxPrimitives.UP,
                        6.0 + y * 0.12, 0.12, s.age * 0.1 + k, 1.0F, 0.92F, 0.6F, 0.7F * colA);
            }
            sigil(m, out, ground, 14.0 * Math.min(1.0, t / 30.0), s.age * 0.02, 1.0F, 0.88F, 0.4F, 0.8F * colA);
        }
        if (t >= burst) {
            float p = Mth.clamp((t - burst) / 18.0F, 0.0F, 1.0F);
            float fade = (1.0F - p) * (1.0F - p);
            PrayerVfxPrimitives.starburst(m, out, coreCenter, PrayerVfxPrimitives.UP, 6.0 + p * 26.0, fade, 1.0F, 0.97F, 0.82F);
            PrayerVfxPrimitives.ringPlane(m, out, coreCenter, PrayerVfxPrimitives.UP, 3.0 + p * 40.0, 0.45, 0.0, 1.0F, 0.92F, 0.6F, 0.9F * fade);
            PrayerVfxPrimitives.ringPlane(m, out, coreCenter, new Vec3(0, 0, 1), 3.0 + p * 30.0, 0.3, 0.0, 0.6F, 0.88F, 1.0F, 0.7F * fade);
            PrayerVfxPrimitives.ringPlane(m, out, ground.add(0, 0.3, 0), PrayerVfxPrimitives.UP, 2.0 + p * 60.0, 0.35, 0.0, 1.0F, 0.95F, 0.75F, 0.8F * fade);
        }
    }

    /** Phase shift: eyes reignite inside a pillar of light that pierces the sky, then a ground nova erupts. */
    private static void drawPhaseShiftVfx(Matrix4fc m, VertexConsumer out, State s, Vec3 coreCenter) {
        float t = s.stateTick + s.partialTick;
        float nova = CelestialSeraphimEntity.PHASE_SHIFT_NOVA_TICK;
        boolean toThree = s.attackParam >= 3;
        float cr = 1.0F, cg = toThree ? 0.55F : 0.88F, cb = toThree ? 0.48F : 0.45F;
        Vec3 ground = new Vec3(0.0D, s.floorLocalY + 0.1D, 0.0D);
        float charge = Mth.clamp(t / nova, 0.0F, 1.0F);
        float colA = t < nova ? charge : Math.max(0.0F, 1.0F - (t - nova) / 22.0F);
        Vec3 sky = coreCenter.add(0, 80, 0);
        PrayerVfxGeometry.taperedTube(m, out, ground, sky, 2.0 + charge * 5.0, 1.0 + charge * 2.0, cr, cg, cb, 0.35F * colA);
        PrayerVfxGeometry.taperedTube(m, out, ground, sky, 0.6 + charge * 2.0, 0.4 + charge, 1.0F, 1.0F, 0.95F, 0.85F * colA);
        if (t < nova) {
            // Energy gathering: shrinking rings converge into the core
            for (int k = 0; k < 3; k++) {
                double f = ((t * 0.06 + k / 3.0) % 1.0);
                double r = 28.0 * (1.0 - f) + 3.0;
                PrayerVfxPrimitives.ringPlane(m, out, coreCenter, PrayerVfxPrimitives.UP, r, 0.18, s.age * 0.05,
                        cr, cg, cb, (float) (0.9 * f) * charge);
            }
            PrayerVfxPrimitives.starburst(m, out, coreCenter, PrayerVfxPrimitives.UP, 3.0 + charge * 6.0, charge, 1.0F, 1.0F, 0.9F);
        } else {
            float p = Mth.clamp((t - nova) / 20.0F, 0.0F, 1.0F);
            float fade = 1.0F - p * 0.8F;
            double shockR = Math.max(1.0D, (t - nova) * 3.8D);
            PrayerVfxPrimitives.ringPlane(m, out, ground.add(0, 0.45, 0), PrayerVfxPrimitives.UP, shockR, 0.7, s.age * 0.1, cr, cg, cb, 0.92F * fade);
            PrayerVfxPrimitives.ringPlane(m, out, ground.add(0, 1.0, 0), PrayerVfxPrimitives.UP, shockR * 0.98, 0.3, -s.age * 0.1, 1.0F, 1.0F, 0.92F, 0.95F * fade);
            float flash = Math.max(0.0F, 1.0F - (t - nova) / 10.0F);
            PrayerVfxPrimitives.starburst(m, out, coreCenter, PrayerVfxPrimitives.UP, 10.0 + p * 30.0, flash, 1.0F, 1.0F, 0.95F);
        }
    }

    /** Seraphic Dive: blazing lane on the floor (telegraph), speed trail during the dash, crater on landing. */
    private static void drawSeraphicDiveVfx(Matrix4fc m, VertexConsumer out, State s, Vec3 coreCenter) {
        float t = s.stateTick + s.partialTick;
        int tele = CelestialSeraphimEntity.diveTelegraphTicks(s.phase);
        double gy = s.floorLocalY + 0.15D;
        Vec3 a = new Vec3(s.diveStart.x - s.worldPos.x, gy, s.diveStart.z - s.worldPos.z);
        Vec3 b = new Vec3(s.diveEnd.x - s.worldPos.x, gy, s.diveEnd.z - s.worldPos.z);
        Vec3 dir = b.subtract(a);
        double len = dir.length();
        if (len < 0.5D) return;
        Vec3 fwd = dir.scale(1.0D / len);
        Vec3 side = new Vec3(-fwd.z, 0.0D, fwd.x).scale(4.6D);
        float dashEnd = tele + CelestialSeraphimEntity.DIVE_DASH_TICKS;

        if (t <= dashEnd + 4.0F) {
            float warn = t <= tele ? Mth.clamp(t / 6.0F, 0.0F, 1.0F) : Math.max(0.0F, 1.0F - (t - tele) / 18.0F);
            float blink = t <= tele ? 0.65F + 0.35F * Mth.sin(t * (0.8F + t / tele)) : 1.0F;
            float al = warn * blink;
            float r = s.phase >= 3 ? 1.0F : 1.0F, g = s.phase >= 3 ? 0.45F : 0.78F, bl = s.phase >= 3 ? 0.35F : 0.3F;
            PrayerVfxGeometry.tube(m, out, a.add(side), b.add(side), 0.16, r, g, bl, 0.9F * al);
            PrayerVfxGeometry.tube(m, out, a.subtract(side), b.subtract(side), 0.16, r, g, bl, 0.9F * al);
            PrayerVfxGeometry.tube(m, out, a, b, 0.07, 1.0F, 0.96F, 0.8F, 0.55F * al);
            // Chevrons racing along the lane toward the impact point
            int chevrons = (int) (len / 6.0D);
            for (int i = 0; i < chevrons; i++) {
                double f = ((i / (double) chevrons) + t * 0.05D) % 1.0D;
                Vec3 c = a.add(dir.scale(f));
                Vec3 tip = c.add(fwd.scale(2.2D));
                Vec3 sideN = side.scale(0.55D);
                PrayerVfxGeometry.tube(m, out, c.add(sideN), tip, 0.12, r, g, bl, 0.8F * al);
                PrayerVfxGeometry.tube(m, out, c.subtract(sideN), tip, 0.12, r, g, bl, 0.8F * al);
            }
            PrayerVfxPrimitives.ringPlane(m, out, b, PrayerVfxPrimitives.UP, 5.5, 0.18, s.age * 0.2, r, g, bl, 0.85F * al);
        }
        if (t > tele && t <= dashEnd + 6.0F) {
            // Speed trail from the lane start to the boss's core
            float trailA = t <= dashEnd ? 1.0F : Math.max(0.0F, 1.0F - (t - dashEnd) / 6.0F);
            Vec3 tail = a.add(0.0D, 3.5D, 0.0D);
            PrayerVfxGeometry.taperedTube(m, out, tail, coreCenter, 0.4, 3.4, 1.0F, 0.9F, 0.55F, 0.45F * trailA);
            PrayerVfxGeometry.taperedTube(m, out, tail, coreCenter, 0.15, 1.5, 1.0F, 1.0F, 0.95F, 0.85F * trailA);
            for (int k = 1; k <= 4; k++) {
                Vec3 ghost = coreCenter.subtract(fwd.scale(k * 3.2D));
                PrayerVfxPrimitives.ringPlane(m, out, ghost, fwd, 3.5 - k * 0.5, 0.14, 0.0, 1.0F, 0.95F, 0.75F, (0.7F - k * 0.15F) * trailA);
            }
        }
        if (t >= dashEnd) {
            float p = Mth.clamp((t - dashEnd) / 14.0F, 0.0F, 1.0F);
            float fade = (1.0F - p) * (1.0F - p);
            PrayerVfxPrimitives.ringPlane(m, out, b.add(0, 0.3, 0), PrayerVfxPrimitives.UP, 2.0 + p * 14.0, 0.5, 0.0, 1.0F, 0.9F, 0.6F, 0.95F * fade);
            PrayerVfxPrimitives.starburst(m, out, b.add(0, 1.0, 0), PrayerVfxPrimitives.UP, 3.0 + p * 9.0, fade, 1.0F, 0.97F, 0.85F);
        }
    }

    /** Judgment Cross: 4 rotating ground lasers (faint while warning, blazing while active). */
    private static void drawJudgmentCrossVfx(Matrix4fc m, VertexConsumer out, State s, Vec3 coreCenter) {
        float t = s.stateTick + s.partialTick;
        Vec3 center = new Vec3(s.arenaCenter.x - s.worldPos.x, s.floorLocalY + 0.55D, s.arenaCenter.z - s.worldPos.z);
        boolean warning = t <= CelestialSeraphimEntity.JUDGMENT_WARN_TICKS;
        float endFade = PrayerVfxPrimitives.fade(t, CelestialSeraphimEntity.JUDGMENT_TICKS, 4, 6);
        double base = CelestialSeraphimEntity.judgmentAngle(s.attackParam, t);
        PrayerVfxGeometry.taperedTube(m, out, coreCenter, center, 0.8, 1.6, 1.0F, 0.85F, 0.4F, 0.5F * endFade);
        sigil(m, out, center.add(0, -0.4, 0), 6.0, s.age * 0.04, 1.0F, 0.85F, 0.4F, 0.9F * endFade);
        for (int arm = 0; arm < CelestialSeraphimEntity.JUDGMENT_ARMS; arm++) {
            double ang = base + arm * (Math.PI * 2.0D / CelestialSeraphimEntity.JUDGMENT_ARMS);
            Vec3 d = new Vec3(Math.cos(ang), 0.0D, Math.sin(ang));
            Vec3 from = center.add(d.scale(3.0D));
            Vec3 to = center.add(d.scale(74.0D));
            if (warning) {
                float blink = 0.4F + 0.4F * Mth.sin(t * 1.3F);
                PrayerVfxGeometry.tube(m, out, from, to, 0.08, 1.0F, 0.5F, 0.35F, blink);
            } else {
                PrayerVfxGeometry.tube(m, out, from, to, 1.0, 1.0F, 0.55F, 0.32F, 0.38F * endFade);
                PrayerVfxGeometry.tube(m, out, from, to, 0.42, 1.0F, 0.9F, 0.6F, 0.85F * endFade);
                PrayerVfxGeometry.tube(m, out, from, to, 0.16, 1.0F, 1.0F, 0.97F, 0.98F * endFade);
                PrayerVfxPrimitives.starburst(m, out, to, PrayerVfxPrimitives.UP, 2.5, 0.9F * endFade, 1.0F, 0.8F, 0.5F);
            }
        }
    }

    /** Final Light: an ever-growing sun at the core, converging beams and three cyan sanctuary sigils. */
    private static void drawFinalLightVfx(Matrix4fc m, VertexConsumer out, State s, Vec3 coreCenter) {
        float t = s.stateTick + s.partialTick;
        float p = Mth.clamp(t / CelestialSeraphimEntity.FINAL_LIGHT_TICKS, 0.0F, 1.0F);
        float urgency = 0.5F + 0.5F * Mth.sin(t * (0.25F + p * 1.2F));
        double sunR = 2.5D + p * 8.0D;
        PrayerVfxGeometry.ellipsoid(m, out, coreCenter, new Vec3(sunR, sunR, sunR), 8, 16,
                1.0F, 0.75F + 0.2F * urgency, 0.5F, 0.35F + 0.25F * p, s.age * 0.05);
        PrayerVfxGeometry.wireSphere(m, out, coreCenter, sunR * 1.25D, 12, s.age * 0.08, 1.0F, 0.95F, 0.8F, 0.8F, 0.12);
        PrayerVfxPrimitives.starburst(m, out, coreCenter, PrayerVfxPrimitives.UP, sunR * 2.2, 0.9F, 1.0F, 1.0F, 0.9F);
        // Light streams pulled in from the arena walls
        for (int k = 0; k < 10; k++) {
            double ang = k * (Math.PI * 2.0 / 10.0) + s.age * 0.02;
            double f = ((t * 0.04 + k * 0.13) % 1.0);
            Vec3 from = coreCenter.add(Math.cos(ang) * 60.0 * (1.0 - f * 0.6), -8.0 + Math.sin(k) * 6.0, Math.sin(ang) * 60.0 * (1.0 - f * 0.6));
            PrayerVfxGeometry.taperedTube(m, out, from, coreCenter, 0.05, 0.6, 1.0F, 0.85F, 0.5F, 0.6F * (float) f);
        }
        // Sanctuary sigils (safe zones)
        for (int i = 0; i < CelestialSeraphimEntity.FINAL_LIGHT_SIGILS; i++) {
            Vec3 w = CelestialSeraphimEntity.finalLightSigilPos(s.arenaCenter, s.attackParam, i);
            Vec3 g = w.subtract(s.worldPos).add(0.0D, 0.12D, 0.0D);
            float pulse = 0.7F + 0.3F * Mth.sin(s.age * 0.3F + i);
            sigil(m, out, g, CelestialSeraphimEntity.FINAL_LIGHT_SIGIL_R, -s.age * 0.05 + i, 0.45F, 0.9F, 1.0F, 0.95F * pulse);
            PrayerVfxPrimitives.ringPlane(m, out, g, PrayerVfxPrimitives.UP, CelestialSeraphimEntity.FINAL_LIGHT_SIGIL_R, 0.18, 0.0, 0.6F, 0.95F, 1.0F, pulse);
            PrayerVfxGeometry.taperedTube(m, out, g, g.add(0, 26, 0), CelestialSeraphimEntity.FINAL_LIGHT_SIGIL_R * 0.8, 0.4, 0.45F, 0.85F, 1.0F, 0.22F * pulse);
        }
        // Release flash in the last ticks
        if (t > CelestialSeraphimEntity.FINAL_LIGHT_TICKS - 6) {
            float f = (t - (CelestialSeraphimEntity.FINAL_LIGHT_TICKS - 6)) / 6.0F;
            PrayerVfxPrimitives.ringPlane(m, out, coreCenter, PrayerVfxPrimitives.UP, sunR + f * 60.0, 1.2, 0.0, 1.0F, 1.0F, 0.95F, 1.0F - f * 0.5F);
        }
    }

    /** Stunned / punish window: orbiting stars over the exposed core. */
    private static void drawDazedHalo(Matrix4fc m, VertexConsumer out, State s, Vec3 coreCenter) {
        Vec3 top = coreCenter.add(0.0D, 3.2D, 0.0D);
        PrayerVfxPrimitives.ringPlane(m, out, top, PrayerVfxPrimitives.UP, 2.6, 0.06, s.age * 0.2, 0.56F, 0.85F, 0.96F, 0.8F);
        for (int k = 0; k < 5; k++) {
            double ang = s.age * 0.25 + k * (Math.PI * 2.0 / 5.0);
            Vec3 star = top.add(Math.cos(ang) * 2.6, Math.sin(s.age * 0.3 + k) * 0.3, Math.sin(ang) * 2.6);
            PrayerVfxPrimitives.starburst(m, out, star, PrayerVfxPrimitives.UP, 0.7, 0.95F, 1.0F, 0.95F, 0.6F);
        }
    }

    /** Phase III: rose-white embers spiral up around the boss. */
    private static void drawSupernovaAura(Matrix4fc m, VertexConsumer out, State s, Vec3 coreCenter) {
        for (int k = 0; k < 9; k++) {
            double f = ((s.age * 0.012 + k / 9.0) % 1.0);
            double ang = s.age * 0.05 + k * 2.399963;
            double r = 9.0 + 3.0 * Math.sin(k * 1.3);
            Vec3 p = coreCenter.add(Math.cos(ang) * r, -10.0 + f * 24.0, Math.sin(ang) * r);
            float a = (float) Math.sin(f * Math.PI);
            PrayerVfxPrimitives.starburst(m, out, p, PrayerVfxPrimitives.UP, 0.8, 0.8F * a, 1.0F, 0.6F, 0.5F);
        }
    }

    private static void sigil(Matrix4fc m, VertexConsumer out, Vec3 c, double radius, double rot,
                              float r, float g, float b, float a) {
        PrayerVfxPrimitives.circleSigil(m, out, c, radius, rot, a, r, g, b);
        PrayerVfxPrimitives.ringPlane(m, out, c.add(0, 0.03, 0), PrayerVfxPrimitives.UP, radius * 1.02, 0.1, rot, r, g, b, a * 0.8F);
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
        float cr = rgb[0], cg = rgb[1], cb = rgb[2];
        if (supernovaTint > 0.0F && cr - cb > 0.3F) {
            // Warm gold -> rose-white "Supernova" metal
            cr = Mth.lerp(supernovaTint, cr, 1.00F);
            cg = Mth.lerp(supernovaTint, cg, 0.58F);
            cb = Mth.lerp(supernovaTint, cb, 0.52F);
        }
        float r = cr * shade, g = cg * shade, bl = cb * shade;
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
        public Vec3 diveStart = Vec3.ZERO;
        public Vec3 diveEnd = Vec3.ZERO;
        public double floorLocalY = -16.0D;
        public Vec3 playerOffset = new Vec3(0.0, 0.0, 20.0);
    }
}
