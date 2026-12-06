package com.github.ob_yekt.simpleskills.mixin;

import com.github.ob_yekt.simpleskills.TreeFeller;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Makes the first log's mining progress represent the combined work of the connected tree.
 * The same calculation runs on the client and server so the visible progress and server-side
 * break validation stay aligned.
 */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class TreeFellerBreakProgressMixin {

    @Inject(
            method = "getDestroyProgress(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)F",
            at = @At("RETURN"),
            cancellable = true
    )
    private void simpleskills$includeConnectedTreeWork(
            Player player,
            BlockGetter level,
            BlockPos pos,
            CallbackInfoReturnable<Float> cir
    ) {
        if (cir.getReturnValueF() <= 0.0F) return;

        BlockState state = (BlockState) (Object) this;
        float multiplier = TreeFeller.getBreakProgressMultiplier(player, level, pos, state);
        if (multiplier < 1.0F) {
            cir.setReturnValue(cir.getReturnValueF() * multiplier);
        }
    }
}
