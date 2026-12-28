package com.github.ob_yekt.simpleskills.settings;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.github.ob_yekt.simpleskills.managers.ModdedEquipment;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

/**
 * The equipment of other mods the server found, with each item's suggested level and the level in force, for
 * the O menu (Level &gt; Other mods) and for the requirement tooltips on clients.
 */
public record ModdedEquipmentPayload(boolean enabled, boolean canEdit, List<ModdedEquipment.Entry> entries)
        implements CustomPacketPayload {
    public static final Type<ModdedEquipmentPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "modded_equipment"));

    private static final int MAX_ENTRIES = 8192;

    public static final StreamCodec<RegistryFriendlyByteBuf, ModdedEquipmentPayload> CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeBoolean(payload.enabled());
                buf.writeBoolean(payload.canEdit());
                List<ModdedEquipment.Entry> list = payload.entries();
                int count = Math.min(MAX_ENTRIES, list.size());
                buf.writeVarInt(count);
                for (int i = 0; i < count; i++) {
                    ModdedEquipment.Entry entry = list.get(i);
                    buf.writeUtf(entry.id(), 256);
                    buf.writeVarInt(entry.kind().ordinal());
                    buf.writeVarInt(entry.suggested());
                    buf.writeVarInt(entry.level());
                    buf.writeBoolean(entry.custom());
                    buf.writeVarInt(entry.prestige());
                }
            },
            buf -> {
                boolean enabled = buf.readBoolean();
                boolean canEdit = buf.readBoolean();
                int count = Math.min(MAX_ENTRIES, Math.max(0, buf.readVarInt()));
                List<ModdedEquipment.Entry> list = new ArrayList<>(count);
                for (int i = 0; i < count; i++) {
                    String id = buf.readUtf(256);
                    ModdedEquipment.Kind kind = ModdedEquipment.Kind.byOrdinal(buf.readVarInt());
                    int suggested = buf.readVarInt();
                    int level = buf.readVarInt();
                    boolean custom = buf.readBoolean();
                    int prestige = buf.readVarInt();
                    if (kind != null) list.add(new ModdedEquipment.Entry(id, kind, suggested, level, custom, prestige));
                }
                return new ModdedEquipmentPayload(enabled, canEdit, list);
            });

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
