package com.github.ob_yekt.simpleskills.mixin;

import com.github.ob_yekt.simpleskills.summoning.WildMobPowers;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.skeleton.AbstractSkeleton;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Multi Shot and Triple Shot: extra arrows after a powered skeleton's own shot. */
@Mixin(AbstractSkeleton.class)
public abstract class WildMobSkeletonVolleyMixin {
    @Inject(method = "performRangedAttack", at = @At("TAIL"))
    private void simpleskills$wildVolley(LivingEntity target, float power, CallbackInfo ci) {
        WildMobPowers.afterSkeletonShot((AbstractSkeleton) (Object) this, target, false);
    }
}
