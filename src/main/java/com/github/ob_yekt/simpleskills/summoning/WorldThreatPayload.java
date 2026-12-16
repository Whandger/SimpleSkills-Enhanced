package com.github.ob_yekt.simpleskills.summoning;

import com.github.ob_yekt.simpleskills.Simpleskills;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Server-wide natural mob scaling progress, from 0 to 100 percent. */
public record WorldThreatPayload(int percent) implements CustomPacketPayload {
    public static final Type<WorldThreatPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "world_threat"));
    public static final StreamCodec<RegistryFriendlyByteBuf, WorldThreatPayload> CODEC =
            StreamCodec.composite(ByteBufCodecs.VAR_INT, WorldThreatPayload::percent, WorldThreatPayload::new);

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
