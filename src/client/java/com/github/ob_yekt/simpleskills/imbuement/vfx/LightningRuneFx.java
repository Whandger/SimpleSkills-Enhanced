package com.github.ob_yekt.simpleskills.imbuement.vfx;

import static com.github.ob_yekt.simpleskills.imbuement.vfx.RuneFxKit.UP;
import static com.github.ob_yekt.simpleskills.imbuement.vfx.RuneFxKit.around;
import static com.github.ob_yekt.simpleskills.imbuement.vfx.RuneFxKit.clamp01;
import static com.github.ob_yekt.simpleskills.imbuement.vfx.RuneFxKit.easeOut;
import static com.github.ob_yekt.simpleskills.imbuement.vfx.RuneFxKit.envelope;
import static com.github.ob_yekt.simpleskills.imbuement.vfx.RuneFxKit.fade;
import static com.github.ob_yekt.simpleskills.imbuement.vfx.RuneFxKit.flash;
import static com.github.ob_yekt.simpleskills.imbuement.vfx.RuneFxKit.hash;

import com.github.ob_yekt.simpleskills.imbuement.RuneFamily;
import com.github.ob_yekt.simpleskills.imbuement.RuneMotion;
import com.github.ob_yekt.simpleskills.imbuement.anim.BladeTracker;
import com.github.ob_yekt.simpleskills.imbuement.anim.RuneMotionClient;
import com.github.ob_yekt.simpleskills.imbuement.anim.RuneMotionLibrary;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * Lightning: the swordsman of speed. Yellow and white lightning, streaks across the field, afterimages,
 * electric cuts and shockwaves. Every visual here is the mod's own geometry; no vanilla particle is used.
 */
final class LightningRuneFx {
    private static final int WHITE = 0xFFFFFF;
    private static final int YELLOW = 0xFFE95A;
    private static final int GOLD = 0xFFC21A;
    private static final int PALE = 0xFFF6B0;
    private static final int RED = 0xFF3A2A;

    private LightningRuneFx() {}

    static int life(RuneFx fx) {
        return switch (fx.type) {
            case STORM_DASH -> 32;
            case THUNDERCLAP -> (int) Math.min(60, fx.param(1, 30)) + 14;
            case CHAIN_LIGHTNING -> switch (fx.stage) {
                case 0 -> (int) fx.param(0, 60) + 4;
                case 1 -> 8;
                case 2 -> fx.param(1, 0) > 0.5F ? 40 : 24;
                case 4 -> 14;
                default -> 2;
            };
            case OVERCHARGE -> switch (fx.stage) {
                case 0 -> 26;
                case 1 -> 10;
                case 2 -> 22;
                default -> 2;
            };
            default -> 30;
        };
    }

    static void draw(RuneVfxDraw d, RuneFx fx, double age, Vec3[] p, Vec3 follow, Vec3 cam, float partial) {
        if (!d.glow) return;
        switch (fx.type) {
            case STORM_DASH -> flashStrike(d, fx, age, p);
            case THUNDERCLAP -> thunderclap(d, fx, age, p);
            case CHAIN_LIGHTNING -> {
                switch (fx.stage) {
                    case 0 -> markingField(d, fx, age, follow);
                    case 1 -> markZap(d, fx, age, follow, cam, partial);
                    case 2 -> executionCut(d, fx, age, p);
                    case 4 -> overload(d, fx, age, follow);
                    default -> { }
                }
            }
            case OVERCHARGE -> {
                switch (fx.stage) {
                    case 0 -> thunderGodStrike(d, fx, age, follow);
                    case 1 -> godSlash(d, fx, age, cam, partial);
                    case 2 -> discharge(d, fx, age, follow);
                    default -> { }
                }
            }
            default -> { }
        }
    }

    // ------------------------------------------------------------------ shared pieces

