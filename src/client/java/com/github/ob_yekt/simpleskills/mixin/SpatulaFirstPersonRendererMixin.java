package com.github.ob_yekt.simpleskills.mixin;

import com.github.ob_yekt.simpleskills.cooking.FryingPanContent;
import com.github.ob_yekt.simpleskills.cooking.SpatulaClientAnimation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Adds a responsive first-person scoop-and-flick animation when the player flips
 * or collects food from the frying pan with the Spatula.
 */
@Mixin(FirstPersonHandsAndItemsRenderer.class)
public abstract class SpatulaFirstPersonRendererMixin {

    @Invoker("applyItemArmTransform")
    protected abstract void simpleskills$applySpatulaArmTransform(
            PoseStack poseStack, HumanoidArm arm, float inverseArmHeight);

    @Inject(method = "submitArmWithItem", at = @At("HEAD"), cancellable = true)
    private void simpleskills$renderSpatulaAction(PlayerRenderState playerState,
                                                  FirstPersonHandsAndItemsRenderState renderState,
                                                  float partialTicks, float xRot, InteractionHand hand,
                                                  float attack, ItemStack itemStack, float inverseArmHeight,
                                                  PoseStack poseStack, SubmitNodeCollector collector,
                                                  int lightCoords, CallbackInfo ci) {
        if (renderState.isScoping || itemStack == null || !itemStack.is(FryingPanContent.SPATULA)) return;
        if (!SpatulaClientAnimation.isActive(hand)) return;

        AvatarRenderState avatar = playerState.avatarRenderState;
        if (avatar == null) return;

        boolean isMainHand = hand == InteractionHand.MAIN_HAND;
        HumanoidArm arm = isMainHand ? avatar.mainArm : avatar.mainArm.getOpposite();
        int invert = arm == HumanoidArm.RIGHT ? 1 : -1;
        float t = SpatulaClientAnimation.progress();

        poseStack.pushPose();
        this.simpleskills$applySpatulaArmTransform(poseStack, arm, inverseArmHeight);

        if (SpatulaClientAnimation.isFlipAction()) {
            // Phase 1 (0..0.38): dip forward & under the meat; Phase 2 (0.38..0.72): crisp upward flick;
            // Phase 3 (0.72..1.0): ease dip and pitch smoothly back to rest (zero snap at t = 1.0).
            float dip;
            if (t < 0.38F) {
                dip = Mth.sin((t / 0.38F) * (float) (Math.PI * 0.5));
            } else if (t < 0.72F) {
                dip = 1.0F;
            } else {
                float u = (t - 0.72F) / 0.28F;
                float smooth = u * u * (3.0F - 2.0F * u);
                dip = 1.0F - smooth;
            }
            float flick = t >= 0.35F ? Mth.sin(Mth.clamp((t - 0.35F) / 0.65F, 0.0F, 1.0F) * (float) Math.PI) : 0.0F;
            float env = Mth.sin(t * (float) Math.PI);

            poseStack.translate(
                    invert * (-0.16F * env),
                    -0.12F * dip * (1.0F - flick) + 0.22F * flick,
                    -0.24F * env);
            poseStack.rotateDegrees(Axis.XP, -28.0F * dip + 72.0F * flick);
            poseStack.rotateDegrees(Axis.YP, invert * (18.0F * env));
            poseStack.rotateDegrees(Axis.ZP, invert * (-26.0F * flick));
        } else {
            // Collect action: smooth scoop forward and lift up toward the player.
            float scoop = Mth.sin(t * (float) Math.PI);
            float lift = Mth.sin(Mth.clamp((t - 0.22F) / 0.78F, 0.0F, 1.0F) * (float) Math.PI);

            poseStack.translate(
                    invert * (-0.12F * scoop),
                    -0.06F * scoop + 0.18F * lift,
                    -0.20F * scoop + 0.08F * lift);
            poseStack.rotateDegrees(Axis.XP, -18.0F * scoop + 34.0F * lift);
            poseStack.rotateDegrees(Axis.YP, invert * (14.0F * scoop));
            poseStack.rotateDegrees(Axis.ZP, invert * (-12.0F * lift));
        }

        (isMainHand ? renderState.mainHandRenderState : renderState.offHandRenderState)
                .submit(poseStack, collector, lightCoords, OverlayTexture.NO_OVERLAY, 0);
        poseStack.popPose();
        ci.cancel();
    }
}
