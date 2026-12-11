package com.github.ob_yekt.simpleskills.cooking;

import com.github.ob_yekt.simpleskills.Simpleskills;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Client-to-server request to open the held Food Pouch on left-click. */
public record OpenFoodPouchPayload() implements CustomPacketPayload {
    public static final OpenFoodPouchPayload INSTANCE = new OpenFoodPouchPayload();
    public static final Type<OpenFoodPouchPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "open_food_pouch"));
    public static final StreamCodec<RegistryFriendlyByteBuf, OpenFoodPouchPayload> CODEC =
            StreamCodec.unit(INSTANCE);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
