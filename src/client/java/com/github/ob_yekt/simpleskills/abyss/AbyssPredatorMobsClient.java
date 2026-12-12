package com.github.ob_yekt.simpleskills.abyss;

import com.github.ob_yekt.simpleskills.abyss.client.CrimsonMimicModel;
import com.github.ob_yekt.simpleskills.abyss.client.CrimsonMimicRenderer;
import com.github.ob_yekt.simpleskills.abyss.client.TheBurrowerModel;
import com.github.ob_yekt.simpleskills.abyss.client.TheBurrowerRenderer;
import com.github.ob_yekt.simpleskills.abyss.client.TheWatcherModel;
import com.github.ob_yekt.simpleskills.abyss.client.TheWatcherRenderer;
import com.github.ob_yekt.simpleskills.abyss.entity.CrimsonMimicEntity;
import com.github.ob_yekt.simpleskills.abyss.entity.TheBurrowerEntity;
import com.github.ob_yekt.simpleskills.abyss.entity.TheWatcherEntity;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;

/** Client registration for Crimson Mimic, The Watcher, and The Burrower models & renderers. */
public final class AbyssPredatorMobsClient {
    private AbyssPredatorMobsClient() {}

    public static void register() {
        ModelLayerRegistry.registerModelLayer(CrimsonMimicModel.LAYER_LOCATION, CrimsonMimicModel::createBodyLayer);
        EntityRendererRegistry.register(CrimsonMimicEntity.TYPE, CrimsonMimicRenderer::new);

        ModelLayerRegistry.registerModelLayer(TheWatcherModel.LAYER_LOCATION, TheWatcherModel::createBodyLayer);
        EntityRendererRegistry.register(TheWatcherEntity.TYPE, TheWatcherRenderer::new);

        ModelLayerRegistry.registerModelLayer(TheBurrowerModel.LAYER_LOCATION, TheBurrowerModel::createBodyLayer);
        EntityRendererRegistry.register(TheBurrowerEntity.TYPE, TheBurrowerRenderer::new);
    }
}
