package com.github.ob_yekt.simpleskills.mixin;

import com.github.ob_yekt.simpleskills.crafting.TranscendentAbilities;
import com.github.ob_yekt.simpleskills.managers.EquipmentLevelManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Adds the server-side impact effect for Transcendent crossbow bolts. */
@Mixin(Projectile.class)
public abstract class TranscendentProjectileMixin {
    @Inject(method = "onHit", at = @At("TAIL"))
    private void simpleskills$transcendentImpact(HitResult result, CallbackInfo ci) {
        TranscendentAbilities.onProjectileImpact((Projectile) (Object) this, result);
    }
    @Inject(method = "tick()V", at = @At("HEAD"))
    private void simpleskills$registerThrownTridentAffixes(CallbackInfo ci) {
        Projectile projectile = (Projectile) (Object) this;
        if (projectile instanceof net.minecraft.world.entity.projectile.arrow.ThrownTrident trident) {
            com.github.ob_yekt.simpleskills.crafting.CraftingEquipmentManager
                    .registerThrownTridentDamageBonus(trident);
            if (trident.getOwner() instanceof ServerPlayer player) {
                EquipmentLevelManager.registerProjectilePenalty(trident, player, trident.getWeaponItem());
            }
        }
    }

}

