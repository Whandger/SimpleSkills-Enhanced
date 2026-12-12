package com.github.ob_yekt.simpleskills.abyss.client;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

public final class TheWatcherEmissiveLayer
        extends RenderLayer<TheWatcherRenderState, TheWatcherModel> {
    private static final Identifier EMISSIVE = Identifier.fromNamespaceAndPath(
            Simpleskills.MOD_ID, "textures/entity/abyss/the_watcher_emissive.png");

    public TheWatcherEmissiveLayer(RenderLayerParent<TheWatcherRenderState, TheWatcherModel> parent) {
        super(parent);
    }

    @Override
    public void submit(PoseStack poseStack, SubmitNodeCollector collector, int packedLight,
                       TheWatcherRenderState state, float yRot, float xRot) {
        if (state.crimsonGlow <= 0.02F) return;
        int alpha = Mth.clamp(Math.round(state.crimsonGlow * 255.0F), 0, 255);
        int color = (alpha << 24) | 0x00FFFFFF;
        collector.order(1).submitModel(
                this.getParentModel(), state, poseStack,
                RenderTypes.eyes(EMISSIVE), 0xF000F0,
                OverlayTexture.NO_OVERLAY, color, null, state.outlineColor);
    }
}
