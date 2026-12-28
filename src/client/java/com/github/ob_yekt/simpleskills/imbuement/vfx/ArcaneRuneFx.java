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
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/** Arcane: purple energy, dimensional tears and gravity, with the sword as the focus of every power. */
final class ArcaneRuneFx {
    private static final int CORE = 0xFFE8FF;
    private static final int ARCANE = 0xB05CFF;
    private static final int PINK = 0xFF7BE5;
    private static final int DEEP = 0x5A1AB0;
    private static final int VOIDC = 0x8A4DFF;
    private static final int DARK = 0x07000F;
    /** Slant of Void Slash's crescents, in radians. */
    private static final double SLASH_ROLL = 0.42;

    private ArcaneRuneFx() {}

    static int life(RuneFx fx) {
        return switch (fx.type) {
            case VOID_SLASH -> 26;
            case BLINK -> 28;
            case ARCANE_NOVA -> 38;
            case GRAVITON, RIFT -> (int) Math.min(400, fx.param(0, 80)) + 16;
            default -> 30;
        };
    }

    static void draw(RuneVfxDraw d, RuneFx fx, double age, Vec3[] p, Vec3 follow, Vec3 cam, float partial) {
        switch (fx.type) {
            case VOID_SLASH -> voidSlash(d, fx, age, p);
            case BLINK -> blink(d, fx, age, p);
            case ARCANE_NOVA -> arcaneNova(d, fx, age, p);
            case GRAVITON -> graviton(d, fx, age, p);
            case RIFT -> rift(d, fx, age, p);
            default -> { }
        }
    }

    // ------------------------------------------------------------------ Void Slash

    private static void voidSlash(RuneVfxDraw d, RuneFx fx, double age, Vec3[] p) {
        if (p.length < 2) return;
        Vec3 start = p[0];
        Vec3 end = p[1];
        double length = Math.max(0.5, start.distanceTo(end));
        Vec3 dir = end.subtract(start).scale(1.0 / length);
        double front = length * easeOut(age / 6.0);
        float env = envelope(age, 0, 16, fx.life);
        // The slash leaves the blade and flies on as a crescent, its echoes behind it. It is cut on a slant,
        // so it reads as a blade from the side too, and its violet body is drawn in the solid pass, so it
        // stays void-coloured in daylight; the light pass adds the white-hot edge.
        for (int ghost = 0; ghost < 5; ghost++) {
            double at = front - ghost * 1.2;
            if (at < 0) continue;
            float a = env * (1.0F - ghost * 0.19F);
            Vec3 center = start.add(dir.scale(at - 1.6));
            double thick = 1.2 - ghost * 0.15;
            if (!d.glow) {
                d.crescent(center, dir, SLASH_ROLL, 2.3, thick, 1.2, DARK, a * 0.35F, ghost == 0 ? VOIDC : DEEP, a * 0.85F);
                continue;
            }
            d.crescent(center, dir, SLASH_ROLL, 2.3, thick * 0.6, 1.2,
                    ghost == 0 ? CORE : (ghost % 2 == 0 ? ARCANE : PINK), 0.0F,
                    RuneVfxDraw.hot(ghost == 0 ? CORE : ARCANE, 0.5), a * (ghost == 0 ? 0.8F : 0.45F));
            if (ghost == 0) d.crescent(center.add(0, 0.12, 0), dir, SLASH_ROLL, 2.32, 0.22, 1.1, PINK, 0.0F, CORE, a * 0.7F);
        }
        if (!d.glow) return;
        d.flatLine(start.add(0, -0.6, 0), start.add(dir.scale(front)).add(0, -0.6, 0), UP, 0.2, ARCANE, env * 0.5F);
        for (int i = 0; i < 10; i++) {
            double s = hash(fx.seed, i) * front;
            Vec3 at = start.add(dir.scale(s)).add(RuneFxKit.side(dir).scale((hash(fx.seed, i + 30) - 0.5) * 2.6))
                    .add(0, (hash(fx.seed, i + 8) - 0.5) * 1.0, 0);
            float a = (float) (0.5 + 0.5 * Math.sin(age * 1.3 + i * 2.0)) * env;
            d.floatingGlyph(at, RuneFamily.ARCANE, 0.22, PINK, a);
        }
        d.flare(start.add(dir.scale(front)), 1.3 * env + 0.2, age * 0.4, PINK, env);
    }

