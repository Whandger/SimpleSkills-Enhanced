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
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Nature: vines, roots, thorns and stone, all called up by the sword striking or sweeping the ground. */
final class NatureRuneFx {
    private static final int CORE = 0xF4FFD8;
    private static final int NATURE = 0x6FD45A;
    private static final int LEAF = 0xB8F05A;
    private static final int BARK = 0x3B5A22;
    private static final int THORN = 0x5E7A2C;
    private static final int STONE = 0x6E6152;
    private static final int AMBER = 0xFFB347;
    private static final int DIVINE = 0xFFE7A0;

    private NatureRuneFx() {}

    static int life(RuneFx fx) {
        return switch (fx.type) {
            case ENTANGLE -> fx.stage == 1 ? (int) Math.min(200, fx.param(0, 60)) + 10 : (int) fx.param(1, 8) + 26;
            case THORN_PRISON -> (int) Math.min(240, fx.param(1, 60)) + 16;
            case EARTHSHATTER -> (int) fx.param(0, 12) + 30;
            case NATURES_EMBRACE -> fx.stage == 1 ? 22 : (int) Math.min(400, fx.param(0, 160)) + 10;
            default -> 30;
        };
    }

    static void draw(RuneVfxDraw d, RuneFx fx, double age, Vec3[] p, Vec3 follow, Vec3 cam, float partial) {
        switch (fx.type) {
            case ENTANGLE -> {
                if (fx.stage == 1) bind(d, fx, age, follow, partial, cam);
                else entangle(d, fx, age, p);
            }
            case THORN_PRISON -> thornPrison(d, fx, age, p);
            case EARTHSHATTER -> earthRend(d, fx, age, p);
            case NATURES_EMBRACE -> {
                if (fx.stage == 1) healPulse(d, fx, age, follow != null ? follow : p[0]);
                else naturesEmbrace(d, fx, age, follow != null ? follow : p[0]);
            }
            default -> { }
        }
    }

    // ------------------------------------------------------------------ Entangle

    private static void entangle(RuneVfxDraw d, RuneFx fx, double age, Vec3[] p) {
        if (p.length < 2) return;
        Vec3 start = p[0];
        Vec3 end = p[1];
        double length = Math.max(0.5, start.distanceTo(end));
        Vec3 dir = RuneFxKit.flatDir(start, end);
        Vec3 side = RuneFxKit.side(dir);
        double travel = Math.max(1.0, fx.param(1, 8));
        double front = length * clamp01(age / travel);
        float env = envelope(age, 0, 14, fx.life);
        // Three vines snake along the ground from the sweep.
        for (int v = 0; v < 3; v++) {
            Vec3 prev = null;
            double phase = v * 2.1;
            for (double s = 0; s <= front; s += 0.3) {
                double wave = Math.sin(s * 1.4 + phase) * 0.45 * (0.6 + 0.4 * Math.sin(phase));
                double rise = 0.08 + 0.18 * Math.max(0.0, Math.sin(s * 2.3 + phase));
                Vec3 pt = start.add(dir.scale(s)).add(side.scale(wave + (v - 1) * 0.3)).add(0, rise, 0);
                if (prev != null) {
                    double t = s / Math.max(0.5, length);
                    double r = 0.07 * (1.0 - t * 0.5);
                    if (d.glow) {
                        d.beam(prev, pt, r * 2.6, NATURE, env * 0.35F);
                    } else {
                        d.spike(prev, pt.add(pt.subtract(prev).scale(0.2)), r, BARK, env, 5);
                    }
                    if (d.glow && ((int) (s * 10) + v) % 6 == 0) {
                        Vec3 leafOut = side.scale((v - 1) * 0.15 + 0.12).add(0, 0.1, 0);
                        d.triangle(pt, LEAF, env, pt.add(leafOut).add(dir.scale(0.12)), NATURE, env * 0.8F,
                                pt.add(leafOut.scale(1.8)), CORE, 0.0F);
                    }
                }
                prev = pt;
            }
            if (d.glow && prev != null && age < travel + 2) d.flare(prev, 0.35, age + v, LEAF, env);
        }
        if (d.glow) {
            d.flatLine(start.add(0, 0.04, 0), start.add(dir.scale(front)).add(0, 0.04, 0), UP, 0.9, NATURE, env * 0.22F);
            float f = flash(age, 0.0, 7.0);
            d.flare(start.add(0, 0.25, 0), 1.2 * f + 0.2, age * 0.3, CORE, f);
        }
    }

