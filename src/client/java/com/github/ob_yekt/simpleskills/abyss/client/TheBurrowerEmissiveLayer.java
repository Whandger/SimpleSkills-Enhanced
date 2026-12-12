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

public final class TheBurrowerEmissiveLayer
        extends RenderLayer<TheBurrowerRenderState, TheBurrowerModel> {
    private static final Identifier EMISSIVE = Identifier.fromNamespaceAndPath(
            Simpleskills.MOD_ID, "textures/entity/abyss/the_burrower_emissive.png");

    public TheBurrowerEmissiveLayer(RenderLayerParent<TheBurrowerRenderState, TheBurrowerModel> parent) {
        super(parent);
    }

    @Override
    public void submit(PoseStack poseStack, SubmitNodeCollector collector, int packedLight,
                       TheBurrowerRenderState state, float yRot, float xRot) {
        float visible = Mth.clamp(1.0F - state.burrowDepth * 0.75F, 0.20F, 1.0F);
        float pulse = 0.65F + 0.35F * Mth.sin(state.ageInTicks * 0.18F);
        int alpha = Mth.clamp(Math.round(visible * pulse * 235.0F), 0, 255);
        int color = (alpha << 24) | 0x00FFFFFF;
        collector.order(1).submitModel(
                this.getParentModel(), state, poseStack,
                RenderTypes.eyes(EMISSIVE), 0xF000F0,
                OverlayTexture.NO_OVERLAY, color, null, state.outlineColor);
    }
}
