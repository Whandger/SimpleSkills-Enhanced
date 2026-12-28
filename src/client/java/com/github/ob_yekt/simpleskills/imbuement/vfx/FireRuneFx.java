package com.github.ob_yekt.simpleskills.imbuement.vfx;

import static com.github.ob_yekt.simpleskills.imbuement.vfx.RuneFxKit.UP;
import static com.github.ob_yekt.simpleskills.imbuement.vfx.RuneFxKit.around;
import static com.github.ob_yekt.simpleskills.imbuement.vfx.RuneFxKit.clamp01;
import static com.github.ob_yekt.simpleskills.imbuement.vfx.RuneFxKit.easeOut;
import static com.github.ob_yekt.simpleskills.imbuement.vfx.RuneFxKit.envelope;
import static com.github.ob_yekt.simpleskills.imbuement.vfx.RuneFxKit.fade;
import static com.github.ob_yekt.simpleskills.imbuement.vfx.RuneFxKit.flash;
import static com.github.ob_yekt.simpleskills.imbuement.vfx.RuneFxKit.hash;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/** Fire: aggressive flames, sparks, burning trails and explosions, all leaving from the blade. */
final class FireRuneFx {
    private static final int CORE = 0xFFF4C8;
    private static final int HOT = 0xFFC05A;
    private static final int FIRE = 0xFF7A26;
    private static final int EMBER = 0xFF3A10;
    private static final int ROCK = 0x3A1A0C;
    private static final int SMOKE = 0x2A2422;

    private FireRuneFx() {}

    static int life(RuneFx fx) {
        return switch (fx.type) {
            case INFERNO_SLASH -> (int) fx.param(0, 11) + 28;
            case FLAMEBURST -> 40;
            case PHOENIX_STRIKE -> 36;
            case METEOR_BRAND -> (int) (fx.param(1, 16) + fx.param(2, 14)) + 40;
            default -> 30;
        };
    }

    static void draw(RuneVfxDraw d, RuneFx fx, double age, Vec3[] p, Vec3 follow, Vec3 cam) {
        switch (fx.type) {
            case INFERNO_SLASH -> infernalStrike(d, fx, age, p);
            case FLAMEBURST -> blazingExplosion(d, fx, age, p);
            case PHOENIX_STRIKE -> phoenixStrike(d, fx, age, p, follow);
            case METEOR_BRAND -> meteorMark(d, fx, age, p);
            default -> { }
        }
    }

    // ------------------------------------------------------------------ Infernal Strike

    private static void infernalStrike(RuneVfxDraw d, RuneFx fx, double age, Vec3[] p) {
        if (p.length < 2) return;
        Vec3 start = p[0];
        Vec3 end = p[1];
        double length = Math.max(0.5, start.distanceTo(end));
        Vec3 dir = end.subtract(start).scale(1.0 / length);
        Vec3 side = RuneFxKit.side(dir);
        double front = Math.min(length, age);
        float env = envelope(age, 0.5, 12, fx.life);
        if (d.glow) {
            // Where the blade bit into the ground.
            float f = flash(age, 0.0, 8.0);
            d.flare(start.add(0, 0.3, 0), 1.6 * f + 0.2, age * 0.4, CORE, f);
            RuneFxKit.cracks(d, start, 1.7, 7, fx.seed, EMBER, HOT, fade(age, 6, 14), easeOut(age / 3.0));
            RuneFxKit.sparks(d, start.add(0, 0.2, 0), age, fx.seed, 18, 0.55, 0.025, 10, dir.scale(0.7).add(0, 0.6, 0),
                    EMBER, CORE, 0.07, env);
        }
        // The furrow the wave leaves: flames that die down behind it.
        for (double s = 0; s <= front; s += 0.45) {
            double passed = age - s;
            float a = fade(passed, 4, 18) * env;
            if (a <= 0.02F) continue;
            Vec3 base = start.add(dir.scale(s));
            if (d.glow) {
                double flicker = 0.7 + 0.3 * Math.sin(age * 2.1 + s * 3.3);
                double h = (0.7 + 0.7 * hash(fx.seed, (int) (s * 10))) * flicker * Math.min(1.0, passed / 2.0 + 0.4);
                Vec3 off = side.scale((hash(fx.seed, (int) (s * 7)) - 0.5) * 0.9);
                d.beam(base.add(off), base.add(off).add(0, h, 0), 0.6, 0.06, HOT, a, EMBER, 0.0F);
                d.disc(base.add(0, 0.04, 0), 0.8, 10, EMBER, a * 0.4F, 0.0F);
            } else if (passed > 3 && hash(fx.seed, (int) (s * 13)) > 0.6) {
                // Soot rising from the burned ground.
                double rise = (passed - 3) * 0.12;
                Vec3 c = base.add(0, 0.6 + rise, 0);
                d.quad(c.add(side.scale(0.25)), c.add(0, 0.35, 0), c.subtract(side.scale(0.25)), c.add(0, -0.25, 0),
                        SMOKE, a * 0.35F);
            }
        }
        if (!d.glow) return;
        Vec3 furrowEnd = start.add(dir.scale(front));
        d.flatLine(start.add(0, 0.05, 0), furrowEnd.add(0, 0.05, 0), UP, 0.55, EMBER, 0.7F * env);
        d.flatLine(start.add(0, 0.06, 0), furrowEnd.add(0, 0.06, 0), UP, 0.16, CORE, 0.85F * env);
        // The wave front: a curved wall of fire racing along the ground.
        if (age <= length + 2) {
            float a = (float) clamp01((length + 2 - age) / 3.0) * env;
            for (int j = -6; j <= 6; j++) {
                double t = j / 6.0;
                double bow = (1.0 - t * t) * 0.6;
                Vec3 base = start.add(dir.scale(Math.max(0.0, front - 0.6 + bow))).add(side.scale(t * 1.3));
                double tall = (1.1 + 0.6 * Math.sin(age * 2.7 + j * 1.3)) * (1.0 - Math.abs(t) * 0.45);
                d.beam(base, base.add(dir.scale(0.2)).add(0, tall, 0), 0.5, 0.04, CORE, a, FIRE, 0.0F);
            }
            d.sprite(start.add(dir.scale(front)).add(0, 0.6, 0), 1.2, FIRE, a * 0.5F);
        }
    }

