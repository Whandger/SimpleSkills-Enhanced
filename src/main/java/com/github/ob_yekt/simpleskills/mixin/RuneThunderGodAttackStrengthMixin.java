package com.github.ob_yekt.simpleskills.mixin;

import com.github.ob_yekt.simpleskills.imbuement.RunicLightningState;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Thunder God: while it runs, a sword in the main hand is always fully charged, so attacks follow one
 * another without the weapon's recovery. Nothing is written to the attributes; the normal cooldown is back
 * as soon as the rune's time ends or the sword leaves the hand.
 */
@Mixin(Player.class)
public abstract class RuneThunderGodAttackStrengthMixin {
    @Inject(method = "getAttackStrengthScale", at = @At("HEAD"), cancellable = true)
    private void simpleskills$thunderGod(float partialTick, CallbackInfoReturnable<Float> cir) {
        if (RunicLightningState.noAttackCooldown((Player) (Object) this)) cir.setReturnValue(1.0F);
    }
}
