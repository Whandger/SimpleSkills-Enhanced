package com.github.ob_yekt.simpleskills.abyss.client;

import com.github.ob_yekt.simpleskills.abyss.entity.CrimsonExecutionSlashEntity;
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
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4fc;

/**
 * Draws the boss's crimson execution cut on a golem: a red warning line that grows across it,
 * then a large blood-red crescent with a dark core and a short starburst where it cuts through.
 */
public final class CrimsonExecutionSlashRenderer
        extends EntityRenderer<CrimsonExecutionSlashEntity, CrimsonExecutionSlashRenderer.State> {

    public CrimsonExecutionSlashRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0F;
    }

    @Override
    public boolean shouldRender(CrimsonExecutionSlashEntity entity, Frustum frustum, double x, double y, double z,
                                float partialTick) {
        return true;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(CrimsonExecutionSlashEntity entity, State state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.age = entity.life() + partialTick;
        state.yaw = entity.slashYaw();
        state.roll = entity.slashRoll();
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        collector.submitCustomGeometry(pose, RenderTypes.lightning(), (matrix, out) ->
                drawSlash(matrix.pose(), out, state));
    }

    private static void drawSlash(Matrix4fc m, VertexConsumer out, State s) {
        float age = s.age;
        float yawRad = s.yaw * Mth.DEG_TO_RAD;
        Vec3 forward = new Vec3(-Math.sin(yawRad), 0.0D, Math.cos(yawRad)).normalize();
        Vec3 flatRight = new Vec3(Math.cos(yawRad), 0.0D, Math.sin(yawRad)).normalize();
        Vec3 up = new Vec3(0.0D, 1.0D, 0.0D);

        double c = Math.cos(s.roll), sn = Math.sin(s.roll);
        Vec3 cutDir = flatRight.scale(c).add(up.scale(sn)).normalize();
        Vec3 cutNormal = up.scale(c).subtract(flatRight.scale(sn)).normalize();

        int hit = CrimsonExecutionSlashEntity.HIT_TICK;
        if (age < hit) {
            // Warning: a thin red line grows and flickers across the golem.
            double p = age / (double) hit;
            float flicker = 0.7F + 0.3F * Mth.sin(age * 2.6F);
            double halfLen = 0.6D + p * 2.2D;
            Vec3 a = cutDir.scale(-halfLen);
            Vec3 b = cutDir.scale(halfLen);
            PrayerVfxGeometry.taperedTube(m, out, a, b, 0.05, 0.05, 0.75F, 0.02F, 0.05F, (float) (0.55 * p) * flicker);
            PrayerVfxGeometry.taperedTube(m, out, a, b, 0.016, 0.016, 1.0F, 0.35F, 0.32F, (float) (0.95 * p) * flicker);
            return;
        }

        float post = (age - hit) / (float) (CrimsonExecutionSlashEntity.MAX_LIFE - hit);
        float fade = Mth.clamp(1.0F - post, 0.0F, 1.0F);
        float alpha = fade * fade;
        if (alpha <= 0.01F) return;

        // Large crescent: the golem is ~2.7 blocks tall, so the cut reaches well past it.
        double reach = 2.9D + post * 1.6D;
        int segs = 16;
        Vec3 prev = null;
        for (int i = 0; i <= segs; i++) {
            double u = (i / (double) segs) * 2.0D - 1.0D;
            double bow = (1.0D - u * u) * 0.95D;
            Vec3 pt = cutDir.scale(u * reach).add(forward.scale(bow - 0.25D));
            if (prev != null) {
                double midU = ((i - 0.5D) / segs) * 2.0D - 1.0D;
                double taper = Math.max(0.06D, 1.0D - midU * midU);
                // Dark blood haze
                PrayerVfxGeometry.taperedTube(m, out, prev, pt,
                        0.42D * taper * fade, 0.42D * taper * fade,
                        0.45F, 0.0F, 0.02F, 0.5F * alpha);
                // Crimson blade
                PrayerVfxGeometry.taperedTube(m, out, prev, pt,
                        0.2D * taper * fade, 0.2D * taper * fade,
                        0.92F, 0.06F, 0.08F, 0.85F * alpha);
                // Hot edge
                PrayerVfxGeometry.taperedTube(m, out, prev, pt,
                        0.07D * taper * fade, 0.07D * taper * fade,
                        1.0F, 0.62F, 0.55F, alpha);
            }
            prev = pt;
        }

        if (post < 0.4F) {
            float flash = 1.0F - post / 0.4F;
            PrayerVfxPrimitives.starburst(m, out, Vec3.ZERO, cutNormal, 1.3D + post * 2.0D,
                    flash, 1.0F, 0.18F, 0.15F);
        }
    }

    public static final class State extends EntityRenderState {
        public float age;
        public float yaw;
        public float roll;
    }
}
