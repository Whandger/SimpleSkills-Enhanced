package com.github.ob_yekt.simpleskills.aetherial.client;

import com.github.ob_yekt.simpleskills.aetherial.entity.AetherialHarpyEntity;
import com.github.ob_yekt.simpleskills.prayer.divine.PrayerHolyConvergenceVfx;
import com.github.ob_yekt.simpleskills.prayer.divine.PrayerSpearsOfLightVfx;
import com.github.ob_yekt.simpleskills.prayer.fx.PrayerVfxStyles;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Renders the Harpy's converging Holy Cone Laser and Spears of Light angelic summoning aureole
 * in layer space, respecting the active Vanilla-like vs Enhanced Prayer VFX setting.
 */
public final class AetherialHarpyAttackLayer
        extends RenderLayer<AetherialHarpyRenderState, AetherialHarpyModel> {

    public AetherialHarpyAttackLayer(RenderLayerParent<AetherialHarpyRenderState, AetherialHarpyModel> parent) {
        super(parent);
    }

    @Override
    public void submit(PoseStack poseStack, SubmitNodeCollector collector, int packedLight,
                       AetherialHarpyRenderState state, float yRot, float xRot) {
        int type = state.attackType;
        if (type != AetherialHarpyEntity.ATTACK_CONVERGING_LASER
                && type != AetherialHarpyEntity.ATTACK_SPEARS_OF_LIGHT) {
            return;
        }

        poseStack.pushPose();
        poseStack.translate(0.0F, 1.501F, 0.0F);
        poseStack.scale(-1.0F, -1.0F, 1.0F);
        poseStack.mulPose(new Matrix4f().rotation(Axis.YP.rotationDegrees(-(180.0F - state.bodyRot))));

        final float age = state.attackTick + state.partialTick;
        final boolean enhanced = PrayerVfxStyles.active() == PrayerVfxStyles.NEW_SKILL;

        if (type == AetherialHarpyEntity.ATTACK_CONVERGING_LASER) {
            Matrix3f toLayer = new Matrix3f(poseStack.last().pose()).invert();
            Vec3 originLocal = transform(toLayer, AetherialHarpyEntity.chestOriginOffset());
            Vec3 targetLocal = transform(toLayer, state.laserTargetOffset);
            collector.submitCustomGeometry(poseStack, RenderTypes.lightning(), (matrix, vertices) ->
                    PrayerHolyConvergenceVfx.drawConeLaser(
                            matrix.pose(), vertices, originLocal, targetLocal,
                            age, AetherialHarpyEntity.LASER_DURATION, 1.0D, enhanced));
        } else {
            collector.submitCustomGeometry(poseStack, RenderTypes.lightning(), (matrix, vertices) ->
                    PrayerSpearsOfLightVfx.draw(matrix.pose(), vertices, age, AetherialHarpyEntity.SPEARS_DURATION));
        }

        poseStack.popPose();
    }

    private static Vec3 transform(Matrix3f matrix, Vec3 vec) {
        Vector3f out = matrix.transform(new Vector3f((float) vec.x, (float) vec.y, (float) vec.z));
        return new Vec3(out.x, out.y, out.z);
    }
}
