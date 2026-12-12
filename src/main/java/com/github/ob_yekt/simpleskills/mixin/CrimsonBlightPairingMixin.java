package com.github.ob_yekt.simpleskills.mixin;

import com.github.ob_yekt.simpleskills.abyss.CrimsonBlightSync;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Sends active Crimson Blight state whenever a player begins tracking an already-affected mob or player. */
@Mixin(ServerEntity.class)
public abstract class CrimsonBlightPairingMixin {
    @Shadow
    @Final
    private Entity entity;

    @Inject(method = "addPairing", at = @At("TAIL"))
    private void simpleskills$syncCrimsonBlightOnTrack(ServerPlayer player, CallbackInfo ci) {
        CrimsonBlightSync.sendCurrentToPlayer(this.entity, player);
    }
}
