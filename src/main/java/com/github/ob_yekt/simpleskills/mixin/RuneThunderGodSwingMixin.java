package com.github.ob_yekt.simpleskills.mixin;

import com.github.ob_yekt.simpleskills.imbuement.RunicAbilities;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.component.SwingAnimation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Thunder God: every sword swing of a charged player throws an electric slash (server side, seen by all). */
@Mixin(LivingEntity.class)
public abstract class RuneThunderGodSwingMixin {
    @Inject(method = "swing(Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/item/component/SwingAnimation;Z)Z",
            at = @At("HEAD"))
    private void simpleskills$thunderGodSlash(InteractionHand hand, SwingAnimation animation, boolean updateSelf,
                                              CallbackInfoReturnable<Boolean> cir) {
        if (hand == InteractionHand.MAIN_HAND && (Object) this instanceof ServerPlayer player) {
            RunicAbilities.onSwing(player);
        }
    }
}
