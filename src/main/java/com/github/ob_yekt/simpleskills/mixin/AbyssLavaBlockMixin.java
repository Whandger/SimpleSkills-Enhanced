package com.github.ob_yekt.simpleskills.mixin;

import com.github.ob_yekt.simpleskills.abyss.AbyssWorldgen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Prevents vanilla water and lava from flowing or being placed inside the
 * Overworld's Abyss after chunk generation. Non-vanilla fluids are unaffected.
 */
@Mixin(LiquidBlock.class)
public abstract class AbyssLavaBlockMixin {

    @Inject(method = "onPlace", at = @At("HEAD"), cancellable = true)
    private void simpleskills$removeVanillaFluidsFromAbyss(
            BlockState state,
            Level level,
            BlockPos pos,
            BlockState oldState,
            boolean movedByPiston,
            CallbackInfo ci
    ) {
        if (!AbyssWorldgen.isOverworld(level) || !AbyssWorldgen.isAbyssY(pos.getY())) {
            return;
        }

        var fluid = state.getFluidState();
        if (!fluid.is(Fluids.WATER) && !fluid.is(Fluids.LAVA)) {
            return;
        }

        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        ci.cancel();
    }
}