    /** Vines wrapped around a bound enemy, following it, for as long as the root lasts. */
    private static void bind(RuneVfxDraw d, RuneFx fx, double age, Vec3 follow, float partial, Vec3 cam) {
        if (follow == null) return;
        double ticks = Math.min(200, fx.param(0, 60));
        double w = Math.max(0.4, fx.param(1, 0.6F));
        double h = Math.max(0.6, fx.param(2, 1.8F));
        float env = envelope(age, 2, 8, ticks + 10);
        double grow = easeOut(age / 6.0);
        for (int v = 0; v < 4; v++) {
            Vec3 prev = null;
            double base = v * Math.PI / 2;
            for (int i = 0; i <= 18; i++) {
                double t = i / 18.0;
                if (t > grow) break;
                double ang = base + t * 4.5;
                double r = w * 0.62 + 0.08 + 0.04 * Math.sin(t * 9 + v);
                Vec3 pt = around(follow, r, ang, t * h * 0.7);
                if (prev != null) {
                    if (d.glow) d.beam(prev, pt, 0.12, NATURE, env * 0.4F);
                    else d.spike(prev, pt.add(pt.subtract(prev).scale(0.2)), 0.05, BARK, env, 4);
                }
                if (d.glow && i % 4 == 2) d.sprite(pt, 0.08, LEAF, env * 0.8F);
                prev = pt;
            }
        }
        if (d.glow) d.softRing(follow.add(0, 0.06, 0), w * 0.7 + 0.25, 0.25, 28, NATURE, env * 0.8F);
    }

    // ------------------------------------------------------------------ Thorn Prison

    private static void thornPrison(RuneVfxDraw d, RuneFx fx, double age, Vec3[] p) {
        float env = envelope(age, 2, 10, fx.life);
        double grow = easeOut(age / 5.0) * clamp01((fx.life - age) / 8.0);
        for (int i = 1; i < p.length; i++) {
            double w = fx.param(2 + (i - 1) * 2, 0.6F);
            double h = fx.param(3 + (i - 1) * 2, 1.8F);
            Vec3 base = p[i];
            double delay = base.subtract(p[0]).length() * 0.5;
            double g = grow * easeOut((age - delay) / 4.0);
            if (g <= 0.0) continue;
            for (int k = 0; k < 8; k++) {
                double ang = k * Math.PI * 2 / 8 + hash(fx.seed, i * 8 + k) * 0.25;
                Vec3 b = around(base, w * 0.8 + 0.35, ang, 0.0);
                Vec3 mid = around(base, w * 0.9 + 0.45, ang + 0.15, (h + 0.3) * 0.5 * g);
                Vec3 tip = around(base, w * 0.2, ang + 0.35, (h + 0.5) * g);
                d.spike(b, mid, 0.13, d.glow ? NATURE : BARK, d.glow ? 0.45F * env : env, 5);
                d.spike(mid, tip, 0.09, d.glow ? LEAF : BARK, d.glow ? 0.45F * env : env, 5);
                if (!d.glow) {
                    Vec3 barb = mid.add(Math.cos(ang) * 0.3, 0.15, Math.sin(ang) * 0.3);
                    d.spike(mid, barb, 0.04, THORN, env, 4);
                }
            }
            if (d.glow) d.softRing(base.add(0, 0.08, 0), w + 0.5, 0.35, 28, NATURE, env * 0.8F);
        }
        if (!d.glow) return;
        Vec3 c = p[0];
        float f = flash(age, 0.0, 7.0);
        d.flare(c.add(0, 0.3, 0), 1.8 * f + 0.2, age * 0.2, CORE, f);
        RuneFxKit.cracks(d, c, 2.2, 8, fx.seed, NATURE, LEAF, fade(age, 6, 14), easeOut(age / 3.0));
        d.sigil(c, 2.4, age * 0.1, RuneFamily.NATURE, NATURE, env, easeOut(age / 6.0));
        RuneFxKit.shockwave(d, c, fx.param(0, 6.0F) * easeOut(age / 8.0), 0.8, 0.9 * fade(age, 2, 8), NATURE, LEAF,
                fade(age, 2, 12));
    }

    // ------------------------------------------------------------------ Earth Rend

