package com.github.ob_yekt.simpleskills.summoning;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;

/**
 * Registered on every living-entity renderer. When a render state carries {@link ShadowRenderData#APPEARANCE}
 * (set by the shadow renderers on their mimic's state, whose normal body pass is hidden), this layer draws
 * the creature's own model and texture twice: a tinted translucent body, then the style's animated energy
 * overlay. Original geometry and animations are kept because the model is already posed by its renderer.
 */
public final class ShadowAppearanceLayer<S extends LivingEntityRenderState, M extends EntityModel<S>> extends RenderLayer<S, M> {
    private final LivingEntityRenderer<?, S, M> renderer;

    public ShadowAppearanceLayer(RenderLayerParent<S, M> parent, LivingEntityRenderer<?, S, M> renderer) {
        super(parent);
        this.renderer = renderer;
    }

    @Override
    public void submit(PoseStack poseStack, SubmitNodeCollector collector, int lightCoords, S state, float yRot, float xRot) {
        ShadowAppearance appearance = state.getData(ShadowRenderData.APPEARANCE);
        if (appearance == null) return;
        float alpha = clamp01(state.getDataOrDefault(ShadowRenderData.ALPHA, 1.0F));
        float flash = clamp01(state.getDataOrDefault(ShadowRenderData.FLASH, 0.0F));
        if (alpha <= 0.01F) return;

        ShadowAppearanceVisuals override = state.getData(ShadowRenderData.VISUALS);
        ShadowAppearanceVisuals visuals = override != null ? override : ShadowAppearanceVisuals.of(appearance);
        Identifier skin = renderer.getTextureLocation(state);
        Identifier texture = visuals.baseTexture() != null ? visuals.baseTexture() : skin;
        M model = getParentModel();

        int base = visuals.baseTint();
        if (flash > 0.0F) base = ARGB.srgbLerp(flash, base, 0xFFFFFFFF);
        base = ARGB.color(Math.round(ARGB.alpha(base) * alpha), base);
        // Shadows stay readable at night: a little self-light on the body.
        int bodyLight = LightCoordsUtil.pack(Math.max(6, LightCoordsUtil.block(lightCoords)), LightCoordsUtil.sky(lightCoords));
        collector.order(0).submitModel(model, state, poseStack, RenderTypes.entityTranslucent(texture), bodyLight,
                LivingEntityRenderer.getOverlayCoords(state, 0.0F), base, null, state.outlineColor);
        if (texture != skin) {
            // Faint pass of the creature's own skin so eyes and markings still show through the mist.
            int detail = ARGB.color(Math.round(ARGB.alpha(base) * 0.30F), 0xFFB9A6E6);
            collector.order(0).submitModel(model, state, poseStack, RenderTypes.entityTranslucent(skin), bodyLight,
                    OverlayTexture.NO_OVERLAY, detail, null, state.outlineColor);
        }

        float t = state.ageInTicks;
        int overlay = visuals.overlayTint();
        overlay = ARGB.color(Math.round(255 * alpha), ARGB.scaleRGB(overlay, Math.min(1.0F, 0.75F + 0.25F * (float) Math.sin(t * 0.15F) + flash)));
        collector.order(1).submitModel(model, state, poseStack,
                RenderTypes.energySwirl(visuals.overlay(), (t * visuals.scrollU()) % 1.0F, (t * visuals.scrollV()) % 1.0F),
                LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, overlay, null, state.outlineColor);
    }

    private static float clamp01(float v) {
        return Math.max(0.0F, Math.min(1.0F, v));
    }
}