    /** A streak of lightning between two points: hot core, wide glow and jagged bolts around it. */
    private static void streak(RuneVfxDraw d, Vec3 a, Vec3 b, double width, long seed, double age, float alpha) {
        if (alpha <= 0.01F) return;
        d.beam(a, b, width * 2.8, YELLOW, alpha * 0.25F);
        d.beam(a, b, width, PALE, alpha * 0.85F);
        d.beam(a, b, width * 0.35, WHITE, alpha);
        long flicker = (long) (age * 2.0);
        for (int i = 0; i < 3; i++) {
            d.bolt(a, b, seed + i * 977L + flicker * 31L, 0.35 + i * 0.12, 0.05, YELLOW, alpha * (0.9F - i * 0.2F), 1);
        }
    }

    /** An electric cut through an enemy: two crossing slashes facing the camera, a flash and sparks. */
    private static void cutMark(RuneVfxDraw d, Vec3 at, double age, long seed, double size, float alpha) {
        if (alpha <= 0.01F) return;
        Vec3 view = at.lengthSqr() < 1.0E-6 ? new Vec3(0, 0, 1) : at.normalize();
        Vec3 right = view.cross(UP);
        if (right.lengthSqr() < 1.0E-6) right = new Vec3(1, 0, 0);
        right = right.normalize();
        Vec3 up = right.cross(view).normalize();
        double grow = easeOut(age / 2.0);
        for (int s = 0; s < 2; s++) {
            double ang = (s == 0 ? 0.6 : -0.6) + (hash(seed, s) - 0.5) * 0.2;
            Vec3 dir = right.scale(Math.cos(ang)).add(up.scale(Math.sin(ang)));
            Vec3 a = at.subtract(dir.scale(size * grow));
            Vec3 b = at.add(dir.scale(size * grow));
            d.beam(a, b, 0.5 * size, YELLOW, alpha * 0.25F);
            d.beam(a, at, 0.02, 0.16 * size, PALE, 0.0F, WHITE, alpha);
            d.beam(at, b, 0.16 * size, 0.02, WHITE, alpha, PALE, 0.0F);
        }
        d.flare(at, 1.1 * size * flash(age, 0.0, 6.0) + 0.15, age * 0.4, WHITE, alpha);
        RuneFxKit.sparks(d, at, age, seed, 16, 0.55, 0.02, 9, Vec3.ZERO, GOLD, WHITE, 0.05, alpha);
    }

    // ------------------------------------------------------------------ Flash Strike

    private static void flashStrike(RuneVfxDraw d, RuneFx fx, double age, Vec3[] p) {
        if (p.length < 2) return;
        Vec3 from = p[0];
        Vec3 to = p[1];
        Vec3 dir = RuneFxKit.flatDir(from, to);
        double yaw = Math.toDegrees(Math.atan2(-dir.x, dir.z));
        double len = from.distanceTo(to);
        float env = envelope(age, 0, 14, fx.life);
        float streakA = fade(age, 3, 9);
        // The bolt the swordsman became.
        streak(d, from.add(0, 1.0, 0), to.add(0, 1.0, 0), 0.32, fx.seed, age, streakA);
        // Afterimages along the way, the earliest fading first.
        int ghosts = Math.max(2, (int) Math.ceil(len / 1.6));
        for (int i = 0; i < ghosts; i++) {
            double f = (i + 0.5) / ghosts;
            float a = fade(age, i * 0.6, 8) * 0.75F;
            RuneFxKit.afterimage(d, from.add(to.subtract(from).scale(f)), yaw, 1.8, f * 2.0, false, YELLOW, WHITE, a);
        }
        // Scorched, crackling line on the ground.
        float ground = fade(age, 4, 20) * env;
        d.flatLine(from.add(0, 0.05, 0), to.add(0, 0.05, 0), UP, 0.9, GOLD, ground * 0.35F);
        d.flatLine(from.add(0, 0.06, 0), to.add(0, 0.06, 0), UP, 0.2, WHITE, ground * 0.8F);
        long flicker = (long) (age / 1.5);
        for (int i = 0; i < 4; i++) {
            double t0 = hash(fx.seed + flicker, i);
            double t1 = Math.min(1.0, t0 + 0.12 + 0.1 * hash(fx.seed + flicker, i + 9));
            d.bolt(from.add(to.subtract(from).scale(t0)).add(0, 0.1, 0), from.add(to.subtract(from).scale(t1)).add(0, 0.15, 0),
                    fx.seed + flicker * 13 + i, 0.15, 0.03, YELLOW, ground, 0);
        }
        // Departure and arrival.
        float f = flash(age, 0.0, 6.0);
        d.flare(from.add(0, 1.0, 0), 1.6 * f + 0.1, age * 0.3, WHITE, f);
        d.flare(to.add(0, 1.0, 0), 2.0 * f + 0.2, age * 0.3, WHITE, f);
        RuneFxKit.shockwave(d, to, 0.4 + age * 0.3, 0.4, 0.6 * f, YELLOW, WHITE, fade(age, 1, 8));
        RuneFxKit.sparks(d, to.add(0, 0.8, 0), age, fx.seed + 3, 22, 0.6, 0.02, 10, dir.scale(0.8), GOLD, WHITE, 0.05, env);
        // Every enemy crossed carries the cut.
        for (int i = 2; i < p.length; i++) {
            double reach = Math.min(2.0, from.distanceTo(p[i]) / Math.max(0.5, len) * 1.2);
            if (age < reach) continue;
            cutMark(d, p[i], age - reach, fx.seed + i * 101L, 1.0, fade(age, reach + 4, 10));
        }
    }

