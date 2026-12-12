package com.github.ob_yekt.simpleskills.aetherial;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.github.ob_yekt.simpleskills.aetherial.item.SeraphicElytraItem;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Client -> Server packet triggered when the player presses Jump while gliding / Sneak+Jump with Seraphic Elytra. */
public record SeraphicElytraBoostPayload() implements CustomPacketPayload {
    public static final Type<SeraphicElytraBoostPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "seraphic_elytra_boost"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SeraphicElytraBoostPayload> CODEC =
            StreamCodec.unit(new SeraphicElytraBoostPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void registerPayloads() {
        PayloadTypeRegistry.serverboundPlay().register(TYPE, CODEC);
    }

    public static void registerReceivers() {
        ServerPlayNetworking.registerGlobalReceiver(TYPE, (payload, context) ->
                context.server().execute(() -> SeraphicElytraItem.tryVerticalBoost(context.player())));
    }
}
