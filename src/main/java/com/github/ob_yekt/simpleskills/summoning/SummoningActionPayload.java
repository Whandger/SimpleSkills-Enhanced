package com.github.ob_yekt.simpleskills.summoning;

import com.github.ob_yekt.simpleskills.Simpleskills;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Client request. The server re-validates everything; no probability or reward is ever sent by the client. */
public record SummoningActionPayload(int action, int entityId, String id, int value) implements CustomPacketPayload {
    public static final int EXTRACT_ATTEMPT = 1;
    public static final int EXTRACT_CANCEL = 2;
    public static final int GRIMOIRE_OPEN = 10;
    public static final int EQUIP = 11;
    public static final int UNEQUIP = 12;
    public static final int APPEARANCE = 13;
    public static final int SUMMON_TOGGLE = 14;
    /** Answer of the swap screen: take the newly extracted creature, or keep the stored one. */
    public static final int REPLACE_ACCEPT = 15;
    public static final int REPLACE_KEEP = 16;
    /** Shadow Staff: pick the gem ({@code value}), use the gem's command (marked mob in {@code entityId}, -1 = none),
     *  and summon / dismiss with a left click. */
    public static final int STAFF_GEM = 20;
    public static final int STAFF_USE = 21;
    public static final int STAFF_SUMMON = 22;

    public static final Type<SummoningActionPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "summoning_action"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SummoningActionPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, SummoningActionPayload::action,
            ByteBufCodecs.VAR_INT, SummoningActionPayload::entityId,
            ByteBufCodecs.stringUtf8(256), SummoningActionPayload::id,
            ByteBufCodecs.VAR_INT, SummoningActionPayload::value,
            SummoningActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
