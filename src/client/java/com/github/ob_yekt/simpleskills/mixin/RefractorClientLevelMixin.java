package com.github.ob_yekt.simpleskills.mixin;

import com.github.ob_yekt.simpleskills.aetherial.RefractorOcclusionRenderer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keeps Refractor depth-occlusion meshes synchronized with block edits under both Vanilla and Sodium. */
@Mixin(ClientLevel.class)
public abstract class RefractorClientLevelMixin {
    @Inject(method = "setBlocksDirty", at = @At("TAIL"))
    private void simpleskills$onClientBlockDirty(BlockPos pos, BlockState oldState, BlockState newState, CallbackInfo ci) {
        RefractorOcclusionRenderer.onBlockChanged(pos, oldState, newState);
    }
}
