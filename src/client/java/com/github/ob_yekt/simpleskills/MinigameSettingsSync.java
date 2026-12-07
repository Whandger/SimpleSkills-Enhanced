package com.github.ob_yekt.simpleskills;

import com.github.ob_yekt.simpleskills.settings.MinigameSettingsPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;

/** Envia ao servidor preferências de minigame, mira e Friendly Fire ao entrar ou quando são alteradas. */
public final class MinigameSettingsSync {
    private MinigameSettingsSync() {}

    public static void register() {
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) ->
                client.execute(MinigameSettingsSync::push));
    }

    public static void push() {
        if (!ClientPlayNetworking.canSend(MinigameSettingsPayload.TYPE)) return;
        ClientPlayNetworking.send(new MinigameSettingsPayload(
                ClientConfig.isFishingMinigameEnabled(), ClientConfig.isEnchantingMinigameEnabled(),
                ClientConfig.isPrayerAimbotEnabled(), ClientConfig.isPrayerFriendlyFireEnabled()));
    }
}
