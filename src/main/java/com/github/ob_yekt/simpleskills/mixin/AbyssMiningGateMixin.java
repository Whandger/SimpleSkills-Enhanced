package com.github.ob_yekt.simpleskills.mixin;

import com.github.ob_yekt.simpleskills.abyss.AbyssWorldgen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Prevents lower-tier pickaxes from accumulating any mining progress on Abyss targets.
 * EventHandlers performs the matching authoritative server-side check before a block
 * can actually be removed, so the client progress bar and server validation stay aligned.
 */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class AbyssMiningGateMixin {

    @Inject(
            method = "getDestroyProgress(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)F",
            at = @At("HEAD"),
            cancellable = true
    )
    private void simpleskills$requireNetheriteForAbyss(
            Player player,
            BlockGetter level,
            BlockPos pos,
            CallbackInfoReturnable<Float> cir
    ) {
        if (player == null || !(level instanceof Level world)) return;

        BlockState state = (BlockState) (Object) this;
        if (!AbyssWorldgen.isAbyssMiningTarget(world, pos, state)) return;

        ItemStack heldTool = player.getMainHandItem();
        if (!AbyssWorldgen.isAllowedAbyssPickaxe(heldTool)) {
            cir.setReturnValue(0.0F);
        }
    }
}
