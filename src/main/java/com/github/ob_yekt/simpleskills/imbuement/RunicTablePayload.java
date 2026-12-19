package com.github.ob_yekt.simpleskills.imbuement;

import com.github.ob_yekt.simpleskills.Simpleskills;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/**
 * What lies on a Rune Table for nearby players: the sword being engraved, the chosen place, the rune
 * about to be drawn and whether the player is drawing it right now.
 *
 * @param mode {@link #MODE_NONE}, {@link #MODE_RESTING} or {@link #MODE_TRACING}
 */
public record RunicTablePayload(BlockPos pos, ItemStack sword, int position, int rune, int mode)
        implements CustomPacketPayload {
    public static final int MODE_NONE = 0;
    public static final int MODE_RESTING = 1;
    public static final int MODE_TRACING = 2;

    public static final Type<RunicTablePayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "runic_table"));
    public static final StreamCodec<RegistryFriendlyByteBuf, RunicTablePayload> CODEC =
            StreamCodec.ofMember(RunicTablePayload::write, RunicTablePayload::read);

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeBlockPos(pos);
        ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, sword == null ? ItemStack.EMPTY : sword);
        buf.writeVarInt(position);
        buf.writeVarInt(rune);
        buf.writeVarInt(mode);
    }

    private static RunicTablePayload read(RegistryFriendlyByteBuf buf) {
        BlockPos pos = buf.readBlockPos();
        ItemStack sword = ItemStack.OPTIONAL_STREAM_CODEC.decode(buf);
        int position = buf.readVarInt();
        int rune = buf.readVarInt();
        int mode = buf.readVarInt();
        return new RunicTablePayload(pos, sword, position, rune, mode);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
