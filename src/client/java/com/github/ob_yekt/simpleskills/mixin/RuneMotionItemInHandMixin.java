package com.github.ob_yekt.simpleskills.mixin;

import com.github.ob_yekt.simpleskills.imbuement.SwordRunes;
import com.github.ob_yekt.simpleskills.imbuement.anim.RuneMotionClient;
import com.github.ob_yekt.simpleskills.imbuement.anim.RunePose;
import com.github.ob_yekt.simpleskills.imbuement.anim.ThirdPersonBlade;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Third person: turns the sword inside the hand during rune techniques, around the hand itself. With a
 * sweep, the grip solved by {@link ThirdPersonBlade} lays the blade along it; stances use their keyframes.
 * Every runed sword drawn in a hand is also measured, so the solver knows how the item sits there.
 */
@Mixin(ItemInHandLayer.class)
public abstract class RuneMotionItemInHandMixin {
    @Inject(method = "submitArmWithItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/item/ItemStackRenderState;submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;III)V"))
    private void simpleskills$runeGrip(ArmedEntityRenderState state, ItemStackRenderState itemState, ItemStack itemStack,
                                       HumanoidArm arm, PoseStack poseStack, SubmitNodeCollector collector,
                                       int lightCoords, CallbackInfo ci) {
        if (!(state instanceof AvatarRenderState avatar) || avatar.mainArm != arm
                || !SwordRunes.isEligibleSword(itemStack)) return;
        RuneMotionClient.Active active = RuneMotionClient.get(avatar.id);
        if (active != null) {
            Quaternionf solved = ThirdPersonBlade.grip(avatar.id);
            if (solved != null) {
                poseStack.rotate(solved);
            } else {
                float w = RuneMotionClient.weight(active);
                RunePose pose = RuneMotionClient.pose(active);
                float side = arm == HumanoidArm.RIGHT ? 1.0F : -1.0F;
                poseStack.rotateDegrees(Axis.XP, pose.gripPitch() * w);
                poseStack.rotateDegrees(Axis.YP, pose.gripRoll() * side * w);
            }
        }
        ThirdPersonBlade.beginMeasure(poseStack.last().pose());
    }
}
