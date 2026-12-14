package com.github.ob_yekt.simpleskills.mixin;

import com.github.ob_yekt.simpleskills.prayer.grimoire.GrimoireRunes;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Terceira pessoa: com o Grimório na mão principal o braço fica erguido à frente do peito, como quem
 * lê o livro aberto (o modelo 3D do item é ajustado para essa pose em spell_grimoire*_3d.json).
 */
@Mixin(PlayerModel.class)
public abstract class GrimoirePlayerModelMixin {
    @Inject(method = "setupAnim", at = @At("TAIL"))
    private void simpleskills$holdGrimoire(AvatarRenderState state, CallbackInfo ci) {
        if (state == null || !GrimoireRunes.isGrimoire(state.getMainHandItemStack())) return;
        PlayerModel model = (PlayerModel) (Object) this;
        boolean right = state.mainArm == HumanoidArm.RIGHT;
        ModelPart arm = right ? model.rightArm : model.leftArm;
        float swing = Mth.sin(state.swingAnimation * Mth.PI);
        float bob = Mth.cos(state.walkAnimationPos * 0.6662F) * 0.06F * Math.min(1.0F, state.walkAnimationSpeed);
        arm.xRot = -0.95F - swing * 0.45F + bob;
        arm.yRot = right ? -0.30F : 0.30F;
        arm.zRot = 0.0F;
    }
}
