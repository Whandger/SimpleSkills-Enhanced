package com.github.ob_yekt.simpleskills.summoning;

import com.github.ob_yekt.simpleskills.Simpleskills;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Shown as the "Shadow Extracted!" banner once the absorption cinematic ends. Display only. */
public record ShadowExtractedPayload(String mobId, int xp, boolean isNew, int rank, int tier, boolean upgraded,
                                     int shadowLevel) implements CustomPacketPayload {
    public static final Type<ShadowExtractedPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "shadow_extracted"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ShadowExtractedPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, ShadowExtractedPayload::mobId,
            ByteBufCodecs.VAR_INT, ShadowExtractedPayload::xp,
            ByteBufCodecs.BOOL, ShadowExtractedPayload::isNew,
            ByteBufCodecs.VAR_INT, ShadowExtractedPayload::rank,
            ByteBufCodecs.VAR_INT, ShadowExtractedPayload::tier,
            ByteBufCodecs.BOOL, ShadowExtractedPayload::upgraded,
            ByteBufCodecs.VAR_INT, ShadowExtractedPayload::shadowLevel,
            ShadowExtractedPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
