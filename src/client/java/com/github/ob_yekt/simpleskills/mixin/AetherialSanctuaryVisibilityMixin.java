package com.github.ob_yekt.simpleskills.mixin;

import com.github.ob_yekt.simpleskills.aetherial.RefractorOcclusionRenderer;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.renderpearl.api.commands.RenderPass;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.level.BlockOutlineRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.phys.Vec3;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Integrates the hardware depth-mask pre-pass for {@code RefractorBlock} directly into
 * Minecraft 26.3's {@link LevelRenderer} pipeline:
 * <ul>
 *   <li>Prepares GPU vertex buffers & index buffer sizing right before the main RenderPass opens.</li>
 *   <li>Writes depth-only ({@code writeMask = 0, depthWrite = true}) before opaque terrain, entities,
 *       block entities, particles, classic translucency, and Wavelet OIT.</li>
 *   <li>Suppresses Refractor selection wireframes unless holding a Refractor Block, and strips
 *       depth-ignoring glowing outlines / see-through nametags on entities occluded behind Refractor blocks.</li>
 * </ul>
 */
@Mixin(LevelRenderer.class)
public abstract class AetherialSanctuaryVisibilityMixin {
    @Shadow
    @Final
    private LevelRenderState levelRenderState;

    @Inject(method = "prepareTranslucents", at = @At("HEAD"))
    private void simpleskills$prepareRefractorOcclusion(CallbackInfo ci) {
        RefractorOcclusionRenderer.prepareFrame(this.levelRenderState.cameraRenderState);
    }

    @Inject(method = "executeSolid", at = @At("HEAD"))
    private void simpleskills$renderRefractorDepthMask(
            ChunkSectionsToRender chunkSectionsToRender,
            FeatureRenderDispatcher.PreparedFrame featureFrame,
            RenderPass renderPass,
            CallbackInfo ci) {
        RefractorOcclusionRenderer.renderDepthMask(renderPass, this.levelRenderState.cameraRenderState);
    }

    @ModifyExpressionValue(
            method = "submitBlockOutline",
            at = @At(value = "FIELD",
                    target = "Lnet/minecraft/client/renderer/state/level/LevelRenderState;blockOutlineRenderState:Lnet/minecraft/client/renderer/state/level/BlockOutlineRenderState;",
                    opcode = Opcodes.GETFIELD))
    private BlockOutlineRenderState simpleskills$filterRefractorOutline(BlockOutlineRenderState original) {
        if (original == null) return null;
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return original;
        return RefractorOcclusionRenderer.shouldSuppressBlockOutline(level, original.pos()) ? null : original;
    }

    @ModifyExpressionValue(
            method = "submitEntities",
            at = @At(value = "FIELD",
                    target = "Lnet/minecraft/client/renderer/state/level/LevelRenderState;entityRenderStates:Ljava/util/List;",
                    opcode = Opcodes.GETFIELD))
    private List<EntityRenderState> simpleskills$stripOccludedEntityOverlays(List<EntityRenderState> original) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || original.isEmpty()) return original;
        Vec3 camPos = this.levelRenderState.cameraRenderState.pos;
        for (int i = 0; i < original.size(); i++) {
            EntityRenderState state = original.get(i);
            // Normal entity meshes are hardware depth-occluded by the Refractor depth mask;
            // only depth-ignoring overlays (glowing outline & see-through nametags) need stripping.
            if (state.outlineColor == 0 && state.nameTag == null) continue;
            double midY = state.y + Math.max(0.5, state.boundingBoxHeight * 0.5);
            if (RefractorOcclusionRenderer.isOverlayOccluded(level, camPos, state.x, midY, state.z)) {
                state.outlineColor = 0;
                state.nameTag = null;
            }
        }
        return original;
    }

    @Inject(method = "resetLevelRenderData", at = @At("TAIL"))
    private void simpleskills$clearRefractorOnReset(CallbackInfo ci) {
        RefractorOcclusionRenderer.clear();
    }

    @Inject(method = "invalidateCompiledGeometry", at = @At("HEAD"))
    private void simpleskills$rescanRefractorOnRecompile(CallbackInfo ci) {
        RefractorOcclusionRenderer.requestLoadedChunkRescan();
    }

    @Inject(method = "close", at = @At("HEAD"))
    private void simpleskills$closeRefractorBuffers(CallbackInfo ci) {
        RefractorOcclusionRenderer.clear();
    }
}