    // ------------------------------------------------------------------ Thunderclap

    private static void thunderclap(RuneVfxDraw d, RuneFx fx, double age, Vec3[] p) {
        Vec3 c = p[0];
        Vec3 contact = p.length > 1 ? p[1] : c;
        double radius = fx.param(0, 5.0F);
        double stun = Math.min(60, fx.param(1, 30));
        float env = envelope(age, 0, 14, fx.life);
        long flicker = (long) (age / 1.5);
        if (age < 6) {
            float k = fade(age, 1, 5);
            for (int b = 0; b < 2; b++) {
                Vec3 sky = contact.add((hash(fx.seed, b) - 0.5) * 3, 16, (hash(fx.seed, b + 3) - 0.5) * 3);
                d.bolt(sky, contact.add(0, 0.2, 0), fx.seed + b * 101 + flicker * 7, 1.1, 0.2, YELLOW, k, 2);
            }
        }
        float f = flash(age, 0.0, 7.0);
        d.flare(contact.add(0, 0.6, 0), 4.0 * f + 0.4, age * 0.3, WHITE, f);
        double r = radius * easeOut(age / 6.0);
        RuneFxKit.shockwave(d, c, r, 0.9, 1.3 * fade(age, 2, 9), YELLOW, WHITE, fade(age, 3, 12));
        d.disc(c.add(0, 0.05, 0), radius, 40, GOLD, 0.26F * env, 0.0F);
        RuneFxKit.cracks(d, contact, 2.0, 7, fx.seed, GOLD, WHITE, fade(age, 6, 14), easeOut(age / 2.5));
        // Arcs running along the ground to the edge of the wave.
        for (int i = 0; i < 14; i++) {
            double ang = i * Math.PI * 2 / 14 + hash(fx.seed, i) * 0.4;
            Vec3 a = around(c, 0.3, ang, 0.12);
            Vec3 b = around(c, r, ang + (hash(fx.seed + flicker, i) - 0.5) * 0.3, 0.12);
            d.bolt(a, b, fx.seed + i * 53 + flicker * 19, 0.3, 0.06, YELLOW, env * 0.85F, 1);
        }
        // Discharges crawl over every stunned enemy.
        for (int i = 2; i < p.length; i++) {
            float k = (float) clamp01((stun - age) / 10.0) * env;
            if (k <= 0.01F) continue;
            for (int j = 0; j < 3; j++) {
                long s = fx.seed + i * 31L + j * 7L + flicker * 977L;
                Vec3 a = p[i].add(RuneFxKit.hashDir(s, 1).scale(0.5));
                Vec3 b = p[i].add(RuneFxKit.hashDir(s, 2).scale(0.55));
                d.bolt(a, b, s, 0.15, 0.03, YELLOW, k, 0);
            }
            d.sprite(p[i], 0.5, YELLOW, k * 0.25F);
        }
        d.sigil(c, 2.0, age * 0.2, RuneFamily.LIGHTNING, YELLOW, env, easeOut(age / 4.0));
        RuneFxKit.sparks(d, contact.add(0, 0.3, 0), age, fx.seed + 5, 30, 0.7, 0.03, 12, new Vec3(0, 0.6, 0), GOLD, WHITE,
                0.06, env);
    }

