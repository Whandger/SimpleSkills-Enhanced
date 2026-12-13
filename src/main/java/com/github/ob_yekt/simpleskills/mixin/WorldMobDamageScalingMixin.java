package com.github.ob_yekt.simpleskills.mixin;

import com.github.ob_yekt.simpleskills.summoning.ShadowTier;
import com.github.ob_yekt.simpleskills.summoning.WorldMobScaling;
import com.github.ob_yekt.simpleskills.summoning.WorldMobVariantAccess;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Scales mob-owned projectile, explosion and Warden sonic boom damage with natural variant stats. */
@Mixin(LivingEntity.class)
public abstract class WorldMobDamageScalingMixin {
    @ModifyVariable(method = "hurtServer", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private float simpleskills$scaleWorldMobSpecialDamage(float damage,
                                                            @Local(argsOnly = true) DamageSource source) {
        if (damage <= 0.0F || !(source.getEntity() instanceof Mob attacker)
                || !(attacker instanceof WorldMobVariantAccess variant)) return damage;
        int level = variant.simpleskills$wildLevel();
        if (level <= 0) return damage;
        boolean specialAttack = source.is(DamageTypeTags.IS_PROJECTILE)
                || source.is(DamageTypeTags.IS_EXPLOSION)
                || source.is(DamageTypes.SONIC_BOOM);
        if (!specialAttack) return damage;
        int tierOrdinal = variant.simpleskills$wildTierOrdinal();
        ShadowTier tier = tierOrdinal >= 0 && tierOrdinal < ShadowTier.values().length
                ? ShadowTier.values()[tierOrdinal] : ShadowTier.COMMON;
        return (float) (damage * WorldMobScaling.damageStatMultiplier(level, tier));
    }
}