    // ------------------------------------------------------------------ Blazing Explosion

    private static void blazingExplosion(RuneVfxDraw d, RuneFx fx, double age, Vec3[] p) {
        Vec3 feet = p[0].add(0, 0.05, 0);
        Vec3 contact = p.length > 1 ? p[1] : feet;
        double radius = fx.param(0, 5.0F);
        float env = envelope(age, 1, 14, fx.life);
        RuneFxKit.debris(d, contact, age, fx.seed, 12, 0.18, 0x5A4A3A, 16);
        if (!d.glow) return;
        float f = flash(age, 0.0, 7.0);
        d.flare(contact.add(0, 0.4, 0), 3.0 * f + 0.3, age * 0.3, CORE, f);
        d.sphere(contact.add(0, 0.3, 0), 0.4 + 1.6 * easeOut(age / 5.0), FIRE, f * 0.7F, 8, 16);
        RuneFxKit.cracks(d, contact, 2.4, 8, fx.seed, EMBER, HOT, fade(age, 6, 16), easeOut(age / 2.5));
        RuneFxKit.cracks(d, feet, radius * 0.9, 12, fx.seed + 7, EMBER, HOT, fade(age, 8, 18) * 0.7F, easeOut((age - 1) / 5.0));
        for (int wave = 0; wave < 3; wave++) {
            double t = (age - wave * 2.5) / 9.0;
            if (t < 0 || t > 1.4) continue;
            double r = radius * easeOut(t);
            float a = (float) (1.0 - clamp01(t / 1.4));
            RuneFxKit.shockwave(d, feet.add(0, wave * 0.04, 0), r, 0.9 - wave * 0.2, (1.9 - wave * 0.45) * a,
                    wave == 0 ? HOT : FIRE, CORE, a);
        }
        d.disc(feet, radius * 0.95, 40, EMBER, 0.35F * fade(age, 2, 16), 0.0F);
        // Tongues of flame licking outwards.
        for (int i = 0; i < 20; i++) {
            double ang = i * Math.PI * 2 / 20 + hash(fx.seed, i) * 0.3;
            double t = clamp01((age - hash(fx.seed, i + 40) * 3) / 10.0);
            if (t <= 0) continue;
            double r = radius * easeOut(t);
            float a = (float) (1.0 - t) * env;
            Vec3 base = around(feet, r * 0.35, ang, 0.1);
            Vec3 tip = around(feet, r, ang, 0.9 + 1.0 * Math.sin(t * Math.PI));
            d.beam(base, tip, 0.75, 0.05, HOT, a, EMBER, 0.0F);
        }
        RuneFxKit.sparks(d, contact.add(0, 0.3, 0), age, fx.seed + 3, 40, 0.7, 0.03, 16, new Vec3(0, 0.8, 0),
                EMBER, CORE, 0.08, env);
    }

