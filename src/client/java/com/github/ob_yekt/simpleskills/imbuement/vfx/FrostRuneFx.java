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
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/** Frost: crystalline ice growing out of the blade's strikes, frost spreading on the ground, shards. */
final class FrostRuneFx {
    private static final int WHITE = 0xF2FCFF;
    private static final int ICE = 0xCFF4FF;
    private static final int FROST = 0x7FD8FF;
    private static final int DEEP = 0x3FA8F0;

    private FrostRuneFx() {}

    static int life(RuneFx fx) {
        return switch (fx.type) {
            case ICE_LANCE -> 28;
            case FROST_NOVA -> 46;
            case GLACIAL_STEP -> (int) fx.param(0, 40) + 30;
            case ABSOLUTE_ZERO -> (int) Math.min(240, fx.param(1, 80)) + (int) fx.param(2, 8) + 24;
            default -> 30;
        };
    }

    static void draw(RuneVfxDraw d, RuneFx fx, double age, Vec3[] p, Vec3 follow, Vec3 cam) {
        switch (fx.type) {
            case ICE_LANCE -> iceLance(d, fx, age, p);
            case FROST_NOVA -> frostNova(d, fx, age, p);
            case GLACIAL_STEP -> glacialStep(d, fx, age, p, follow, cam);
            case ABSOLUTE_ZERO -> absoluteZero(d, fx, age, p);
            default -> { }
        }
    }

    // ------------------------------------------------------------------ Ice Lance

    private static void iceLance(RuneVfxDraw d, RuneFx fx, double age, Vec3[] p) {
        if (p.length < 2) return;
        Vec3 start = p[0];
        Vec3 end = p[1];
        Vec3 dir = end.subtract(start).normalize();
        double travel = Math.max(1.0, fx.param(1, 4));
        double t = clamp01(age / travel);
        Vec3 head = start.add(end.subtract(start).scale(t));
        float env = envelope(age, 0, 14, fx.life);
        boolean flying = age < travel + 0.5;
        Vec3 s1 = dir.cross(UP);
        if (s1.lengthSqr() < 1.0E-6) s1 = new Vec3(1, 0, 0);
        s1 = s1.normalize();
        Vec3 s2 = dir.cross(s1).normalize();
        // The crystal itself is drawn in saturated blue in the solid pass, so it stays ice in daylight; the
        // light pass only adds its pale shine.
        if (flying) {
            d.spike(head.subtract(dir.scale(2.2)), head, 0.24, d.glow ? ICE : FROST, d.glow ? 0.55F : 0.95F, 6);
            d.spike(head.subtract(dir.scale(2.2)), head.subtract(dir.scale(3.2)), 0.18, d.glow ? FROST : DEEP,
                    d.glow ? 0.5F : 0.9F, 6);
            // Fins of ice along the lance.
            for (int i = 0; i < 3; i++) {
                double ang = i * Math.PI * 2 / 3 + age * 0.4;
                Vec3 out = s1.scale(Math.cos(ang)).add(s2.scale(Math.sin(ang)));
                Vec3 base = head.subtract(dir.scale(1.6));
                d.spike(base, base.add(out.scale(0.35)).subtract(dir.scale(0.6)), 0.06, d.glow ? ICE : FROST,
                        d.glow ? 0.4F : 0.85F, 4);
            }
        }
        // The frost spiral it leaves behind: deep blue body, light on top.
        double len = start.distanceTo(head);
        Vec3 prev = null;
        for (double s = 0; s <= len; s += 0.3) {
            double ang = s * 2.2 + age * 0.6;
            Vec3 pt = start.add(dir.scale(s)).add(s1.scale(Math.cos(ang) * 0.32)).add(s2.scale(Math.sin(ang) * 0.32));
            if (prev != null) d.beam(prev, pt, 0.1, d.glow ? FROST : DEEP, env * (d.glow ? 0.55F : 0.6F));
            prev = pt;
        }
        if (!d.glow) {
            d.beam(start, head, 0.06, 0.4, DEEP, 0.0F, FROST, env * 0.45F);
            return;
        }
        d.beam(start, head, 0.1, 0.9, FROST, 0.0F, ICE, env * 0.6F);
        if (flying) d.flare(head, 0.6, age * 0.5, WHITE, 0.8F);
        double length = start.distanceTo(end);
        // Shards burst out of every enemy the lance passes through, as it reaches it.
        for (int i = 2; i < p.length; i++) {
            double reach = start.distanceTo(p[i]) / Math.max(0.5, length) * travel;
            if (age < reach) continue;
            float k = fade(age, reach, 12);
            d.flare(p[i], 1.3 * k + 0.2, age * 0.4 + i, ICE, k);
            for (int s = 0; s < 8; s++) {
                Vec3 out = RuneFxKit.hashDir(fx.seed, i * 13 + s);
                double r = (age - reach) * 0.22;
                d.beam(p[i].add(out.scale(r)), p[i].add(out.scale(r + 0.35)), 0.1, 0.0, WHITE, k, FROST, 0.0F);
            }
        }
        if (age >= travel) {
            float k = fade(age, travel, 14);
            d.flare(end, 2.0 * k + 0.2, age * 0.3, ICE, k);
            d.floatingGlyph(end, RuneFamily.FROST, 0.8 + (age - travel) * 0.08, FROST, k);
        }
    }

