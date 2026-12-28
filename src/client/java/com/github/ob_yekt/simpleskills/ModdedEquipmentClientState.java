package com.github.ob_yekt.simpleskills;

import com.github.ob_yekt.simpleskills.managers.ModdedEquipment;
import com.github.ob_yekt.simpleskills.settings.ModdedEquipmentPayload;
import com.github.ob_yekt.simpleskills.settings.ModdedEquipmentUpdatePayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;

/** Client copy of the server's list of equipment from other mods (O menu &gt; Level &gt; Other mods). */
public final class ModdedEquipmentClientState {
    private static List<ModdedEquipment.Entry> entries = List.of();
    private static boolean enabled = true;
    private static boolean canEdit;
    private static boolean received;

    private ModdedEquipmentClientState() {}

    public static void accept(ModdedEquipmentPayload payload) {
        entries = List.copyOf(payload.entries());
        enabled = payload.enabled();
        canEdit = payload.canEdit();
        received = true;
        // In single player the game already runs the server's own list; on other servers, the requirement
        // tooltips read this copy.
        if (!Minecraft.getInstance().hasSingleplayerServer()) ModdedEquipment.acceptFromServer(entries, enabled);
    }

    public static List<ModdedEquipment.Entry> entries() {
        return entries;
    }

    public static boolean isEnabled() {
        return enabled;
    }

    public static boolean canEdit() {
        return canEdit;
    }

    public static boolean hasReceived() {
        return received;
    }

    /** Sets an item's own level; the list shows it at once and the server sends the confirmed list back. */
    public static void setLevel(String id, int level) {
        int clamped = Math.max(0, Math.min(99, level));
        if (!send(new ModdedEquipmentUpdatePayload(ModdedEquipmentUpdatePayload.SET_LEVEL, id, clamped))) return;
        replace(id, e -> new ModdedEquipment.Entry(e.id(), e.kind(), e.suggested(), clamped, true, e.prestige()));
    }

    /** Sends an item back to the level suggested by its strength. */
    public static void reset(String id) {
        if (!send(new ModdedEquipmentUpdatePayload(ModdedEquipmentUpdatePayload.RESET_LEVEL, id, 0))) return;
        replace(id, e -> new ModdedEquipment.Entry(e.id(), e.kind(), e.suggested(), e.suggested(), false, e.prestige()));
    }

    /** Turns the requirements of all listed items on or off. */
    public static void setEnabled(boolean on) {
        if (!send(new ModdedEquipmentUpdatePayload(ModdedEquipmentUpdatePayload.SET_ENABLED, "", on ? 1 : 0))) return;
        enabled = on;
    }

    public static void clear() {
        entries = List.of();
        enabled = true;
        canEdit = false;
        received = false;
        if (!Minecraft.getInstance().hasSingleplayerServer()) ModdedEquipment.clear();
    }

    private static boolean send(ModdedEquipmentUpdatePayload payload) {
        if (!canEdit || !ClientPlayNetworking.canSend(ModdedEquipmentUpdatePayload.TYPE)) return false;
        ClientPlayNetworking.send(payload);
        return true;
    }

    private static void replace(String id, UnaryOperator<ModdedEquipment.Entry> change) {
        List<ModdedEquipment.Entry> copy = new ArrayList<>(entries.size());
        for (ModdedEquipment.Entry entry : entries) copy.add(entry.id().equals(id) ? change.apply(entry) : entry);
        entries = List.copyOf(copy);
    }
}
