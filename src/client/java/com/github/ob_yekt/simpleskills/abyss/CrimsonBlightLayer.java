package com.github.ob_yekt.simpleskills.abyss;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

/** Full-bright crimson crystal spikes attached to entities affected by Crimson Blight. */
public final class CrimsonBlightLayer<S extends LivingEntityRenderState, M extends EntityModel<S>>
        extends RenderLayer<S, M> {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(
            "simpleskills", "textures/entity/crystal_corruption_spikes.png");

    private final CrimsonBlightModel<S> crystalModel;

    public CrimsonBlightLayer(RenderLayerParent<S, M> parent, EntityModelSet modelSet) {
        super(parent);
        this.crystalModel = new CrimsonBlightModel<>(modelSet.bakeLayer(CrimsonBlightModel.LAYER_LOCATION));
    }

    @Override
    public void submit(PoseStack poseStack, SubmitNodeCollector collector, int packedLight,
                       S state, float yRot, float xRot) {
        if (state.isInvisible || !(state instanceof CrimsonBlightRenderState blightState)) {
            return;
        }

        // The renderer mixin copies the server-synchronized effect amplifier into this
        // render-state snapshot. LivingEntityRenderState has no public entity ID in 26.3.
        int amplifier = blightState.simpleskills$getCrimsonBlightLevel();
        if (amplifier < 0) {
            return;
        }

        this.crystalModel.setCorruptionLevel(amplifier);
        this.crystalModel.setupAnim(state);

        // The model is authored around a 0.6 x 2.0-block reference hitbox.
        // Scale it to the dimensions captured for this entity's render state.
        float widthScale = Mth.clamp(state.boundingBoxWidth / 0.60F, 0.60F, 8.0F);
        float heightScale = Mth.clamp(state.boundingBoxHeight / 2.0F, 0.60F, 8.0F);

        poseStack.pushPose();
        try {
            poseStack.scale(widthScale, heightScale, widthScale);
            collector.order(2).submitModel(
                    this.crystalModel,
                    state,
                    poseStack,
                    RenderTypes.eyes(TEXTURE),
                    0xF000F0,
                    OverlayTexture.NO_OVERLAY,
                    -1,
                    null,
                    state.outlineColor
            );
        } finally {
            poseStack.popPose();
        }
    }
}