    // ------------------------------------------------------------------ Phoenix Strike

    private static void phoenixStrike(RuneVfxDraw d, RuneFx fx, double age, Vec3[] p, Vec3 follow) {
        if (!d.glow || p.length < 2) return;
        Vec3 origin = p[0];
        Vec3 target = p[1];
        Vec3 dir = target.subtract(origin).normalize();
        Vec3 side = dir.cross(UP);
        if (side.lengthSqr() < 1.0E-6) side = new Vec3(1, 0, 0);
        side = side.normalize();
        Vec3 up = side.cross(dir).normalize();
        double fly = easeOut(age / 8.0);
        Vec3 body = origin.add(target.subtract(origin).scale(fly));
        float env = envelope(age, 1, 16, fx.life);
        double flap = Math.sin(age * 0.9) * 0.45;
        // Wings: fans of fiery feathers spreading from the strike.
        for (int w = -1; w <= 1; w += 2) {
            for (int f = 0; f < 9; f++) {
                double spread = 0.25 + f * 0.12;
                double len = 2.6 - f * 0.12;
                Vec3 feather = side.scale(w * Math.cos(spread))
                        .add(up.scale(Math.sin(spread) * 0.4 + flap * (1.0 - f / 9.0)))
                        .add(dir.scale(-0.35 - f * 0.06)).normalize();
                Vec3 tip = body.add(feather.scale(len * (0.6 + 0.4 * fly)));
                d.beam(body, tip, 0.55, 0.06, HOT, env, f % 2 == 0 ? FIRE : EMBER, 0.0F);
            }
        }
        for (int t = 0; t < 5; t++) {
            double off = (t - 2) * 0.18;
            Vec3 tip = body.subtract(dir.scale(3.4 - Math.abs(off) * 2)).add(side.scale(off * 2))
                    .add(up.scale(-0.3 + Math.sin(age * 0.5 + t) * 0.15));
            d.beam(body, tip, 0.45, 0.02, HOT, env * 0.9F, EMBER, 0.0F);
        }
        d.sprite(body, 1.1, HOT, env);
        d.flare(body.add(dir.scale(0.6)), 0.9, age * 0.5, CORE, env);
        // The thrust of fire that carries it.
        d.beam(origin, body, 0.25, 1.3, FIRE, 0.0F, HOT, env * 0.75F);
        if (age > 2) {
            float a = fade(age, 5, 16) * env;
            for (int i = 0; i < 14; i++) {
                double ang = (i / 13.0 - 0.5) * 1.6;
                Vec3 ray = dir.scale(Math.cos(ang)).add(side.scale(Math.sin(ang))).add(up.scale((hash(fx.seed, i) - 0.4) * 0.5));
                double reach = 6.0 * easeOut((age - 2) / 6.0);
                d.beam(origin.add(dir.scale(0.6)), origin.add(ray.scale(reach)), 0.3, 1.3, HOT, a, EMBER, 0.0F);
            }
        }
        if (age > 7) {
            float k = fade(age, 7, 14);
            d.flare(target, 3.0 * k + 0.4, age * 0.2, CORE, k);
            d.softRing(target.add(0, -0.9, 0), 0.5 + (age - 7) * 0.35, 0.8, 40, FIRE, k);
        }
        // Healing: embers of the phoenix flow back into the swordsman.
        if (fx.param(1, 0) > 0.0F && follow != null && age > 6) {
            Vec3 home = follow.add(0, 1.1, 0);
            for (int i = 0; i < 10; i++) {
                double t = clamp01((age - 6 - hash(fx.seed, i + 80) * 6) / 10.0);
                if (t <= 0 || t >= 1) continue;
                Vec3 from = target.add(RuneFxKit.hashDir(fx.seed, i + 90).scale(1.2));
                Vec3 mid = from.add(home).scale(0.5).add(0, 1.5, 0);
                Vec3 at = from.scale((1 - t) * (1 - t)).add(mid.scale(2 * t * (1 - t))).add(home.scale(t * t));
                d.sprite(at, 0.18, 0xFFD27A, (float) (1.0 - t) * env);
            }
        }
    }

    // ------------------------------------------------------------------ Meteor Mark

