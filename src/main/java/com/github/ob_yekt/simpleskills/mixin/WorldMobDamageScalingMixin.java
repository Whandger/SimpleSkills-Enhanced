package com.github.ob_yekt.simpleskills.mixin;

import com.github.ob_yekt.simpleskills.summoning.ShadowTier;
import com.github.ob_yekt.simpleskills.summoning.WildMobPowers;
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
        if (damage <= 0.0F) return damage;
        // Mob powers: More Damage / Giant double what the attacker deals; defensive powers cut what the mob takes.
        float scaled = damage * WildMobPowers.outgoingMultiplier(source.getEntity())
                * WildMobPowers.incomingMultiplier((LivingEntity) (Object) this, source);
        if (!(source.getEntity() instanceof Mob attacker)
                || !(attacker instanceof WorldMobVariantAccess variant)) return scaled;
        int level = variant.simpleskills$wildLevel();
        if (level <= 0) return scaled;
        boolean specialAttack = source.is(DamageTypeTags.IS_PROJECTILE)
                || source.is(DamageTypeTags.IS_EXPLOSION)
                || source.is(DamageTypes.SONIC_BOOM);
        if (!specialAttack || !com.github.ob_yekt.simpleskills.managers.ConfigManager.isWorldDangerEnabled()) return scaled;
        int tierOrdinal = variant.simpleskills$wildTierOrdinal();
        ShadowTier tier = tierOrdinal >= 0 && tierOrdinal < ShadowTier.values().length
                ? ShadowTier.values()[tierOrdinal] : ShadowTier.COMMON;
        return (float) (scaled * WorldMobScaling.damageStatMultiplier(level, tier));
    }
}
