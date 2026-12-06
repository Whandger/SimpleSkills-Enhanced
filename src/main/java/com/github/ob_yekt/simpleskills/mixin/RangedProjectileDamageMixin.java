
package com.github.ob_yekt.simpleskills.mixin;

import com.github.ob_yekt.simpleskills.Ranged;
import com.github.ob_yekt.simpleskills.managers.EquipmentLevelManager;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(LivingEntity.class)
public abstract class RangedProjectileDamageMixin {

    @ModifyVariable(
            method = "hurtServer",
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 0
    )
    private float simpleskills$applyRangedDamageBonus(
            float damage,
            @Local(argsOnly = true) DamageSource source
    ) {
        // Ignore invalid damage values.
        if (damage <= 0.0F) {
            return damage;
        }

        // Bows/crossbows and thrown tridents use the Ranged profession.
        if (!(source.getDirectEntity() instanceof Projectile projectile)
                || (!(projectile instanceof AbstractArrow)
                    && !(projectile instanceof ThrownTrident)
                    && !(projectile instanceof FireworkRocketEntity))) {
            return damage;
        }

        if (!(projectile.getOwner() instanceof ServerPlayer player)) {
            return damage;
        }

        float multiplier = Ranged.getDamageMultiplier(player.getUUID());
        if (projectile instanceof AbstractArrow || projectile instanceof FireworkRocketEntity) {
            multiplier *= (float) com.github.ob_yekt.simpleskills.crafting.CraftingEquipmentManager
                    .getProjectileDamageMultiplier(projectile, (LivingEntity) (Object) this);
        }
        multiplier *= EquipmentLevelManager.getProjectileDamageMultiplier(projectile);

        if (com.github.ob_yekt.simpleskills.DefenseCombat.hasCounterMastery(player)) {
            multiplier *= com.github.ob_yekt.simpleskills.DefenseCombat.COUNTER_DAMAGE_MULTIPLIER;
        }

        return damage * multiplier;
    }
}
