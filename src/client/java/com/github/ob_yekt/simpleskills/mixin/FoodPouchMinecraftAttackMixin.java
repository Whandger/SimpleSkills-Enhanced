package com.github.ob_yekt.simpleskills.mixin;

import com.github.ob_yekt.simpleskills.cooking.FryingPanContent;
import com.github.ob_yekt.simpleskills.cooking.OpenFoodPouchPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Intercepts left-click while holding the Food Pouch so it opens the pouch UI
 * without attacking entities, breaking blocks, or repeatedly triggering while held.
 */
@Mixin(Minecraft.class)
public abstract class FoodPouchMinecraftAttackMixin {
    @Unique
    private long simpleskills$lastPouchOpenNanos;

    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void simpleskills$openFoodPouchOnLeftClick(CallbackInfoReturnable<Boolean> cir) {
        Minecraft client = (Minecraft) (Object) this;
        LocalPlayer player = client.player;
        if (player == null || !player.isAlive() || player.isSpectator()
                || client.gui.screen() != null
                || !player.getMainHandItem().is(FryingPanContent.FOOD_POUCH)) {
            return;
        }

        // Prevent rapid double-triggers while clicking or right after closing
        long now = System.nanoTime();
        if (now - this.simpleskills$lastPouchOpenNanos >= 200_000_000L) {
            this.simpleskills$lastPouchOpenNanos = now;
            if (ClientPlayNetworking.canSend(OpenFoodPouchPayload.TYPE)) {
                ClientPlayNetworking.send(OpenFoodPouchPayload.INSTANCE);
            }
        }
        cir.setReturnValue(false);
    }

    @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
    private void simpleskills$blockMiningWithFoodPouch(boolean down, CallbackInfo ci) {
        Minecraft client = (Minecraft) (Object) this;
        LocalPlayer player = client.player;
        if (down && player != null && client.gui.screen() == null
                && player.getMainHandItem().is(FryingPanContent.FOOD_POUCH)) {
            if (client.gameMode != null) {
                client.gameMode.stopDestroyBlock();
            }
            ci.cancel();
        }
    }
}
