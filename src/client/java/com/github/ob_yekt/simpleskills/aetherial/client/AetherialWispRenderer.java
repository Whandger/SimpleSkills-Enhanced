package com.github.ob_yekt.simpleskills.aetherial.client;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.github.ob_yekt.simpleskills.aetherial.entity.AetherialWispEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

public final class AetherialWispRenderer
        extends MobRenderer<AetherialWispEntity, AetherialWispRenderState, AetherialWispModel> {
    private static final Identifier[] TEXTURES = {
            Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "textures/entity/aetherial/aetherial_wisp_holy.png"),
            Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "textures/entity/aetherial/aetherial_wisp_fire.png"),
            Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "textures/entity/aetherial/aetherial_wisp_ice.png"),
            Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "textures/entity/aetherial/aetherial_wisp_storm.png")
    };

    public AetherialWispRenderer(EntityRendererProvider.Context context) {
        super(context, new AetherialWispModel(context.bakeLayer(AetherialWispModel.LAYER_LOCATION)), 0.32F);
        this.addLayer(new AetherialWispEmissiveLayer(this));
    }

    @Override
    public AetherialWispRenderState createRenderState() {
        return new AetherialWispRenderState();
    }

    @Override
    public void extractRenderState(AetherialWispEntity entity, AetherialWispRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.variant = entity.variant();
        state.castTicks = entity.castTicks();
    }

    @Override
    public Identifier getTextureLocation(AetherialWispRenderState state) {
        return TEXTURES[Math.floorMod(state.variant, TEXTURES.length)];
    }

    @Override
    protected @Nullable RenderType getRenderType(AetherialWispRenderState state, boolean isVisible,
                                                 boolean isTranslucent, boolean appearsGlowing) {
        if (!isVisible && !isTranslucent) return null;
        return RenderTypes.entityTranslucent(getTextureLocation(state));
    }
}
