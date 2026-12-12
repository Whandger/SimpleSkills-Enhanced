package com.github.ob_yekt.simpleskills.abyss;

import com.github.ob_yekt.simpleskills.Simpleskills;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Synchronizes any LivingEntity's Crimson Blight amplifier (-1 when cleared) to nearby clients. */
public record CrimsonBlightSyncPayload(int entityId, int amplifier) implements CustomPacketPayload {
    public static final Type<CrimsonBlightSyncPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "crimson_blight_sync"));

    public static final StreamCodec<RegistryFriendlyByteBuf, CrimsonBlightSyncPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, CrimsonBlightSyncPayload::entityId,
            ByteBufCodecs.VAR_INT, CrimsonBlightSyncPayload::amplifier,
            CrimsonBlightSyncPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
