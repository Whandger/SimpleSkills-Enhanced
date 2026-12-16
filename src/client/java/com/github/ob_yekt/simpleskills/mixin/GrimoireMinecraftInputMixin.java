package com.github.ob_yekt.simpleskills.mixin;

import com.github.ob_yekt.simpleskills.prayer.GrimoireClient;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Com o Grimório na mão principal (e nenhuma tela aberta): clique esquerdo abre o menu de magias
 * que já existe, clique direito conjura a magia da página. Sem o grimório, nada muda.
 */
@Mixin(Minecraft.class)
public abstract class GrimoireMinecraftInputMixin {
    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void simpleskills$grimoireLeftClick(CallbackInfoReturnable<Boolean> cir) {
        if (com.github.ob_yekt.simpleskills.summoning.ShadowStaffClient.isActive()) {
            com.github.ob_yekt.simpleskills.summoning.ShadowStaffClient.onAttack();
            cir.setReturnValue(false);
            return;
        }
        if (!GrimoireClient.isActive()) return;
        GrimoireClient.onAttack();
        cir.setReturnValue(false);
    }

    @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
    private void simpleskills$grimoireNoMining(boolean down, CallbackInfo ci) {
        if (!down || !GrimoireClient.isActive()
                && !com.github.ob_yekt.simpleskills.summoning.ShadowStaffClient.isActive()) return;
        Minecraft client = (Minecraft) (Object) this;
        if (client.gameMode != null) client.gameMode.stopDestroyBlock();
        ci.cancel();
    }

    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void simpleskills$grimoireRightClick(CallbackInfo ci) {
        if (com.github.ob_yekt.simpleskills.summoning.ShadowStaffClient.isActive()) {
            com.github.ob_yekt.simpleskills.summoning.ShadowStaffClient.onUse();
            ci.cancel();
            return;
        }
        if (!GrimoireClient.isActive()) return;
        GrimoireClient.onUse();
        ci.cancel();
    }

    /** O Grimório não vai para a mão secundária: a tecla de trocar de mão é ignorada com ele na mão. */
    @Inject(method = "handleKeybinds", at = @At("HEAD"))
    private void simpleskills$grimoireNoOffhandSwap(CallbackInfo ci) {
        Minecraft client = (Minecraft) (Object) this;
        if (client.player == null || !com.github.ob_yekt.simpleskills.prayer.grimoire.GrimoireRunes
                .isGrimoire(client.player.getMainHandItem())
                && !com.github.ob_yekt.simpleskills.summoning.ShadowStaffItem.isStaff(client.player.getMainHandItem())) return;
        while (client.options.keySwapOffhand.consumeClick()) {
            // descarta
        }
    }
}
