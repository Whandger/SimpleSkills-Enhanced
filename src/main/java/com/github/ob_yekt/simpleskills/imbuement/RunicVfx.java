package com.github.ob_yekt.simpleskills.imbuement;

import java.util.List;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** Sends rune visual effects to the players who can see them. */
public final class RunicVfx {
    public static final int ABILITY = 0;
    public static final int ENGRAVE = 1;
    private static final double RANGE_SQR = 96.0 * 96.0;

    private RunicVfx() {}

    public static void send(ServerLevel level, double x, double y, double z, int kind, RuneType type, int stage,
                            double[] points, double[] params) {
        send(level, x, y, z, kind, type, stage, -1, points, params);
    }

    public static void send(ServerLevel level, double x, double y, double z, int kind, RuneType type, int stage,
                            int follow, double[] points, double[] params) {
        if (level == null || type == null) return;
        RunicVfxPayload payload = new RunicVfxPayload(kind, type.ordinal(), stage, follow,
                toFloats(points), toFloats(params));
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(x, y, z) > RANGE_SQR) continue;
            if (ServerPlayNetworking.canSend(player, RunicVfxPayload.TYPE)) ServerPlayNetworking.send(player, payload);
        }
    }

    public static double[] points(Vec3... values) {
        double[] out = new double[values.length * 3];
        for (int i = 0; i < values.length; i++) {
            out[i * 3] = values[i].x;
            out[i * 3 + 1] = values[i].y;
            out[i * 3 + 2] = values[i].z;
        }
        return out;
    }

    public static double[] points(List<Vec3> values) {
        return points(values.toArray(new Vec3[0]));
    }

    private static float[] toFloats(double[] values) {
        if (values == null) return new float[0];
        float[] out = new float[values.length];
        for (int i = 0; i < values.length; i++) out[i] = (float) values[i];
        return out;
    }
}
