package com.github.ob_yekt.simpleskills.mixin;

import com.github.ob_yekt.simpleskills.prayer.GrimoireBookRenderer;
import com.github.ob_yekt.simpleskills.prayer.grimoire.GrimoireRunes;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Grimório na mão principal: em vez do item achatado, o livro aberto segurado pela mão (layout da concept art). */
@Mixin(FirstPersonHandsAndItemsRenderer.class)
public abstract class GrimoireFirstPersonRendererMixin {
    @Invoker("renderPlayerArm")
    protected abstract void simpleskills$renderGrimoireArm(PoseStack poseStack, SubmitNodeCollector collector, int lightCoords,
                                                          float inverseArmHeight, float attackValue, HumanoidArm arm,
                                                          PlayerRenderState playerState);

    @Inject(method = "submitArmWithItem", at = @At("HEAD"), cancellable = true)
    private void simpleskills$renderOpenGrimoire(PlayerRenderState playerState, FirstPersonHandsAndItemsRenderState renderState,
                                                 float partialTicks, float xRot, InteractionHand hand, float attack,
                                                 ItemStack itemStack, float inverseArmHeight, PoseStack poseStack,
                                                 SubmitNodeCollector collector, int lightCoords, CallbackInfo ci) {
        if (renderState.isScoping || hand != InteractionHand.MAIN_HAND || !GrimoireRunes.isGrimoire(itemStack)) return;
        AvatarRenderState avatar = playerState.avatarRenderState;
        if (avatar == null) return;
        HumanoidArm arm = avatar.mainArm;
        float invert = arm == HumanoidArm.RIGHT ? 1.0F : -1.0F;

        poseStack.pushPose();
        poseStack.translate(invert * 0.125F, -0.125F, 0.0F);
        if (!avatar.isInvisible) {
            // mesmo braço do mapa de uma mão: a mão segura a página direita por baixo
            poseStack.pushPose();
            poseStack.rotateDegrees(Axis.ZP, invert * 10.0F);
            this.simpleskills$renderGrimoireArm(poseStack, collector, lightCoords, inverseArmHeight, attack, arm, playerState);
            poseStack.popPose();
        }
        GrimoireBookRenderer.submit(poseStack, collector, itemStack, arm, inverseArmHeight, attack, lightCoords, partialTicks);
        poseStack.popPose();
        ci.cancel();
    }
}
