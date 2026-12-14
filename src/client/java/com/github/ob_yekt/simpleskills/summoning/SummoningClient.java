package com.github.ob_yekt.simpleskills.summoning;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;

/** Client entry point of the Summoning profession. */
public final class SummoningClient {
    private SummoningClient() {}

    public static void register() {
        EntityRendererRegistry.register(ShadowAuraEntity.TYPE, ShadowAuraRenderer::new);
        EntityRendererRegistry.register(ShadowSummonEntity.TYPE, ShadowSummonRenderer::new);

        // One generic appearance layer on every living renderer (vanilla and modded).
        LivingEntityRenderLayerRegistrationCallback.EVENT.register((entityType, entityRenderer, helper, context) -> {
            if (entityRenderer instanceof LivingEntityRenderer<?, ?, ?> living) {
                addLayer(living, helper);
            }
        });

        SummoningHud.register();
        ShadowStaffClient.register();
        if (Boolean.getBoolean("simpleskills.summoning.debug")) SummoningDebug.register();

        ClientPlayNetworking.registerGlobalReceiver(SummoningScreenPayload.TYPE, (payload, context) ->
                context.client().execute(() -> {
                    if (payload.kind() == SummoningScreenPayload.GRIMOIRE) {
                        ShadowGrimoireScreen.handle(payload.json());
                    } else if (payload.kind() == SummoningScreenPayload.REPLACE) {
                        ShadowReplaceScreen.open(payload.json());
                    } else {
                        ShadowExtractionScreen.handle(payload.kind(), payload.json());
                    }
                }));
        ClientPlayNetworking.registerGlobalReceiver(ShadowExtractedPayload.TYPE, (payload, context) ->
                context.client().execute(() -> SummoningHud.onExtracted(payload)));
        ClientPlayNetworking.registerGlobalReceiver(SummonStatusPayload.TYPE, (payload, context) ->
                context.client().execute(() -> SummoningHud.onStatus(payload)));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
            SummoningHud.reset();
            ShadowMimics.clear();
        }));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void addLayer(LivingEntityRenderer<?, ?, ?> renderer,
                                 LivingEntityRenderLayerRegistrationCallback.RegistrationHelper helper) {
        LivingEntityRenderer raw = renderer;
        helper.register(new ShadowAppearanceLayer(raw, raw));
    }

    public static void toggleSummon() {
        if (ClientPlayNetworking.canSend(SummoningActionPayload.TYPE)) {
            // Value 2: recall a far shadow, dismiss a near one, summon when none is out.
            ClientPlayNetworking.send(new SummoningActionPayload(SummoningActionPayload.SUMMON_TOGGLE, -1, "", 2));
        }
    }
}
