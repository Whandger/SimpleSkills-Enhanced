package com.github.ob_yekt.simpleskills.mixin;

import com.github.ob_yekt.simpleskills.abyss.AbyssWorldgen;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.material.Fluids;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Prevents vanilla water and lava aquifer results from being written into the
 * Abyss. This closes the source of most ceiling leaks: aquifers can still use
 * water as the Overworld's default fluid, but their result is replaced with air
 * inside the Abyss band only.
 */
@Mixin(Aquifer.NoiseBasedAquifer.class)
public abstract class AbyssAquiferMixin {

    @Inject(method = "computeSubstance", at = @At("RETURN"), cancellable = true)
    private void simpleskills$removeVanillaFluidsFromAbyss(
            int blockX,
            int blockY,
            int blockZ,
            double density,
            CallbackInfoReturnable<BlockState> cir
    ) {
        if (!AbyssWorldgen.isAbyssY(blockY)) {
            return;
        }

        BlockState generatedState = cir.getReturnValue();
        if (generatedState == null) {
            return;
        }

        var fluid = generatedState.getFluidState();
        if (fluid.is(Fluids.WATER) || fluid.is(Fluids.LAVA)) {
            cir.setReturnValue(Blocks.AIR.defaultBlockState());
        }
    }
}
