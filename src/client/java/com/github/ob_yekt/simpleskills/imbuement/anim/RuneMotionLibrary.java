package com.github.ob_yekt.simpleskills.imbuement.anim;

import com.github.ob_yekt.simpleskills.imbuement.RuneMotion;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.world.phys.Vec3;

/**
 * Keyframes of every rune technique, and the path the sword sweeps through the air during the strike.
 *
 * <p>Each technique follows the same beats so it reads at a glance: a short anticipation (the sword is
 * drawn back), a very fast strike that lands on {@link RuneMotion#impactTick()}, a brief follow-through
 * hold (a hit-stop of a tick or two) and an eased recovery back to the guard.
 *
 * <p>The sweep is described in the caster's own frame (x to the sword arm's side, y up, z forward, origin
 * at the feet) so the trail and the arm always move together in first and third person alike.
 */
public final class RuneMotionLibrary {
    /** Easing of the segment that ends on a key. */
    public enum Ease {
        LINEAR, IN, OUT, IN_OUT, SNAP, BACK;

        float apply(float t) {
            float k = Math.max(0.0F, Math.min(1.0F, t));
            return switch (this) {
                case LINEAR -> k;
                case IN -> k * k * k;
                case OUT -> 1.0F - (1.0F - k) * (1.0F - k) * (1.0F - k);
                case IN_OUT -> k < 0.5F ? 4.0F * k * k * k : 1.0F - (float) Math.pow(-2.0F * k + 2.0F, 3) / 2.0F;
                case SNAP -> k >= 1.0F ? 1.0F : 1.0F - (float) Math.pow(2.0, -10.0 * k);
                case BACK -> {
                    float c1 = 1.70158F;
                    float c3 = c1 + 1.0F;
                    float m = k - 1.0F;
                    yield 1.0F + c3 * m * m * m + c1 * m * m;
                }
            };
        }
    }

    public record Key(float time, Ease ease, RunePose pose) {}

    /** How the blade travels during the strike, for the slash trail. */
    public static final class Sweep {
        /** Directions from {@link #center} the blade points to, traversed in order. Null for straight cuts. */
        final Vec3[] directions;
        /** For straight cuts (thrusts, stabs): the point of the blade from {@code tipFrom} to {@code tipTo}. */
        final Vec3 tipFrom;
        final Vec3 tipTo;
        final Vec3 center;
        public final double inner;
        public final double outer;
        public final float start;
        public final float end;
        final Ease ease;

        private Sweep(Vec3[] directions, Vec3 tipFrom, Vec3 tipTo, Vec3 center, double inner, double outer,
                      float start, float end, Ease ease) {
            this.directions = directions;
            this.tipFrom = tipFrom;
            this.tipTo = tipTo;
            this.center = center;
            this.inner = inner;
            this.outer = outer;
            this.start = start;
            this.end = end;
            this.ease = ease;
        }

        static Sweep arc(Vec3 center, double inner, double outer, float start, float end, Ease ease, Vec3... dirs) {
            Vec3[] normalized = new Vec3[dirs.length];
            for (int i = 0; i < dirs.length; i++) normalized[i] = dirs[i].normalize();
            return new Sweep(normalized, null, null, center, inner, outer, start, end, ease);
        }

        static Sweep straight(Vec3 tipFrom, Vec3 tipTo, double bladeLength, float start, float end, Ease ease) {
            return new Sweep(null, tipFrom, tipTo, null, 0.0, bladeLength, start, end, ease);
        }

        public boolean straight() {
            return directions == null;
        }

        /** Progress of the strike from 0 to 1 at {@code time} (ticks). */
        public double progress(double time) {
            if (time <= start) return 0.0;
            if (time >= end) return 1.0;
            return ease.apply((float) ((time - start) / (end - start)));
        }

        /**
         * The blade at strike progress {@code u}: {@code [hilt side point, tip]} in the caster's frame.
         */
        public Vec3[] blade(double u) {
            if (straight()) {
                Vec3 tip = tipFrom.add(tipTo.subtract(tipFrom).scale(u));
                Vec3 back = tipTo.subtract(tipFrom);
                back = back.lengthSqr() < 1.0E-6 ? new Vec3(0, 0, -1) : back.normalize().scale(-outer);
                return new Vec3[]{tip.add(back), tip};
            }
            Vec3 dir = direction(u);
            return new Vec3[]{center.add(dir.scale(inner)), center.add(dir.scale(outer))};
        }

