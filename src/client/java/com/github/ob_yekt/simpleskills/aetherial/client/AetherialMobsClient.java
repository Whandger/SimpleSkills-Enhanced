package com.github.ob_yekt.simpleskills.aetherial.client;

import com.github.ob_yekt.simpleskills.aetherial.entity.AetherialHarpyEntity;
import com.github.ob_yekt.simpleskills.aetherial.entity.AetherialWispEntity;
import com.github.ob_yekt.simpleskills.aetherial.entity.LightSpearEntity;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;

/** Client registration for Aetherial Harpy, Elemental Wisps, and Light Spear renderers & models. */
public final class AetherialMobsClient {
    private AetherialMobsClient() {}

    public static void register() {
        ModelLayerRegistry.registerModelLayer(AetherialHarpyModel.LAYER_LOCATION, AetherialHarpyModel::createBodyLayer);
        EntityRendererRegistry.register(AetherialHarpyEntity.TYPE, AetherialHarpyRenderer::new);

        ModelLayerRegistry.registerModelLayer(AetherialWispModel.LAYER_LOCATION, AetherialWispModel::createBodyLayer);
        EntityRendererRegistry.register(AetherialWispEntity.TYPE, AetherialWispRenderer::new);

        EntityRendererRegistry.register(LightSpearEntity.TYPE, LightSpearRenderer::new);
    }
}
