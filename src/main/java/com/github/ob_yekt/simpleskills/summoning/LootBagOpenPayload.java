package com.github.ob_yekt.simpleskills.summoning;

import com.github.ob_yekt.simpleskills.Simpleskills;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/** Tells the opener's client which bag was opened and what came out, so it can play the reveal animation. */
public record LootBagOpenPayload(int tier, List<ItemStack> items) implements CustomPacketPayload {
    public static final Type<LootBagOpenPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "loot_bag_open"));
    public static final StreamCodec<RegistryFriendlyByteBuf, LootBagOpenPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, LootBagOpenPayload::tier,
            ItemStack.OPTIONAL_LIST_STREAM_CODEC, LootBagOpenPayload::items,
            LootBagOpenPayload::new);

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
