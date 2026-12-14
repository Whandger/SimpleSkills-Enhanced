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
    @Unique private float simpleskills$healthBeforeHit;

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
        simpleskills$healthBeforeHit = living.getHealth();
    }

    @Inject(method = "hurtServer", at = @At("RETURN"))
    private void simpleskills$creditNativeShadowHits(ServerLevel level, DamageSource source, float amount,
                                                      CallbackInfoReturnable<Boolean> cir) {
        LivingEntity victim = (LivingEntity) (Object) this;
        if (!Boolean.TRUE.equals(cir.getReturnValue()) || simpleskills$healthBeforeHit <= 0.0F) return;
        Entity attacker = source.getEntity();
        if (!(attacker instanceof Mob mob) || !(attacker instanceof ShadowSummonAccess shadow)
                || !shadow.simpleskills$isShadowSummon()
                || attacker instanceof com.github.ob_yekt.simpleskills.summoning.ShadowSummonEntity) return;
        float dealt = Math.max(0.0F, simpleskills$healthBeforeHit - Math.max(0.0F, victim.getHealth()));
        simpleskills$healthBeforeHit = 0.0F;
        if (dealt <= 0.0F) return;
        if (shadow.simpleskills$lifesteal()) mob.heal((float) (dealt * SummoningConfig.lifestealFraction));
        SummoningManager.onShadowHit(shadow, victim, dealt);
    }
}
