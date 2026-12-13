package com.github.ob_yekt.simpleskills.aetherial.client;

import com.github.ob_yekt.simpleskills.aetherial.entity.SeraphicLightSlashEntity;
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
 * Renders the Seraphic Blade's luminous 2nd-hit light slash slicing diagonally through the target mob!
 */
public final class SeraphicLightSlashRenderer
        extends EntityRenderer<SeraphicLightSlashEntity, SeraphicLightSlashRenderer.State> {

    public SeraphicLightSlashRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0F;
    }

    @Override
    public boolean shouldRender(SeraphicLightSlashEntity entity, Frustum frustum, double x, double y, double z,
                                float partialTick) {
        return true;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(SeraphicLightSlashEntity entity, State state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.age = entity.life() + partialTick;
        state.yaw = entity.slashYaw();
        state.pitch = entity.slashPitch();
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
        double cp = Math.cos(s.pitch), sp = Math.sin(s.pitch);
        Vec3 forward = new Vec3(-Math.sin(yawRad) * cp, sp, Math.cos(yawRad) * cp).normalize();
        Vec3 flatRight = new Vec3(Math.cos(yawRad), 0.0, Math.sin(yawRad)).normalize();
        Vec3 up = flatRight.cross(forward).normalize();

        double c = Math.cos(s.roll), sn = Math.sin(s.roll);
        // Diagonal cut axis across the target
        Vec3 cutDir = flatRight.scale(c).add(up.scale(sn)).normalize();
        Vec3 cutNormal = up.scale(c).subtract(flatRight.scale(sn)).normalize();

        if (age < SeraphicLightSlashEntity.SLASH_HIT_TICK) {
            // Sharp golden anticipation line flashing across the mob right before the 2nd slash triggers!
            double p = age / (double) SeraphicLightSlashEntity.SLASH_HIT_TICK;
            double halfLen = 0.75D + p * 1.15D;
            Vec3 a = cutDir.scale(-halfLen);
            Vec3 b = cutDir.scale(halfLen);
            PrayerVfxGeometry.taperedTube(m, out, a, b, 0.018, 0.018, 1.0F, 0.94F, 0.55F, (float) (0.75 * p));
            PrayerVfxGeometry.taperedTube(m, out, a, b, 0.008, 0.008, 1.0F, 1.0F, 0.96F, (float) (0.95 * p));
            return;
        }

        // Dramatic sweeping crescent blade slicing clean through the mob!
        float post = (age - SeraphicLightSlashEntity.SLASH_HIT_TICK)
                / (float) (SeraphicLightSlashEntity.MAX_LIFE - SeraphicLightSlashEntity.SLASH_HIT_TICK);
        float fade = Mth.clamp(1.0F - post, 0.0F, 1.0F);
        float alpha = fade * fade;
        if (alpha <= 0.01F) return;

        double reach = 1.95D + post * 1.25D;
        int segs = 12;
        Vec3 prevOuter = null;
        for (int i = 0; i <= segs; i++) {
            double u = (i / (double) segs) * 2.0D - 1.0D; // -1 .. +1
            double arcBow = (1.0D - u * u) * 0.65D;
            Vec3 pt = cutDir.scale(u * reach).add(forward.scale(arcBow - 0.18D));
            if (prevOuter != null) {
                double midU = ((i - 0.5D) / segs) * 2.0D - 1.0D;
                double taper = Math.max(0.08D, 1.0D - midU * midU);
                // Outer radiant yellow-gold slash aura
                PrayerVfxGeometry.taperedTube(m, out, prevOuter, pt,
                        0.26D * taper * fade, 0.26D * taper * fade,
                        1.0F, 0.84F, 0.24F, 0.55F * alpha);
                // Bright golden blade edge
                PrayerVfxGeometry.taperedTube(m, out, prevOuter, pt,
                        0.13D * taper * fade, 0.13D * taper * fade,
                        1.0F, 0.95F, 0.62F, 0.88F * alpha);
                // Pure blinding white cutting core
                PrayerVfxGeometry.taperedTube(m, out, prevOuter, pt,
                        0.055D * taper * fade, 0.055D * taper * fade,
                        1.0F, 1.0F, 0.98F, 1.0F * alpha);
            }
            prevOuter = pt;
        }

        // Central starburst flash right where the light cut through the mob
        if (post < 0.45F) {
            float flashA = (1.0F - post / 0.45F);
            PrayerVfxPrimitives.starburst(m, out, Vec3.ZERO, cutNormal, 0.95D + post * 1.4D,
                    flashA, 1.0F, 0.96F, 0.68F);
        }
    }

    public static final class State extends EntityRenderState {
        public float age;
        public float yaw;
        public float pitch;
        public float roll;
    }
}
