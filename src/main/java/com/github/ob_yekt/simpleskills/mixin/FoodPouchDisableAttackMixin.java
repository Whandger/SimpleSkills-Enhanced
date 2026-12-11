package com.github.ob_yekt.simpleskills.mixin;

import com.github.ob_yekt.simpleskills.cooking.FryingPanContent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Prevents the Food Pouch from ever attacking entities when left-clicked. */
@Mixin(Player.class)
public abstract class FoodPouchDisableAttackMixin {
    @Inject(method = "attack", at = @At("HEAD"), cancellable = true)
    private void simpleskills$preventPouchAttack(Entity target, CallbackInfo ci) {
        Player player = (Player) (Object) this;
        if (player.getMainHandItem().is(FryingPanContent.FOOD_POUCH)) {
            ci.cancel();
        }
    }
}
