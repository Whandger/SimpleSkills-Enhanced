package com.github.ob_yekt.simpleskills.mixin;

import com.github.ob_yekt.simpleskills.imbuement.SwordRunes;
import com.github.ob_yekt.simpleskills.imbuement.anim.FirstPersonBlade;
import com.github.ob_yekt.simpleskills.imbuement.anim.RuneMotionClient;
import com.github.ob_yekt.simpleskills.imbuement.anim.RuneMotionLibrary;
import com.github.ob_yekt.simpleskills.imbuement.anim.RunePose;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;

/**
 * First person: during a rune technique the sword travels along the same sweep its slash trail is drawn
 * from (see {@link FirstPersonBlade}), so blade and trail move as one; techniques without a sweep (stances,
 * dashes) use their first-person keyframes. The vanilla swing and equip bob are held still meanwhile and the
 * other hand is lowered out of the way. While the sword is at rest, its place is measured for the above.
 */
@Mixin(FirstPersonHandsAndItemsRenderer.class)
public abstract class RuneMotionFirstPersonMixin {
    @WrapMethod(method = "submitArmWithItem")
    private void simpleskills$runeTechnique(PlayerRenderState playerState, FirstPersonHandsAndItemsRenderState renderState,
                                            float partialTicks, float xRot, InteractionHand hand, float attack,
                                            ItemStack itemStack, float inverseArmHeight, PoseStack poseStack,
                                            SubmitNodeCollector collector, int lightCoords, Operation<Void> original) {
        Minecraft mc = Minecraft.getInstance();
        RuneMotionClient.Active active = mc.player == null ? null : RuneMotionClient.get(mc.player.getId());
        boolean right = mc.player == null || mc.player.getMainArm() == HumanoidArm.RIGHT;
        if (active == null || renderState.isScoping) {
            boolean measure = mc.player != null && hand == InteractionHand.MAIN_HAND && attack == 0.0F
                    && inverseArmHeight == 0.0F && !renderState.isScoping && SwordRunes.isEligibleSword(itemStack);
            if (measure) FirstPersonBlade.beginMeasure(poseStack.last().pose(), right);
            try {
                original.call(playerState, renderState, partialTicks, xRot, hand, attack, itemStack, inverseArmHeight,
                        poseStack, collector, lightCoords);
            } finally {
                if (measure) FirstPersonBlade.endMeasure();
            }
            return;
        }
        float w = RuneMotionClient.weight(active);
        if (hand != InteractionHand.MAIN_HAND) {
            // Off hand: lowered while the sword works.
            original.call(playerState, renderState, partialTicks, xRot, hand, attack, itemStack,
                    Math.max(inverseArmHeight, 0.75F * w), poseStack, collector, lightCoords);
            return;
        }
        if (RuneMotionClient.localFor(itemStack) == null) {
            original.call(playerState, renderState, partialTicks, xRot, hand, attack, itemStack, inverseArmHeight,
                    poseStack, collector, lightCoords);
            return;
        }
        RuneMotionLibrary.Clip clip = RuneMotionLibrary.clip(active.motion());
        poseStack.pushPose();
        if (clip != null && clip.sweep() != null) {
            FirstPersonBlade.Target target = simpleskills$sweepTarget(active, clip, right, xRot, mc);
            FirstPersonBlade.apply(poseStack, target, right);
        } else {
            simpleskills$keyframes(active, right, w, poseStack);
        }
        original.call(playerState, renderState, partialTicks, xRot, hand, attack * (1.0F - w), itemStack,
                inverseArmHeight * (1.0F - w), poseStack, collector, lightCoords);
        poseStack.popPose();
    }

    /** Where the sword is now: rest, wind-up towards the sweep, the sweep itself, the hold, the return. */
    private static FirstPersonBlade.Target simpleskills$sweepTarget(RuneMotionClient.Active active,
                                                                     RuneMotionLibrary.Clip clip, boolean right,
                                                                     float pitch, Minecraft mc) {
        double eye = mc.player.getEyeHeight();
        float fov = mc.gameRenderer.mainCamera().getFov();
        RuneMotionLibrary.Phase phase = RuneMotionLibrary.phase(clip, active.age(), active.motion().duration());
        FirstPersonBlade.Target from = phase.from() == null ? FirstPersonBlade.rest(right)
                : FirstPersonBlade.along(phase.from(), phase.fromU(), right, pitch, eye, fov);
        if (phase.k() <= 0.0F) return from;
        FirstPersonBlade.Target to = phase.to() == null ? FirstPersonBlade.rest(right)
                : FirstPersonBlade.along(phase.to(), phase.toU(), right, pitch, eye, fov);
        return phase.k() >= 1.0F ? to : FirstPersonBlade.blend(from, to, phase.k());
    }

    /** Stances and dashes: the technique's own first-person keyframes, around the hand. */
    private static void simpleskills$keyframes(RuneMotionClient.Active active, boolean right, float w, PoseStack poseStack) {
        RunePose pose = RuneMotionClient.pose(active);
        float side = right ? 1.0F : -1.0F;
        float px = side * 0.56F;
        float py = -0.52F;
        float pz = -0.72F;
        poseStack.translate(pose.fx() * side * w, pose.fy() * w, pose.fz() * w);
        poseStack.translate(px, py, pz);
        poseStack.rotateDegrees(Axis.YP, -pose.fYaw() * side * w);
        poseStack.rotateDegrees(Axis.XP, pose.fPitch() * w);
        poseStack.rotateDegrees(Axis.ZP, pose.fRoll() * side * w);
        poseStack.translate(-px, -py, -pz);
    }

}
