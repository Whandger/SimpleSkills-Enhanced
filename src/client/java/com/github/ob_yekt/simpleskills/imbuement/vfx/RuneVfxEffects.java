package com.github.ob_yekt.simpleskills.imbuement.vfx;

import com.github.ob_yekt.simpleskills.imbuement.RuneFamily;
import com.github.ob_yekt.simpleskills.imbuement.RuneType;
import com.github.ob_yekt.simpleskills.imbuement.RunicVfx;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * The look of every rune power. Each effect has two halves: {@link #draw} builds light and solid geometry
 * every frame from the effect's age, and {@link #tick} adds vanilla particles once per tick for density.
 */
final class RuneVfxEffects {
    private static final Vec3 UP = new Vec3(0, 1, 0);

    // Palette
    private static final int FIRE = 0xFF6A2B;
    private static final int FIRE_HOT = 0xFFC05A;
    private static final int EMBER = 0xFF3A12;
    private static final int FROST = 0x7FD8FF;
    private static final int ICE = 0xCFF4FF;
    private static final int ARCANE = 0xB05CFF;
    private static final int ARCANE_PINK = 0xFF7BE5;
    private static final int NATURE = 0x6FD45A;
    private static final int LEAF = 0xB8F05A;
    private static final int BARK = 0x3B5A22;
    private static final int STONE = 0x6E6152;
    private static final int AMBER = 0xFFB347;
    private static final int LIGHTNING = 0xFFE14D;
    private static final int STORM = 0x9FD8FF;
    private static final int BLOOD = 0xE0263A;
    private static final int BLOOD_DARK = 0x6A0712;
    private static final int DIVINE = 0xFFE7A0;
    private static final int GOLD = 0xFFC94D;
    private static final int VOID = 0x8A4DFF;
    private static final int SOUL = 0x4FE3D6;

    private RuneVfxEffects() {}

    // ------------------------------------------------------------------ timing helpers

    private static double clamp01(double v) { return Math.max(0.0, Math.min(1.0, v)); }

    private static double easeOut(double t) {
        double k = clamp01(t);
        return 1.0 - (1.0 - k) * (1.0 - k) * (1.0 - k);
    }

    /** 0 to 1 over {@code in} ticks, stays 1, then back to 0 over the last {@code out} ticks of {@code life}. */
    private static float envelope(double age, double in, double out, double life) {
        double a = in <= 0 ? 1.0 : clamp01(age / in);
        double b = out <= 0 ? 1.0 : clamp01((life - age) / out);
        return (float) Math.min(a, b);
    }

    private static float fade(double age, double start, double length) {
        return (float) (1.0 - clamp01((age - start) / length));
    }

    private static double hash(long seed, int i) {
        long x = seed * 6364136223846793005L + i * 1442695040888963407L;
        x ^= (x >>> 33);
        x *= 0xff51afd7ed558ccdL;
        x ^= (x >>> 33);
        return (x >>> 11) / (double) (1L << 53);
    }

    private static Vec3 flatDir(Vec3 from, Vec3 to) {
        Vec3 d = new Vec3(to.x - from.x, 0, to.z - from.z);
        return d.lengthSqr() < 1.0E-6 ? new Vec3(0, 0, 1) : d.normalize();
    }

    private static Vec3 around(Vec3 c, double r, double ang, double y) {
        return c.add(Math.cos(ang) * r, y, Math.sin(ang) * r);
    }

    // ------------------------------------------------------------------ lifetimes

    static int life(RuneFx fx) {
        if (fx.kind == RunicVfx.ENGRAVE) return 44;
        return switch (fx.type) {
            case FLAMEBURST -> 34;
            case INFERNO_SLASH -> (int) fx.param(0, 11) + 30;
            case PHOENIX_STRIKE -> 34;
            case METEOR_BRAND -> 70;
            case ICE_LANCE -> 26;
            case FROST_NOVA -> 44;
            case GLACIAL_STEP -> (int) fx.param(0, 40) + 30;
            case ABSOLUTE_ZERO -> (int) Math.min(240, fx.param(1, 80)) + 24;
            case VOID_SLASH -> 24;
            case BLINK -> 26;
            case ARCANE_NOVA -> 36;
            case GRAVITON, RIFT -> (int) Math.min(400, fx.param(0, 80)) + 14;
            case ENTANGLE -> (int) Math.min(400, fx.param(1, 80)) + 14;
            case THORN_PRISON -> (int) Math.min(240, fx.param(1, 60)) + 14;
            case EARTHSHATTER -> (int) fx.param(0, 12) + 30;
            case NATURES_EMBRACE -> 64;
            case STORM_DASH -> 26;
            case THUNDERCLAP -> 32;
            case CHAIN_LIGHTNING -> 30;
            case OVERCHARGE -> (int) Math.max(20, fx.param(0, 100));
            case CRIMSON_HARVEST -> 36;
            case RADIANT_JUDGMENT -> 50;
            case SINGULARITY -> (int) Math.min(400, fx.param(0, 40)) + 26;
            case SOUL_WAVE -> 32;
        };
    }

    // ------------------------------------------------------------------ drawing

    static void draw(RuneVfxDraw d, RuneFx fx, double age, Vec3 cam, Vec3 followWorld) {
        Vec3 follow = followWorld == null ? null : followWorld.subtract(cam);
        Vec3[] p = new Vec3[fx.points.length];
        for (int i = 0; i < p.length; i++) p[i] = fx.points[i].subtract(cam);
        if (p.length == 0) return;
        if (fx.kind == RunicVfx.ENGRAVE) {
            engrave(d, fx, age, p);
            return;
        }
        switch (fx.type) {
            case FLAMEBURST -> flameburst(d, fx, age, p);
            case INFERNO_SLASH -> infernoSlash(d, fx, age, p);
            case PHOENIX_STRIKE -> phoenixStrike(d, fx, age, p);
            case METEOR_BRAND -> meteorBrand(d, fx, age, p);
            case ICE_LANCE -> iceLance(d, fx, age, p);
            case FROST_NOVA -> frostNova(d, fx, age, p);
            case GLACIAL_STEP -> glacialStep(d, fx, age, p, follow, cam);
            case ABSOLUTE_ZERO -> absoluteZero(d, fx, age, p);
            case VOID_SLASH -> voidSlash(d, fx, age, p);
            case BLINK -> blink(d, fx, age, p);
            case ARCANE_NOVA -> arcaneNova(d, fx, age, p);
            case GRAVITON -> graviton(d, fx, age, p);
            case RIFT -> rift(d, fx, age, p);
            case ENTANGLE -> entangle(d, fx, age, p);
            case THORN_PRISON -> thornPrison(d, fx, age, p);
            case EARTHSHATTER -> earthshatter(d, fx, age, p);
            case NATURES_EMBRACE -> naturesEmbrace(d, fx, age, follow != null ? follow : p[0]);
            case STORM_DASH -> stormDash(d, fx, age, follow, cam);
            case THUNDERCLAP -> thunderclap(d, fx, age, p);
            case CHAIN_LIGHTNING -> chainLightning(d, fx, age, p);
            case OVERCHARGE -> overcharge(d, fx, age, follow != null ? follow : p[0]);
            case CRIMSON_HARVEST -> crimsonHarvest(d, fx, age, p, follow);
            case RADIANT_JUDGMENT -> radiantJudgment(d, fx, age, p);
            case SINGULARITY -> singularity(d, fx, age, p);
            case SOUL_WAVE -> soulWave(d, fx, age, p);
        }
    }

    // ---------------------------------------------------------------- engraving at the Rune Table

    private static void engrave(RuneVfxDraw d, RuneFx fx, double age, Vec3[] p) {
        if (!d.glow) return;
        RuneFamily family = fx.type.family();
        int col = family.color();
        Vec3 top = p[0].add(0, -0.08, 0);
        float env = envelope(age, 4, 18, fx.life);
        d.sigil(top, 0.95, age * 0.12, fx.type, col, env, easeOut(age / 8.0));
        double h = 4.0 * easeOut(age / 6.0);
        d.beam(top, top.add(0, h, 0), 0.9, 0.2, RuneVfxDraw.hot(col, 0.5), env * 0.8F, col, 0.0F);
        d.beam(top, top.add(0, h * 0.8, 0), 0.25, 0.05, 0xFFFFFF, env, col, 0.0F);
        double glyphY = age < 14 ? 0.4 + 1.4 * easeOut(age / 10.0) : Math.max(0.15, 1.8 - (age - 14) * 0.35);
        d.floatingGlyph(top.add(0, glyphY, 0), fx.type, 0.35, col, env);
        if (age > 18 && age < 30) {
            float k = fade(age, 18, 12);
            d.flare(top.add(0, 0.3, 0), 1.4 * k + 0.2, age * 0.2, col, k);
            d.softRing(top.add(0, 0.05, 0), 0.4 + (age - 18) * 0.25, 0.4, 40, col, k);
        }
    }

    // ---------------------------------------------------------------- fire

    private static void flameburst(RuneVfxDraw d, RuneFx fx, double age, Vec3[] p) {
        if (!d.glow) return;
        Vec3 c = p[0].add(0, 0.05, 0);
        double radius = fx.param(0, 5.0f);
        float env = envelope(age, 2, 14, fx.life);
        d.sigil(c, 2.2, age * 0.15, RuneFamily.FIRE, FIRE, env, easeOut(age / 5.0));
        d.disc(c, radius * 0.9, 40, EMBER, 0.35F * fade(age, 2, 16), 0.0F);
        for (int wave = 0; wave < 3; wave++) {
            double t = (age - wave * 2.5) / 9.0;
            if (t < 0 || t > 1.4) continue;
            double r = radius * easeOut(t);
            float a = (float) (1.0 - clamp01(t / 1.4));
            d.softRing(c.add(0, 0.1 + wave * 0.05, 0), r, 0.9 - wave * 0.2, 56, wave == 0 ? FIRE_HOT : FIRE, a);
            d.wall(c, r, (1.8 - wave * 0.4) * a, 48, FIRE, a * 0.55F, 0.0F);
        }
        float burst = fade(age, 0, 7);
        if (burst > 0) {
            d.flare(c.add(0, 1.0, 0), 3.2 * burst + 0.3, age * 0.3, FIRE_HOT, burst);
            d.sphere(c.add(0, 0.8, 0), 1.0 + radius * 0.35 * easeOut(age / 6.0), FIRE, burst * 0.6F, 8, 16);
        }
        // Tongues of flame licking outwards.
        for (int i = 0; i < 18; i++) {
            double ang = i * Math.PI * 2 / 18 + hash(fx.seed, i) * 0.3;
            double t = clamp01((age - hash(fx.seed, i + 40) * 3) / 10.0);
            if (t <= 0) continue;
            double r = radius * easeOut(t);
            float a = (float) (1.0 - t) * env;
            Vec3 base = around(c, r * 0.35, ang, 0.1);
            Vec3 tip = around(c, r, ang, 0.8 + 0.9 * Math.sin(t * Math.PI));
            d.beam(base, tip, 0.7, 0.05, FIRE_HOT, a, EMBER, 0.0F);
        }
    }

    private static void infernoSlash(RuneVfxDraw d, RuneFx fx, double age, Vec3[] p) {
        if (!d.glow || p.length < 2) return;
        Vec3 start = p[0];
        Vec3 end = p[1];
        double length = Math.max(0.5, start.distanceTo(end));
        Vec3 dir = end.subtract(start).scale(1.0 / length);
        double front = Math.min(length, age);
        float env = envelope(age, 1, 14, fx.life);
        for (double s = 0; s <= front; s += 0.45) {
            double passed = age - s;
            float a = fade(passed, 6, 22) * env;
            if (a <= 0) continue;
            Vec3 base = start.add(dir.scale(s));
            double flicker = 0.75 + 0.25 * Math.sin(age * 1.7 + s * 3.1);
            double h = (1.2 + 0.8 * hash(fx.seed, (int) (s * 10))) * flicker * Math.min(1.0, passed / 2.0 + 0.3);
            Vec3 side = new Vec3(-dir.z, 0, dir.x).scale((hash(fx.seed, (int) (s * 7)) - 0.5) * 0.7);
            d.beam(base.add(side), base.add(side).add(0, h, 0), 0.75, 0.08, FIRE_HOT, a, EMBER, 0.0F);
            d.disc(base.add(0, 0.04, 0), 0.9, 10, EMBER, a * 0.35F, 0.0F);
        }
        // Scorched, glowing furrow.
        Vec3 furrowEnd = start.add(dir.scale(front));
        d.flatLine(start.add(0, 0.05, 0), furrowEnd.add(0, 0.05, 0), UP, 0.5, EMBER, 0.7F * env);
        d.flatLine(start.add(0, 0.06, 0), furrowEnd.add(0, 0.06, 0), UP, 0.16, FIRE_HOT, 0.9F * env);
        if (age <= length + 2) {
            Vec3 head = furrowEnd.add(0, 0.7, 0);
            d.crescent(head.subtract(dir.scale(1.2)), dir, 1.5, 0.9, 1.1, FIRE, env);
            d.flare(head, 1.3, age * 0.4, FIRE_HOT, env);
        }
    }

    private static void phoenixStrike(RuneVfxDraw d, RuneFx fx, double age, Vec3[] p) {
        if (!d.glow || p.length < 2) return;
        Vec3 origin = p[0];
        Vec3 target = p[1];
        Vec3 dir = target.subtract(origin).normalize();
        Vec3 side = dir.cross(UP);
        if (side.lengthSqr() < 1.0E-6) side = new Vec3(1, 0, 0);
        side = side.normalize();
        Vec3 up = side.cross(dir).normalize();
        double fly = easeOut(age / 9.0);
        Vec3 body = origin.add(target.subtract(origin).scale(fly));
        float env = envelope(age, 1, 16, fx.life);
        double flap = Math.sin(age * 0.9) * 0.45;
        // Wings: fans of fiery feathers.
        for (int w = -1; w <= 1; w += 2) {
            for (int f = 0; f < 9; f++) {
                double spread = 0.25 + f * 0.12;
                double len = 2.6 - f * 0.12;
                Vec3 feather = side.scale(w * Math.cos(spread))
                        .add(up.scale(Math.sin(spread) * 0.4 + flap * (1.0 - f / 9.0)))
                        .add(dir.scale(-0.35 - f * 0.06)).normalize();
                Vec3 tip = body.add(feather.scale(len * (0.6 + 0.4 * fly)));
                d.beam(body, tip, 0.55, 0.06, FIRE_HOT, env, f % 2 == 0 ? FIRE : EMBER, 0.0F);
            }
        }
        // Tail.
        for (int t = 0; t < 5; t++) {
            double off = (t - 2) * 0.18;
            Vec3 tip = body.subtract(dir.scale(3.4 - Math.abs(off) * 2)).add(side.scale(off * 2)).add(up.scale(-0.3 + Math.sin(age * 0.5 + t) * 0.15));
            d.beam(body, tip, 0.45, 0.02, FIRE_HOT, env * 0.9F, EMBER, 0.0F);
        }
        d.sprite(body, 1.1, FIRE_HOT, env);
        d.flare(body.add(dir.scale(0.6)), 0.9, age * 0.5, 0xFFF2C0, env);
        // Trail of fire back to the caster.
        d.beam(origin, body, 0.2, 1.3, FIRE, 0.0F, FIRE_HOT, env * 0.7F);
        // Cone of flame bursting forward.
        if (age > 3) {
            float a = fade(age, 6, 18) * env;
            for (int i = 0; i < 14; i++) {
                double ang = (i / 13.0 - 0.5) * 1.6;
                Vec3 ray = dir.scale(Math.cos(ang)).add(side.scale(Math.sin(ang))).add(up.scale((hash(fx.seed, i) - 0.4) * 0.5));
                double reach = 6.0 * easeOut((age - 3) / 6.0);
                d.beam(origin.add(dir.scale(0.6)), origin.add(ray.scale(reach)), 0.3, 1.4, FIRE_HOT, a, EMBER, 0.0F);
            }
        }
        if (age > 8) {
            float k = fade(age, 8, 14);
            d.flare(target, 3.0 * k + 0.4, age * 0.2, FIRE_HOT, k);
            d.softRing(target.add(0, -0.9, 0), 0.5 + (age - 8) * 0.35, 0.8, 40, FIRE, k);
        }
    }

    private static void meteorBrand(RuneVfxDraw d, RuneFx fx, double age, Vec3[] p) {
        if (p.length < 2) return;
        Vec3 target = p[0];
        Vec3 sky = p[1];
        double radius = fx.param(0, 4.0f);
        if (age < 30) {
            // Warning circle and targeting beam.
            if (d.glow) {
                float warn = envelope(age, 4, 0, 30);
                double pulse = 0.5 + 0.5 * Math.sin(age * 0.8);
                d.sigil(target, radius, age * 0.1, RuneFamily.FIRE, FIRE, warn, easeOut(age / 14.0));
                d.softRing(target.add(0, 0.06, 0), radius * (0.3 + 0.7 * pulse), 0.3, 48, EMBER, warn * 0.6F);
                d.beam(target, sky, 0.12, 0.12, FIRE, warn * 0.5F, FIRE, 0.0F);
            }
            if (age >= 16) {
                double t = (age - 16) / 14.0;
                double e = t * t;
                Vec3 meteor = sky.add(target.subtract(sky).scale(e));
                Vec3 back = sky.subtract(target).normalize();
                if (d.glow) {
                    d.sphere(meteor, 1.15, FIRE, 0.9F, 8, 14);
                    d.sprite(meteor, 2.4, FIRE_HOT, 1.0F);
                    d.beam(meteor, meteor.add(back.scale(7.0)), 1.9, 0.1, 0xFFF0C0, 1.0F, EMBER, 0.0F);
                    d.beam(meteor, meteor.add(back.scale(4.0)), 0.9, 0.05, 0xFFFFFF, 0.9F, FIRE_HOT, 0.0F);
                    for (int i = 0; i < 6; i++) {
                        double ang = age * 0.6 + i * Math.PI / 3;
                        Vec3 off = new Vec3(Math.cos(ang), 0, Math.sin(ang)).scale(1.0);
                        d.beam(meteor.add(off), meteor.add(off).add(back.scale(3.0)), 0.35, 0.02, FIRE, 0.8F, EMBER, 0.0F);
                    }
                } else {
                    d.sphere(meteor, 0.75, 0x3A1A0C, 1.0F, 6, 10);
                }
            }
            return;
        }
        double t = age - 30;
        if (!d.glow) return;
        float k = fade(t, 0, 24);
        float slow = fade(t, 6, 34);
        d.flare(target.add(0, 1.0, 0), 7.0 * fade(t, 0, 6) + 0.5, t * 0.15, 0xFFF2C0, fade(t, 0, 10));
        for (int wave = 0; wave < 3; wave++) {
            double tw = (t - wave * 2) / 12.0;
            if (tw < 0 || tw > 1) continue;
            double r = (radius + 3.0) * easeOut(tw);
            d.softRing(target.add(0, 0.1, 0), r, 1.2 - wave * 0.3, 64, wave == 0 ? 0xFFF0C0 : FIRE, (float) (1 - tw));
            d.wall(target, r, 2.5 * (1 - tw), 56, FIRE, (float) (1 - tw) * 0.5F, 0.0F);
        }
        d.beam(target, target.add(0, 14.0 * easeOut(t / 4.0), 0), 2.6 * k, 0.3, FIRE_HOT, k, FIRE, 0.0F);
        d.sphere(target.add(0, 0.6, 0), 1.0 + 3.2 * easeOut(t / 7.0), FIRE, fade(t, 0, 12) * 0.8F, 10, 18);
        d.disc(target.add(0, 0.05, 0), radius + 1.0, 40, EMBER, 0.55F * slow, 0.0F);
        // Glowing cracks radiating from the crater.
        for (int i = 0; i < 12; i++) {
            double ang = i * Math.PI * 2 / 12 + hash(fx.seed, i) * 0.4;
            double len = radius * (0.7 + 0.6 * hash(fx.seed, i + 20)) * easeOut(t / 5.0);
            Vec3 a = target.add(0, 0.07, 0);
            Vec3 mid = around(target, len * 0.5, ang + (hash(fx.seed, i + 50) - 0.5) * 0.4, 0.07);
            Vec3 b = around(target, len, ang, 0.07);
            d.flatLine(a, mid, UP, 0.22, FIRE_HOT, slow);
            d.flatLine(mid, b, UP, 0.14, FIRE, slow);
        }
    }

    // ---------------------------------------------------------------- frost

    private static void iceLance(RuneVfxDraw d, RuneFx fx, double age, Vec3[] p) {
        if (p.length < 2) return;
        Vec3 start = p[0];
        Vec3 end = p[1];
        Vec3 dir = end.subtract(start).normalize();
        double travel = clamp01(age / 4.0);
        Vec3 head = start.add(end.subtract(start).scale(travel));
        float env = envelope(age, 0, 14, fx.life);
        boolean flying = age < 4.5;
        if (flying) {
            d.spike(head.subtract(dir.scale(2.4)), head, 0.26, ICE, d.glow ? 1.0F : 0.92F, 6);
            d.spike(head.subtract(dir.scale(2.4)), head.subtract(dir.scale(3.4)), 0.2, FROST, d.glow ? 0.8F : 0.85F, 6);
        }
        if (!d.glow) return;
        d.beam(start, head, 0.1, 0.9, FROST, 0.0F, ICE, env);
        // Frost spiral around the path.
        Vec3 s1 = dir.cross(UP);
        if (s1.lengthSqr() < 1.0E-6) s1 = new Vec3(1, 0, 0);
        s1 = s1.normalize();
        Vec3 s2 = dir.cross(s1).normalize();
        double len = start.distanceTo(head);
        Vec3 prev = null;
        for (double s = 0; s <= len; s += 0.35) {
            double ang = s * 2.2 + age * 0.6;
            Vec3 pt = start.add(dir.scale(s)).add(s1.scale(Math.cos(ang) * 0.35)).add(s2.scale(Math.sin(ang) * 0.35));
            if (prev != null) d.beam(prev, pt, 0.12, FROST, env * 0.8F);
            prev = pt;
        }
        if (flying) d.flare(head, 0.9, age * 0.5, 0xFFFFFF, 1.0F);
        if (age >= 4) {
            float k = fade(age, 4, 16);
            d.flare(end, 2.2 * k + 0.2, age * 0.3, ICE, k);
            d.floatingGlyph(end, RuneFamily.FROST, 0.9 + (age - 4) * 0.08, FROST, k);
            for (int i = 0; i < 10; i++) {
                Vec3 out = new Vec3(hash(fx.seed, i) - 0.5, hash(fx.seed, i + 10) - 0.3, hash(fx.seed, i + 20) - 0.5).normalize();
                double r = (age - 4) * 0.25;
                d.beam(end.add(out.scale(r)), end.add(out.scale(r + 0.5)), 0.12, 0.0, ICE, k, FROST, 0.0F);
            }
        }
        for (int i = 2; i < p.length; i++) {
            float k = fade(age, 1, 12);
            d.flare(p[i], 1.2 * k + 0.2, age * 0.4 + i, ICE, k);
        }
    }

    private static void frostNova(RuneVfxDraw d, RuneFx fx, double age, Vec3[] p) {
        Vec3 c = p[0];
        double radius = fx.param(0, 5.0f);
        float env = envelope(age, 2, 16, fx.life);
        double grow = easeOut(age / 7.0);
        double shatter = clamp01((age - 18) / 10.0);
        int spikes = 30;
        for (int i = 0; i < spikes; i++) {
            double ang = i * Math.PI * 2 / spikes + hash(fx.seed, i) * 0.12;
            double r = radius * grow * (0.85 + 0.15 * hash(fx.seed, i + 30));
            double h = (1.0 + 0.7 * hash(fx.seed, i + 60)) * (1.0 - shatter);
            if (h <= 0.02) continue;
            Vec3 base = around(c, r * 0.92, ang, 0.0);
            Vec3 tip = around(c, r * 1.12, ang, h * 1.4);
            d.spike(base, tip, 0.22 * (1.0 - shatter * 0.5), i % 3 == 0 ? FROST : ICE, d.glow ? env : 0.9F * env, 5);
        }
        if (!d.glow) return;
        d.sigil(c, 2.0, -age * 0.12, RuneFamily.FROST, FROST, env, easeOut(age / 5.0));
        d.softRing(c.add(0, 0.1, 0), radius * grow, 1.0, 64, ICE, fade(age, 3, 12));
        d.disc(c.add(0, 0.05, 0), radius * grow, 48, FROST, 0.3F * env, 0.05F * env);
        d.flare(c.add(0, 1.0, 0), 2.6 * fade(age, 0, 6) + 0.2, age * 0.2, 0xFFFFFF, fade(age, 0, 8));
        d.floatingGlyph(c.add(0, 1.4 + age * 0.04, 0), RuneFamily.FROST, 0.7, FROST, env * 0.9F);
        if (shatter > 0) {
            for (int i = 0; i < 20; i++) {
                double ang = hash(fx.seed, i + 90) * Math.PI * 2;
                double r = radius * (0.8 + 0.4 * hash(fx.seed, i + 120)) + shatter * 1.5;
                Vec3 a = around(c, r, ang, 0.4 + shatter * (1.0 + hash(fx.seed, i + 150)));
                d.flare(a, 0.25 * (1 - shatter), ang, ICE, (float) (1 - shatter));
            }
        }
    }

    private static void glacialStep(RuneVfxDraw d, RuneFx fx, double age, Vec3[] p, Vec3 follow, Vec3 cam) {
        List<Vec3> trail = new ArrayList<>();
        int recorded = Math.min(fx.trail.size(), 12);
        for (int i = 0; i < recorded; i++) trail.add(fx.trail.get(i).subtract(cam));
        if (trail.isEmpty()) trail.add(p[0]);
        double life = fx.life;
        float env = envelope(age, 1, 14, life);
        for (int i = 0; i < trail.size(); i++) {
            Vec3 at = trail.get(i);
            for (int k = 0; k < 3; k++) {
                double ang = hash(fx.seed, i * 3 + k) * Math.PI * 2;
                Vec3 base = around(at, 0.35 * hash(fx.seed, i * 3 + k + 40), ang, 0.0);
                Vec3 tip = base.add(Math.cos(ang) * 0.25, 0.6 + 0.6 * hash(fx.seed, i * 3 + k + 80), Math.sin(ang) * 0.25);
                d.spike(base, tip.scale(1.0).subtract(base).scale(env).add(base), 0.14, k == 0 ? FROST : ICE,
                        d.glow ? env : 0.9F * env, 5);
            }
        }
        if (!d.glow) return;
        for (int i = 1; i < trail.size(); i++) {
            d.flatLine(trail.get(i - 1).add(0, 0.05, 0), trail.get(i).add(0, 0.05, 0), UP, 0.9, FROST, 0.45F * env);
            d.flatLine(trail.get(i - 1).add(0, 0.06, 0), trail.get(i).add(0, 0.06, 0), UP, 0.25, ICE, 0.9F * env);
        }
        if (follow != null && age < 12) {
            float k = fade(age, 4, 8);
            d.sprite(follow.add(0, 1.0, 0), 1.1, ICE, k * 0.7F);
            d.softRing(follow.add(0, 0.08, 0), 0.9, 0.4, 32, FROST, k);
        }
    }

    private static void absoluteZero(RuneVfxDraw d, RuneFx fx, double age, Vec3[] p) {
        Vec3 c = p[0];
        double radius = fx.param(0, 6.0f);
        float env = envelope(age, 3, 18, fx.life);
        double holdEnd = fx.life - 18;
        double shatter = clamp01((age - holdEnd) / 8.0);
        for (int i = 1; i < p.length; i++) {
            double w = fx.param(2 + (i - 1) * 2, 0.6f);
            double h = fx.param(3 + (i - 1) * 2, 1.8f);
            Vec3 base = p[i];
            double grow = easeOut((age - 2) / 6.0) * (1.0 - shatter);
            if (grow <= 0) continue;
            for (int k = 0; k < 7; k++) {
                double ang = k * Math.PI * 2 / 7 + hash(fx.seed, i * 7 + k) * 0.3;
                Vec3 b = around(base, w * 0.75 + 0.15, ang, 0.0);
                Vec3 tip = around(base, w * 0.25, ang + 0.2, (h + 0.5) * grow);
                d.spike(b, tip, 0.25, k % 2 == 0 ? ICE : FROST, d.glow ? 0.9F : 0.55F, 6);
            }
            if (d.glow) {
                d.sphere(base.add(0, h * 0.5, 0), Math.max(w, h * 0.5) + 0.3, FROST, 0.35F * (float) grow, 6, 12);
                d.flare(base.add(0, h + 0.4, 0), 0.6, age * 0.1 + i, ICE, (float) grow);
            }
        }
        if (!d.glow) return;
        d.sigil(c, radius, age * 0.05, RuneFamily.FROST, FROST, env, easeOut(age / 8.0));
        d.sigil(c, radius * 0.55, -age * 0.08, RuneFamily.FROST, ICE, env * 0.8F, easeOut((age - 3) / 8.0));
        double dome = radius * easeOut(age / 9.0);
        d.sphere(c, dome, ICE, 0.45F * fade(age, 6, 16), 10, 24);
        d.softRing(c.add(0, 0.1, 0), dome, 1.2, 64, 0xFFFFFF, fade(age, 2, 12));
        d.disc(c.add(0, 0.04, 0), radius, 48, FROST, 0.28F * env, 0.08F * env);
        d.flare(c.add(0, 1.2, 0), 3.4 * fade(age, 0, 8) + 0.2, age * 0.12, 0xFFFFFF, fade(age, 0, 10));
    }

    // ---------------------------------------------------------------- arcane

    private static void voidSlash(RuneVfxDraw d, RuneFx fx, double age, Vec3[] p) {
        if (!d.glow || p.length < 2) return;
        Vec3 start = p[0];
        Vec3 end = p[1];
        double length = Math.max(0.5, start.distanceTo(end));
        Vec3 dir = end.subtract(start).scale(1.0 / length);
        double front = length * easeOut(age / 6.0);
        float env = envelope(age, 0, 16, fx.life);
        for (int ghost = 0; ghost < 4; ghost++) {
            double at = front - ghost * 1.4;
            if (at < 0) continue;
            float a = env * (1.0F - ghost * 0.24F);
            Vec3 center = start.add(dir.scale(at - 1.6));
            d.crescent(center, dir, 2.2, 1.1 - ghost * 0.15, 1.15, ghost == 0 ? ARCANE_PINK : ARCANE, a);
        }
        d.flatLine(start.add(0, -0.6, 0), start.add(dir.scale(front)).add(0, -0.6, 0), UP, 0.25, ARCANE, env * 0.6F);
        for (int i = 0; i < 8; i++) {
            double s = hash(fx.seed, i) * front;
            Vec3 at = start.add(dir.scale(s)).add(0, (hash(fx.seed, i + 8) - 0.5) * 1.2, 0);
            float a = (float) (0.5 + 0.5 * Math.sin(age * 1.3 + i * 2.0)) * env;
            d.floatingGlyph(at, RuneFamily.ARCANE, 0.28, ARCANE_PINK, a);
        }
        d.flare(start.add(dir.scale(front)), 1.4 * env + 0.2, age * 0.4, ARCANE_PINK, env);
    }

    private static void blink(RuneVfxDraw d, RuneFx fx, double age, Vec3[] p) {
        if (!d.glow || p.length < 2) return;
        Vec3 from = p[0];
        Vec3 to = p[1];
        float env = envelope(age, 0, 14, fx.life);
        float early = fade(age, 0, 8);
        // Collapse at the starting point.
        d.softRing(from.add(0, 1.0, 0), 1.6 * (1.0 - clamp01(age / 6.0)) + 0.05, 0.4, 32, ARCANE, early);
        d.sigil(from, 1.3, age * 0.3, RuneFamily.ARCANE, ARCANE, early, 1.0);
        Vec3 standing = from.add(0, 1.1, 0);
        d.glyph(standing, flatDir(from, to).cross(UP), UP, RuneFamily.ARCANE, 0.45, 0.8, 0.08, ARCANE_PINK, early);
        // Streak.
        d.beam(from.add(0, 1.0, 0), to.add(0, 1.0, 0), 1.0 * early, 0.4 * early, ARCANE, early * 0.6F, ARCANE_PINK, early);
        d.beam(from.add(0, 1.0, 0), to.add(0, 1.0, 0), 0.2, 0xFFFFFF, early);
        // Arrival burst.
        d.sigil(to, 1.6, -age * 0.2, RuneFamily.ARCANE, ARCANE, env, easeOut(age / 5.0));
        d.softRing(to.add(0, 0.1, 0), 0.3 + age * 0.18, 0.5, 40, ARCANE_PINK, env);
        d.flare(to.add(0, 1.0, 0), 1.8 * early + 0.3, age * 0.3, ARCANE_PINK, env);
    }

    private static void arcaneNova(RuneVfxDraw d, RuneFx fx, double age, Vec3[] p) {
        if (!d.glow) return;
        Vec3 c = p[0];
        double radius = fx.param(0, 6.0f);
        float env = envelope(age, 2, 16, fx.life);
        d.sigil(c, radius * 0.75, age * 0.2, RuneFamily.ARCANE, ARCANE, env, easeOut(age / 6.0));
        double grow = easeOut(age / 8.0);
        d.sphere(c.add(0, 1.0, 0), radius * grow, ARCANE, 0.55F * fade(age, 4, 14), 10, 22);
        d.softRing(c.add(0, 0.1, 0), radius * grow, 1.0, 64, ARCANE_PINK, fade(age, 3, 12));
        // Three tilted rings spinning around the caster.
        for (int r = 0; r < 3; r++) {
            double tilt = 0.6 + r * 0.5;
            double spin = age * (0.18 + r * 0.05) + r * 2.0;
            double rr = (1.4 + r * 0.6) * (0.6 + 0.4 * grow);
            Vec3 center = c.add(0, 1.1, 0);
            Vec3 prev = null;
            for (int i = 0; i <= 40; i++) {
                double a = i * Math.PI * 2 / 40;
                double x = Math.cos(a) * rr;
                double y = Math.sin(a) * rr * Math.sin(tilt);
                double z = Math.sin(a) * rr * Math.cos(tilt);
                double rx = x * Math.cos(spin) - z * Math.sin(spin);
                double rz = x * Math.sin(spin) + z * Math.cos(spin);
                Vec3 pt = center.add(rx, y, rz);
                if (prev != null) d.beam(prev, pt, 0.1, r == 1 ? ARCANE_PINK : ARCANE, env);
                prev = pt;
            }
        }
        for (int i = 0; i < 6; i++) {
            double ang = age * 0.15 + i * Math.PI / 3;
            Vec3 at = around(c, 2.2, ang, 1.0 + age * 0.06 + Math.sin(age * 0.3 + i) * 0.2);
            d.floatingGlyph(at, RuneFamily.ARCANE, 0.35, ARCANE_PINK, env);
        }
        d.flare(c.add(0, 1.1, 0), 3.0 * fade(age, 0, 7) + 0.3, age * 0.25, ARCANE_PINK, fade(age, 0, 10));
    }

    private static void vortex(RuneVfxDraw d, Vec3 c, double outer, double age, int arms, int col, int hot, float alpha) {
        for (int arm = 0; arm < arms; arm++) {
            Vec3 prev = null;
            for (int i = 0; i <= 24; i++) {
                double t = i / 24.0;
                double r = outer * (1.0 - t) + 0.25;
                double ang = age * 0.35 + arm * Math.PI * 2 / arms + t * 3.2;
                Vec3 pt = around(c, r, ang, Math.sin(t * Math.PI) * 0.15);
                if (prev != null) d.beam(prev, pt, 0.08 + 0.22 * t, RuneVfxDraw.mix(col, hot, t), alpha * (float) (0.25 + 0.75 * t));
                prev = pt;
            }
        }
    }

    private static void graviton(RuneVfxDraw d, RuneFx fx, double age, Vec3[] p) {
        Vec3 c = p[0];
        double duration = Math.min(400, fx.param(0, 80));
        double outer = Math.min(4.0, fx.param(1, 7.0f) * 0.55);
        float env = envelope(age, 5, 10, fx.life);
        double collapse = clamp01((age - duration) / 4.0);
        double core = 0.45 * (1.0 + 0.12 * Math.sin(age * 0.9)) * (1.0 - collapse);
        if (!d.glow) {
            d.sphere(c, core, 0x07000F, env, 8, 14);
            return;
        }
        vortex(d, c, outer * (1.0 - collapse), age, 4, VOID, ARCANE_PINK, env);
        d.sphere(c, core + 0.3, ARCANE, 0.8F * env, 8, 14);
        d.softRing(c, 1.1 * (1.0 - collapse), 0.25, 48, 0xFFFFFF, env * 0.8F);
        for (int k = 0; k < 2; k++) {
            double phase = ((age + k * 10) % 20) / 20.0;
            d.softRing(c, 7.0 * (1.0 - phase), 0.4, 56, ARCANE, (float) (phase) * env * 0.6F);
        }
        d.sigil(c.add(0, -0.75, 0), 3.0, age * 0.1, RuneFamily.ARCANE, ARCANE, env * 0.8F, easeOut(age / 8.0));
        for (int i = 0; i < 5; i++) {
            double ang = -age * 0.25 + i * Math.PI * 2 / 5;
            d.floatingGlyph(around(c, 1.8, ang, Math.sin(age * 0.2 + i) * 0.4), RuneFamily.ARCANE, 0.25, ARCANE_PINK, env);
        }
        if (collapse > 0) d.flare(c, 3.0 * (1.0 - Math.abs(collapse - 0.5) * 2) + 0.5, age, ARCANE_PINK, env);
    }

    private static void rift(RuneVfxDraw d, RuneFx fx, double age, Vec3[] p) {
        Vec3 c = p[0];
        double duration = Math.min(400, fx.param(0, 80));
        double radius = fx.param(1, 4.0f);
        float env = envelope(age, 6, 10, fx.life);
        double open = easeOut(age / 6.0) * clamp01((fx.life - age) / 8.0);
        Vec3 view = c.lengthSqr() < 1.0E-6 ? new Vec3(0, 0, 1) : c.normalize();
        Vec3 side = view.cross(UP);
        if (side.lengthSqr() < 1.0E-6) side = new Vec3(1, 0, 0);
        side = side.normalize();
        int steps = 14;
        Vec3[] left = new Vec3[steps + 1];
        Vec3[] right = new Vec3[steps + 1];
        for (int i = 0; i <= steps; i++) {
            double t = i / (double) steps;
            double y = (t - 0.5) * 3.0 * open;
            double width = Math.sin(t * Math.PI) * 0.55 * open * (0.85 + 0.15 * Math.sin(age * 0.8 + i));
            double jag = (hash(fx.seed, i) - 0.5) * 0.35 * open;
            Vec3 mid = c.add(side.scale(jag)).add(0, y, 0);
            left[i] = mid.subtract(side.scale(width));
            right[i] = mid.add(side.scale(width));
        }
        for (int i = 0; i < steps; i++) {
            if (!d.glow) {
                d.quad(left[i], right[i], right[i + 1], left[i + 1], 0x05000A, 0.95F * env);
            } else {
                d.glowLine(left[i], left[i + 1], 0.12, ARCANE_PINK, env);
                d.glowLine(right[i], right[i + 1], 0.12, ARCANE_PINK, env);
            }
        }
        if (!d.glow) return;
        d.sprite(c, 1.8 * open, ARCANE, env * 0.6F);
        d.sigil(c.add(0, -1.0, 0), radius, -age * 0.08, RuneFamily.ARCANE, ARCANE, env * 0.85F, easeOut(age / 10.0));
        double phase = (age % 10) / 10.0;
        if (age < duration) d.softRing(c.add(0, -0.95, 0), radius * phase, 0.6, 48, ARCANE_PINK, (float) (1.0 - phase) * env);
        for (int i = 0; i < 6; i++) {
            double ang = age * 0.12 + i * Math.PI / 3;
            Vec3 at = around(c, 1.4 + 0.3 * Math.sin(age * 0.2 + i), ang, Math.sin(age * 0.15 + i * 1.3) * 1.0);
            d.sprite(at, 0.18, ARCANE_PINK, env);
        }
    }

    // ---------------------------------------------------------------- nature

    private static void vine(RuneVfxDraw d, Vec3 base, double height, double sway, long seed, int index,
                             double grow, float alpha) {
        int segs = 7;
        Vec3 prev = base;
        double ang = hash(seed, index) * Math.PI * 2;
        for (int s = 1; s <= segs; s++) {
            double t = s / (double) segs;
            if (t > grow) break;
            double curl = Math.sin(t * 4.0 + sway + index) * 0.35 * t;
            Vec3 pt = base.add(Math.cos(ang + t * 2.5) * curl, height * t, Math.sin(ang + t * 2.5) * curl);
            double r = 0.11 * (1.0 - t * 0.7);
            if (d.glow) {
                d.beam(prev, pt, r * 2.2, NATURE, alpha * 0.35F);
            } else {
                d.spike(prev, pt.add(pt.subtract(prev).scale(0.15)), r, BARK, alpha, 5);
            }
            if (s % 2 == 0 && d.glow) d.sprite(pt, 0.14, LEAF, alpha * 0.9F);
            prev = pt;
        }
        if (d.glow && grow >= 1.0) d.flare(prev, 0.22, sway, LEAF, alpha);
    }

    private static void entangle(RuneVfxDraw d, RuneFx fx, double age, Vec3[] p) {
        Vec3 c = p[0];
        double radius = fx.param(0, 4.5f);
        float env = envelope(age, 4, 10, fx.life);
        double grow = easeOut(age / 10.0) * clamp01((fx.life - age) / 10.0);
        for (int i = 0; i < 16; i++) {
            double ang = hash(fx.seed, i) * Math.PI * 2;
            double r = Math.sqrt(hash(fx.seed, i + 16)) * radius * 0.9;
            Vec3 base = around(c, r, ang, 0.0);
            vine(d, base, 1.2 + hash(fx.seed, i + 32) * 1.0, age * 0.12, fx.seed, i, grow, env);
        }
        if (!d.glow) return;
        d.sigil(c, radius, age * 0.04, RuneFamily.NATURE, NATURE, env, easeOut(age / 10.0));
        d.disc(c.add(0, 0.04, 0), radius, 40, NATURE, 0.25F * env, 0.05F * env);
    }

    private static void thornPrison(RuneVfxDraw d, RuneFx fx, double age, Vec3[] p) {
        float env = envelope(age, 3, 10, fx.life);
        double grow = easeOut(age / 6.0) * clamp01((fx.life - age) / 8.0);
        for (int i = 1; i < p.length; i++) {
            double w = fx.param(2 + (i - 1) * 2, 0.6f);
            double h = fx.param(3 + (i - 1) * 2, 1.8f);
            Vec3 base = p[i];
            for (int k = 0; k < 8; k++) {
                double ang = k * Math.PI * 2 / 8 + hash(fx.seed, i * 8 + k) * 0.25;
                Vec3 b = around(base, w * 0.8 + 0.35, ang, 0.0);
                Vec3 mid = around(base, w * 0.9 + 0.45, ang + 0.15, (h + 0.3) * 0.5 * grow);
                Vec3 tip = around(base, w * 0.2, ang + 0.35, (h + 0.5) * grow);
                d.spike(b, mid, 0.13, d.glow ? NATURE : BARK, d.glow ? 0.5F * env : env, 5);
                d.spike(mid, tip, 0.09, d.glow ? LEAF : BARK, d.glow ? 0.5F * env : env, 5);
                if (!d.glow) {
                    Vec3 barb = mid.add(Math.cos(ang) * 0.3, 0.15, Math.sin(ang) * 0.3);
                    d.spike(mid, barb, 0.04, 0x5E7A2C, env, 4);
                }
            }
            if (d.glow) d.softRing(base.add(0, 0.08, 0), w + 0.5, 0.35, 28, NATURE, env * 0.8F);
        }
        if (!d.glow) return;
        d.sigil(p[0], 2.4, age * 0.1, RuneFamily.NATURE, NATURE, env, easeOut(age / 6.0));
        d.softRing(p[0].add(0, 0.1, 0), fx.param(0, 6.0f) * easeOut(age / 8.0), 0.8, 56, LEAF, fade(age, 2, 12));
    }

    private static void earthshatter(RuneVfxDraw d, RuneFx fx, double age, Vec3[] p) {
        if (p.length < 2) return;
        Vec3 start = p[0];
        Vec3 end = p[1];
        double length = Math.max(0.5, start.distanceTo(end));
        Vec3 dir = flatDir(start, end);
        Vec3 side = new Vec3(-dir.z, 0, dir.x);
        double front = Math.min(length, age + 1.0);
        float env = envelope(age, 1, 14, fx.life);
        for (int step = 1; step <= (int) front; step++) {
            double since = age - (step - 1);
            double rise = easeOut(since / 3.0) * clamp01((22 - since) / 8.0);
            if (rise <= 0) continue;
            Vec3 at = start.add(dir.scale(step));
            for (int k = 0; k < 3; k++) {
                double off = (k - 1) * 0.55 + (hash(fx.seed, step * 3 + k) - 0.5) * 0.3;
                Vec3 base = at.add(side.scale(off)).add(0, -0.2, 0);
                double h = (0.9 + 0.9 * hash(fx.seed, step * 3 + k + 50)) * rise;
                Vec3 tip = base.add(side.scale(off * 0.4)).add(dir.scale(0.2)).add(0, h, 0);
                d.spike(base, tip, 0.32, d.glow ? AMBER : STONE, d.glow ? 0.25F * env : env, 5);
            }
            if (d.glow) {
                float k = fade(since, 0, 10);
                d.softRing(at.add(0, 0.08, 0), 0.4 + since * 0.15, 0.5, 24, AMBER, k * 0.6F);
            }
        }
        if (!d.glow) return;
        Vec3 crackEnd = start.add(dir.scale(front));
        Vec3 prev = start.add(0, 0.06, 0);
        int n = (int) Math.max(2, front * 2);
        for (int i = 1; i <= n; i++) {
            double t = i / (double) n;
            Vec3 pt = start.add(crackEnd.subtract(start).scale(t)).add(side.scale((hash(fx.seed, i + 200) - 0.5) * 0.5)).add(0, 0.06, 0);
            d.flatLine(prev, pt, UP, 0.28, AMBER, env * 0.9F);
            d.flatLine(prev, pt, UP, 0.09, 0xFFE3A0, env);
            prev = pt;
        }
        d.sigil(start.add(0, 0.02, 0), 1.5, age * 0.1, RuneFamily.NATURE, AMBER, fade(age, 4, 12), easeOut(age / 4.0));
    }

    private static void naturesEmbrace(RuneVfxDraw d, RuneFx fx, double age, Vec3 at) {
        if (!d.glow) return;
        float env = envelope(age, 4, 20, fx.life);
        Vec3 feet = at.add(0, 0.05, 0);
        // Blooming flower of petals on the ground.
        double bloom = easeOut(age / 12.0);
        for (int i = 0; i < 12; i++) {
            double ang = i * Math.PI * 2 / 12 + age * 0.02;
            Vec3 tip = around(feet, 1.6 * bloom, ang, 0.0);
            Vec3 l = around(feet, 0.7 * bloom, ang - 0.28, 0.0);
            Vec3 r = around(feet, 0.7 * bloom, ang + 0.28, 0.0);
            d.triangle(feet, LEAF, 0.0F, l, NATURE, 0.6F * env, tip, LEAF, 0.0F);
            d.triangle(feet, LEAF, 0.0F, tip, LEAF, 0.0F, r, NATURE, 0.6F * env);
        }
        d.sigil(feet, 1.3, -age * 0.1, RuneFamily.NATURE, NATURE, env * 0.8F, bloom);
        // Healing helix.
        for (int strand = 0; strand < 3; strand++) {
            Vec3 prev = null;
            for (int i = 0; i <= 20; i++) {
                double t = i / 20.0;
                double ang = age * 0.25 + strand * Math.PI * 2 / 3 + t * 5.0;
                double h = t * 2.6;
                double rise = clamp01((age * 0.12) - t * 0.6 + 0.3);
                if (rise <= 0) break;
                Vec3 pt = around(feet, 0.75 * (1.0 - t * 0.3), ang, h);
                if (prev != null) d.beam(prev, pt, 0.12, RuneVfxDraw.mix(NATURE, DIVINE, t), env * (float) rise);
                prev = pt;
            }
        }
        d.wall(feet, 0.9, 2.6, 24, NATURE, 0.25F * env, 0.0F);
        d.floatingGlyph(at.add(0, 2.5 + Math.sin(age * 0.15) * 0.1, 0), RuneFamily.NATURE, 0.35, LEAF, env);
    }

    // ---------------------------------------------------------------- lightning

    private static void stormDash(RuneVfxDraw d, RuneFx fx, double age, Vec3 follow, Vec3 cam) {
        if (!d.glow) return;
        float env = envelope(age, 0, 12, fx.life);
        int n = Math.min(fx.trail.size(), 14);
        long flicker = (long) (age / 1.5);
        for (int i = 1; i < n; i++) {
            Vec3 a = fx.trail.get(i - 1).subtract(cam).add(0, 1.0, 0);
            Vec3 b = fx.trail.get(i).subtract(cam).add(0, 1.0, 0);
            d.bolt(a, b, fx.seed + i * 31 + flicker * 977, 0.35, 0.07, LIGHTNING, env, 1);
            if (i % 3 == 0) d.flare(b, 0.5 * env, age + i, STORM, env);
        }
        if (follow != null && age < 14) {
            Vec3 body = follow.add(0, 1.0, 0);
            for (int k = 0; k < 4; k++) {
                Vec3 out = new Vec3(hash(fx.seed + flicker, k) - 0.5, hash(fx.seed + flicker, k + 9) - 0.5,
                        hash(fx.seed + flicker, k + 19) - 0.5).normalize().scale(1.2);
                d.bolt(body, body.add(out), fx.seed + flicker * 13 + k, 0.25, 0.05, STORM, env, 0);
            }
            d.sprite(body, 1.3, LIGHTNING, env * 0.5F);
        }
    }

    private static void thunderclap(RuneVfxDraw d, RuneFx fx, double age, Vec3[] p) {
        if (!d.glow) return;
        Vec3 c = p[0];
        double radius = fx.param(0, 5.0f);
        float env = envelope(age, 0, 16, fx.life);
        long flicker = (long) (age / 1.5);
        if (age < 8) {
            float k = fade(age, 2, 6);
            for (int b = 0; b < 3; b++) {
                Vec3 sky = c.add((hash(fx.seed, b) - 0.5) * 3, 18, (hash(fx.seed, b + 3) - 0.5) * 3);
                d.bolt(sky, c.add(0, 0.2, 0), fx.seed + b * 101 + flicker * 7, 1.2, 0.22, LIGHTNING, k, 2);
            }
            d.flare(c.add(0, 1.0, 0), 5.0 * k + 0.5, age * 0.3, 0xFFFFFF, k);
        }
        double r = radius * easeOut(age / 7.0);
        d.softRing(c.add(0, 0.12, 0), r, 0.9, 64, LIGHTNING, fade(age, 3, 14));
        d.wall(c, r, 1.2 * fade(age, 2, 10), 48, STORM, 0.5F * fade(age, 2, 10), 0.0F);
        d.disc(c.add(0, 0.05, 0), radius, 40, LIGHTNING, 0.3F * env, 0.0F);
        for (int i = 0; i < 12; i++) {
            double ang = i * Math.PI * 2 / 12 + hash(fx.seed, i) * 0.4;
            Vec3 a = around(c, 0.3, ang, 0.15);
            Vec3 b = around(c, r, ang + (hash(fx.seed + flicker, i) - 0.5) * 0.3, 0.15);
            d.bolt(a, b, fx.seed + i * 53 + flicker * 19, 0.3, 0.06, STORM, env * 0.8F, 1);
        }
        d.sigil(c, 2.0, age * 0.2, RuneFamily.LIGHTNING, LIGHTNING, env, easeOut(age / 4.0));
    }

    private static void chainLightning(RuneVfxDraw d, RuneFx fx, double age, Vec3[] p) {
        if (!d.glow) return;
        long flicker = (long) age;
        for (int i = 1; i < p.length; i++) {
            double appear = (i - 1) * 1.6;
            if (age < appear) break;
            float a = fade(age, appear + 6, 14);
            if (a <= 0) continue;
            d.bolt(p[i - 1], p[i], fx.seed + i * 211 + flicker * 3, 0.55, 0.12, LIGHTNING, a, 2);
            d.bolt(p[i - 1], p[i], fx.seed + i * 977 + flicker * 5, 0.4, 0.05, STORM, a * 0.6F, 0);
            float hit = fade(age, appear, 12);
            d.flare(p[i], 1.6 * hit + 0.3, age * 0.4 + i, 0xFFFFFF, hit);
            d.softRing(p[i].add(0, -0.6, 0), 0.3 + (age - appear) * 0.15, 0.3, 24, LIGHTNING, hit);
        }
        d.flare(p[0], 0.8 * fade(age, 0, 8), age, LIGHTNING, fade(age, 0, 8));
    }

    private static void overcharge(RuneVfxDraw d, RuneFx fx, double age, Vec3 at) {
        if (!d.glow) return;
        float env = envelope(age, 3, 16, fx.life);
        Vec3 body = at.add(0, 1.0, 0);
        long flicker = (long) (age / 2.0);
        for (int r = 0; r < 2; r++) {
            double spin = age * (0.3 + r * 0.12);
            double tilt = 0.5 + r * 0.9;
            Vec3 prev = null;
            for (int i = 0; i <= 28; i++) {
                double a = i * Math.PI * 2 / 28;
                double x = Math.cos(a) * 0.9;
                double y = Math.sin(a) * 0.9 * Math.sin(tilt);
                double z = Math.sin(a) * 0.9 * Math.cos(tilt);
                Vec3 pt = body.add(x * Math.cos(spin) - z * Math.sin(spin), y, x * Math.sin(spin) + z * Math.cos(spin));
                if (prev != null) d.beam(prev, pt, 0.07, LIGHTNING, env * 0.8F);
                prev = pt;
            }
        }
        for (int k = 0; k < 3; k++) {
            Vec3 a = body.add((hash(fx.seed + flicker, k) - 0.5) * 0.7, (hash(fx.seed + flicker, k + 5) - 0.5) * 1.6,
                    (hash(fx.seed + flicker, k + 9) - 0.5) * 0.7);
            Vec3 b = a.add((hash(fx.seed + flicker, k + 13) - 0.5) * 1.0, (hash(fx.seed + flicker, k + 17) - 0.3) * 0.8,
                    (hash(fx.seed + flicker, k + 21) - 0.5) * 1.0);
            d.bolt(a, b, fx.seed + flicker * 31 + k, 0.2, 0.04, STORM, env, 0);
        }
        if (age < 24) {
            float k = fade(age, 6, 18);
            d.sigil(at.add(0, 0.05, 0), 1.6, age * 0.3, RuneFamily.LIGHTNING, LIGHTNING, k, easeOut(age / 4.0));
            d.flare(body, 2.0 * fade(age, 0, 6) + 0.2, age, 0xFFFFFF, fade(age, 0, 8));
        }
    }

    // ---------------------------------------------------------------- special runes

    private static void crimsonHarvest(RuneVfxDraw d, RuneFx fx, double age, Vec3[] p, Vec3 follow) {
        if (!d.glow || p.length < 2) return;
        Vec3 origin = p[0];
        Vec3 front = p[1];
        Vec3 dir = flatDir(origin, front);
        float env = envelope(age, 0, 16, fx.life);
        // Scythe sweep.
        if (age < 12) {
            float k = fade(age, 4, 8);
            double sweep = easeOut(age / 5.0);
            Vec3 side = new Vec3(-dir.z, 0, dir.x);
            Vec3 forward = dir.scale(Math.cos((sweep - 0.5) * 1.8)).add(side.scale(Math.sin((sweep - 0.5) * 1.8)));
            d.crescent(origin.add(0, -0.2, 0), forward, 4.5, 1.6, 0.6, BLOOD, k);
            d.crescent(origin.add(0, -0.15, 0), forward, 4.6, 0.5, 0.5, 0xFF8090, k);
        }
        // Blood drawn from every victim back to the caster.
        Vec3 home = follow != null ? follow.add(0, 1.1, 0) : origin;
        for (int i = 2; i < p.length; i++) {
            Vec3 from = p[i];
            Vec3 mid = from.add(home).scale(0.5).add(0, 1.2 + hash(fx.seed, i) * 0.8, 0);
            float a = envelope(age - 3, 3, 10, 24);
            if (a <= 0) continue;
            Vec3 prev = from;
            for (int s = 1; s <= 12; s++) {
                double t = s / 12.0;
                Vec3 pt = from.scale((1 - t) * (1 - t)).add(mid.scale(2 * t * (1 - t))).add(home.scale(t * t));
                d.beam(prev, pt, 0.16, BLOOD_DARK, a * 0.8F);
                prev = pt;
            }
            for (int pulse = 0; pulse < 3; pulse++) {
                double t = clamp01(((age - 3) * 0.08 + pulse * 0.33) % 1.0);
                Vec3 pt = from.scale((1 - t) * (1 - t)).add(mid.scale(2 * t * (1 - t))).add(home.scale(t * t));
                d.sprite(pt, 0.28, BLOOD, a);
            }
            d.flare(from, 0.7 * fade(age, 0, 10), age + i, BLOOD, fade(age, 0, 10));
        }
        if (p.length > 2) d.sprite(home, 0.9 + 0.2 * Math.sin(age * 0.8), BLOOD, env * 0.6F);
        d.floatingGlyph(origin.add(0, 1.0, 0), RuneFamily.BLOOD, 0.5, BLOOD, fade(age, 2, 10));
    }

    private static void radiantJudgment(RuneVfxDraw d, RuneFx fx, double age, Vec3[] p) {
        if (!d.glow) return;
        Vec3 c = p[0];
        double radius = fx.param(0, 7.0f);
        float env = envelope(age, 3, 18, fx.life);
        d.sigil(c, radius * 0.9, age * 0.06, RuneFamily.DIVINE, GOLD, env, easeOut(age / 10.0));
        d.sigil(c.add(0, 0.02, 0), radius * 0.45, -age * 0.1, RuneFamily.DIVINE, DIVINE, env, easeOut((age - 4) / 8.0));
        double pillar = easeOut(age / 5.0) * clamp01((fx.life - age) / 14.0);
        d.wall(c, 1.3 * pillar, 26, 32, DIVINE, 0.6F * env, 0.0F);
        d.beam(c, c.add(0, 26, 0), 1.6 * pillar, 0.4, 0xFFFFFF, env, DIVINE, 0.0F);
        d.softRing(c.add(0, 4.2, 0), 1.6, 0.3, 40, GOLD, env);
        d.softRing(c.add(0, 4.25, 0), 1.2, 0.15, 40, 0xFFFFFF, env);
        // Spears of light falling around the circle.
        for (int i = 0; i < 10; i++) {
            double ang = i * Math.PI * 2 / 10 + 0.3;
            double drop = 4 + hash(fx.seed, i) * 8;
            double t = clamp01((age - drop) / 3.0);
            if (t <= 0) continue;
            Vec3 ground = around(c, radius * 0.7, ang, 0.0);
            Vec3 tip = ground.add(0, 12 * (1 - t), 0);
            float after = fade(age, drop + 3, 16);
            d.beam(tip.add(0, 3.5, 0), tip, 0.1, 0.5, DIVINE, 0.0F, 0xFFFFFF, after);
            d.spike(tip.add(0, 2.2, 0), tip, 0.16, GOLD, after, 4);
            if (t >= 1) {
                float hit = fade(age, drop + 3, 10);
                d.flare(ground.add(0, 0.4, 0), 1.6 * hit + 0.2, age * 0.2 + i, DIVINE, hit);
                d.softRing(ground.add(0, 0.08, 0), 0.3 + (age - drop - 3) * 0.2, 0.3, 24, GOLD, hit);
            }
        }
        // Sunburst rays.
        float burst = fade(age, 0, 12);
        for (int i = 0; i < 16; i++) {
            double ang = i * Math.PI / 8 + age * 0.02;
            d.beam(c.add(0, 1.0, 0), around(c, radius * easeOut(age / 6.0), ang, 1.0), 0.6, 0.0, 0xFFFFFF, burst, GOLD, 0.0F);
        }
        d.flare(c.add(0, 1.2, 0), 5.0 * burst + 0.4, age * 0.1, DIVINE, burst);
    }

    private static void singularity(RuneVfxDraw d, RuneFx fx, double age, Vec3[] p) {
        Vec3 c = p[0];
        double pull = Math.min(400, fx.param(0, 40));
        double reach = fx.param(1, 9.0f);
        double collapse = clamp01((age - pull) / 3.0);
        double size = (0.55 + 0.45 * easeOut(age / 10.0)) * (1.0 - collapse);
        float env = envelope(age, 4, 12, fx.life);
        if (!d.glow) {
            if (size > 0.01) d.sphere(c, size, 0x000000, 1.0F, 10, 18);
            return;
        }
        if (age < pull + 3) {
            // Accretion disc.
            for (int ring = 0; ring < 5; ring++) {
                double r = size * (1.4 + ring * 0.45);
                int col = RuneVfxDraw.mix(0xFFFFFF, VOID, ring / 4.0);
                d.softRing(c, r, 0.3 + ring * 0.08, 56, col, env * (1.0F - ring * 0.15F));
            }
            d.softRing(c, size * 1.08, 0.08, 48, 0xFFFFFF, env);
            vortex(d, c, size * 3.4, age * 1.4, 6, VOID, 0xFFD6FF, env * 0.9F);
            // Matter falling in from far away.
            for (int i = 0; i < 18; i++) {
                double phase = ((age * 0.05) + hash(fx.seed, i)) % 1.0;
                double r = reach * (1.0 - phase) + size;
                double ang = hash(fx.seed, i + 30) * Math.PI * 2 + phase * 2.0;
                double y = (hash(fx.seed, i + 60) - 0.5) * 2.0 * (1.0 - phase);
                Vec3 a = around(c, r, ang, y);
                Vec3 b = around(c, Math.max(size, r - 1.2), ang + 0.25, y * 0.8);
                d.beam(a, b, 0.02, 0.12, VOID, 0.0F, 0xE0B0FF, (float) phase * env);
            }
            d.sprite(c, size * 3.0, VOID, env * 0.35F);
        }
        if (age >= pull) {
            double t = age - pull;
            float k = fade(t, 2, 20);
            d.flare(c, 8.0 * fade(t, 0, 6) + 0.6, t * 0.2, 0xFFE8FF, fade(t, 0, 8));
            d.sphere(c, 1.0 + 6.0 * easeOut(t / 8.0), VOID, k * 0.7F, 10, 20);
            for (int w = 0; w < 3; w++) {
                double tw = (t - w * 2) / 12.0;
                if (tw < 0 || tw > 1) continue;
                d.softRing(c, 7.0 * easeOut(tw), 1.0, 64, w == 0 ? 0xFFFFFF : VOID, (float) (1.0 - tw));
            }
        }
    }

    private static void soulWave(RuneVfxDraw d, RuneFx fx, double age, Vec3[] p) {
        if (!d.glow || p.length < 2) return;
        Vec3 start = p[0];
        Vec3 end = p[1];
        double length = start.distanceTo(end);
        Vec3 dir = end.subtract(start).scale(1.0 / Math.max(0.5, length));
        Vec3 side = dir.cross(UP);
        if (side.lengthSqr() < 1.0E-6) side = new Vec3(1, 0, 0);
        side = side.normalize();
        float env = envelope(age, 0, 14, fx.life);
        double front = Math.min(length, age * 2.0);
        for (int ghost = 0; ghost < 4; ghost++) {
            double at = front - ghost * 1.6;
            if (at < 0) continue;
            float a = env * (1.0F - ghost * 0.22F);
            Vec3 center = start.add(dir.scale(at));
            for (int i = -5; i <= 5; i++) {
                double off = i * 0.36;
                double h = (1.1 + 0.6 * Math.sin(age * 0.9 + i * 1.7)) * (1.0 - Math.abs(i) / 7.0);
                Vec3 base = center.add(side.scale(off)).add(0, -0.9, 0);
                d.beam(base, base.add(0, h * 1.8, 0), 0.45, 0.02, 0xC8FFF8, a, SOUL, 0.0F);
            }
            d.crescent(center.add(0, -0.85, 0).subtract(dir.scale(1.2)), dir, 1.4, 0.6, 1.1, SOUL, a * 0.7F);
        }
        for (int i = 0; i < 10; i++) {
            double s = hash(fx.seed, i) * front;
            Vec3 at = start.add(dir.scale(s)).add(side.scale((hash(fx.seed, i + 10) - 0.5) * 3.0))
                    .add(0, Math.sin(age * 0.3 + i) * 0.6, 0);
            d.sprite(at, 0.22, SOUL, env * 0.8F);
        }
        d.floatingGlyph(start.add(dir.scale(Math.min(front, 1.5))), RuneFamily.SOUL, 0.5, SOUL, fade(age, 2, 10));
    }

    // ---------------------------------------------------------------- particles

    static void tick(ClientLevel level, RuneFx fx, int age, Vec3 follow) {
        RandomSource random = level.getRandom();
        Vec3 p0 = fx.point(0);
        if (fx.kind == RunicVfx.ENGRAVE) {
            if (age < 20) {
                for (int i = 0; i < 4; i++) {
                    spawn(level, ParticleTypes.ENCHANT, p0, 0.6, random, 0.0, 0.25, 0.0);
                }
                spawn(level, new DustParticleOptions(fx.type.family().color(), 1.2F), p0, 0.3, random, 0, 0.05, 0);
            }
            if (age == 18) burst(level, RuneVfxHand.ambient(fx.type.family(), random), p0, 24, 0.12, random);
            return;
        }
        switch (fx.type) {
            case FLAMEBURST -> {
                if (age == 0) {
                    burst(level, ParticleTypes.FLAME, p0.add(0, 0.6, 0), 70, 0.35, random);
                    burst(level, ParticleTypes.LAVA, p0.add(0, 0.6, 0), 10, 0.2, random);
                }
                if (age < 12) ringParticles(level, ParticleTypes.FLAME, p0.add(0, 0.2, 0), fx.param(0, 5) * easeOut(age / 9.0), 10, random);
            }
            case INFERNO_SLASH -> {
                Vec3 end = fx.point(1);
                double len = p0.distanceTo(end);
                if (age <= len) {
                    Vec3 at = p0.add(end.subtract(p0).scale(Math.min(1.0, age / Math.max(0.5, len))));
                    for (int i = 0; i < 6; i++) spawn(level, ParticleTypes.FLAME, at.add(0, 0.4, 0), 0.5, random, 0, 0.06, 0);
                    spawn(level, ParticleTypes.LAVA, at, 0.3, random, 0, 0, 0);
                    spawn(level, ParticleTypes.LARGE_SMOKE, at.add(0, 0.8, 0), 0.4, random, 0, 0.03, 0);
                }
            }
            case PHOENIX_STRIKE -> {
                Vec3 target = fx.point(1);
                Vec3 at = p0.add(target.subtract(p0).scale(easeOut(age / 9.0)));
                if (age < 10) for (int i = 0; i < 5; i++) spawn(level, ParticleTypes.FLAME, at, 0.6, random, 0, 0.03, 0);
                if (age == 8) {
                    burst(level, ParticleTypes.FIREWORK, target, 24, 0.25, random);
                    burst(level, ParticleTypes.FLAME, target, 30, 0.2, random);
                }
            }
            case METEOR_BRAND -> {
                Vec3 target = fx.point(0);
                Vec3 sky = fx.point(1);
                if (age >= 16 && age < 30) {
                    double t = (age - 16) / 14.0;
                    Vec3 m = sky.add(target.subtract(sky).scale(t * t));
                    for (int i = 0; i < 6; i++) spawn(level, ParticleTypes.FLAME, m, 0.6, random, 0, 0.05, 0);
                    spawn(level, ParticleTypes.LARGE_SMOKE, m.add(0, 1, 0), 0.5, random, 0, 0.05, 0);
                }
                if (age == 30) {
                    burst(level, ParticleTypes.FLAME, target.add(0, 0.5, 0), 90, 0.5, random);
                    burst(level, ParticleTypes.LAVA, target.add(0, 0.5, 0), 24, 0.3, random);
                    burst(level, ParticleTypes.LARGE_SMOKE, target.add(0, 1.0, 0), 30, 0.15, random);
                }
                if (age > 30 && age < 60 && random.nextInt(2) == 0) {
                    spawn(level, ParticleTypes.LAVA, target, 2.5, random, 0, 0, 0);
                }
            }
            case ICE_LANCE -> {
                Vec3 end = fx.point(1);
                if (age < 5) {
                    Vec3 at = p0.add(end.subtract(p0).scale(clamp01(age / 4.0)));
                    for (int i = 0; i < 4; i++) spawn(level, ParticleTypes.SNOWFLAKE, at, 0.3, random, 0, 0, 0);
                }
                if (age == 4) burst(level, ParticleTypes.SNOWFLAKE, end, 30, 0.2, random);
            }
            case FROST_NOVA -> {
                if (age == 0) burst(level, ParticleTypes.SNOWFLAKE, p0.add(0, 0.8, 0), 60, 0.4, random);
                if (age == 18) ringParticles(level, ParticleTypes.CLOUD, p0.add(0, 0.5, 0), fx.param(0, 5), 30, random);
                if (age < 10) ringParticles(level, ParticleTypes.SNOWFLAKE, p0.add(0, 0.3, 0), fx.param(0, 5) * easeOut(age / 7.0), 8, random);
            }
            case GLACIAL_STEP -> {
                if (follow != null && age < 10) for (int i = 0; i < 4; i++) spawn(level, ParticleTypes.SNOWFLAKE, follow.add(0, 0.3, 0), 0.4, random, 0, 0.02, 0);
            }
            case ABSOLUTE_ZERO -> {
                double radius = fx.param(0, 6);
                if (age == 0) burst(level, ParticleTypes.SNOWFLAKE, p0.add(0, 1.0, 0), 80, 0.45, random);
                if (age % 2 == 0) {
                    double ang = random.nextDouble() * Math.PI * 2;
                    Vec3 at = around(p0, random.nextDouble() * radius, ang, 2.5 + random.nextDouble());
                    level.addParticle(ParticleTypes.SNOWFLAKE, at.x, at.y, at.z, -Math.sin(ang) * 0.15, -0.05, Math.cos(ang) * 0.15);
                }
            }
            case VOID_SLASH -> {
                Vec3 end = fx.point(1);
                if (age < 7) {
                    Vec3 at = p0.add(end.subtract(p0).scale(easeOut(age / 6.0)));
                    for (int i = 0; i < 5; i++) spawn(level, ParticleTypes.WITCH, at, 0.9, random, 0, 0, 0);
                    spawn(level, ParticleTypes.REVERSE_PORTAL, at, 0.6, random, 0, 0, 0);
                }
            }
            case BLINK -> {
                if (age == 0) {
                    burst(level, ParticleTypes.PORTAL, p0.add(0, 1, 0), 40, 0.6, random);
                    burst(level, ParticleTypes.REVERSE_PORTAL, fx.point(1).add(0, 1, 0), 40, 0.15, random);
                }
            }
            case ARCANE_NOVA -> {
                if (age == 0) {
                    burst(level, ParticleTypes.ENCHANT, p0.add(0, 1, 0), 80, 1.0, random);
                    burst(level, ParticleTypes.END_ROD, p0.add(0, 1, 0), 30, 0.35, random);
                }
            }
            case GRAVITON, SINGULARITY -> {
                double pull = Math.min(400, fx.param(0, 60));
                if (age < pull) {
                    for (int i = 0; i < 3; i++) {
                        double ang = random.nextDouble() * Math.PI * 2;
                        double r = fx.param(1, 7) * (0.5 + random.nextDouble() * 0.5);
                        Vec3 at = around(p0, r, ang, (random.nextDouble() - 0.5) * 2.0);
                        Vec3 v = p0.subtract(at).scale(0.08);
                        level.addParticle(ParticleTypes.PORTAL, at.x, at.y, at.z, v.x, v.y, v.z);
                    }
                    if (fx.type == RuneType.SINGULARITY) spawn(level, ParticleTypes.SQUID_INK, p0, 0.2, random, 0, 0, 0);
                }
                if ((int) pull == age) burst(level, ParticleTypes.REVERSE_PORTAL, p0, 60, 0.6, random);
            }
            case RIFT -> {
                spawn(level, ParticleTypes.REVERSE_PORTAL, p0, 0.4, random, 0, 0, 0);
                if (age % 3 == 0) spawn(level, ParticleTypes.WITCH, p0, 1.0, random, 0, 0, 0);
            }
            case ENTANGLE, THORN_PRISON -> {
                if (age % 3 == 0) spawn(level, ParticleTypes.HAPPY_VILLAGER, p0.add(0, 0.4, 0), fx.param(0, 4), random, 0, 0, 0);
                if (age < 8) spawn(level, new DustParticleOptions(NATURE, 1.3F), p0.add(0, 0.3, 0), 2.0, random, 0, 0.04, 0);
            }
            case EARTHSHATTER -> {
                Vec3 end = fx.point(1);
                double len = p0.distanceTo(end);
                if (age < len) {
                    Vec3 at = p0.add(flatDir(p0, end).scale(age + 1.0));
                    BlockParticleOption stone = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.STONE.defaultBlockState());
                    for (int i = 0; i < 10; i++) spawn(level, stone, at.add(0, 0.3, 0), 0.5, random, 0, 0.2, 0);
                    spawn(level, ParticleTypes.CAMPFIRE_COSY_SMOKE, at, 0.3, random, 0, 0.02, 0);
                }
            }
            case NATURES_EMBRACE -> {
                Vec3 at = follow != null ? follow : p0;
                if (age == 0) burst(level, ParticleTypes.HEART, at.add(0, 2.1, 0), 4, 0.05, random);
                if (age % 2 == 0) spawn(level, ParticleTypes.HAPPY_VILLAGER, at.add(0, 1.0, 0), 0.8, random, 0, 0.05, 0);
                if (age % 3 == 0) spawn(level, new DustParticleOptions(LEAF, 1.0F), at.add(0, 0.2, 0), 1.2, random, 0, 0.06, 0);
            }
            case STORM_DASH -> {
                if (follow != null && age < 12) for (int i = 0; i < 5; i++) spawn(level, ParticleTypes.ELECTRIC_SPARK, follow.add(0, 1.0, 0), 0.6, random, 0, 0, 0);
            }
            case THUNDERCLAP -> {
                if (age == 0) burst(level, ParticleTypes.ELECTRIC_SPARK, p0.add(0, 0.5, 0), 90, 0.6, random);
                if (age < 10) ringParticles(level, ParticleTypes.ELECTRIC_SPARK, p0.add(0, 0.2, 0), fx.param(0, 5) * easeOut(age / 7.0), 10, random);
            }
            case CHAIN_LIGHTNING -> {
                for (int i = 1; i < fx.points.length; i++) {
                    if ((int) Math.floor((i - 1) * 1.6) == age) burst(level, ParticleTypes.ELECTRIC_SPARK, fx.point(i), 20, 0.3, random);
                }
            }
            case OVERCHARGE -> {
                Vec3 at = follow != null ? follow : p0;
                if (random.nextInt(2) == 0) spawn(level, ParticleTypes.ELECTRIC_SPARK, at.add(0, 1.0, 0), 0.6, random, 0, 0, 0);
            }
            case CRIMSON_HARVEST -> {
                if (age == 1) {
                    for (int i = 2; i < fx.points.length; i++) burst(level, new DustParticleOptions(BLOOD, 1.4F), fx.point(i), 14, 0.15, random);
                }
                if (age < 14) spawn(level, new DustParticleOptions(BLOOD_DARK, 1.2F), p0, 2.0, random, 0, -0.02, 0);
            }
            case RADIANT_JUDGMENT -> {
                if (age == 0) burst(level, ParticleTypes.END_ROD, p0.add(0, 1, 0), 50, 0.4, random);
                if (age % 2 == 0) spawn(level, ParticleTypes.END_ROD, p0.add(0, 6, 0), 1.0, random, 0, -0.3, 0);
            }
            case SOUL_WAVE -> {
                Vec3 end = fx.point(1);
                double len = p0.distanceTo(end);
                double front = Math.min(len, age * 2.0);
                Vec3 at = p0.add(end.subtract(p0).scale(front / Math.max(0.5, len)));
                if (age < 11) {
                    for (int i = 0; i < 5; i++) spawn(level, ParticleTypes.SOUL, at, 1.2, random, 0, 0.03, 0);
                    for (int i = 0; i < 4; i++) spawn(level, ParticleTypes.SOUL_FIRE_FLAME, at, 1.0, random, 0, 0.02, 0);
                }
            }
        }
    }

    private static void spawn(ClientLevel level, ParticleOptions particle, Vec3 at, double spread, RandomSource random,
                              double vx, double vy, double vz) {
        level.addParticle(particle,
                at.x + (random.nextDouble() - 0.5) * 2 * spread,
                at.y + (random.nextDouble() - 0.5) * 2 * spread,
                at.z + (random.nextDouble() - 0.5) * 2 * spread,
                vx + (random.nextDouble() - 0.5) * 0.02, vy, vz + (random.nextDouble() - 0.5) * 0.02);
    }

    private static void burst(ClientLevel level, ParticleOptions particle, Vec3 at, int count, double speed,
                              RandomSource random) {
        for (int i = 0; i < count; i++) {
            Vec3 v = new Vec3(random.nextDouble() - 0.5, random.nextDouble() - 0.3, random.nextDouble() - 0.5)
                    .normalize().scale(speed * (0.4 + random.nextDouble() * 0.6));
            level.addParticle(particle, at.x, at.y, at.z, v.x, v.y, v.z);
        }
    }

    private static void ringParticles(ClientLevel level, ParticleOptions particle, Vec3 c, double radius, int count,
                                      RandomSource random) {
        for (int i = 0; i < count; i++) {
            double ang = random.nextDouble() * Math.PI * 2;
            level.addParticle(particle, c.x + Math.cos(ang) * radius, c.y, c.z + Math.sin(ang) * radius,
                    Math.cos(ang) * 0.05, 0.02, Math.sin(ang) * 0.05);
        }
    }
}
