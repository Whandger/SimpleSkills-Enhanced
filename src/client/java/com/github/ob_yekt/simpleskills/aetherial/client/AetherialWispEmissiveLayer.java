package com.github.ob_yekt.simpleskills.aetherial.client;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

public final class AetherialWispEmissiveLayer
        extends RenderLayer<AetherialWispRenderState, AetherialWispModel> {
    private static final Identifier[] EMISSIVE_TEXTURES = {
            Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "textures/entity/aetherial/aetherial_wisp_holy_emissive.png"),
            Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "textures/entity/aetherial/aetherial_wisp_fire_emissive.png"),
            Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "textures/entity/aetherial/aetherial_wisp_ice_emissive.png"),
            Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "textures/entity/aetherial/aetherial_wisp_storm_emissive.png")
    };

    public AetherialWispEmissiveLayer(RenderLayerParent<AetherialWispRenderState, AetherialWispModel> parent) {
        super(parent);
    }

    @Override
    public void submit(PoseStack poseStack, SubmitNodeCollector collector, int packedLight,
                       AetherialWispRenderState state, float yRot, float xRot) {
        Identifier tex = EMISSIVE_TEXTURES[Math.floorMod(state.variant, EMISSIVE_TEXTURES.length)];
        collector.order(1).submitModel(
                this.getParentModel(), state, poseStack,
                RenderTypes.eyes(tex), 0xF000F0,
                OverlayTexture.NO_OVERLAY, -1, null, state.outlineColor);
    }
}