        /** Catmull-Rom through the direction list, renormalized so the sweep keeps its radius. */
        Vec3 direction(double u) {
            int n = directions.length;
            if (n == 1) return directions[0];
            double f = Math.max(0.0, Math.min(1.0, u)) * (n - 1);
            int i = Math.min(n - 2, (int) Math.floor(f));
            double t = f - i;
            Vec3 p0 = directions[Math.max(0, i - 1)];
            Vec3 p1 = directions[i];
            Vec3 p2 = directions[i + 1];
            Vec3 p3 = directions[Math.min(n - 1, i + 2)];
            double t2 = t * t;
            double t3 = t2 * t;
            Vec3 v = p0.scale(-0.5 * t3 + t2 - 0.5 * t)
                    .add(p1.scale(1.5 * t3 - 2.5 * t2 + 1.0))
                    .add(p2.scale(-1.5 * t3 + 2.0 * t2 + 0.5 * t))
                    .add(p3.scale(0.5 * t3 - 0.5 * t2));
            return v.lengthSqr() < 1.0E-8 ? p1 : v.normalize();
        }
    }

    public record Clip(Key[] keys, Sweep sweep, Sweep sweep2) {
        public RunePose sample(double time) {
            if (keys.length == 0) return RunePose.NEUTRAL;
            if (time <= keys[0].time()) return keys[0].pose();
            for (int i = 1; i < keys.length; i++) {
                Key b = keys[i];
                if (time <= b.time()) {
                    Key a = keys[i - 1];
                    float span = Math.max(1.0E-3F, b.time() - a.time());
                    float t = b.ease().apply((float) ((time - a.time()) / span));
                    return RunePose.lerp(a.pose(), b.pose(), t);
                }
            }
            return keys[keys.length - 1].pose();
        }
    }

    /**
     * Where the sword is in a technique with a sweep: between {@code from} at {@code fromU} and {@code to} at
     * {@code toU}, {@code k} of the way (a null sweep is the sword at rest). Wind-up from rest to the start
     * of the cut, the cut itself, the link to a second cut, a short hold on the finished cut, the return.
     */
    public record Phase(Sweep from, double fromU, Sweep to, double toU, float k) {}

    /** The phase of {@code clip} at {@code age} ticks into a technique lasting {@code duration} ticks. */
    public static Phase phase(Clip clip, double age, double duration) {
        Sweep first = clip.sweep();
        Sweep second = clip.sweep2();
        if (age < first.start) return new Phase(null, 0.0, first, 0.0, smooth(age / Math.max(0.5, first.start)));
        if (age <= first.end) {
            double u = first.progress(age);
            return new Phase(first, u, first, u, 1.0F);
        }
        Sweep last = first;
        if (second != null) {
            if (age < second.start) {
                return new Phase(first, 1.0, second, 0.0,
                        smooth((age - first.end) / Math.max(0.3, second.start - first.end)));
            }
            if (age <= second.end) {
                double u = second.progress(age);
                return new Phase(second, u, second, u, 1.0F);
            }
            last = second;
        }
        double hold = last.end + 2.0;
        if (age <= hold) return new Phase(last, 1.0, last, 1.0, 1.0F);
        return new Phase(last, 1.0, null, 0.0, smooth((age - hold) / Math.max(1.0, duration - hold)));
    }

    private static float smooth(double t) {
        double k = Math.max(0.0, Math.min(1.0, t));
        return (float) (k * k * (3.0 - 2.0 * k));
    }

    private static final Map<RuneMotion, Clip> CLIPS = new EnumMap<>(RuneMotion.class);

    private RuneMotionLibrary() {}

    public static Clip clip(RuneMotion motion) {
        return CLIPS.get(motion);
    }

    // ------------------------------------------------------------------ authoring helpers

