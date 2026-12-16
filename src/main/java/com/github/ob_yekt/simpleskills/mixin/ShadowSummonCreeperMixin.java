package com.github.ob_yekt.simpleskills.mixin;

import com.github.ob_yekt.simpleskills.summoning.ShadowSummonAccess;
import com.github.ob_yekt.simpleskills.summoning.ShadowSummonManager;
import net.minecraft.world.entity.monster.Creeper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A sombra creeper que explode some com discard() (não morre), então o evento de morte não roda e a invocação
 * ficava livre na hora. Aqui a explosão conta como a sombra destruída: entra a recarga normal da invocação.
 */
@Mixin(Creeper.class)
public abstract class ShadowSummonCreeperMixin {
    @Inject(method = "explodeCreeper", at = @At("TAIL"))
    private void simpleskills$shadowExploded(CallbackInfo ci) {
        Creeper creeper = (Creeper) (Object) this;
        if (!creeper.level().isClientSide() && creeper instanceof ShadowSummonAccess shadow && shadow.simpleskills$isShadowSummon()) {
            ShadowSummonManager.onShadowDestroyed(creeper);
        }
    }
}