    // ------------------------------------------------------------------ Frost Nova

    private static void frostNova(RuneVfxDraw d, RuneFx fx, double age, Vec3[] p) {
        Vec3 c = p[0];
        Vec3 stab = p.length > 1 ? p[1] : c;
        double radius = fx.param(0, 5.0F);
        float env = envelope(age, 1, 16, fx.life);
        double grow = easeOut(age / 7.0);
        double shatter = clamp01((age - 20) / 10.0);
        // The ring of spikes bursting out from the stab.
        int spikes = 32;
        for (int i = 0; i < spikes; i++) {
            double ang = i * Math.PI * 2 / spikes + hash(fx.seed, i) * 0.12;
            double r = radius * grow * (0.82 + 0.18 * hash(fx.seed, i + 30));
            double h = (1.0 + 0.8 * hash(fx.seed, i + 60)) * (1.0 - shatter);
            if (h <= 0.02) continue;
            Vec3 base = around(c, r * 0.9, ang, 0.0);
            Vec3 tip = around(c, r * 1.12, ang, h * 1.4);
            d.spike(base, tip, 0.22 * (1.0 - shatter * 0.5), i % 3 == 0 ? FROST : ICE, d.glow ? env : 0.9F * env, 5);
        }
        // Shards thrown into the air that drive into the ground, then break.
        for (int i = 0; i < 14; i++) {
            double ang = hash(fx.seed, i + 200) * Math.PI * 2;
            double out = radius * (0.35 + 0.45 * hash(fx.seed, i + 210));
            double flight = clamp01(age / 7.0);
            double y = Math.sin(flight * Math.PI) * (1.2 + hash(fx.seed, i + 220));
            Vec3 at = around(c, out * flight, ang, y);
            Vec3 tilt = new Vec3(Math.cos(ang), -1.4 + flight * 0.6, Math.sin(ang)).normalize();
            double s = 1.0 - shatter;
            if (s > 0.02) d.spike(at.subtract(tilt.scale(0.25)), at.add(tilt.scale(0.4 * s)), 0.07 * s, WHITE, d.glow ? 0.7F * env : 0.9F, 4);
        }
        if (!d.glow) return;
        float f = flash(age, 0.0, 8.0);
        d.flare(stab.add(0, 0.4, 0), 2.4 * f + 0.2, age * 0.2, WHITE, f);
        RuneFxKit.cracks(d, stab, radius * 0.8, 9, fx.seed, FROST, WHITE, fade(age, 8, 18), easeOut(age / 4.0));
        d.disc(c.add(0, 0.04, 0), radius * grow, 48, FROST, 0.32F * env, 0.06F * env);
        RuneFxKit.shockwave(d, c, radius * grow, 1.0, 0.8 * fade(age, 2, 8), ICE, WHITE, fade(age, 3, 12));
        d.sigil(c, 2.0, -age * 0.12, RuneFamily.FROST, FROST, env, easeOut(age / 5.0));
        if (shatter > 0) {
            for (int i = 0; i < 24; i++) {
                double ang = hash(fx.seed, i + 90) * Math.PI * 2;
                double r = radius * (0.8 + 0.4 * hash(fx.seed, i + 120)) + shatter * 1.5;
                Vec3 a = around(c, r, ang, 0.4 + shatter * (1.0 + hash(fx.seed, i + 150)));
                d.flare(a, 0.25 * (1 - shatter), ang, ICE, (float) (1 - shatter));
            }
        }
    }

    // ------------------------------------------------------------------ Glacial Step