    /**
     * Third person: right arm (x, y, z), left arm (x, y, z), body twist, right leg, left leg, grip pitch, grip
     * roll. First person: offset (x, y, z), pitch, yaw, roll.
     */
    private static RunePose p(float rax, float ray, float raz, float lax, float lay, float laz, float body,
                              float rleg, float lleg, float grip, float roll,
                              float fx, float fy, float fz, float fp, float fyaw, float froll) {
        return new RunePose(rax, ray, raz, lax, lay, laz, body, rleg, lleg, grip, roll, fx, fy, fz, fp, fyaw, froll);
    }

    private static Key k(float time, Ease ease, RunePose pose) {
        return new Key(time, ease, pose);
    }

    private static Vec3 v(double x, double y, double z) {
        return new Vec3(x, y, z);
    }

    private static void put(RuneMotion motion, Sweep sweep, Key... keys) {
        CLIPS.put(motion, new Clip(keys, sweep, null));
    }

    private static void put(RuneMotion motion, Sweep sweep, Sweep sweep2, Key... keys) {
        CLIPS.put(motion, new Clip(keys, sweep, sweep2));
    }

    private static final RunePose N = RunePose.NEUTRAL;

    static {
        // Horizontal slash, sword side to the other side.
        put(RuneMotion.SLASH,
                Sweep.arc(v(0, 1.30, 0.10), 0.45, 2.30, 3.0F, 5.0F, Ease.OUT,
                        v(1, 0.30, 0.15), v(0.75, 0.15, 0.85), v(0, 0.05, 1), v(-0.80, -0.08, 0.70), v(-0.95, -0.20, -0.10)),
                k(0, Ease.LINEAR, N),
                k(3.0F, Ease.IN_OUT, p(-115, 35, 55, -25, 0, -10, 28, 0, 0, 0, 20,
                        0.32F, 0.20F, 0.18F, -12, 70, -40)),
                k(4.6F, Ease.SNAP, p(-85, -55, -25, -30, 0, 8, -32, 14, -10, 0, 30,
                        -0.95F, -0.10F, -0.22F, -10, -75, 62)),
                k(6.5F, Ease.OUT, p(-78, -62, -32, -28, 0, 10, -36, 14, -10, 0, 32,
                        -1.05F, -0.18F, -0.18F, -14, -82, 68)),
                k(14.0F, Ease.IN_OUT, N));

        // Backhand slash: the other way round.
        put(RuneMotion.SLASH_BACKHAND,
                Sweep.arc(v(0, 1.30, 0.10), 0.45, 2.30, 3.0F, 5.0F, Ease.OUT,
                        v(-1, 0.25, 0.10), v(-0.70, 0.12, 0.85), v(0, 0.02, 1), v(0.80, -0.06, 0.70), v(0.95, -0.15, -0.15)),
                k(0, Ease.LINEAR, N),
                k(3.0F, Ease.IN_OUT, p(-95, -60, -35, -20, 0, -10, -30, 0, 0, 0, -20,
                        -0.70F, 0.14F, 0.05F, -8, -70, 55)),
                k(4.6F, Ease.SNAP, p(-80, 55, 45, -25, 0, 10, 32, -10, 14, 0, -30,
                        0.55F, -0.05F, -0.20F, 8, 70, 48)),
                k(6.5F, Ease.OUT, p(-72, 62, 52, -22, 0, 12, 36, -10, 14, 0, -32,
                        0.62F, -0.12F, -0.16F, 12, 78, 52)),
                k(14.0F, Ease.IN_OUT, N));

        // Diagonal, high on the sword side down to the ground in front.
        put(RuneMotion.SLASH_DIAGONAL,
                Sweep.arc(v(0.10, 1.35, 0.10), 0.45, 2.25, 3.0F, 5.0F, Ease.OUT,
                        v(0.70, 0.85, 0.10), v(0.45, 0.45, 0.80), v(0.05, -0.05, 1), v(-0.30, -0.60, 0.75)),
                k(0, Ease.LINEAR, N),
                k(3.0F, Ease.IN_OUT, p(-165, 20, 30, -30, 0, -10, 25, 0, 0, 0, 10,
                        0.28F, 0.42F, 0.20F, -45, 40, -15)),
                k(4.5F, Ease.SNAP, p(-40, -45, -20, -20, 0, 10, -28, 18, -12, 35, 20,
                        -0.62F, -0.42F, -0.30F, 55, -45, -55)),
                k(6.8F, Ease.OUT, p(-36, -50, -24, -18, 0, 10, -30, 18, -12, 40, 22,
                        -0.70F, -0.50F, -0.26F, 60, -50, -58)),
                k(15.0F, Ease.IN_OUT, N));

        // Rising: from low in front up to the sky, then held up.
        put(RuneMotion.SLASH_RISING,
                Sweep.arc(v(0.05, 1.35, 0.10), 0.45, 2.30, 4.0F, 6.0F, Ease.OUT,
                        v(0.25, -0.70, 0.65), v(0.15, -0.10, 1.0), v(0.08, 0.55, 0.80), v(0.0, 1.0, 0.15)),
                k(0, Ease.LINEAR, N),
                k(4.0F, Ease.IN_OUT, p(-15, -15, 25, -25, 0, -12, 18, -12, 18, 30, 10,
                        0.10F, -0.38F, 0.05F, 55, 15, -20)),
                k(6.0F, Ease.SNAP, p(-175, -5, 12, -40, 0, -10, -6, 6, -6, 0, 0,
                        0.02F, 0.55F, -0.10F, -78, -5, 5)),
                k(12.0F, Ease.OUT, p(-178, -5, 10, -42, 0, -10, -6, 6, -6, 0, 0,
                        0.00F, 0.60F, -0.10F, -82, -5, 5)),
                k(19.0F, Ease.IN_OUT, N));

        // Straight overhead cut.
        put(RuneMotion.SLASH_VERTICAL,
                Sweep.arc(v(0.10, 1.35, 0.05), 0.45, 2.35, 3.0F, 4.8F, Ease.OUT,
                        v(0.05, 0.80, -0.60), v(0.02, 1.0, 0.25), v(0, 0.35, 0.95), v(0, -0.45, 0.90)),
                k(0, Ease.LINEAR, N),
                k(3.0F, Ease.IN_OUT, p(-175, 10, 8, -160, -10, -8, 0, 0, 0, 0, 0,
                        0.05F, 0.50F, 0.25F, -60, 10, 0)),
                k(4.4F, Ease.SNAP, p(-45, 0, 0, -45, 0, 0, 0, 16, -10, 30, 0,
                        -0.22F, -0.30F, -0.35F, 60, -8, -10)),
                k(6.5F, Ease.OUT, p(-40, 0, 0, -40, 0, 0, 0, 16, -10, 35, 0,
                        -0.24F, -0.36F, -0.32F, 64, -8, -10)),
                k(15.0F, Ease.IN_OUT, N));

        // Low sweep along the ground.
        put(RuneMotion.SWEEP_LOW,
                Sweep.arc(v(0, 1.15, 0.10), 0.45, 2.25, 3.0F, 5.0F, Ease.OUT,
                        v(1, -0.40, 0.20), v(0.65, -0.55, 0.75), v(0, -0.60, 1), v(-0.70, -0.55, 0.65), v(-0.95, -0.45, -0.10)),
                k(0, Ease.LINEAR, N),
                k(3.0F, Ease.IN_OUT, p(-35, 40, 60, -15, 0, -10, 30, -10, 20, 25, 25,
                        0.38F, -0.20F, 0.10F, 30, 70, -15)),
                k(4.6F, Ease.SNAP, p(-30, -55, -10, -20, 0, 10, -30, 20, -10, 30, 30,
                        -0.90F, -0.45F, -0.20F, 45, -70, -30)),
                k(6.5F, Ease.OUT, p(-28, -60, -14, -18, 0, 10, -34, 20, -10, 32, 32,
                        -1.00F, -0.50F, -0.18F, 48, -78, -34)),
                k(14.0F, Ease.IN_OUT, N));

        // Wide reaping sweep.
        put(RuneMotion.REAP,
                Sweep.arc(v(0, 1.25, 0.05), 0.50, 2.60, 3.5F, 6.0F, Ease.OUT,
                        v(1, 0.30, -0.45), v(0.95, 0.15, 0.40), v(0.05, 0.0, 1), v(-0.90, -0.10, 0.45), v(-0.95, -0.20, -0.40)),
                k(0, Ease.LINEAR, N),
                k(3.5F, Ease.IN_OUT, p(-110, 55, 75, -35, 0, -15, 45, -15, 15, 0, 25,
                        0.40F, 0.25F, 0.30F, -15, 95, -45)),
                k(5.4F, Ease.SNAP, p(-80, -65, -30, -30, 0, 10, -45, 18, -12, 0, 32,
                        -1.05F, -0.12F, -0.15F, 12, -95, -68)),
                k(8.0F, Ease.OUT, p(-74, -70, -34, -28, 0, 10, -48, 18, -12, 0, 34,
                        -1.12F, -0.20F, -0.10F, 16, -102, -72)),
                k(17.0F, Ease.IN_OUT, N));

        // Thrust.
        put(RuneMotion.THRUST,
                Sweep.straight(v(0.30, 1.30, 0.35), v(0.12, 1.42, 2.30), 1.15, 2.0F, 3.4F, Ease.OUT),
                k(0, Ease.LINEAR, N),
                k(2.0F, Ease.IN_OUT, p(-60, 25, 15, -20, 0, -10, 22, -8, 12, -60, 0,
                        0.18F, -0.05F, 0.38F, -78, 10, 0)),
                k(3.3F, Ease.SNAP, p(-88, -8, 0, -25, 0, 8, -14, 16, -10, -80, 0,
                        -0.12F, 0.12F, -0.55F, -88, -2, 0)),
                k(5.5F, Ease.OUT, p(-88, -8, 0, -25, 0, 8, -14, 16, -10, -80, 0,
                        -0.14F, 0.10F, -0.60F, -88, -2, 0)),
                k(12.0F, Ease.IN_OUT, N));

        // Lunge: a bigger thrust with a step in.
        put(RuneMotion.LUNGE,
                Sweep.straight(v(0.35, 1.25, 0.20), v(0.10, 1.35, 2.90), 1.20, 2.6F, 4.4F, Ease.OUT),
                k(0, Ease.LINEAR, N),
                k(2.6F, Ease.IN_OUT, p(-50, 35, 25, -15, 0, -15, 30, -20, 20, -55, 0,
                        0.25F, -0.08F, 0.45F, -75, 18, 0)),
                k(4.2F, Ease.SNAP, p(-90, -10, 0, -40, 0, 15, -20, 35, -25, -85, 0,
                        -0.15F, 0.10F, -0.75F, -90, -3, 0)),
                k(7.0F, Ease.OUT, p(-90, -10, 0, -40, 0, 15, -20, 35, -25, -85, 0,
                        -0.16F, 0.08F, -0.80F, -90, -3, 0)),
                k(15.0F, Ease.IN_OUT, N));

        // Two-handed slam into the ground in front.
        put(RuneMotion.SLAM,
                Sweep.arc(v(0.05, 1.40, 0.05), 0.45, 2.20, 3.6F, 5.0F, Ease.IN,
                        v(0.05, 0.55, -0.85), v(0.02, 1.0, 0.0), v(0, 0.40, 0.92), v(0, -0.55, 0.85)),
                k(0, Ease.LINEAR, N),
                k(3.4F, Ease.IN_OUT, p(-178, 5, 6, -172, -5, -6, 0, -10, 10, -10, 0,
                        0.02F, 0.62F, 0.28F, -70, 8, 0)),
                k(5.0F, Ease.IN, p(-35, -8, 0, -35, 8, 0, 0, 22, -14, 55, 0,
                        -0.25F, -0.48F, -0.35F, 72, -8, -8)),
                k(7.5F, Ease.OUT, p(-32, -8, 0, -32, 8, 0, 0, 22, -14, 58, 0,
                        -0.26F, -0.52F, -0.33F, 74, -8, -8)),
                k(17.0F, Ease.IN_OUT, N));

        // Crouch, rise high, slam with the whole body.
        put(RuneMotion.LEAP_SLAM,
                Sweep.arc(v(0.05, 1.45, 0.05), 0.45, 2.25, 4.6F, 6.0F, Ease.IN,
                        v(0.05, 0.60, -0.80), v(0.02, 1.0, 0.05), v(0, 0.35, 0.94), v(0, -0.60, 0.80)),
                k(0, Ease.LINEAR, N),
                k(1.5F, Ease.OUT, p(-40, 10, 15, -40, -10, -15, 0, -25, -25, 20, 0,
                        0.10F, -0.20F, 0.10F, 20, 5, 0)),
                k(4.4F, Ease.IN_OUT, p(-180, 5, 4, -180, -5, -4, 0, 8, -8, -15, 0,
                        0.00F, 0.70F, 0.30F, -80, 5, 0)),
                k(6.0F, Ease.IN, p(-30, -8, 0, -30, 8, 0, 0, 26, -16, 60, 0,
                        -0.25F, -0.55F, -0.38F, 76, -8, -8)),
                k(8.6F, Ease.OUT, p(-28, -8, 0, -28, 8, 0, 0, 26, -16, 62, 0,
                        -0.26F, -0.58F, -0.36F, 78, -8, -8)),
                k(18.0F, Ease.IN_OUT, N));

        // A full turn with the blade sweeping around the body, then down to the ground.
        put(RuneMotion.SPIN_SLAM,
                Sweep.arc(v(0, 1.30, 0), 0.45, 2.30, 1.0F, 4.0F, Ease.LINEAR,
                        v(1, 0.15, 0.10), v(0.35, 0.15, -0.95), v(-0.95, 0.15, -0.20), v(-0.40, 0.20, 0.90),
                        v(0.70, 0.25, 0.70)),
                Sweep.arc(v(0.05, 1.40, 0.05), 0.45, 2.20, 4.8F, 6.0F, Ease.IN,
                        v(0.10, 1.0, -0.10), v(0, 0.40, 0.92), v(0, -0.55, 0.85)),
                k(0, Ease.LINEAR, N),
                k(1.0F, Ease.IN, p(-90, 50, 70, -20, 0, -10, 40, 0, 0, 0, 20,
                        0.40F, 0.10F, 0.10F, -10, 75, -45)),
                k(2.5F, Ease.LINEAR, p(-95, -60, -30, -20, 0, 10, -60, 10, -10, 0, 30,
                        -0.90F, 0.00F, -0.10F, 5, -80, -60)),
                k(4.0F, Ease.LINEAR, p(-150, 20, 20, -140, -20, -20, 20, -8, 8, -10, 10,
                        0.10F, 0.55F, 0.20F, -60, 25, -10)),
                k(6.0F, Ease.IN, p(-35, -8, 0, -35, 8, 0, 0, 22, -14, 55, 0,
                        -0.25F, -0.48F, -0.35F, 72, -8, -8)),
                k(8.5F, Ease.OUT, p(-32, -8, 0, -32, 8, 0, 0, 22, -14, 58, 0,
                        -0.26F, -0.52F, -0.33F, 74, -8, -8)),
                k(18.0F, Ease.IN_OUT, N));

        // Reverse grip, stab into the ground at the feet.
        put(RuneMotion.STAB_DOWN,
                Sweep.straight(v(0.30, 1.75, 0.45), v(0.25, 0.05, 0.55), 1.10, 3.0F, 4.0F, Ease.IN),
                k(0, Ease.LINEAR, N),
                k(3.0F, Ease.IN_OUT, p(-150, 15, 15, -145, -15, -15, 0, -8, 8, 180, 0,
                        0.05F, 0.55F, 0.15F, 160, 8, 0)),
                k(4.0F, Ease.IN, p(-60, 5, 5, -60, -5, -5, 0, 25, -10, 180, 0,
                        -0.10F, -0.55F, -0.10F, 175, 0, 0)),
                k(7.0F, Ease.OUT, p(-58, 5, 5, -58, -5, -5, 0, 25, -10, 180, 0,
                        -0.10F, -0.58F, -0.08F, 176, 0, 0)),
                k(15.0F, Ease.IN_OUT, N));

        // Drive the sword point first into the ground in front and keep it there.
        put(RuneMotion.PLANT,
                Sweep.straight(v(0.10, 1.70, 0.75), v(0.02, 0.0, 1.40), 1.20, 4.4F, 6.0F, Ease.IN),
                k(0, Ease.LINEAR, N),
                k(4.2F, Ease.IN_OUT, p(-165, 10, 10, -160, -10, -10, 0, -6, 6, 150, 0,
                        0.00F, 0.58F, 0.10F, 150, 5, 0)),
                k(6.0F, Ease.IN, p(-60, 5, 5, -60, -5, -5, 0, 28, -12, 160, 0,
                        -0.20F, -0.52F, -0.45F, 172, 0, 0)),
                k(14.0F, Ease.LINEAR, p(-58, 5, 5, -58, -5, -5, 0, 28, -12, 160, 0,
                        -0.20F, -0.55F, -0.45F, 173, 0, 0)),
                k(22.0F, Ease.IN_OUT, N));

        // Raise the sword to the sky.
        put(RuneMotion.RAISE,
                Sweep.straight(v(0.25, 1.30, 0.40), v(0.10, 3.00, 0.30), 1.15, 3.0F, 6.0F, Ease.OUT),
                k(0, Ease.LINEAR, N),
                k(3.0F, Ease.IN_OUT, p(-30, 20, 20, -20, 0, -10, 10, 0, 0, -20, 0,
                        0.12F, -0.18F, 0.12F, -10, 10, -10)),
                k(6.0F, Ease.OUT, p(-180, -5, 8, -35, 0, -25, 0, 0, 0, 0, 0,
                        0.00F, 0.62F, -0.15F, -84, 0, 0)),
                k(16.0F, Ease.LINEAR, p(-180, -5, 8, -38, 0, -25, 0, 0, 0, 0, 0,
                        0.00F, 0.65F, -0.15F, -86, 0, 0)),
                k(22.0F, Ease.IN_OUT, N));

        // Hold the sword upright before the face, then a flourish.
        put(RuneMotion.CHANNEL, null,
                k(0, Ease.LINEAR, N),
                k(4.0F, Ease.IN_OUT, p(-95, -25, 0, -85, 30, 0, 0, 0, 0, -90, 0,
                        -0.38F, 0.18F, 0.10F, -55, -20, 0)),
                k(6.0F, Ease.OUT, p(-100, -28, 0, -90, 32, 0, 0, 0, 0, -95, 0,
                        -0.40F, 0.25F, 0.05F, -60, -22, 0)),
                k(13.0F, Ease.LINEAR, p(-100, -28, 0, -90, 32, 0, 0, 0, 0, -95, 0,
                        -0.40F, 0.26F, 0.05F, -62, -22, 0)),
                k(20.0F, Ease.IN_OUT, N));

        // Dash with the sword carried low and back.
        put(RuneMotion.DASH, null,
                k(0, Ease.LINEAR, N),
                k(1.0F, Ease.OUT, p(25, 0, 25, -40, 0, -10, 0, 25, -25, 60, 0,
                        0.30F, -0.30F, 0.35F, 60, 30, -25)),
                k(8.0F, Ease.LINEAR, p(28, 0, 25, -42, 0, -10, 0, 25, -25, 62, 0,
                        0.32F, -0.32F, 0.38F, 62, 32, -25)),
                k(12.0F, Ease.IN_OUT, N));

        // Charge with the sword pointed forward like a lance.
        put(RuneMotion.CHARGE, null,
                k(0, Ease.LINEAR, N),
                k(1.0F, Ease.OUT, p(-85, -5, 0, -30, 0, 10, -10, 25, -25, -85, 0,
                        -0.10F, 0.05F, -0.40F, -88, 0, 0)),
                k(8.0F, Ease.LINEAR, p(-88, -5, 0, -30, 0, 10, -10, 25, -25, -88, 0,
                        -0.10F, 0.05F, -0.45F, -88, 0, 0)),
                k(12.0F, Ease.IN_OUT, N));

        // A flick of the point towards where the caster vanishes.
        put(RuneMotion.BLINK,
                Sweep.arc(v(0.10, 1.35, 0.10), 0.45, 2.10, 1.0F, 2.2F, Ease.OUT,
                        v(0.60, 0.40, 0.65), v(0.05, 0.10, 1)),
                k(0, Ease.LINEAR, N),
                k(1.0F, Ease.IN_OUT, p(-100, 30, 25, -20, 0, -10, 15, 0, 0, -30, 0,
                        0.25F, 0.12F, 0.20F, -40, 35, -20)),
                k(2.2F, Ease.SNAP, p(-88, -10, 0, -25, 0, 8, -10, 10, -10, -75, 0,
                        -0.10F, 0.10F, -0.50F, -86, -3, 0)),
                k(10.0F, Ease.IN_OUT, N));

        // Lightning: low draw stance, then the cut delivered while crossing the field at lightning speed.
        put(RuneMotion.FLASH,
                Sweep.arc(v(0, 1.20, 0.10), 0.45, 2.40, 2.8F, 3.8F, Ease.OUT,
                        v(1, -0.10, -0.20), v(0.80, -0.05, 0.60), v(0, 0.0, 1), v(-0.80, 0.05, 0.60), v(-1, 0.10, -0.10)),
                k(0, Ease.LINEAR, N),
                k(2.6F, Ease.OUT, p(15, 10, 25, -55, 35, 0, 35, -28, 30, 70, 10,
                        0.30F, -0.42F, 0.30F, 55, 40, -40)),
                k(3.6F, Ease.SNAP, p(-80, -70, -45, -20, 0, 15, -45, 30, -30, 0, 35,
                        -1.00F, -0.05F, -0.25F, -10, -85, 70)),
                k(9.0F, Ease.LINEAR, p(-78, -75, -50, -18, 0, 15, -48, 30, -30, 0, 38,
                        -1.05F, -0.10F, -0.22F, -12, -88, 72)),
                k(15.0F, Ease.IN_OUT, N));

        // Lightning: the draw stance held while the targets are marked.
        put(RuneMotion.MARK_STANCE, null,
                k(0, Ease.LINEAR, N),
                k(3.0F, Ease.OUT, p(18, 10, 22, -60, 38, 0, 35, -25, 28, 72, 10,
                        0.30F, -0.42F, 0.32F, 55, 40, -42)),
                k(32.0F, Ease.IN_OUT, p(16, 12, 24, -62, 40, 0, 38, -26, 29, 74, 10,
                        0.31F, -0.44F, 0.33F, 56, 42, -43)),
                k(60.0F, Ease.IN_OUT, p(18, 10, 22, -60, 38, 0, 35, -25, 28, 72, 10,
                        0.30F, -0.42F, 0.32F, 55, 40, -42)),
                k(64.0F, Ease.IN_OUT, N));

        // Lightning: one cut of an execution.
        put(RuneMotion.EXECUTE_SLASH,
                Sweep.arc(v(0, 1.25, 0.10), 0.45, 2.30, 0.2F, 1.4F, Ease.OUT,
                        v(1, 0.15, 0.05), v(0.6, 0.05, 0.85), v(-0.5, -0.05, 0.85), v(-1, -0.15, 0.0)),
                k(0, Ease.LINEAR, p(15, 10, 25, -55, 35, 0, 35, -28, 30, 70, 10,
                        0.30F, -0.42F, 0.30F, 55, 40, -40)),
                k(1.3F, Ease.SNAP, p(-80, -70, -45, -20, 0, 15, -45, 30, -30, 0, 35,
                        -1.00F, -0.05F, -0.25F, -10, -85, 70)),
                k(4.0F, Ease.LINEAR, p(-78, -75, -50, -18, 0, 15, -48, 30, -30, 0, 38,
                        -1.05F, -0.10F, -0.22F, -12, -88, 72)),
                k(7.0F, Ease.IN_OUT, N));

        // Lightning: the sword is raised and lightning strikes it.
        put(RuneMotion.THUNDER_RAISE,
                Sweep.straight(v(0.25, 1.30, 0.40), v(0.10, 3.00, 0.30), 1.15, 2.0F, 5.0F, Ease.OUT),
                k(0, Ease.LINEAR, N),
                k(2.0F, Ease.IN_OUT, p(-30, 20, 20, -20, 0, -10, 10, 0, 0, -20, 0,
                        0.12F, -0.18F, 0.12F, -10, 10, -10)),
                k(5.0F, Ease.OUT, p(-180, -5, 8, -35, 0, -25, 0, 0, 0, 0, 0,
                        0.00F, 0.62F, -0.15F, -84, 0, 0)),
                k(14.0F, Ease.LINEAR, p(-180, -5, 8, -38, 0, -25, 0, 0, 0, 0, 0,
                        0.00F, 0.65F, -0.15F, -86, 0, 0)),
                k(20.0F, Ease.IN_OUT, N));
    }
}
