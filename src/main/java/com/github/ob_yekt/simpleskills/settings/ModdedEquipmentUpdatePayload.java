package com.github.ob_yekt.simpleskills.settings;

import com.github.ob_yekt.simpleskills.Simpleskills;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Operator-only change to the equipment of other mods: set one item's level, send it back to its suggested
 * level, or turn the requirements of all of them on or off ({@code value} 1 or 0, no item).
 */
public record ModdedEquipmentUpdatePayload(int action, String id, int value) implements CustomPacketPayload {
    public static final int SET_LEVEL = 0;
    public static final int RESET_LEVEL = 1;
    public static final int SET_ENABLED = 2;

    public static final Type<ModdedEquipmentUpdatePayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "modded_equipment_update"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ModdedEquipmentUpdatePayload> CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, ModdedEquipmentUpdatePayload::action,
                    ByteBufCodecs.stringUtf8(256), ModdedEquipmentUpdatePayload::id,
                    ByteBufCodecs.VAR_INT, ModdedEquipmentUpdatePayload::value,
                    ModdedEquipmentUpdatePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