    // ------------------------------------------------------------------ Thunder Execution

    /** The marking window: a lightning sigil turns under the swordsman, growing brighter. */
    private static void markingField(RuneVfxDraw d, RuneFx fx, double age, Vec3 follow) {
        if (follow == null) return;
        double window = Math.max(1.0, fx.param(0, 60));
        float a = (float) (0.4 + 0.6 * clamp01(age / window)) * fade(age, window, 4);
        d.sigil(follow, 1.8, age * 0.15, RuneFamily.LIGHTNING, YELLOW, a, easeOut(age / 6.0));
        double ring = 2.6 - 1.6 * clamp01(age / window);
        d.softRing(follow.add(0, 0.06, 0), ring, 0.25, 48, WHITE, a * 0.7F);
    }

    /** The moment a target is marked: a red bolt from the swordsman to it. */
    private static void markZap(RuneVfxDraw d, RuneFx fx, double age, Vec3 follow, Vec3 cam, float partial) {
        if (follow == null) return;
        Minecraft mc = Minecraft.getInstance();
        int casterId = Math.round(fx.param(1, -1));
        Entity caster = mc.level == null ? null : mc.level.getEntity(casterId);
        if (caster == null) return;
        Vec3 from = caster.getPosition(partial).subtract(cam).add(0, caster.getBbHeight() * 0.6, 0);
        Entity target = mc.level.getEntity(fx.follow);
        double h = target == null ? 1.0 : target.getBbHeight() * 0.55;
        Vec3 to = follow.add(0, h, 0);
        float a = fade(age, 1, 6);
        d.bolt(from, to, fx.seed + (long) (age * 2) * 13, 0.3, 0.06, RED, a, 1);
        d.bolt(from, to, fx.seed + 77 + (long) (age * 2) * 17, 0.2, 0.03, YELLOW, a * 0.7F, 0);
    }

    /** Right before the execution, the swordsman is wrapped in blinding lightning. */
    private static void overload(RuneVfxDraw d, RuneFx fx, double age, Vec3 follow) {
        if (follow == null) return;
        Vec3 body = follow.add(0, 1.0, 0);
        float f = flash(age, 0.0, 10.0);
        d.flare(body, 3.0 * f + 0.3, age * 0.4, WHITE, f);
        d.sphere(body, 0.6 + 1.1 * easeOut(age / 4.0), YELLOW, f * 0.35F, 8, 16);
        long flicker = (long) (age * 2.0);
        for (int i = 0; i < 8; i++) {
            Vec3 out = RuneFxKit.hashDir(fx.seed + flicker, i).scale(1.6 + hash(fx.seed, i) * 1.2);
            d.bolt(body, body.add(out), fx.seed + flicker * 31 + i, 0.3, 0.05, YELLOW, f, 1);
        }
        RuneFxKit.shockwave(d, follow, 0.5 + age * 0.35, 0.4, 0.8 * f, YELLOW, WHITE, f);
    }