    private static void glacialStep(RuneVfxDraw d, RuneFx fx, double age, Vec3[] p, Vec3 follow, Vec3 cam) {
        List<Vec3> trail = new ArrayList<>();
        int recorded = Math.min(fx.trail.size(), 12);
        for (int i = 0; i < recorded; i++) trail.add(fx.trail.get(i).subtract(cam));
        if (trail.isEmpty()) trail.add(p[0]);
        float env = envelope(age, 1, 14, fx.life);
        for (int i = 0; i < trail.size(); i++) {
            Vec3 at = trail.get(i);
            double grow = easeOut((age - i) / 3.0);
            for (int k = 0; k < 3; k++) {
                double ang = hash(fx.seed, i * 3 + k) * Math.PI * 2;
                Vec3 base = around(at, 0.35 * hash(fx.seed, i * 3 + k + 40), ang, 0.0);
                Vec3 tip = base.add(Math.cos(ang) * 0.25, 0.6 + 0.6 * hash(fx.seed, i * 3 + k + 80), Math.sin(ang) * 0.25);
                d.spike(base, base.add(tip.subtract(base).scale(env * grow)), 0.14, k == 0 ? FROST : ICE,
                        d.glow ? env : 0.9F * env, 5);
            }
        }
        if (!d.glow) return;
        for (int i = 1; i < trail.size(); i++) {
            d.flatLine(trail.get(i - 1).add(0, 0.05, 0), trail.get(i).add(0, 0.05, 0), UP, 1.0, FROST, 0.45F * env);
            d.flatLine(trail.get(i - 1).add(0, 0.06, 0), trail.get(i).add(0, 0.06, 0), UP, 0.25, WHITE, 0.9F * env);
        }
        // Ghosts of the swordsman left in the frost during the dash.
        if (trail.size() > 2 && age < 14) {
            float g = fade(age, 3, 10);
            for (int i = 1; i < trail.size() - 1; i += 3) {
                Vec3 a = trail.get(i);
                Vec3 b = trail.get(Math.min(trail.size() - 1, i + 1));
                Vec3 dir = RuneFxKit.flatDir(a, b);
                double yaw = Math.toDegrees(Math.atan2(-dir.x, dir.z));
                RuneFxKit.afterimage(d, a, yaw, 1.8, i * 0.2, false, FROST, WHITE, g * 0.6F);
            }
        }
        if (follow != null && age < 12) {
            float k = fade(age, 4, 8);
            d.sprite(follow.add(0, 1.0, 0), 1.1, ICE, k * 0.6F);
            d.softRing(follow.add(0, 0.08, 0), 0.9, 0.4, 32, FROST, k);
        }
    }

    // ------------------------------------------------------------------ Absolute Zero

    private static void absoluteZero(RuneVfxDraw d, RuneFx fx, double age, Vec3[] p) {
        Vec3 c = p[0];
        double radius = fx.param(0, 6.0F);
        double freeze = Math.min(240, fx.param(1, 80));
        double wave = Math.max(1.0, fx.param(2, 8));
        float env = envelope(age, 2, 18, fx.life);
        double holdEnd = wave + freeze;
        double shatter = clamp01((age - holdEnd) / 8.0);
        double reach = radius * clamp01(age / wave);
        // The cold racing out from the planted blade: a ring of crystals rising as it passes.
        for (int i = 0; i < 48; i++) {
            double ang = i * Math.PI * 2 / 48 + hash(fx.seed, i) * 0.1;
            for (int ring = 0; ring < 4; ring++) {
                double r = radius * (0.25 + ring * 0.25) * (0.9 + 0.2 * hash(fx.seed, i * 4 + ring));
                if (r > reach) continue;
                double since = age - r / radius * wave;
                double h = (0.35 + 0.55 * hash(fx.seed, i * 4 + ring + 100)) * easeOut(since / 3.0) * (1.0 - shatter);
                if (h <= 0.02 || hash(fx.seed, i * 4 + ring + 300) < 0.45) continue;
                Vec3 base = around(c, r, ang, 0.0);
                Vec3 tip = around(c, r + 0.15, ang + 0.05, h);
                d.spike(base, tip, 0.12, ring % 2 == 0 ? ICE : FROST, d.glow ? 0.75F * env : 0.9F * env, 5);
            }
        }
        // Frozen enemies are sealed in ice when the wave reaches them.
        for (int i = 1; i < p.length; i++) {
            int base = 3 + (i - 1) * 3;
            double w = fx.param(base, 0.6F);
            double h = fx.param(base + 1, 1.8F);
            double delay = fx.param(base + 2, 0.0F);
            double grow = easeOut((age - delay) / 4.0) * (1.0 - shatter);
            if (grow <= 0) continue;
            Vec3 at = p[i];
            for (int k = 0; k < 7; k++) {
                double ang = k * Math.PI * 2 / 7 + hash(fx.seed, i * 7 + k) * 0.3;
                Vec3 b = around(at, w * 0.75 + 0.15, ang, 0.0);
                Vec3 tip = around(at, w * 0.25, ang + 0.2, (h + 0.5) * grow);
                // Translucent ice (solid pass) with only a faint glow, so the frozen enemy stays visible inside.
                d.spike(b, tip, 0.22, k % 2 == 0 ? ICE : FROST, d.glow ? 0.2F : 0.5F, 6);
            }
            if (d.glow) {
                d.sphere(at.add(0, h * 0.5, 0), Math.max(w, h * 0.5) + 0.3, FROST, 0.07F * (float) grow, 6, 12);
                d.flare(at.add(0, h + 0.4, 0), 0.35, age * 0.1 + i, ICE, 0.6F * (float) grow);
            }
        }
        if (!d.glow) return;
        float f = flash(age, 0.0, 10.0);
        d.flare(c.add(0, 0.6, 0), 3.4 * f + 0.2, age * 0.12, WHITE, f);
        d.beam(c, c.add(0, 6.0 * easeOut(age / 3.0), 0), 1.2 * f, 0.1, WHITE, f, FROST, 0.0F);
        RuneFxKit.cracks(d, c, radius * 1.1, 14, fx.seed, FROST, WHITE, env * 0.8F, clamp01(age / wave));
        d.sigil(c, radius, age * 0.05, RuneFamily.FROST, FROST, env, easeOut(age / 8.0));
        d.sigil(c, radius * 0.55, -age * 0.08, RuneFamily.FROST, ICE, env * 0.8F, easeOut((age - 3) / 8.0));
        RuneFxKit.shockwave(d, c, reach, 1.2, 1.4 * fade(age, wave * 0.5, wave), ICE, WHITE, fade(age, wave, 8));
        d.disc(c.add(0, 0.04, 0), reach, 48, FROST, 0.26F * env, 0.08F * env);
        if (shatter > 0) {
            RuneFxKit.sparks(d, c.add(0, 0.8, 0), age - holdEnd, fx.seed + 11, 30, 0.6, 0.03, 14, new Vec3(0, 0.5, 0),
                    FROST, WHITE, 0.06, (float) (1.0 - shatter));
        }
    }

