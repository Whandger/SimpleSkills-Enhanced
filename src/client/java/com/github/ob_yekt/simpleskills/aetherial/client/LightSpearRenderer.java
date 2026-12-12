package com.github.ob_yekt.simpleskills.aetherial.client;

import com.github.ob_yekt.simpleskills.aetherial.entity.LightSpearEntity;
import com.github.ob_yekt.simpleskills.prayer.PrayerVfxGeometry;
import com.github.ob_yekt.simpleskills.prayer.PrayerVfxPrimitives;
import com.github.ob_yekt.simpleskills.prayer.fx.PrayerVfxStyles;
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

/**
 * Renders glowing 3D Spears of Light in both Vanilla-like (OLD_SKILLS) and Enhanced (NEW_SKILL)
 * Prayer VFX styles.
 */
public final class LightSpearRenderer extends EntityRenderer<LightSpearEntity, LightSpearRenderer.State> {

    public LightSpearRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0F;
    }

    @Override
    public boolean shouldRender(LightSpearEntity entity, Frustum frustum, double x, double y, double z,
                                float partialTick) {
        return true;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(LightSpearEntity entity, State state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.spearState = entity.spearState();
        state.aimDir = entity.aimDir();
        state.age = entity.tickCount + partialTick;
        state.slot = entity.slotIndex();
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector,
                       net.minecraft.client.renderer.state.level.CameraRenderState camera) {
        boolean enhanced = PrayerVfxStyles.active() == PrayerVfxStyles.NEW_SKILL;
        collector.submitCustomGeometry(pose, RenderTypes.lightning(), (matrix, out) ->
                drawSpear(matrix.pose(), out, state, enhanced));
    }

    private static void drawSpear(Matrix4fc m, VertexConsumer out, State state, boolean enhanced) {
        Vec3 dir = PrayerVfxPrimitives.safeNormalize(state.aimDir, new Vec3(0.0, 0.0, 1.0));
        Vec3 upRef = Math.abs(dir.y) > 0.92D ? new Vec3(1.0, 0.0, 0.0) : PrayerVfxPrimitives.UP;
        Vec3 right = dir.cross(upRef).normalize();
        Vec3 up = right.cross(dir).normalize();

        if (state.spearState == LightSpearEntity.STATE_IMPACTED) {
            float burstA = Math.max(0.0F, 1.0F - (state.age % 6.0F) / 6.0F);
            PrayerVfxPrimitives.starburst(m, out, Vec3.ZERO, dir, enhanced ? 1.15D : 0.78D,
                    burstA, 1.0F, 0.96F, 0.72F);
            PrayerVfxPrimitives.ringPlane(m, out, Vec3.ZERO, dir, enhanced ? 0.85D : 0.55D,
                    0.025D, state.age * 0.3D, 1.0F, 0.88F, 0.40F, 0.8F * burstA);
            return;
        }

        boolean launched = state.spearState == LightSpearEntity.STATE_LAUNCHED;
        double appear = Math.min(1.0D, state.age / 3.0D);
        float alpha = (float) appear;

        // Spear geometry: butt (-0.95) -> guard (+0.32) -> sharp needle tip (+1.05)
        Vec3 butt = dir.scale(-0.95D * appear);
        Vec3 guard = dir.scale(0.32D * appear);
        Vec3 tip = dir.scale(1.05D * appear);

        // Outer golden aura shaft
        double outerShaft = enhanced ? 0.072D : 0.052D;
        double coreShaft = enhanced ? 0.028D : 0.020D;
        PrayerVfxGeometry.taperedTube(m, out, butt, tip,
                outerShaft * 0.65D, 0.008D,
                1.0F, 0.82F, 0.25F, (enhanced ? 0.55F : 0.42F) * alpha);
        // Bright white-gold inner spear shaft & blade
        PrayerVfxGeometry.taperedTube(m, out, butt, guard,
                coreShaft, coreShaft * 1.15D,
                1.0F, 0.97F, 0.80F, 0.96F * alpha);
        // Pointed crystalline spearhead
        PrayerVfxGeometry.taperedTube(m, out, guard, tip,
                enhanced ? 0.095D : 0.075D, 0.004D,
                1.0F, 1.0F, 0.94F, 1.0F * alpha);

        // Angelic winged crossguard vanes
        double vaneW = enhanced ? 0.24D : 0.18D;
        Vec3 vaneL = guard.add(right.scale(-vaneW)).subtract(dir.scale(0.14D));
        Vec3 vaneR = guard.add(right.scale(vaneW)).subtract(dir.scale(0.14D));
        Vec3 vaneU = guard.add(up.scale(vaneW * 0.72D)).subtract(dir.scale(0.14D));
        Vec3 vaneD = guard.add(up.scale(-vaneW * 0.72D)).subtract(dir.scale(0.14D));
        PrayerVfxGeometry.taperedTube(m, out, guard, vaneL, 0.024D, 0.005D, 1.0F, 0.92F, 0.52F, 0.90F * alpha);
        PrayerVfxGeometry.taperedTube(m, out, guard, vaneR, 0.024D, 0.005D, 1.0F, 0.92F, 0.52F, 0.90F * alpha);
        PrayerVfxGeometry.taperedTube(m, out, guard, vaneU, 0.020D, 0.005D, 1.0F, 0.96F, 0.74F, 0.82F * alpha);
        PrayerVfxGeometry.taperedTube(m, out, guard, vaneD, 0.020D, 0.005D, 1.0F, 0.96F, 0.74F, 0.82F * alpha);

        // Hovering summoning halo ring around each waiting spear
        if (!launched) {
            PrayerVfxPrimitives.ringPlane(m, out, guard.subtract(dir.scale(0.2D)), dir,
                    enhanced ? 0.30D : 0.22D, 0.015D, state.age * 0.22D + state.slot,
                    1.0F, 0.90F, 0.44F, (enhanced ? 0.82F : 0.62F) * alpha);
        } else {
            // High-speed luminous wake trail behind launched spear
            Vec3 trailEnd = butt.subtract(dir.scale(enhanced ? 2.65D : 1.55D));
            PrayerVfxGeometry.taperedTube(m, out, trailEnd, butt,
                    0.006D, outerShaft * 1.15D,
                    1.0F, 0.84F, 0.30F, (enhanced ? 0.62F : 0.42F) * alpha);
            if (enhanced) {
                PrayerVfxGeometry.taperedTube(m, out, trailEnd.lerp(butt, 0.35D), butt,
                        0.004D, coreShaft * 1.1D,
                        1.0F, 1.0F, 0.92F, 0.90F * alpha);
                PrayerVfxPrimitives.starburst(m, out, tip, dir, 0.34D, 0.85F * alpha, 1.0F, 0.98F, 0.82F);
            }
        }
    }

    public static final class State extends EntityRenderState {
        public int spearState = LightSpearEntity.STATE_HOVERING;
        public Vec3 aimDir = new Vec3(0.0, 0.0, 1.0);
        public float age = 0.0F;
        public int slot = 0;
    }
}
