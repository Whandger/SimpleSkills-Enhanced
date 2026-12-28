package com.github.ob_yekt.simpleskills.imbuement;

import com.github.ob_yekt.simpleskills.Simpleskills;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Server-authoritative rune state for one player, as JSON:
 * {"slots":[0,1,1,2,3,4,5], "sel":{"swordId":slot}, "cd":{"cooldownKey":[remainingMs,totalMs]}, "act":"cooldownKey", "act_type":"runeId"}.
 */
public record RunicStatePayload(String json) implements CustomPacketPayload {
    public static final Type<RunicStatePayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "runic_state"));
    public static final StreamCodec<RegistryFriendlyByteBuf, RunicStatePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, RunicStatePayload::json, RunicStatePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
