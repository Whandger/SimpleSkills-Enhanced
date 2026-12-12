package com.github.ob_yekt.simpleskills.mixin;

import com.github.ob_yekt.simpleskills.abyss.CrimsonBlightEffect;
import com.github.ob_yekt.simpleskills.abyss.CrimsonBlightSync;
import java.util.Collection;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Broadcasts Crimson Blight effect changes on any LivingEntity to nearby clients for crystal rendering. */
@Mixin(LivingEntity.class)
public abstract class CrimsonBlightSyncMixin {
    @Inject(method = "onEffectAdded", at = @At("TAIL"))
    private void simpleskills$onBlightAdded(MobEffectInstance effect, Entity source, CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (!self.level().isClientSide() && effect.getEffect().is(CrimsonBlightEffect.ID)) {
            CrimsonBlightSync.broadcast(self, effect.getAmplifier());
        }
    }

    @Inject(method = "onEffectUpdated", at = @At("TAIL"))
    private void simpleskills$onBlightUpdated(MobEffectInstance effect, boolean doRefreshAttributes,
                                              Entity source, CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (!self.level().isClientSide() && effect.getEffect().is(CrimsonBlightEffect.ID)) {
            CrimsonBlightSync.broadcast(self, effect.getAmplifier());
        }
    }

    @Inject(method = "onEffectsRemoved", at = @At("TAIL"))
    private void simpleskills$onBlightRemoved(Collection<MobEffectInstance> effects, CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self.level().isClientSide()) return;
        for (MobEffectInstance effect : effects) {
            if (effect.getEffect().is(CrimsonBlightEffect.ID)) {
                CrimsonBlightSync.broadcast(self, -1);
                return;
            }
        }
    }
}