    private static void earthRend(RuneVfxDraw d, RuneFx fx, double age, Vec3[] p) {
        if (p.length < 2) return;
        Vec3 start = p[0];
        Vec3 end = p[1];
        double length = Math.max(0.5, start.distanceTo(end));
        Vec3 dir = RuneFxKit.flatDir(start, end);
        Vec3 side = RuneFxKit.side(dir);
        double front = Math.min(length, age + 1.0);
        float env = envelope(age, 1, 14, fx.life);
        for (int step = 1; step <= (int) front; step++) {
            double since = age - (step - 1);
            double rise = easeOut(since / 2.5) * clamp01((24 - since) / 8.0);
            if (rise <= 0) continue;
            Vec3 at = start.add(dir.scale(step));
            for (int k = 0; k < 3; k++) {
                double off = (k - 1) * 0.55 + (hash(fx.seed, step * 3 + k) - 0.5) * 0.3;
                Vec3 base = at.add(side.scale(off)).add(0, -0.2, 0);
                double h = (0.9 + 1.0 * hash(fx.seed, step * 3 + k + 50)) * rise;
                Vec3 tip = base.add(side.scale(off * 0.4)).add(dir.scale(0.2)).add(0, h, 0);
                d.spike(base, tip, 0.34, d.glow ? AMBER : STONE, d.glow ? 0.22F * env : env, 5);
            }
            RuneFxKit.debris(d, at, since, fx.seed + step, 4, 0.12, 0x6A5A48, 12);
            if (d.glow) {
                float k = fade(since, 0, 10);
                d.softRing(at.add(0, 0.08, 0), 0.4 + since * 0.15, 0.5, 24, AMBER, k * 0.6F);
            }
        }
        if (!d.glow) return;
        float f = flash(age, 0.0, 7.0);
        d.flare(start.add(0, 0.3, 0), 2.0 * f + 0.2, age * 0.3, 0xFFE3A0, f);
        Vec3 crackEnd = start.add(dir.scale(front));
        Vec3 prev = start.add(0, 0.06, 0);
        int n = (int) Math.max(2, front * 2);
        for (int i = 1; i <= n; i++) {
            double t = i / (double) n;
            Vec3 pt = start.add(crackEnd.subtract(start).scale(t)).add(side.scale((hash(fx.seed, i + 200) - 0.5) * 0.5)).add(0, 0.06, 0);
            d.flatLine(prev, pt, UP, 0.3, AMBER, env * 0.9F);
            d.flatLine(prev, pt, UP, 0.1, 0xFFE3A0, env);
            prev = pt;
        }
        RuneFxKit.cracks(d, start, 1.8, 6, fx.seed, AMBER, 0xFFE3A0, fade(age, 6, 14), easeOut(age / 3.0));
    }

    // ------------------------------------------------------------------ Nature's Embrace

    private static void naturesEmbrace(RuneVfxDraw d, RuneFx fx, double age, Vec3 at) {
        if (!d.glow) return;
        double duration = Math.min(400, fx.param(0, 160));
        float env = envelope(age, 4, 20, duration + 10);
        Vec3 feet = at.add(0, 0.05, 0);
        double bloom = easeOut(age / 12.0);
        for (int i = 0; i < 12; i++) {
            double ang = i * Math.PI * 2 / 12 + age * 0.02;
            Vec3 tip = around(feet, 1.6 * bloom, ang, 0.0);
            Vec3 l = around(feet, 0.7 * bloom, ang - 0.28, 0.0);
            Vec3 r = around(feet, 0.7 * bloom, ang + 0.28, 0.0);
            d.triangle(feet, LEAF, 0.0F, l, NATURE, 0.55F * env, tip, LEAF, 0.0F);
            d.triangle(feet, LEAF, 0.0F, tip, LEAF, 0.0F, r, NATURE, 0.55F * env);
        }
        d.sigil(feet, 1.3, -age * 0.1, RuneFamily.NATURE, NATURE, env * 0.8F, bloom);
        // Seen from inside (the swordsman in first person) the rising strands and the veil would run across
        // the eye for the whole aura: from there only the ground bloom and the leaves farther out are drawn.
        if (RuneFxKit.cameraInside(feet, 1.3, 2.6)) {
            leaves(d, fx, age, feet, env, true);
            return;
        }
        for (int strand = 0; strand < 3; strand++) {
            Vec3 prev = null;
            for (int i = 0; i <= 20; i++) {
                double t = i / 20.0;
                double ang = age * 0.25 + strand * Math.PI * 2 / 3 + t * 5.0;
                double h = t * 2.4;
                double rise = clamp01((age * 0.12) - t * 0.6 + 0.3);
                if (rise <= 0) break;
                Vec3 pt = around(feet, 0.75 * (1.0 - t * 0.3), ang, h);
                if (prev != null) d.beam(prev, pt, 0.1, RuneVfxDraw.mix(NATURE, DIVINE, t), env * (float) rise * 0.8F);
                prev = pt;
            }
        }
        leaves(d, fx, age, feet, env, false);
        d.wall(feet, 0.9, 2.4, 24, NATURE, 0.18F * env, 0.0F);
    }