    // ------------------------------------------------------------------ particles

    static void tick(ClientLevel level, RuneFx fx, int age, Vec3 follow) {
        RandomSource random = level.getRandom();
        Vec3 p0 = fx.point(0);
        switch (fx.type) {
            case ICE_LANCE -> {
                Vec3 end = fx.point(1);
                double travel = Math.max(1.0, fx.param(1, 4));
                if (age <= travel) {
                    Vec3 at = p0.add(end.subtract(p0).scale(clamp01(age / travel)));
                    for (int i = 0; i < 4; i++) RuneParticles.spawn(level, ParticleTypes.SNOWFLAKE, at, 0.3, random, 0, 0, 0);
                }
                if (age == (int) travel) RuneParticles.burst(level, ParticleTypes.SNOWFLAKE, end, 26, 0.2, random);
            }
            case FROST_NOVA -> {
                if (age == 0) {
                    RuneParticles.burst(level, ParticleTypes.SNOWFLAKE, p0.add(0, 0.8, 0), 60, 0.4, random);
                    RuneParticles.groundDebris(level, fx.point(1), 10, 0.15, random);
                }
                if (age == 20) RuneParticles.ring(level, ParticleTypes.CLOUD, p0.add(0, 0.5, 0), fx.param(0, 5), 30, random);
                if (age < 10) RuneParticles.ring(level, ParticleTypes.SNOWFLAKE, p0.add(0, 0.3, 0), fx.param(0, 5) * easeOut(age / 7.0), 8, random);
            }
            case GLACIAL_STEP -> {
                if (follow != null && age < 10) for (int i = 0; i < 4; i++) RuneParticles.spawn(level, ParticleTypes.SNOWFLAKE, follow.add(0, 0.3, 0), 0.4, random, 0, 0.02, 0);
            }
            case ABSOLUTE_ZERO -> {
                double radius = fx.param(0, 6);
                if (age == 0) {
                    RuneParticles.burst(level, ParticleTypes.SNOWFLAKE, p0.add(0, 1.0, 0), 80, 0.45, random);
                    RuneParticles.groundDebris(level, p0, 12, 0.15, random);
                }
                if (age % 2 == 0) {
                    double ang = random.nextDouble() * Math.PI * 2;
                    Vec3 at = around(p0, random.nextDouble() * radius, ang, 2.5 + random.nextDouble());
                    RuneParticles.add(level, ParticleTypes.SNOWFLAKE, at, -Math.sin(ang) * 0.15, -0.05, Math.cos(ang) * 0.15);
                }
            }
            default -> { }
        }
    }
}
