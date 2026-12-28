package com.github.ob_yekt.simpleskills.imbuement;

import com.github.ob_yekt.simpleskills.Simpleskills;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Starts a rune visual effect on nearby clients. Everything gameplay related already happened on the
 * server; this only carries where and how to draw it.
 *
 * @param kind     {@link RunicVfx#ABILITY} or {@link RunicVfx#ENGRAVE}
 * @param rune     rune ordinal
 * @param stage    sub-effect of the ability (0 = the cast itself)
 * @param follow   entity id the effect follows, or -1
 * @param points   world positions, flattened x, y, z
 * @param params   extra numbers (radius, length, duration in ticks...)
 */
public record RunicVfxPayload(int kind, int rune, int stage, int follow, float[] points, float[] params)
        implements CustomPacketPayload {
    private static final int MAX_VALUES = 192;

    public static final Type<RunicVfxPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "runic_vfx"));
    public static final StreamCodec<RegistryFriendlyByteBuf, RunicVfxPayload> CODEC =
            StreamCodec.ofMember(RunicVfxPayload::write, RunicVfxPayload::read);

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(kind);
        buf.writeVarInt(rune);
        buf.writeVarInt(stage);
        buf.writeVarInt(follow);
        writeArray(buf, points);
        writeArray(buf, params);
    }

    private static RunicVfxPayload read(RegistryFriendlyByteBuf buf) {
        int kind = buf.readVarInt();
        int rune = buf.readVarInt();
        int stage = buf.readVarInt();
        int follow = buf.readVarInt();
        float[] points = readArray(buf);
        float[] params = readArray(buf);
        return new RunicVfxPayload(kind, rune, stage, follow, points, params);
    }

    private static void writeArray(RegistryFriendlyByteBuf buf, float[] values) {
        int n = values == null ? 0 : Math.min(MAX_VALUES, values.length);
        buf.writeVarInt(n);
        for (int i = 0; i < n; i++) buf.writeFloat(values[i]);
    }

    private static float[] readArray(RegistryFriendlyByteBuf buf) {
        int n = Math.max(0, Math.min(MAX_VALUES, buf.readVarInt()));
        float[] values = new float[n];
        for (int i = 0; i < n; i++) values[i] = buf.readFloat();
        return values;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