    private static void meteorMark(RuneVfxDraw d, RuneFx fx, double age, Vec3[] p) {
        if (p.length < 2) return;
        Vec3 target = p[0];
        Vec3 sky = p[1];
        Vec3 blade = p.length > 2 ? p[2] : target;
        double radius = fx.param(0, 4.0F);
        double mark = fx.param(1, 16);
        double fall = fx.param(2, 14);
        double impact = mark + fall;
        if (age < impact) {
            if (d.glow) {
                // The streak of fire the rising slash sent into the sky.
                if (age < 10) {
                    double rise = easeOut(age / 4.0) * 26.0;
                    float a = fade(age, 3, 7);
                    d.beam(blade, blade.add(0, rise, 0), 0.35, 0.9, HOT, a, FIRE, a * 0.4F);
                    d.beam(blade, blade.add(0, rise * 0.9, 0), 0.08, 0.25, CORE, a, HOT, 0.0F);
                    d.flare(blade.add(0, rise, 0), 1.2, age, CORE, a);
                }
                // The mark: a burning sigil and a ring that closes as the meteor nears.
                float warn = envelope(age, 3, 0, impact);
                double close = clamp01(age / impact);
                d.sigil(target, radius, age * 0.1, com.github.ob_yekt.simpleskills.imbuement.RuneFamily.FIRE, FIRE, warn,
                        easeOut(age / 8.0));
                d.softRing(target.add(0, 0.06, 0), radius * (1.0 - close) + 0.3, 0.35, 48, CORE, warn * 0.9F);
                d.disc(target.add(0, 0.04, 0), radius, 40, EMBER, 0.22F * warn, 0.0F);
                d.beam(target, sky, 0.08, 0.08, FIRE, warn * 0.35F, FIRE, 0.0F);
            }
            if (age >= mark) {
                double t = (age - mark) / fall;
                Vec3 meteor = sky.add(target.subtract(sky).scale(t * t));
                Vec3 back = sky.subtract(target).normalize();
                if (d.glow) {
                    d.sphere(meteor, 1.15, FIRE, 0.85F, 8, 14);
                    d.sprite(meteor, 2.4, HOT, 1.0F);
                    d.beam(meteor, meteor.add(back.scale(7.0)), 1.9, 0.1, CORE, 1.0F, EMBER, 0.0F);
                    d.beam(meteor, meteor.add(back.scale(4.0)), 0.9, 0.05, 0xFFFFFF, 0.9F, HOT, 0.0F);
                    for (int i = 0; i < 6; i++) {
                        double ang = age * 0.6 + i * Math.PI / 3;
                        Vec3 off = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                        d.beam(meteor.add(off), meteor.add(off).add(back.scale(3.0)), 0.35, 0.02, FIRE, 0.8F, EMBER, 0.0F);
                    }
                } else {
                    d.sphere(meteor, 0.8, ROCK, 1.0F, 6, 10);
                    for (int i = 0; i < 4; i++) {
                        Vec3 c = meteor.add(back.scale(1.2 + i * 1.1)).add(RuneFxKit.hashDir(fx.seed, i).scale(0.3));
                        d.sphere(c, 0.45 - i * 0.08, SMOKE, 0.45F - i * 0.09F, 4, 8);
                    }
                }
            }
            return;
        }
        double t = age - impact;
        RuneFxKit.debris(d, target, t, fx.seed, 18, 0.25, 0x4A3A2C, 18);
        if (!d.glow) return;
        float k = fade(t, 0, 24);
        float slow = fade(t, 6, 34);
        d.flare(target.add(0, 1.0, 0), 7.0 * fade(t, 0, 6) + 0.5, t * 0.15, CORE, fade(t, 0, 10));
        for (int wave = 0; wave < 3; wave++) {
            double tw = (t - wave * 2) / 12.0;
            if (tw < 0 || tw > 1) continue;
            double r = (radius + 3.0) * easeOut(tw);
            RuneFxKit.shockwave(d, target, r, 1.2 - wave * 0.3, 2.6 * (1 - tw), wave == 0 ? CORE : FIRE, CORE, (float) (1 - tw));
        }
        d.beam(target, target.add(0, 14.0 * easeOut(t / 4.0), 0), 2.6 * k, 0.3, HOT, k, FIRE, 0.0F);
        d.sphere(target.add(0, 0.6, 0), 1.0 + 3.2 * easeOut(t / 7.0), FIRE, fade(t, 0, 12) * 0.8F, 10, 18);
        d.disc(target.add(0, 0.05, 0), radius + 1.0, 40, EMBER, 0.55F * slow, 0.0F);
        RuneFxKit.cracks(d, target, radius * 1.3, 12, fx.seed, EMBER, HOT, slow, easeOut(t / 5.0));
        RuneFxKit.sparks(d, target.add(0, 0.5, 0), t, fx.seed + 5, 50, 1.0, 0.03, 20, new Vec3(0, 0.9, 0), EMBER, CORE,
                0.1, k);
    }

