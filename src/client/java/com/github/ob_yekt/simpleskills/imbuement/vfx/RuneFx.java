package com.github.ob_yekt.simpleskills.imbuement.vfx;

import com.github.ob_yekt.simpleskills.imbuement.RuneType;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;

/** One running rune effect on the client. Positions are in world space. */
final class RuneFx {
    final int kind;
    final RuneType type;
    final int stage;
    final int follow;
    final Vec3[] points;
    final float[] params;
    final double startTick;
    final int life;
    final long seed;
    /** Positions recorded while following an entity (dash trails). */
    final List<Vec3> trail = new ArrayList<>();
    int lastTickedAge = -1;

    RuneFx(int kind, RuneType type, int stage, int follow, Vec3[] points, float[] params, double startTick, int life,
           long seed) {
        this.kind = kind;
        this.type = type;
        this.stage = stage;
        this.follow = follow;
        this.points = points;
        this.params = params;
        this.startTick = startTick;
        this.life = Math.max(1, life);
        this.seed = seed;
    }

    Vec3 point(int index) {
        if (points.length == 0) return Vec3.ZERO;
        return points[Math.max(0, Math.min(points.length - 1, index))];
    }

    float param(int index, float fallback) {
        return index >= 0 && index < params.length ? params[index] : fallback;
    }
}
