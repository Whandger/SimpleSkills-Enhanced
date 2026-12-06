package com.github.ob_yekt.simpleskills;

import com.github.ob_yekt.simpleskills.settings.EquipmentSettingsDataPayload;
import com.github.ob_yekt.simpleskills.settings.EquipmentSettingsRequestPayload;
import com.github.ob_yekt.simpleskills.settings.EquipmentSettingsUpdatePayload;
import com.github.ob_yekt.simpleskills.managers.ConfigManager;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

/** Client cache and networking helpers for server-owned equipment progression settings. */
public final class EquipmentSettingsClientState {
    private static JsonObject snapshot;
    private static boolean canEdit;
    private static boolean loading;

    private EquipmentSettingsClientState() {}

    public static void request() {
        if (!ClientPlayNetworking.canSend(EquipmentSettingsRequestPayload.TYPE)) {
            snapshot = null;
            canEdit = false;
            loading = false;
            return;
        }
        loading = true;
        ClientPlayNetworking.send(new EquipmentSettingsRequestPayload(0));
    }

    public static JsonObject getSnapshot() {
        return snapshot == null ? null : snapshot.deepCopy();
    }

    public static boolean canEdit() {
        return canEdit;
    }

    public static boolean isLoading() {
        return loading;
    }

    public static void accept(EquipmentSettingsDataPayload payload) {
        try {
            snapshot = JsonParser.parseString(payload.json()).getAsJsonObject();
            canEdit = payload.canEdit();
            ConfigManager.applyEquipmentSettingsSnapshotFromServer(payload.json());
        } catch (RuntimeException exception) {
            snapshot = null;
            canEdit = false;
            Simpleskills.LOGGER.warn("Received invalid equipment settings snapshot: {}", exception.getMessage());
        }
        loading = false;
    }

    public static void submit(JsonObject updatedSnapshot) {
        if (updatedSnapshot == null || !canEdit
                || !ClientPlayNetworking.canSend(EquipmentSettingsUpdatePayload.TYPE)) return;
        snapshot = updatedSnapshot.deepCopy();
        ClientPlayNetworking.send(new EquipmentSettingsUpdatePayload(snapshot.toString()));
    }

    public static void clear() {
        snapshot = null;
        canEdit = false;
        loading = false;
    }
}