    // ------------------------------------------------------------------ particles

    static void tick(ClientLevel level, RuneFx fx, int age, Vec3 follow) {
        RandomSource random = level.getRandom();
        Vec3 p0 = fx.point(0);
        switch (fx.type) {
            case INFERNO_SLASH -> {
                Vec3 end = fx.point(1);
                double len = p0.distanceTo(end);
                if (age == 0) RuneParticles.groundDebris(level, p0, 8, 0.12, random);
                if (age <= len) {
                    Vec3 at = p0.add(end.subtract(p0).scale(Math.min(1.0, age / Math.max(0.5, len))));
                    for (int i = 0; i < 5; i++) RuneParticles.spawn(level, ParticleTypes.FLAME, at.add(0, 0.4, 0), 0.5, random, 0, 0.06, 0);
                    if (random.nextInt(2) == 0) RuneParticles.spawn(level, ParticleTypes.LAVA, at, 0.3, random, 0, 0, 0);
                    RuneParticles.spawn(level, ParticleTypes.SMOKE, at.add(0, 0.8, 0), 0.4, random, 0, 0.03, 0);
                }
            }
            case FLAMEBURST -> {
                Vec3 contact = fx.point(1);
                if (age == 0) {
                    RuneParticles.burst(level, ParticleTypes.FLAME, contact.add(0, 0.4, 0), 50, 0.35, random);
                    RuneParticles.burst(level, ParticleTypes.LAVA, contact.add(0, 0.4, 0), 8, 0.2, random);
                    RuneParticles.groundDebris(level, contact, 14, 0.18, random);
                }
                if (age < 12) RuneParticles.ring(level, ParticleTypes.FLAME, p0.add(0, 0.2, 0), fx.param(0, 5) * easeOut(age / 9.0), 8, random);
            }
            case PHOENIX_STRIKE -> {
                Vec3 target = fx.point(1);
                Vec3 at = p0.add(target.subtract(p0).scale(easeOut(age / 8.0)));
                if (age < 10) for (int i = 0; i < 4; i++) RuneParticles.spawn(level, ParticleTypes.FLAME, at, 0.6, random, 0, 0.03, 0);
                if (age == 7) RuneParticles.burst(level, ParticleTypes.FLAME, target, 30, 0.2, random);
            }
            case METEOR_BRAND -> {
                Vec3 sky = fx.point(1);
                int mark = (int) fx.param(1, 16);
                int fall = (int) fx.param(2, 14);
                if (age >= mark && age < mark + fall) {
                    double t = (age - mark) / (double) fall;
                    Vec3 m = sky.add(p0.subtract(sky).scale(t * t));
                    for (int i = 0; i < 6; i++) RuneParticles.spawn(level, ParticleTypes.FLAME, m, 0.6, random, 0, 0.05, 0);
                    RuneParticles.spawn(level, ParticleTypes.LARGE_SMOKE, m.add(0, 1, 0), 0.5, random, 0, 0.05, 0);
                }
                if (age == mark + fall) {
                    RuneParticles.burst(level, ParticleTypes.FLAME, p0.add(0, 0.5, 0), 80, 0.5, random);
                    RuneParticles.burst(level, ParticleTypes.LAVA, p0.add(0, 0.5, 0), 20, 0.3, random);
                    RuneParticles.burst(level, ParticleTypes.LARGE_SMOKE, p0.add(0, 1.0, 0), 24, 0.15, random);
                    RuneParticles.groundDebris(level, p0, 24, 0.3, random);
                    RuneVfxEffects.delayedShake(p0, 3.0F, 480, 90);
                }
                if (age > mark + fall && age < mark + fall + 30 && random.nextInt(2) == 0) {
                    RuneParticles.spawn(level, ParticleTypes.LAVA, p0, 2.5, random, 0, 0, 0);
                }
            }
            default -> { }
        }
    }
}
