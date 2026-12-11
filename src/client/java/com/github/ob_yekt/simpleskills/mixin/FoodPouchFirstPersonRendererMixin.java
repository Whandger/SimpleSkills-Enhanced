package com.github.ob_yekt.simpleskills.mixin;

import com.github.ob_yekt.simpleskills.cooking.FoodPouchItem;
import com.github.ob_yekt.simpleskills.cooking.FryingPanContent;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Renders the 4-phase first-person eating animation for the Food Pouch:
 * Phase 1 (Retrieve): pouch tilts open and the actual food emerges from the bag.
 * Phase 2 (Bring to Mouth): food glides smoothly toward the player's mouth.
 * Phase 3 (Eating): classic rhythmic Minecraft chewing motion.
 * Phase 4 (Finish): food shrinks into consumption while the pouch returns smoothly.
 */
@Mixin(FirstPersonHandsAndItemsRenderer.class)
public abstract class FoodPouchFirstPersonRendererMixin {
    @Unique
    private final ItemStackRenderState simpleskills$pouchFoodRenderState = new ItemStackRenderState();

    @Invoker("applyItemArmTransform")
    protected abstract void simpleskills$applyPouchArmTransform(
            PoseStack poseStack, HumanoidArm arm, float inverseArmHeight);

    @Inject(method = "submitArmWithItem", at = @At("HEAD"), cancellable = true)
    private void simpleskills$renderFoodPouchEating(PlayerRenderState playerState,
                                                    FirstPersonHandsAndItemsRenderState renderState,
                                                    float partialTicks, float xRot, InteractionHand hand,
                                                    float attack, ItemStack itemStack, float inverseArmHeight,
                                                    PoseStack poseStack, SubmitNodeCollector collector,
                                                    int lightCoords, CallbackInfo ci) {
        if (renderState.isScoping || itemStack == null || !itemStack.is(FryingPanContent.FOOD_POUCH)) return;

        AvatarRenderState avatar = playerState.avatarRenderState;
        if (avatar == null || !avatar.isUsingItem || renderState.useItemRemainingTicks <= 0
                || avatar.useItemHand != hand) {
            return;
        }

        Minecraft client = Minecraft.getInstance();
        LocalPlayer player = client.player;
        if (player == null) return;

        ItemStack foodToEat = FoodPouchItem.findBestEdibleFood(itemStack, player);
        if (foodToEat.isEmpty()) return;

        boolean isMainHand = hand == InteractionHand.MAIN_HAND;
        HumanoidArm arm = isMainHand ? avatar.mainArm : avatar.mainArm.getOpposite();
        int invert = arm == HumanoidArm.RIGHT ? 1 : -1;

        int totalTicks = Math.max(16, isMainHand ? renderState.mainHandUseDuration : renderState.offHandUseDuration);
        float remaining = Math.max(0.0F, renderState.useItemRemainingTicks - partialTicks + 1.0F);
        float elapsed = Mth.clamp(totalTicks - remaining, 0.0F, totalTicks);
        float p = Mth.clamp(elapsed / (float) totalTicks, 0.0F, 1.0F);

        // --- 1. Render the Food Pouch reacting & settling gently to the side ---
        poseStack.pushPose();
        this.simpleskills$applyPouchArmTransform(poseStack, arm, inverseArmHeight);

        float pouchLower;
        float pouchTilt;
        if (p < 0.24F) {
            // Phase 1: subtle opening dip & tilt toward the player
            float u = p / 0.24F;
            float ease = Mth.sin(u * (float) (Math.PI * 0.5));
            pouchLower = -0.06F * ease;
            pouchTilt = 18.0F * ease;
        } else if (p < 0.88F) {
            // Phase 2 & 3: pouch rests calmly lower in view while eating
            float u = Mth.clamp((p - 0.24F) / 0.20F, 0.0F, 1.0F);
            pouchLower = Mth.lerp(u, -0.06F, -0.22F);
            pouchTilt = Mth.lerp(u, 18.0F, 8.0F);
        } else {
            // Phase 4: pouch returns smoothly to normal resting pose
            float u = (p - 0.88F) / 0.12F;
            float smooth = u * u * (3.0F - 2.0F * u);
            pouchLower = Mth.lerp(smooth, -0.22F, 0.0F);
            pouchTilt = Mth.lerp(smooth, 8.0F, 0.0F);
        }

        poseStack.translate(invert * 0.04F * Math.abs(pouchLower), pouchLower, 0.03F);
        poseStack.rotateDegrees(Axis.XP, pouchTilt);
        poseStack.rotateDegrees(Axis.ZP, invert * (-pouchTilt * 0.35F));
        (isMainHand ? renderState.mainHandRenderState : renderState.offHandRenderState)
                .submit(poseStack, collector, lightCoords, OverlayTexture.NO_OVERLAY, 0);
        poseStack.popPose();

        // --- 2. Render the actual food item emerging from the pouch & moving to mouth ---
        ItemDisplayContext displayCtx = arm == HumanoidArm.RIGHT
                ? ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                : ItemDisplayContext.FIRST_PERSON_LEFT_HAND;
        this.simpleskills$pouchFoodRenderState.clear();
        client.getItemModelResolver().updateForTopItem(
                this.simpleskills$pouchFoodRenderState, foodToEat, displayCtx,
                player.level(), player, player.getId() + 31);

        if (!this.simpleskills$pouchFoodRenderState.isEmpty()) {
            poseStack.pushPose();
            this.simpleskills$applyPouchArmTransform(poseStack, arm, inverseArmHeight);

            float fx, fy, fz, fScale, fRotX, fRotY, fRotZ;
            if (p < 0.24F) {
                // Phase 1 — Retrieve: emerge from the pouch drawstring mouth
                float u = p / 0.24F;
                float ease = 1.0F - (1.0F - u) * (1.0F - u);
                fx = invert * Mth.lerp(ease, 0.0F, -0.06F);
                fy = Mth.lerp(ease, -0.04F, 0.15F);
                fz = Mth.lerp(ease, 0.02F, -0.05F);
                fScale = Mth.lerp(ease, 0.18F, 0.62F);
                fRotX = Mth.lerp(ease, -10.0F, 6.0F);
                fRotY = invert * Mth.lerp(ease, 0.0F, 24.0F);
                fRotZ = invert * Mth.lerp(ease, 0.0F, 12.0F);
            } else if (p < 0.44F) {
                // Phase 2 — Bring to Mouth: cubic ease-in-out glide to eating pose
                float u = (p - 0.24F) / 0.20F;
                float ease = u < 0.5F ? 2.0F * u * u : 1.0F - (float) Math.pow(-2.0F * u + 2.0F, 2.0) * 0.5F;
                fx = invert * Mth.lerp(ease, -0.06F, -0.34F);
                fy = Mth.lerp(ease, 0.15F, 0.24F);
                fz = Mth.lerp(ease, -0.05F, 0.12F);
                fScale = Mth.lerp(ease, 0.62F, 0.88F);
                fRotX = Mth.lerp(ease, 6.0F, 14.0F);
                fRotY = invert * Mth.lerp(ease, 24.0F, 78.0F);
                fRotZ = invert * Mth.lerp(ease, 12.0F, 26.0F);
            } else if (p < 0.90F) {
                // Phase 3 — Eating: familiar Minecraft chewing bob near the mouth
                float chewBob = Mth.abs(Mth.cos(remaining / 4.0F * (float) Math.PI)) * 0.085F;
                float chewTilt = Mth.sin(remaining / 4.0F * (float) Math.PI) * 5.0F;
                fx = invert * -0.34F;
                fy = 0.24F - chewBob;
                fz = 0.12F;
                fScale = 0.88F;
                fRotX = 14.0F + chewTilt;
                fRotY = invert * 78.0F;
                fRotZ = invert * (26.0F + chewTilt * 0.6F);
            } else {
                // Phase 4 — Finish: shrink cleanly into consumption
                float u = (p - 0.90F) / 0.10F;
                float inv = 1.0F - u;
                fx = invert * -0.36F;
                fy = 0.20F - u * 0.05F;
                fz = 0.14F;
                fScale = 0.88F * inv * inv;
                fRotX = 14.0F;
                fRotY = invert * 78.0F;
                fRotZ = invert * 26.0F;
            }

            if (fScale > 0.02F) {
                poseStack.translate(fx, fy, fz);
                poseStack.rotateDegrees(Axis.YP, fRotY);
                poseStack.rotateDegrees(Axis.XP, fRotX);
                poseStack.rotateDegrees(Axis.ZP, fRotZ);
                poseStack.scale(fScale, fScale, fScale);
                this.simpleskills$pouchFoodRenderState.submit(
                        poseStack, collector, lightCoords, OverlayTexture.NO_OVERLAY, 0);
            }
            poseStack.popPose();
        }

        ci.cancel();
    }
}
