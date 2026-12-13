package com.github.ob_yekt.simpleskills.aetherial.client;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

public final class AetherialHarpyEmissiveLayer
        extends RenderLayer<AetherialHarpyRenderState, AetherialHarpyModel> {
    private static final Identifier EMISSIVE = Identifier.fromNamespaceAndPath(
            Simpleskills.MOD_ID, "textures/entity/aetherial/aetherial_harpy_emissive.png");

    public AetherialHarpyEmissiveLayer(RenderLayerParent<AetherialHarpyRenderState, AetherialHarpyModel> parent) {
        super(parent);
    }

    @Override
    public void submit(PoseStack poseStack, SubmitNodeCollector collector, int packedLight,
                       AetherialHarpyRenderState state, float yRot, float xRot) {
        collector.order(1).submitModel(
                this.getParentModel(), state, poseStack,
                RenderTypes.eyes(EMISSIVE), 0xF000F0,
                OverlayTexture.NO_OVERLAY, -1, null, state.outlineColor);
    }
}
