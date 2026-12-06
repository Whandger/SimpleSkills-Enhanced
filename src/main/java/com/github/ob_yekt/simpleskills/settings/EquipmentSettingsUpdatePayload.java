package com.github.ob_yekt.simpleskills.settings;

import com.github.ob_yekt.simpleskills.Simpleskills;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Operator-only update for global Woodcutting, Level, Game and Defense settings. */
public record EquipmentSettingsUpdatePayload(String json) implements CustomPacketPayload {
    public static final Type<EquipmentSettingsUpdatePayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "equipment_settings_update"));
    public static final StreamCodec<RegistryFriendlyByteBuf, EquipmentSettingsUpdatePayload> CODEC =
            StreamCodec.composite(ByteBufCodecs.STRING_UTF8, EquipmentSettingsUpdatePayload::json,
                    EquipmentSettingsUpdatePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
