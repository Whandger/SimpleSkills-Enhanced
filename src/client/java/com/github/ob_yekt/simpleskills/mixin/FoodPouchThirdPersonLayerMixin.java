package com.github.ob_yekt.simpleskills.mixin;

import com.github.ob_yekt.simpleskills.cooking.FoodPouchItem;
import com.github.ob_yekt.simpleskills.cooking.FryingPanContent;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.PlayerItemInHandLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Third-person visual representation when eating from the Food Pouch:
 * renders the actual food item emerging from the pouch in the player's hand.
 */
@Mixin(PlayerItemInHandLayer.class)
public abstract class FoodPouchThirdPersonLayerMixin {
    @Unique
    private final ItemStackRenderState simpleskills$thirdPersonFoodState = new ItemStackRenderState();

    @Inject(method = "submitArmWithItem", at = @At("TAIL"))
    private void simpleskills$renderThirdPersonPouchFood(AvatarRenderState state, ItemStackRenderState itemState,
                                                         ItemStack itemStack, HumanoidArm arm, PoseStack poseStack,
                                                         SubmitNodeCollector collector, int lightCoords, CallbackInfo ci) {
        if (state == null || !state.isUsingItem || itemStack == null
                || !itemStack.is(FryingPanContent.FOOD_POUCH)) {
            return;
        }
        HumanoidArm useArm = state.useItemHand == InteractionHand.MAIN_HAND
                ? state.mainArm : state.mainArm.getOpposite();
        if (arm != useArm) return;

        ItemStack food = FoodPouchItem.findBestEdibleFood(itemStack, null);
        if (food.isEmpty()) return;

        Minecraft client = Minecraft.getInstance();
        this.simpleskills$thirdPersonFoodState.clear();
        client.getItemModelResolver().updateForTopItem(
                this.simpleskills$thirdPersonFoodState, food,
                arm == HumanoidArm.RIGHT ? ItemDisplayContext.THIRD_PERSON_RIGHT_HAND : ItemDisplayContext.THIRD_PERSON_LEFT_HAND,
                client.level, null, 73);

        if (this.simpleskills$thirdPersonFoodState.isEmpty()) return;

        float bob = Mth.abs(Mth.cos(state.ageInTicks * 0.65F)) * 0.04F;
        poseStack.pushPose();
        poseStack.translate(arm == HumanoidArm.RIGHT ? -0.05F : 0.05F, 0.34F - bob, -0.14F);
        poseStack.rotateDegrees(Axis.XP, -80.0F);
        poseStack.scale(0.65F, 0.65F, 0.65F);
        this.simpleskills$thirdPersonFoodState.submit(
                poseStack, collector, lightCoords, OverlayTexture.NO_OVERLAY, 0);
        poseStack.popPose();
    }
}