    /** One cut of the execution: the streak from where the swordsman was, the cut through the target. */
    private static void executionCut(RuneVfxDraw d, RuneFx fx, double age, Vec3[] p) {
        if (p.length < 3) return;
        Vec3 from = p[0];
        Vec3 to = p[1];
        Vec3 target = p[2];
        boolean last = fx.param(1, 0) > 0.5F;
        Vec3 dir = RuneFxKit.flatDir(from, to);
        double yaw = Math.toDegrees(Math.atan2(-dir.x, dir.z));
        float streakA = fade(age, 3, 9);
        streak(d, from.add(0, 1.0, 0), to.add(0, 1.0, 0), 0.3, fx.seed, age, streakA);
        for (int i = 0; i < 3; i++) {
            double f = (i + 1) / 4.0;
            RuneFxKit.afterimage(d, from.add(to.subtract(from).scale(f)), yaw, 1.8, f * 2.0, i == 2, YELLOW, WHITE,
                    fade(age, i * 0.5, 7) * 0.7F);
        }
        RuneFxKit.afterimage(d, to, yaw, 1.8, 0.0, true, YELLOW, WHITE, fade(age, 2, 8) * 0.55F);
        cutMark(d, target, age, fx.seed + 7, last ? 1.6 : 1.1, fade(age, last ? 8 : 4, 12));
        if (last) {
            // The finishing blow: the lightning explodes out of the last target.
            float f = flash(age, 0.0, 14.0);
            long flicker = (long) (age * 1.5);
            for (int i = 0; i < 10; i++) {
                Vec3 out = RuneFxKit.hashDir(fx.seed + flicker, i).scale(2.2 + hash(fx.seed, i + 3) * 1.8);
                d.bolt(target, target.add(out), fx.seed + flicker * 41 + i, 0.45, 0.07, YELLOW, f, 1);
            }
            d.flare(target, 4.0 * f + 0.4, age * 0.3, WHITE, f);
            d.sphere(target, 0.5 + 1.8 * easeOut(age / 6.0), YELLOW, f * 0.3F, 8, 16);
            Vec3 ground = new Vec3(target.x, to.y, target.z);
            RuneFxKit.shockwave(d, ground, 0.5 + age * 0.4, 0.7, 1.4 * f, YELLOW, WHITE, fade(age, 2, 14));
            RuneFxKit.cracks(d, ground, 3.0, 10, fx.seed, GOLD, WHITE, fade(age, 10, 20), easeOut(age / 3.0));
            d.bolt(target.add(0, 18, 0), target, fx.seed + 5 + (long) (age / 2) * 7, 1.2, 0.22, YELLOW, fade(age, 2, 6), 2);
        }
    }

    // ------------------------------------------------------------------ Thunder God

    /** Lightning strikes the raised sword. */
    private static void thunderGodStrike(RuneVfxDraw d, RuneFx fx, double age, Vec3 follow) {
        if (follow == null) return;
        Vec3 blade = follow.add(0, 2.9, 0);
        long flicker = (long) (age / 1.5);
        float k = fade(age, 3, 8);
        d.bolt(blade.add((hash(fx.seed, 1) - 0.5) * 2, 22, (hash(fx.seed, 2) - 0.5) * 2), blade,
                fx.seed + flicker * 7, 1.4, 0.25, YELLOW, k, 2);
        d.bolt(blade.add(0, 20, 0), blade, fx.seed + 99 + flicker * 11, 1.0, 0.12, WHITE, k * 0.8F, 1);
        float f = flash(age, 0.0, 10.0);
        d.flare(blade, 2.6 * f + 0.2, age * 0.4, WHITE, f);
        d.beam(blade, follow.add(0, 0.05, 0), 0.6 * f, 0.2, WHITE, f, YELLOW, f * 0.4F);
        RuneFxKit.shockwave(d, follow, 0.5 + age * 0.45, 0.6, 1.2 * f, YELLOW, WHITE, fade(age, 2, 14));
        RuneFxKit.cracks(d, follow, 2.4, 9, fx.seed, GOLD, WHITE, fade(age, 8, 16), easeOut(age / 3.0));
    }

