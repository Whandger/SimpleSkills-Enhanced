package com.github.ob_yekt.simpleskills.settings;

import com.github.ob_yekt.simpleskills.Simpleskills;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Client request for the current server-wide equipment progression settings. */
public record EquipmentSettingsRequestPayload(int requestId) implements CustomPacketPayload {
    public static final Type<EquipmentSettingsRequestPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "equipment_settings_request"));
    public static final StreamCodec<RegistryFriendlyByteBuf, EquipmentSettingsRequestPayload> CODEC =
            StreamCodec.composite(ByteBufCodecs.VAR_INT, EquipmentSettingsRequestPayload::requestId,
                    EquipmentSettingsRequestPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
