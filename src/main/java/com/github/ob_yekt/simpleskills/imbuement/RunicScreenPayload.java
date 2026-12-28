package com.github.ob_yekt.simpleskills.imbuement;

import com.github.ob_yekt.simpleskills.Simpleskills;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Opens (or refreshes) the Rune Table screen for the table at {@code pos}, with the result of the last
 * action: for an engraving, its quality code ({@link EngravingQuality#code()}, 0 for none) and the Smithing
 * XP it gave.
 */
public record RunicScreenPayload(int status, BlockPos pos, int quality, int xp) implements CustomPacketPayload {
    public static final int STATUS_NONE = 0;
    public static final int STATUS_ENGRAVED = 1;
    public static final int STATUS_INVALID = 2;
    /** Not enough lapis lazuli or experience levels. */
    public static final int STATUS_NO_COST = 3;
    /** The sword already holds as many runes as its rarity allows. */
    public static final int STATUS_FULL = 4;
    public static final int STATUS_REPLACED = 5;
    /** The player is no longer next to the Rune Table. */
    public static final int STATUS_NO_TABLE = 6;
    /** A rune was shattered and its place freed. */
    public static final int STATUS_SHATTERED = 7;

    public static final Type<RunicScreenPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "runic_screen"));
    public static final StreamCodec<RegistryFriendlyByteBuf, RunicScreenPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, RunicScreenPayload::status,
            BlockPos.STREAM_CODEC, RunicScreenPayload::pos,
            ByteBufCodecs.VAR_INT, RunicScreenPayload::quality,
            ByteBufCodecs.VAR_INT, RunicScreenPayload::xp,
            RunicScreenPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
