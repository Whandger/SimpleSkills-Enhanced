package com.github.ob_yekt.simpleskills.mixin;

import com.github.ob_yekt.simpleskills.imbuement.RunicLightningState;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Thunder God: while it runs, the sword's blows sound and look like the rune, not like a vanilla attack.
 * The vanilla attack sounds, the sweep particle and the crit and damage-heart particles are left out (the
 * rune's own electric slash and its own sound are sent for every swing instead). Damage, knockback, sweep
 * damage and enchantment effects are untouched.
 */
@Mixin(Player.class)
public abstract class RuneThunderGodAttackFeedbackMixin {
    @Inject(method = "playServerSideSound", at = @At("HEAD"), cancellable = true)
    private void simpleskills$runeAttackSound(SoundEvent sound, CallbackInfo ci) {
        if (RunicLightningState.noAttackCooldown((Player) (Object) this)) ci.cancel();
    }

    @WrapOperation(method = "attackVisualEffects", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;crit(Lnet/minecraft/world/entity/Entity;)V"))
    private void simpleskills$runeCrit(Player self, Entity target, Operation<Void> original) {
        if (!RunicLightningState.noAttackCooldown(self)) original.call(self, target);
    }

    @WrapOperation(method = "attackVisualEffects", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Player;magicCrit(Lnet/minecraft/world/entity/Entity;)V"))
    private void simpleskills$runeMagicCrit(Player self, Entity target, Operation<Void> original) {
        if (!RunicLightningState.noAttackCooldown(self)) original.call(self, target);
    }

    @WrapOperation(method = {"doSweepAttack", "damageStatsAndHearts"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;sendParticles(Lnet/minecraft/core/particles/ParticleOptions;DDDIDDDD)I"))
    private int simpleskills$runeAttackParticles(ServerLevel level, ParticleOptions particle, double x, double y, double z,
                                                 int count, double dx, double dy, double dz, double speed,
                                                 Operation<Integer> original) {
        if (RunicLightningState.noAttackCooldown((Player) (Object) this)) return 0;
        return original.call(level, particle, x, y, z, count, dx, dy, dz, speed);
    }
}
