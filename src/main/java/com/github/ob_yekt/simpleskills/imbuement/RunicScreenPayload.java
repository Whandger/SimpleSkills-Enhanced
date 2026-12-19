package com.github.ob_yekt.simpleskills.imbuement;

import com.github.ob_yekt.simpleskills.Simpleskills;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Opens (or refreshes) the Rune Imbuement screen, with the result of the last engraving. */
public record RunicScreenPayload(int status) implements CustomPacketPayload {
    public static final int STATUS_NONE = 0;
    public static final int STATUS_ENGRAVED = 1;
    public static final int STATUS_INVALID = 2;
    public static final int STATUS_NO_SCROLL = 3;
    public static final int STATUS_SLOT_LOCKED = 4;
    public static final int STATUS_REPLACED = 5;

    public static final Type<RunicScreenPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "runic_screen"));
    public static final StreamCodec<RegistryFriendlyByteBuf, RunicScreenPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, RunicScreenPayload::status, RunicScreenPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
