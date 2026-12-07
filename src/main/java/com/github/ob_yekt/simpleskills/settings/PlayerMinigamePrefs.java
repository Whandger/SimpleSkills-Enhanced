package com.github.ob_yekt.simpleskills.settings;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Preferências de cada jogador (minigames, mira e Friendly Fire de Oração), enviadas pelo cliente.
 *
 * Sem registro (cliente antigo ou sem o mod), minigames e mira automática ficam ligados,
 * enquanto Friendly Fire permanece desligado. Fica só em memória: o cliente reenvia as
 * preferências ao entrar no servidor.
 */
public final class PlayerMinigamePrefs {
    private static final Map<UUID, MinigameSettingsPayload> BY_PLAYER = new ConcurrentHashMap<>();

    private PlayerMinigamePrefs() {}

    public static void registerPayloads() {
        PayloadTypeRegistry.serverboundPlay().register(MinigameSettingsPayload.TYPE, MinigameSettingsPayload.CODEC);
    }

    public static void registerReceivers() {
        ServerPlayNetworking.registerGlobalReceiver(MinigameSettingsPayload.TYPE, (payload, context) ->
                context.server().execute(() -> BY_PLAYER.put(context.player().getUUID(), payload)));

        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            var player = handler.getPlayer();
            if (player != null) BY_PLAYER.remove(player.getUUID());
        });
    }

    public static boolean isFishingMinigameOn(UUID playerId) {
        MinigameSettingsPayload prefs = BY_PLAYER.get(playerId);
        return prefs == null || prefs.fishingMinigame();
    }

    public static boolean isEnchantingMinigameOn(UUID playerId) {
        MinigameSettingsPayload prefs = BY_PLAYER.get(playerId);
        return prefs == null || prefs.enchantingMinigame();
    }

    /** Aimbot das magias de Oração: a magia trava no alvo e o persegue. Desligado = mira livre. */
    public static boolean isPrayerAimbotOn(UUID playerId) {
        MinigameSettingsPayload prefs = BY_PLAYER.get(playerId);
        return prefs == null || prefs.prayerAimbot();
    }

    /** Friendly Fire das magias de Oração: desligado por padrão. */
    public static boolean isPrayerFriendlyFireOn(UUID playerId) {
        MinigameSettingsPayload prefs = BY_PLAYER.get(playerId);
        return prefs != null && prefs.prayerFriendlyFire();
    }
}
