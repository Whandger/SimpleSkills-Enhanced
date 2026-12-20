package com.github.ob_yekt.simpleskills.settings;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.github.ob_yekt.simpleskills.managers.ConfigManager;
import com.github.ob_yekt.simpleskills.managers.EquipmentArmorEnforcement;
import com.github.ob_yekt.simpleskills.managers.ModdedEquipment;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Server-authoritative networking for global equipment progression settings. */
public final class EquipmentSettingsNetworking {
    private static final int MAX_SETTINGS_JSON_LENGTH = 8192;

    private EquipmentSettingsNetworking() {}

    public static void registerPayloads() {
        PayloadTypeRegistry.serverboundPlay().register(
                EquipmentSettingsRequestPayload.TYPE, EquipmentSettingsRequestPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(
                EquipmentSettingsUpdatePayload.TYPE, EquipmentSettingsUpdatePayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(
                EquipmentSettingsDataPayload.TYPE, EquipmentSettingsDataPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(
                ModdedEquipmentUpdatePayload.TYPE, ModdedEquipmentUpdatePayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(
                ModdedEquipmentPayload.TYPE, ModdedEquipmentPayload.CODEC);
    }

    public static void registerReceivers() {
        // Push the authoritative settings as soon as a player joins so client tooltips
        // use the same material requirements and mode as the server, even before opening O.
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
                server.execute(() -> {
                    sendSnapshot(handler.getPlayer(), server);
                    sendModdedSnapshot(handler.getPlayer(), server);
                }));

        ServerPlayNetworking.registerGlobalReceiver(EquipmentSettingsRequestPayload.TYPE,
                (payload, context) -> {
                    MinecraftServer server = context.server();
                    ServerPlayer player = context.player();
                    server.execute(() -> {
                        sendSnapshot(player, server);
                        sendModdedSnapshot(player, server);
                    });
                });

        ServerPlayNetworking.registerGlobalReceiver(EquipmentSettingsUpdatePayload.TYPE,
                (payload, context) -> {
                    MinecraftServer server = context.server();
                    ServerPlayer player = context.player();
                    server.execute(() -> {
                        if (!canEdit(player, server)) {
                            sendSnapshot(player, server);
                            player.sendSystemMessage(Component.translatable(
                                    "message.simpleskills.equipment_settings.no_permission"), false);
                            return;
                        }

                        String json = payload.json();
                        boolean updated = json != null && json.length() <= MAX_SETTINGS_JSON_LENGTH
                                && ConfigManager.updateEquipmentSettingsFromJson(json);
                        if (!updated) {
                            player.sendSystemMessage(Component.translatable(
                                    "message.simpleskills.equipment_settings.invalid"), false);
                            sendSnapshot(player, server);
                        } else {
                            // The suggested levels of modded equipment follow the tier levels.
                            ModdedEquipment.recompute();
                            // Refresh every online client so their equipment tooltips immediately
                            // reflect the new server-wide level/game values.
                            for (ServerPlayer online : server.getPlayerList().getPlayers()) {
                                // Apply newly increased armor requirements immediately. In RESTRICT
                                // mode, underqualified pieces return to inventory or drop if full.
                                EquipmentArmorEnforcement.scheduleValidation(online);
                                sendSnapshot(online, server);
                                sendModdedSnapshot(online, server);
                            }
                        }
                    });
                });

        ServerPlayNetworking.registerGlobalReceiver(ModdedEquipmentUpdatePayload.TYPE,
                (payload, context) -> {
                    MinecraftServer server = context.server();
                    ServerPlayer player = context.player();
                    server.execute(() -> {
                        if (!canEdit(player, server)) {
                            sendModdedSnapshot(player, server);
                            player.sendSystemMessage(Component.translatable(
                                    "message.simpleskills.equipment_settings.no_permission"), false);
                            return;
                        }
                        boolean changed = switch (payload.action()) {
                            case ModdedEquipmentUpdatePayload.SET_LEVEL ->
                                    ModdedEquipment.setCustomLevel(payload.id(), payload.value());
                            case ModdedEquipmentUpdatePayload.RESET_LEVEL -> ModdedEquipment.resetLevel(payload.id());
                            case ModdedEquipmentUpdatePayload.SET_ENABLED -> {
                                ModdedEquipment.setEnabled(payload.value() != 0);
                                yield true;
                            }
                            default -> false;
                        };
                        if (!changed) {
                            sendModdedSnapshot(player, server);
                            return;
                        }
                        ConfigManager.saveFeatureConfig();
                        broadcastModded(server, true);
                    });
                });
    }

    /**
     * Sends the modded equipment list to every online player. With {@code revalidateArmor}, worn armor is
     * checked again, so a raised requirement takes effect right away (as with the tier levels).
     */
    public static void broadcastModded(MinecraftServer server, boolean revalidateArmor) {
        if (server == null) return;
        for (ServerPlayer online : server.getPlayerList().getPlayers()) {
            if (revalidateArmor) EquipmentArmorEnforcement.scheduleValidation(online);
            sendModdedSnapshot(online, server);
        }
    }

    private static void sendModdedSnapshot(ServerPlayer player, MinecraftServer server) {
        if (player == null || !ServerPlayNetworking.canSend(player, ModdedEquipmentPayload.TYPE)) return;
        try {
            ServerPlayNetworking.send(player, new ModdedEquipmentPayload(
                    ModdedEquipment.isEnabled(), canEdit(player, server), ModdedEquipment.entries()));
        } catch (RuntimeException exception) {
            Simpleskills.LOGGER.error("Could not send the modded equipment list to {}: {}",
                    player.getName().getString(), exception.getMessage());
        }
    }

    private static boolean canEdit(ServerPlayer player, MinecraftServer server) {
        return player != null && server != null
                && server.getPlayerList().isOp(player.nameAndId());
    }

    private static void sendSnapshot(ServerPlayer player, MinecraftServer server) {
        if (player == null || !ServerPlayNetworking.canSend(player, EquipmentSettingsDataPayload.TYPE)) return;
        try {
            ServerPlayNetworking.send(player, new EquipmentSettingsDataPayload(
                    ConfigManager.getEquipmentSettingsSnapshot().toString(), canEdit(player, server)));
        } catch (RuntimeException exception) {
            Simpleskills.LOGGER.error("Could not send equipment settings to {}: {}",
                    player.getName().getString(), exception.getMessage());
        }
    }
}
