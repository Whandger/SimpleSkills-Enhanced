package com.github.ob_yekt.simpleskills.abyss;

import it.unimi.dsi.fastutil.ints.Int2IntMap;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;

/** Registers the Crimson Blight crystal layer on all living-entity renderers and tracks synced mob levels. */
public final class CrimsonBlightClient {
    private static final Int2IntMap SYNCED_LEVELS = new Int2IntOpenHashMap();

    static {
        SYNCED_LEVELS.defaultReturnValue(-1);
    }

    private CrimsonBlightClient() {}

    public static void register() {
        ModelLayerRegistry.registerModelLayer(
                CrimsonBlightModel.LAYER_LOCATION,
                CrimsonBlightModel::createLayer
        );

        LivingEntityRenderLayerRegistrationCallback.EVENT.register(
                (entityType, entityRenderer, registrationHelper, context) -> {
                    if (entityRenderer instanceof LivingEntityRenderer<?, ?, ?> livingRenderer) {
                        registrationHelper.register(
                                new CrimsonBlightLayer(livingRenderer, context.getModelSet())
                        );
                    }
                }
        );

        ClientPlayNetworking.registerGlobalReceiver(CrimsonBlightSyncPayload.TYPE, (payload, context) ->
                context.client().execute(() -> accept(payload)));

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) ->
                client.execute(CrimsonBlightClient::clear));
    }

    public static void accept(CrimsonBlightSyncPayload payload) {
        if (payload.amplifier() < 0) {
            SYNCED_LEVELS.remove(payload.entityId());
        } else {
            SYNCED_LEVELS.put(payload.entityId(), payload.amplifier());
        }
    }

    public static int getSyncedLevel(int entityId) {
        return SYNCED_LEVELS.get(entityId);
    }

    public static void clear() {
        SYNCED_LEVELS.clear();
    }
}
