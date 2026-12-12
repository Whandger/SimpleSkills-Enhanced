package com.github.ob_yekt.simpleskills.aetherial.client;

import com.github.ob_yekt.simpleskills.aetherial.entity.AetherialHarpyEntity;
import com.github.ob_yekt.simpleskills.aetherial.entity.AetherialWispEntity;
import com.github.ob_yekt.simpleskills.aetherial.entity.CelestialSeraphimEntity;
import com.github.ob_yekt.simpleskills.aetherial.entity.LightSpearEntity;
import com.github.ob_yekt.simpleskills.aetherial.entity.SeraphicLightSlashEntity;
import com.github.ob_yekt.simpleskills.aetherial.entity.SeraphimPartEntity;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;

/** Client registration for Aetherial Harpy, Elemental Wisps, Celestial Seraphim boss, and Seraphic Elytra. */
public final class AetherialMobsClient {
    private AetherialMobsClient() {}

    public static void register() {
        ModelLayerRegistry.registerModelLayer(AetherialHarpyModel.LAYER_LOCATION, AetherialHarpyModel::createBodyLayer);
        EntityRendererRegistry.register(AetherialHarpyEntity.TYPE, AetherialHarpyRenderer::new);

        ModelLayerRegistry.registerModelLayer(AetherialWispModel.LAYER_LOCATION, AetherialWispModel::createBodyLayer);
        EntityRendererRegistry.register(AetherialWispEntity.TYPE, AetherialWispRenderer::new);

        EntityRendererRegistry.register(LightSpearEntity.TYPE, LightSpearRenderer::new);
        EntityRendererRegistry.register(SeraphicLightSlashEntity.TYPE, SeraphicLightSlashRenderer::new);
        EntityRendererRegistry.register(CelestialSeraphimEntity.TYPE, CelestialSeraphimRenderer::new);
        EntityRendererRegistry.register(SeraphimPartEntity.CORE_TYPE, SeraphimPartRenderer::new);
        EntityRendererRegistry.register(SeraphimPartEntity.EYE_TYPE, SeraphimPartRenderer::new);

        SeraphicElytraClientHandler.register();
        SeraphimBossHud.register();
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            SeraphimFeedback.tick(client);
            SeraphimMusic.tick(client);
        });
    }
}