    // ------------------------------------------------------------------ Blink

    private static void blink(RuneVfxDraw d, RuneFx fx, double age, Vec3[] p) {
        if (!d.glow || p.length < 2) return;
        Vec3 from = p[0];
        Vec3 to = p[1];
        Vec3 dir = RuneFxKit.flatDir(from, to);
        double yaw = Math.toDegrees(Math.atan2(-dir.x, dir.z));
        float env = envelope(age, 0, 14, fx.life);
        float early = fade(age, 0, 9);
        // The swordsman's arcane afterimage stays behind and comes apart into glyphs.
        RuneFxKit.afterimage(d, from, yaw, 1.8, 0.0, false, ARCANE, CORE, early * 0.8F);
        for (int i = 0; i < 10; i++) {
            Vec3 out = RuneFxKit.hashDir(fx.seed, i).add(0, 0.6, 0).normalize();
            Vec3 at = from.add(0, 0.9 + hash(fx.seed, i + 5) * 0.8, 0).add(out.scale(age * 0.12));
            d.floatingGlyph(at, RuneFamily.ARCANE, 0.18, PINK, early);
        }
        d.sigil(from, 1.3, age * 0.3, RuneFamily.ARCANE, ARCANE, early, 1.0);
        // The arcane trail along the way.
        Vec3 a0 = from.add(0, 1.0, 0);
        Vec3 a1 = to.add(0, 1.0, 0);
        d.beam(a0, a1, 1.0 * early, 0.4 * early, ARCANE, early * 0.5F, PINK, early);
        d.beam(a0, a1, 0.18, CORE, early);
        for (int i = 1; i < 4; i++) {
            Vec3 ghost = from.add(to.subtract(from).scale(i / 4.0));
            RuneFxKit.afterimage(d, ghost, yaw, 1.8, i * 0.25, false, PINK, CORE, early * 0.35F);
        }
        // Arrival.
        d.sigil(to, 1.6, -age * 0.2, RuneFamily.ARCANE, ARCANE, env, easeOut(age / 5.0));
        d.softRing(to.add(0, 0.1, 0), 0.3 + age * 0.18, 0.5, 40, PINK, env);
        d.flare(to.add(0, 1.0, 0), 1.8 * early + 0.3, age * 0.3, PINK, env);
    }

    // ------------------------------------------------------------------ Arcane Nova

