package com.github.ob_yekt.simpleskills.imbuement;

import com.github.ob_yekt.simpleskills.Simpleskills;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Untrusted Runic Imbuement request from the client; everything is validated on the server. */
public record RunicActionPayload(int action, int a, int b, int c) implements CustomPacketPayload {
    /** Cycle the selected rune of the sword in the main hand. */
    public static final int CYCLE = 0;
    /**
     * Engrave the sword on the table after a finished tracing: a = engraving quality code
     * ({@link EngravingQuality#code()}), b = rune slot on the sword, c = rune inventory slot.
     */
    public static final int ENGRAVE = 1;
    /** Ask for a fresh state (cooldowns and selection). */
    public static final int REQUEST_STATE = 2;
    /** Show the chosen place and rune on the table: a unused, b = place on the blade, c = rune slot (or -1). */
    public static final int TABLE_SHOW = 3;
    /** The table screen was closed: stop showing the chosen place and rune. */
    public static final int TABLE_HIDE = 4;
    /** The player is drawing the rune: same arguments as {@link #TABLE_SHOW}. */
    public static final int TABLE_TRACE = 5;
    /** Destroy the rune engraved in place b of the sword on the table, for good. */
    public static final int SHATTER = 6;

    public static final Type<RunicActionPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "runic_action"));
    public static final StreamCodec<RegistryFriendlyByteBuf, RunicActionPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, RunicActionPayload::action,
            ByteBufCodecs.VAR_INT, RunicActionPayload::a,
            ByteBufCodecs.VAR_INT, RunicActionPayload::b,
            ByteBufCodecs.VAR_INT, RunicActionPayload::c,
            RunicActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