    /** Under Thunder God, every swing throws an electric slash. */
    private static void godSlash(RuneVfxDraw d, RuneFx fx, double age, Vec3 cam, float partial) {
        Minecraft mc = Minecraft.getInstance();
        Entity caster = mc.level == null ? null : mc.level.getEntity(fx.follow);
        if (caster == null) return;
        int variant = Math.round(fx.param(0, 0)) & 3;
        RuneMotion motion = switch (variant) {
            case 1 -> RuneMotion.SLASH_BACKHAND;
            case 2 -> RuneMotion.SLASH_DIAGONAL;
            case 3 -> RuneMotion.SLASH;
            default -> RuneMotion.EXECUTE_SLASH;
        };
        RuneMotionLibrary.Clip clip = RuneMotionLibrary.clip(motion);
        if (clip == null || clip.sweep() == null) return;
        RuneMotionLibrary.Sweep sweep = clip.sweep();
        boolean right = !(caster instanceof Player player) || player.getMainArm() == HumanoidArm.RIGHT;
        int samples = 18;
        Vec3[] inner = new Vec3[samples];
        Vec3[] outer = new Vec3[samples];
        double[] life = new double[samples];
        // Seen from outside, the electric cut follows the sword as the game drew the swing.
        boolean firstPerson = caster == mc.player && mc.options.getCameraType().isFirstPerson();
        double t1 = fx.startTick + Math.min(age, 3.0);
        double t0 = fx.startTick + Math.max(-1.0, age - 2.4);
        if (!firstPerson && t1 - t0 > 0.05 && BladeTracker.covers(caster.getId(), t0, t1)) {
            for (int k = 0; k < samples; k++) {
                Vec3[] blade = BladeTracker.at(caster.getId(), t0 + (t1 - t0) * k / (samples - 1));
                if (blade == null) return;
                Vec3 along = blade[1].subtract(blade[0]);
                inner[k] = blade[0].add(along.scale(0.3)).subtract(cam);
                outer[k] = blade[1].add(along.scale(0.8)).subtract(cam);
                life[k] = k / (double) (samples - 1);
            }
            RuneFxKit.slash(d, inner, outer, life, RuneFamily.LIGHTNING, fade(age, 3, 6), fx.seed, age);
            return;
        }
        double head = clamp01(age / 2.5);
        double tail = clamp01((age - 2.2) / 2.5);
        if (head - tail < 0.01) return;
        for (int k = 0; k < samples; k++) {
            double u = tail + (head - tail) * k / (samples - 1);
            Vec3[] blade = RuneMotionClient.blade(sweep, caster, u, right, partial);
            inner[k] = blade[0].subtract(cam);
            outer[k] = blade[1].subtract(cam).add(blade[1].subtract(blade[0]).normalize().scale(0.6));
            life[k] = k / (double) (samples - 1);
        }
        RuneFxKit.slash(d, inner, outer, life, RuneFamily.LIGHTNING, fade(age, 3, 6), fx.seed, age);
    }

    /** Thunder God ends: the stored power discharges. */
    private static void discharge(RuneVfxDraw d, RuneFx fx, double age, Vec3 follow) {
        if (follow == null) return;
        Vec3 body = follow.add(0, 1.0, 0);
        float f = flash(age, 0.0, 12.0);
        d.flare(body, 2.2 * f + 0.2, age * 0.3, WHITE, f);
        long flicker = (long) (age * 1.5);
        for (int i = 0; i < 6; i++) {
            Vec3 out = RuneFxKit.hashDir(fx.seed + flicker, i).scale(1.2 + hash(fx.seed, i) * 0.8);
            d.bolt(body, body.add(out), fx.seed + flicker * 23 + i, 0.25, 0.04, YELLOW, f, 0);
        }
        RuneFxKit.shockwave(d, follow, 0.4 + age * 0.25, 0.4, 0.5 * f, YELLOW, WHITE, f);
        RuneFxKit.sparks(d, body, age, fx.seed + 4, 26, 0.45, 0.025, 16, Vec3.ZERO, GOLD, WHITE, 0.05, fade(age, 4, 16));
    }

    /** No vanilla particles for Lightning: all of it is drawn above. */
    static void tick(ClientLevel level, RuneFx fx, int age, Vec3 follow) {
    }
}