    private static void arcaneNova(RuneVfxDraw d, RuneFx fx, double age, Vec3[] p) {
        if (!d.glow) return;
        Vec3 c = p[0];
        Vec3 contact = p.length > 1 ? p[1] : c;
        double radius = fx.param(0, 6.0F);
        float env = envelope(age, 1, 16, fx.life);
        float f = flash(age, 0.0, 7.0);
        d.flare(contact.add(0, 0.3, 0), 2.4 * f + 0.2, age * 0.3, CORE, f);
        RuneFxKit.cracks(d, contact, 2.0, 7, fx.seed, ARCANE, PINK, fade(age, 6, 14), easeOut(age / 3.0));
        d.sigil(c, radius * 0.75, age * 0.2, RuneFamily.ARCANE, ARCANE, env, easeOut(age / 6.0));
        double grow = easeOut(age / 8.0);
        d.sphere(c.add(0, 1.0, 0), radius * grow, ARCANE, 0.5F * fade(age, 4, 14), 10, 22);
        RuneFxKit.shockwave(d, c, radius * grow, 1.0, 1.4 * fade(age, 2, 9), ARCANE, PINK, fade(age, 3, 12));
        // Lines of force pushing outwards.
        for (int i = 0; i < 24; i++) {
            double ang = i * Math.PI * 2 / 24 + hash(fx.seed, i) * 0.2;
            double r0 = radius * grow * 0.55;
            double r1 = radius * grow * (0.85 + 0.2 * hash(fx.seed, i + 30));
            float a = fade(age, 3, 10) * env;
            d.beam(around(c, r0, ang, 0.6 + hash(fx.seed, i + 60)), around(c, r1, ang, 0.6 + hash(fx.seed, i + 60)),
                    0.02, 0.14, ARCANE, 0.0F, CORE, a);
        }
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
                Vec3 pt = center.add(x * Math.cos(spin) - z * Math.sin(spin), y, x * Math.sin(spin) + z * Math.cos(spin));
                if (prev != null) d.beam(prev, pt, 0.09, r == 1 ? PINK : ARCANE, env);
                prev = pt;
            }
        }
        d.flare(c.add(0, 1.1, 0), 3.0 * fade(age, 0, 7) + 0.3, age * 0.25, PINK, fade(age, 0, 10));
    }

    // ------------------------------------------------------------------ Graviton

    /**
     * A spectral copy of the sword driven point first into the ground at {@code ground}: blade, guard, grip
     * and pommel, in light (glow pass) over a dark translucent body (solid pass).
     */
    static void spectralSword(RuneVfxDraw d, Vec3 ground, double sink, int color, int core, float alpha, double age) {
        Vec3 tip = ground.add(0, -sink, 0);
        Vec3 guard = ground.add(0, 1.15, 0);
        Vec3 pommel = guard.add(0, 0.42, 0);
        Vec3 right = new Vec3(1, 0, 0);
        Vec3 fwd = new Vec3(0, 0, 1);
        if (!d.glow) {
            RuneFxKit.box(d, guard.add(tip).scale(0.5), right.scale(0.09), UP.scale(guard.subtract(tip).length() * 0.5),
                    fwd.scale(0.025), DARK, alpha * 0.55F);
            return;
        }
        double pulse = 0.85 + 0.15 * Math.sin(age * 1.4);
        d.beam(tip, guard, 0.06, 0.2, core, alpha, color, alpha * 0.9F);
        d.beam(tip, guard, 0.2, 0.55, color, alpha * 0.4F * (float) pulse, color, alpha * 0.25F);
        d.beam(guard.add(right.scale(-0.32)), guard.add(right.scale(0.32)), 0.08, core, alpha);
        d.beam(guard.add(fwd.scale(-0.32)), guard.add(fwd.scale(0.32)), 0.08, core, alpha * 0.7F);
        d.beam(guard, pommel, 0.06, color, alpha);
        d.sprite(pommel, 0.12, core, alpha);
        d.sprite(ground.add(0, 0.05, 0), 0.6, color, alpha * 0.5F);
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
        Vec3 ground = p[0];
        Vec3 c = ground.add(0, 0.8, 0);
        double duration = Math.min(400, fx.param(0, 80));
        double reach = fx.param(1, 7.0F);
        float env = envelope(age, 4, 12, fx.life);
        double collapse = clamp01((age - duration) / 4.0);
        float swordA = env * (float) (1.0 - collapse);
        spectralSword(d, ground, 0.35, ARCANE, CORE, swordA, age);
        if (!d.glow) return;
        float f = flash(age, 0.0, 8.0);
        d.flare(ground.add(0, 0.3, 0), 2.4 * f + 0.2, age * 0.3, CORE, f);
        RuneFxKit.cracks(d, ground, 2.4, 8, fx.seed, ARCANE, PINK, env * 0.8F, easeOut(age / 4.0));
        vortex(d, c, Math.min(4.0, reach * 0.55) * (1.0 - collapse), age, 4, VOIDC, PINK, env);
        d.sphere(c, (0.45 + 0.08 * Math.sin(age * 0.9)) * (1.0 - collapse) + 0.25, ARCANE, 0.55F * env, 8, 14);
        for (int k = 0; k < 3; k++) {
            double phase = ((age + k * 7) % 20) / 20.0;
            d.softRing(c, reach * (1.0 - phase), 0.4, 56, ARCANE, (float) phase * env * 0.6F);
        }
        d.sigil(ground, 3.0, age * 0.1, RuneFamily.ARCANE, ARCANE, env * 0.8F, easeOut(age / 8.0));
        // Matter dragged towards the blade.
        for (int i = 0; i < 16; i++) {
            double phase = ((age * 0.06) + hash(fx.seed, i)) % 1.0;
            double r = reach * (1.0 - phase) + 0.3;
            double ang = hash(fx.seed, i + 30) * Math.PI * 2 + phase * 2.5;
            Vec3 a = around(c, r, ang, (hash(fx.seed, i + 60) - 0.5) * 1.6 * (1.0 - phase));
            Vec3 b = around(c, Math.max(0.3, r - 1.0), ang + 0.3, 0.0);
            d.beam(a, b, 0.02, 0.1, ARCANE, 0.0F, CORE, (float) phase * env);
        }
        if (collapse > 0) {
            float k = (float) (1.0 - Math.abs(collapse - 0.5) * 2);
            d.flare(c, 3.0 * k + 0.5, age, PINK, env);
            RuneFxKit.sparks(d, ground.add(0, 0.7, 0), age - duration, fx.seed + 9, 24, 0.5, 0.02, 12, UP, ARCANE, CORE, 0.06, env);
        }
    }

    // ------------------------------------------------------------------ Rift

    private static void rift(RuneVfxDraw d, RuneFx fx, double age, Vec3[] p) {
        Vec3 c = p[0];
        Vec3 origin = p.length > 1 ? p[1] : c;
        double duration = Math.min(400, fx.param(0, 80));
        double radius = fx.param(1, 4.0F);
        float env = envelope(age, 6, 10, fx.life);
        // The vertical cut flies from the blade to where it tears space open.
        double fly = clamp01(age / 3.0);
        if (age < 4.0 && d.glow) {
            Vec3 at = origin.add(c.subtract(origin).scale(easeOut(fly)));
            Vec3 dir = RuneFxKit.flatDir(origin, c);
            Vec3 side = RuneFxKit.side(dir);
            for (int i = -6; i <= 6; i++) {
                double t = i / 6.0;
                Vec3 a = at.add(0, t * 1.6, 0).add(dir.scale((1 - t * t) * 0.5));
                Vec3 b = at.add(0, (i + 1) / 6.0 * 1.6, 0).add(dir.scale((1 - Math.pow((i + 1) / 6.0, 2)) * 0.5));
                if (i < 6) d.glowLine(a, b, 0.12, PINK, (float) (1.0 - fly * 0.3));
            }
            d.beam(at.subtract(side.scale(0.0)), at, 0.3, CORE, 0.5F);
        }
        double open = easeOut((age - 2.0) / 6.0) * clamp01((fx.life - age) / 8.0);
        if (open <= 0.0) return;
        // Someone stepping or dashing into the tear sees it thin out instead of a black screen.
        env *= RuneFxKit.nearFade(c, 0.6, 2.2);
        Vec3 view = c.lengthSqr() < 1.0E-6 ? new Vec3(0, 0, 1) : c.normalize();
        Vec3 side = view.cross(UP);
        if (side.lengthSqr() < 1.0E-6) side = new Vec3(1, 0, 0);
        side = side.normalize();
        int steps = 16;
        Vec3[] left = new Vec3[steps + 1];
        Vec3[] right = new Vec3[steps + 1];
        Vec3[] mid = new Vec3[steps + 1];
        for (int i = 0; i <= steps; i++) {
            double t = i / (double) steps;
            double y = (t - 0.5) * 3.2 * open;
            double width = Math.sin(t * Math.PI) * 0.6 * open * (0.85 + 0.15 * Math.sin(age * 0.8 + i));
            double jag = (hash(fx.seed, i) - 0.5) * 0.35 * open;
            mid[i] = c.add(side.scale(jag)).add(0, y, 0);
            left[i] = mid[i].subtract(side.scale(width));
            right[i] = mid[i].add(side.scale(width));
        }
        for (int i = 0; i < steps; i++) {
            if (!d.glow) {
                d.quad(left[i], right[i], right[i + 1], left[i + 1], DARK, 0.95F * env);
            } else {
                d.glowLine(left[i], left[i + 1], 0.12, PINK, env);
                d.glowLine(right[i], right[i + 1], 0.12, PINK, env);
            }
        }
        if (!d.glow) {
            // The circle's violet, under its light, so it stays arcane in daylight.
            d.sigil(c.add(0, -1.21, 0), radius, -age * 0.08, RuneFamily.ARCANE, DEEP, env * 0.45F, easeOut(age / 10.0));
            return;
        }
        // Stars inside the tear.
        for (int i = 0; i < 10; i++) {
            int row = 2 + (int) (hash(fx.seed, i + 40) * (steps - 4));
            Vec3 star = mid[row].add(side.scale((hash(fx.seed, i + 60) - 0.5) * 0.4 * open));
            float tw = (float) (0.5 + 0.5 * Math.sin(age * 2.0 + i * 1.7));
            d.sprite(star, 0.05 + 0.04 * tw, 0xFFFFFF, env * tw);
        }
        d.sprite(c, 1.2 * open, ARCANE, env * 0.3F);
        d.sigil(c.add(0, -1.2, 0), radius, -age * 0.08, RuneFamily.ARCANE, ARCANE, env * 0.85F, easeOut(age / 10.0));
        double phase = (age % 10) / 10.0;
        if (age < duration) d.softRing(c.add(0, -1.15, 0), radius * phase, 0.6, 48, PINK, (float) (1.0 - phase) * env);
        for (int i = 0; i < 14; i++) {
            double ph = ((age * 0.08) + hash(fx.seed, i + 80)) % 1.0;
            Vec3 from = c.add(RuneFxKit.hashDir(fx.seed, i + 90).scale(radius * (1.0 - ph)));
            Vec3 to = c.add(RuneFxKit.hashDir(fx.seed, i + 90).scale(Math.max(0.2, radius * (1.0 - ph) - 0.6)));
            d.beam(from, to, 0.02, 0.08, ARCANE, 0.0F, PINK, (float) ph * env);
        }
    }

    // ------------------------------------------------------------------ particles

    static void tick(ClientLevel level, RuneFx fx, int age, Vec3 follow) {
        RandomSource random = level.getRandom();
        Vec3 p0 = fx.point(0);
        switch (fx.type) {
            case VOID_SLASH -> {
                Vec3 end = fx.point(1);
                if (age < 7) {
                    Vec3 at = p0.add(end.subtract(p0).scale(easeOut(age / 6.0)));
                    for (int i = 0; i < 4; i++) RuneParticles.spawn(level, ParticleTypes.WITCH, at, 0.9, random, 0, 0, 0);
                    RuneParticles.spawn(level, ParticleTypes.REVERSE_PORTAL, at, 0.6, random, 0, 0, 0);
                }
            }
            case BLINK -> {
                if (age == 0) {
                    RuneParticles.burst(level, ParticleTypes.PORTAL, p0.add(0, 1, 0), 40, 0.6, random);
                    RuneParticles.burst(level, ParticleTypes.REVERSE_PORTAL, fx.point(1).add(0, 1, 0), 40, 0.15, random);
                }
            }
            case ARCANE_NOVA -> {
                if (age == 0) {
                    RuneParticles.burst(level, ParticleTypes.ENCHANT, p0.add(0, 1, 0), 80, 1.0, random);
                    RuneParticles.burst(level, ParticleTypes.END_ROD, p0.add(0, 1, 0), 24, 0.35, random);
                    RuneParticles.groundDebris(level, fx.point(1), 10, 0.15, random);
                }
            }
            case GRAVITON -> {
                double pull = Math.min(400, fx.param(0, 60));
                if (age == 0) RuneParticles.groundDebris(level, p0, 12, 0.15, random);
                if (age < pull) {
                    for (int i = 0; i < 3; i++) {
                        double ang = random.nextDouble() * Math.PI * 2;
                        double r = fx.param(1, 7) * (0.5 + random.nextDouble() * 0.5);
                        Vec3 c = p0.add(0, 0.8, 0);
                        Vec3 at = around(c, r, ang, (random.nextDouble() - 0.5) * 2.0);
                        Vec3 v = c.subtract(at).scale(0.08);
                        RuneParticles.add(level, ParticleTypes.PORTAL, at, v.x, v.y, v.z);
                    }
                }
                if ((int) pull == age) RuneParticles.burst(level, ParticleTypes.REVERSE_PORTAL, p0.add(0, 0.8, 0), 50, 0.5, random);
            }
            case RIFT -> {
                RuneParticles.spawn(level, ParticleTypes.REVERSE_PORTAL, p0, 0.4, random, 0, 0, 0);
                if (age % 3 == 0) RuneParticles.spawn(level, ParticleTypes.WITCH, p0, 1.0, random, 0, 0, 0);
            }
            default -> { }
        }
    }
}
