package com.github.ob_yekt.simpleskills.summoning;

import com.github.ob_yekt.simpleskills.Simpleskills;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Server snapshot for a Summoning screen, as JSON. */
public record SummoningScreenPayload(int kind, String json) implements CustomPacketPayload {
    /** Extraction ritual state (opens or refreshes the extraction screen). */
    public static final int EXTRACTION = 1;
    /** Shadow Grimoire collection data. */
    public static final int GRIMOIRE = 2;
    /** The extraction screen must close (success cinematic started, aura gone, out of range). */
    public static final int EXTRACTION_CLOSE = 3;
    /** Swap screen: the stored shadow's creature next to the one just extracted. */
    public static final int REPLACE = 4;

    public static final Type<SummoningScreenPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "summoning_screen"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SummoningScreenPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, SummoningScreenPayload::kind,
            ByteBufCodecs.STRING_UTF8, SummoningScreenPayload::json,
            SummoningScreenPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
