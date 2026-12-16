package com.github.ob_yekt.simpleskills.mixin;

import com.github.ob_yekt.simpleskills.summoning.ShadowSummonAccess;
import com.github.ob_yekt.simpleskills.summoning.ShadowSummonBehavior;
import com.github.ob_yekt.simpleskills.summoning.SummoningConfig;
import com.github.ob_yekt.simpleskills.summoning.SummoningManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class ShadowSummonLivingEntityMixin {
    @Inject(method = "dropAllDeathLoot", at = @At("HEAD"), cancellable = true)
    private void simpleskills$noShadowLoot(ServerLevel level, DamageSource source, CallbackInfo ci) {
        if ((Object) this instanceof ShadowSummonAccess shadow && shadow.simpleskills$isShadowSummon()) {
            ci.cancel();
        }
    }

    @Inject(method = "hurtServer", at = @At("HEAD"), cancellable = true)
    private void simpleskills$protectOwnerFromShadowDamage(ServerLevel level, DamageSource source, float amount,
                                                           CallbackInfoReturnable<Boolean> cir) {
        LivingEntity living = (LivingEntity) (Object) this;
        if (!(living instanceof Mob mob) || !(living instanceof ShadowSummonAccess shadow)
                || !shadow.simpleskills$isShadowSummon()) return;
        if (com.github.ob_yekt.simpleskills.summoning.ShadowSummonManager.isFading(mob)) {
            cir.setReturnValue(false); // sombra da legião saindo de cena: não toma dano
            return;
        }
        Entity attacker = source.getEntity();
        if (attacker != null && ShadowSummonBehavior.isFriendlyFire(mob, attacker)) cir.setReturnValue(false);
    }
}
