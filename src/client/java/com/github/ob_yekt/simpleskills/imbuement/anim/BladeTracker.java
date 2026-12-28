package com.github.ob_yekt.simpleskills.imbuement.anim;

import com.github.ob_yekt.simpleskills.imbuement.vfx.RuneClock;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import net.minecraft.world.phys.Vec3;

/**
 * Where the sword really was, frame by frame, as the game drew it in a swordsman's hand (third person).
 *
 * <p>The sword renderer records the blade's hilt and tip in world space every frame the owner performs a
 * rune technique (or holds Thunder God), so slash trails can follow the drawn blade exactly instead of an
 * approximation of it, the way swing trails in combat mods do.
 */
public final class BladeTracker {
    public record Sample(double time, Vec3 hilt, Vec3 tip) {}

    /** How long (ticks) the history is kept. */
    private static final double KEEP = 12.0;
    private static final Map<Integer, ArrayDeque<Sample>> SAMPLES = new HashMap<>();

    private BladeTracker() {}

    public static void record(int entityId, Vec3 hilt, Vec3 tip) {
        double now = RuneClock.now();
        ArrayDeque<Sample> queue = SAMPLES.computeIfAbsent(entityId, id -> new ArrayDeque<>());
        Sample last = queue.peekLast();
        // Drawn twice in the same frame (or time went back on a new level): keep the newest only.
        while (last != null && now - last.time() < 1.0E-4) {
            queue.pollLast();
            last = queue.peekLast();
        }
        queue.addLast(new Sample(now, hilt, tip));
        while (queue.size() > 2 && now - queue.peekFirst().time() > KEEP) queue.pollFirst();
    }

    /** True when the history covers [from, to] closely enough to draw a trail from it. */
    public static boolean covers(int entityId, double from, double to) {
        ArrayDeque<Sample> queue = SAMPLES.get(entityId);
        if (queue == null || queue.size() < 2) return false;
        double now = RuneClock.now();
        Sample first = queue.peekFirst();
        Sample last = queue.peekLast();
        // The newest sample must be current (the owner is on screen) and the history old enough.
        return now - last.time() < 1.0 && first.time() <= from + 0.35 && last.time() >= Math.min(to, now) - 0.6;
    }

    /** The blade at {@code time}, between the recorded frames around it: {@code [hilt, tip]}, or null. */
    public static Vec3[] at(int entityId, double time) {
        ArrayDeque<Sample> queue = SAMPLES.get(entityId);
        if (queue == null || queue.isEmpty()) return null;
        Sample before = null;
        for (Sample s : queue) {
            if (s.time() >= time) {
                if (before == null) return new Vec3[]{s.hilt(), s.tip()};
                double span = s.time() - before.time();
                double k = span < 1.0E-6 ? 1.0 : (time - before.time()) / span;
                return new Vec3[]{lerp(before.hilt(), s.hilt(), k), lerp(before.tip(), s.tip(), k)};
            }
            before = s;
        }
        return before == null ? null : new Vec3[]{before.hilt(), before.tip()};
    }

    /** The newest blade if it is from this frame or the last few, else null. */
    public static Vec3[] latest(int entityId) {
        ArrayDeque<Sample> queue = SAMPLES.get(entityId);
        if (queue == null || queue.isEmpty()) return null;
        Sample last = queue.peekLast();
        if (RuneClock.now() - last.time() > 0.5) return null;
        return new Vec3[]{last.hilt(), last.tip()};
    }

    /** Drops the histories nobody recorded into for a while. */
    public static void prune() {
        double now = RuneClock.now();
        Iterator<Map.Entry<Integer, ArrayDeque<Sample>>> it = SAMPLES.entrySet().iterator();
        while (it.hasNext()) {
            ArrayDeque<Sample> queue = it.next().getValue();
            Sample last = queue.peekLast();
            if (last == null || now - last.time() > KEEP || now < last.time() - 1.0) it.remove();
        }
    }

    public static void clear() {
        SAMPLES.clear();
    }

    private static Vec3 lerp(Vec3 a, Vec3 b, double k) {
        return new Vec3(a.x + (b.x - a.x) * k, a.y + (b.y - a.y) * k, a.z + (b.z - a.z) * k);
    }
}