    /** Leaves circling the swordsman; from inside, the ones that pass right by the eye are left out. */
    private static void leaves(RuneVfxDraw d, RuneFx fx, double age, Vec3 feet, float env, boolean inside) {
        for (int i = 0; i < 8; i++) {
            double ang = age * 0.08 + i * Math.PI / 4;
            Vec3 c = around(feet, 1.1 + 0.15 * Math.sin(age * 0.2 + i), ang, 0.6 + 0.8 * hash(fx.seed, i) + 0.15 * Math.sin(age * 0.3 + i));
            float a = inside ? env * RuneFxKit.nearFade(c, 0.7, 1.4) : env;
            if (a <= 0.01F) continue;
            Vec3 tangent = new Vec3(-Math.sin(ang), 0.2, Math.cos(ang)).scale(0.14);
            d.triangle(c.add(tangent), LEAF, a, c.subtract(tangent), NATURE, a, c.add(0, 0.12, 0), CORE, a * 0.6F);
        }
    }

    /** One pulse of healing from the aura. */
    private static void healPulse(RuneVfxDraw d, RuneFx fx, double age, Vec3 at) {
        if (!d.glow) return;
        float a = fade(age, 0, 18);
        Vec3 feet = at.add(0, 0.06, 0);
        d.softRing(feet, 0.5 + age * 0.09, 0.3, 32, LEAF, a);
        for (int i = 0; i < 6; i++) {
            double ang = i * Math.PI / 3 + hash(fx.seed, i);
            Vec3 c = around(feet, 0.6, ang, 0.4 + age * 0.08 + hash(fx.seed, i + 9) * 0.5);
            d.beam(c.add(0, -0.1, 0), c.add(0, 0.1, 0), 0.05, CORE, a);
            d.beam(c.add(-0.1, 0, 0), c.add(0.1, 0, 0), 0.05, CORE, a);
            d.sprite(c, 0.12, NATURE, a * 0.6F);
        }
    }

    // ------------------------------------------------------------------ particles

    static void tick(ClientLevel level, RuneFx fx, int age, Vec3 follow) {
        RandomSource random = level.getRandom();
        Vec3 p0 = fx.point(0);
        switch (fx.type) {
            case ENTANGLE -> {
                if (fx.stage == 1) {
                    if (follow != null && age % 6 == 0) RuneParticles.spawn(level, ParticleTypes.HAPPY_VILLAGER, follow.add(0, 0.6, 0), 0.4, random, 0, 0, 0);
                    return;
                }
                if (age == 0) RuneParticles.groundDebris(level, p0, 6, 0.1, random);
                Vec3 end = fx.point(1);
                double travel = Math.max(1.0, fx.param(1, 8));
                if (age <= travel) {
                    Vec3 at = p0.add(end.subtract(p0).scale(age / travel));
                    RuneParticles.spawn(level, new DustParticleOptions(NATURE, 1.1F), at.add(0, 0.3, 0), 0.4, random, 0, 0.04, 0);
                }
            }
            case THORN_PRISON -> {
                if (age == 0) RuneParticles.groundDebris(level, p0, 10, 0.15, random);
                if (age % 3 == 0) RuneParticles.spawn(level, ParticleTypes.HAPPY_VILLAGER, p0.add(0, 0.4, 0), fx.param(0, 4), random, 0, 0, 0);
            }
            case EARTHSHATTER -> {
                Vec3 end = fx.point(1);
                double len = p0.distanceTo(end);
                if (age == 0) RuneParticles.groundDebris(level, p0, 16, 0.2, random);
                if (age < len) {
                    Vec3 at = p0.add(RuneFxKit.flatDir(p0, end).scale(age + 1.0));
                    RuneParticles.groundDebris(level, at, 8, 0.12, random);
                    RuneParticles.spawn(level, ParticleTypes.CAMPFIRE_COSY_SMOKE, at, 0.3, random, 0, 0.02, 0);
                }
            }
            case NATURES_EMBRACE -> {
                Vec3 at = follow != null ? follow : p0;
                if (fx.stage == 1) {
                    if (age == 0) RuneParticles.burst(level, ParticleTypes.HAPPY_VILLAGER, at.add(0, 1.0, 0), 6, 0.08, random);
                    return;
                }
                if (age == 0) RuneParticles.burst(level, ParticleTypes.HEART, at.add(0, 2.1, 0), 3, 0.05, random);
                if (age % 4 == 0) RuneParticles.spawn(level, ParticleTypes.HAPPY_VILLAGER, at.add(0, 1.0, 0), 0.8, random, 0, 0.05, 0);
                if (age % 5 == 0) RuneParticles.spawn(level, new DustParticleOptions(LEAF, 1.0F), at.add(0, 0.2, 0), 1.2, random, 0, 0.06, 0);
            }
            default -> { }
        }
    }

    static Entity entity(int id) {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null || id < 0 ? null : mc.level.getEntity(id);
    }
}
