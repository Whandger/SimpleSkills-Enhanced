package com.github.ob_yekt.simpleskills.aetherial;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.github.ob_yekt.simpleskills.aetherial.item.SeraphicElytraItem;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Client -> Server packet for Seraphic Elytra free forward super-boost (right-click) or vertical takeoff. */
public record SeraphicElytraBoostPayload(boolean verticalTakeoff) implements CustomPacketPayload {
    public static final Type<SeraphicElytraBoostPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "seraphic_elytra_boost"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SeraphicElytraBoostPayload> CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.BOOL, SeraphicElytraBoostPayload::verticalTakeoff,
                    SeraphicElytraBoostPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void registerPayloads() {
        PayloadTypeRegistry.serverboundPlay().register(TYPE, CODEC);
    }

    public static void registerReceivers() {
        SeraphicElytraItem.registerServerTick();
        ServerPlayNetworking.registerGlobalReceiver(TYPE, (payload, context) ->
                context.server().execute(() -> SeraphicElytraItem.triggerBoost(context.player(), payload.verticalTakeoff())));
    }
}
