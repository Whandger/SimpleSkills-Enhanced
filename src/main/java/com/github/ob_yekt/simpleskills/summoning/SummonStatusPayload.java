package com.github.ob_yekt.simpleskills.summoning;

import com.github.ob_yekt.simpleskills.Simpleskills;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Current summon of the receiving player, for the HUD: entity id (-1 = none) and remaining cooldown. */
public record SummonStatusPayload(int entityId, String mobId, int cooldownTicks) implements CustomPacketPayload {
    public static final Type<SummonStatusPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "summon_status"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SummonStatusPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, SummonStatusPayload::entityId,
            ByteBufCodecs.STRING_UTF8, SummonStatusPayload::mobId,
            ByteBufCodecs.VAR_INT, SummonStatusPayload::cooldownTicks,
            SummonStatusPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
