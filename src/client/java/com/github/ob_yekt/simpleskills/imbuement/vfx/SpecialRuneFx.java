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
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/** The legendary and mythic runes: Blood, Divine, Void and Soul. */
final class SpecialRuneFx {
    private static final int BLOOD = 0xE0263A;
    private static final int BLOOD_HOT = 0xFF8A8A;
    private static final int BLOOD_DARK = 0x6A0612;
    private static final int GOLD = 0xFFC94A;
    private static final int DIVINE = 0xFFF0B8;
    private static final int VOID = 0x8A4DFF;
    private static final int VOID_HOT = 0xE8C8FF;
    private static final int BLACK = 0x000000;
    private static final int SOUL = 0x4FE3D6;
    private static final int SOUL_PALE = 0xC8FFF8;

    private SpecialRuneFx() {}

    static int life(RuneFx fx) {
        return switch (fx.type) {
            case CRIMSON_HARVEST -> 38;
            case RADIANT_JUDGMENT -> 52;
            case SINGULARITY -> (int) Math.min(400, fx.param(0, 40)) + 30;
            case SOUL_WAVE -> (int) fx.param(1, 10) + 22;
            default -> 30;
        };
    }

    static void draw(RuneVfxDraw d, RuneFx fx, double age, Vec3[] p, Vec3 follow, Vec3 cam, float partial) {
        switch (fx.type) {
            case CRIMSON_HARVEST -> crimsonHarvest(d, fx, age, p, follow);
            case RADIANT_JUDGMENT -> radiantJudgment(d, fx, age, p);
            case SINGULARITY -> singularity(d, fx, age, p);
            case SOUL_WAVE -> soulWave(d, fx, age, p);
            default -> { }
        }
    }

    // ------------------------------------------------------------------ Crimson Harvest

    private static void crimsonHarvest(RuneVfxDraw d, RuneFx fx, double age, Vec3[] p, Vec3 follow) {
        if (p.length < 2) return;
        if (!d.glow) {
            crimsonBody(d, fx, age, p);
            return;
        }
        Vec3 origin = p[0];
        Vec3 front = p[1];
        Vec3 dir = RuneFxKit.flatDir(origin, front);
        Vec3 side = RuneFxKit.side(dir);
        double range = fx.param(0, 6.0F);
        boolean healed = fx.param(1, 0) > 0.0F;
        // The reaping wave: a wide crimson crescent sweeping out from the blade across the cone.
        if (age < 14) {
            float k = fade(age, 7, 6);
            double sweep = easeOut(age / 5.0);
            double ang = (sweep - 0.5) * 2.0;
            Vec3 fwd = dir.scale(Math.cos(ang)).add(side.scale(Math.sin(ang)));
            double radius = 1.5 + (range - 1.5) * easeOut(age / 7.0);
            // The body of the wave is drawn in the solid pass (true crimson even in daylight); light adds the
            // white-hot cutting edge and a faint bloom over the body.
            d.crescent(origin.add(0, -0.35, 0), fwd, radius, 1.5, 0.75, BLOOD, k * 0.12F);
            d.crescent(origin.add(0, -0.3, 0), fwd, radius + 0.08, 0.28, 0.62, BLOOD_HOT, k * 0.85F);
        }
        // The cut through every victim, and, if the blade fed, blood flowing back into the swordsman.
        Vec3 home = follow != null ? follow.add(0, 1.1, 0) : origin;
        for (int i = 2; i < p.length; i++) {
            Vec3 from = p[i];
            float cut = fade(age, 2, 12);
            Vec3 view = from.lengthSqr() < 1.0E-6 ? new Vec3(0, 0, 1) : from.normalize();
            Vec3 right = view.cross(UP);
            if (right.lengthSqr() > 1.0E-6) {
                right = right.normalize();
                Vec3 up = right.cross(view).normalize();
                Vec3 slash = right.scale(0.85).add(up.scale(-0.45));
                d.beam(from.subtract(slash), from, 0.02, 0.18, BLOOD_HOT, 0.0F, 0xFFFFFF, cut);
                d.beam(from, from.add(slash), 0.18, 0.02, 0xFFFFFF, cut, BLOOD_HOT, 0.0F);
            }
            d.flare(from, 0.9 * flash(age, 0.0, 8.0) + 0.1, age + i, BLOOD, fade(age, 0, 10));
            if (!healed) continue;
            Vec3 mid = from.add(home).scale(0.5).add(0, 1.2 + hash(fx.seed, i) * 0.8, 0);
            float a = envelope(age - 3, 3, 10, 26);
            if (a <= 0) continue;
            Vec3 prev = from;
            for (int s = 1; s <= 12; s++) {
                double t = s / 12.0;
                Vec3 pt = from.scale((1 - t) * (1 - t)).add(mid.scale(2 * t * (1 - t))).add(home.scale(t * t));
                d.beam(prev, pt, 0.14, BLOOD_DARK, a * 0.8F);
                prev = pt;
            }
            for (int pulse = 0; pulse < 3; pulse++) {
                double t = clamp01(((age - 3) * 0.08 + pulse * 0.33) % 1.0);
                Vec3 pt = from.scale((1 - t) * (1 - t)).add(mid.scale(2 * t * (1 - t))).add(home.scale(t * t));
                d.sprite(pt, 0.26, BLOOD, a);
            }
        }
        if (healed && p.length > 2) {
            float k = envelope(age - 8, 2, 14, 26);
            d.sprite(home, 0.9 + 0.2 * Math.sin(age * 0.8), BLOOD, k * 0.6F);
            d.softRing(home.add(0, -1.0, 0), 0.6 + (age - 8) * 0.05, 0.2, 32, BLOOD_HOT, k);
        }
        d.floatingGlyph(origin.add(0, 0.9, 0), RuneFamily.BLOOD, 0.45, BLOOD, fade(age, 2, 10));
    }

    /** The dark-red body of the reaping wave and the blood it sheds, in the solid (alpha) pass. */
    private static void crimsonBody(RuneVfxDraw d, RuneFx fx, double age, Vec3[] p) {
        Vec3 origin = p[0];
        Vec3 dir = RuneFxKit.flatDir(origin, p[1]);
        Vec3 side = RuneFxKit.side(dir);
        double range = fx.param(0, 6.0F);
        if (age < 14) {
            float k = fade(age, 7, 6);
            double sweep = easeOut(age / 5.0);
            double ang = (sweep - 0.5) * 2.0;
            Vec3 fwd = dir.scale(Math.cos(ang)).add(side.scale(Math.sin(ang)));
            double radius = 1.5 + (range - 1.5) * easeOut(age / 7.0);
            d.crescent(origin.add(0, -0.36, 0), fwd, radius, 1.45, 0.75, BLOOD_DARK, k * 0.55F, BLOOD, k * 0.95F);
            d.crescent(origin.add(0, -0.4, 0), fwd, radius - 0.55, 0.8, 0.7, BLOOD_DARK, k * 0.25F, BLOOD_DARK, k * 0.7F);
        }
        // Drops shed by the wave fall to the sand and are gone.
        float env = envelope(age, 0, 16, fx.life);
        double ground = origin.y - 1.05;
        for (int i = 0; i < 14; i++) {
            double t = hash(fx.seed, i);
            double a = (t - 0.5) * 1.6;
            double r = range * (0.4 + 0.6 * hash(fx.seed, i + 20));
            Vec3 at = origin.add(dir.scale(Math.cos(a) * r)).add(side.scale(Math.sin(a) * r)).add(0, -0.2, 0);
            double fall = Math.max(0.0, age - 4 - t * 4);
            Vec3 drop = at.add(0, -0.04 * fall * fall, 0);
            if (drop.y < ground) continue;
            float k = fade(fall, 0, 14) * env;
            if (k > 0.02F) d.beam(drop.add(0, 0.12, 0), drop, 0.045, BLOOD_DARK, k * 0.85F);
        }
    }

    // ------------------------------------------------------------------ Radiant Judgment

    private static void radiantJudgment(RuneVfxDraw d, RuneFx fx, double age, Vec3[] p) {
        if (!d.glow) return;
        Vec3 c = p[0];
        Vec3 blade = c.add(0, 2.9, 0);
        double radius = fx.param(0, 7.0F);
        float env = envelope(age, 3, 18, fx.life);
        // The caster seen from their own eyes stands inside the pillar: from there the column around them,
        // the flare on the blade and the rays leaving it would turn the whole screen white.
        boolean inside = RuneFxKit.cameraInside(c, 1.6, 3.2);
        // The pillar of light that comes down onto the raised sword.
        double pillar = easeOut(age / 4.0) * clamp01((fx.life - age) / 14.0);
        d.beam(blade, blade.add(0, 28, 0), 0.5 + 1.4 * pillar, 0.4, 0xFFFFFF, inside ? env * 0.45F : env, DIVINE, 0.0F);
        if (!inside) d.wall(c, 1.2 * pillar, 28, 32, DIVINE, 0.45F * env, 0.0F);
        float f = flash(age, 0.0, 10.0);
        d.flare(blade, (3.0 * f + 0.4) * (inside ? 0.3 : 1.0), age * 0.1, DIVINE, Math.max(f, env * 0.4F));
        d.softRing(blade.add(0, 0.4, 0), 0.9 + 0.1 * Math.sin(age * 0.5), 0.15, 32, GOLD, env);
        // From the sword, it explodes over the ground: sigils, a sunburst, a wave.
        d.sigil(c, radius * 0.9, age * 0.06, RuneFamily.DIVINE, GOLD, env, easeOut(age / 10.0));
        d.sigil(c.add(0, 0.02, 0), radius * 0.45, -age * 0.1, RuneFamily.DIVINE, DIVINE, env, easeOut((age - 4) / 8.0));
        RuneFxKit.shockwave(d, c, radius * easeOut(age / 7.0), 1.0, 1.2 * fade(age, 2, 10), GOLD, 0xFFFFFF, fade(age, 3, 14));
        float burst = fade(age, 0, 12);
        for (int i = 0; i < 16; i++) {
            double ang = i * Math.PI / 8 + age * 0.02;
            Vec3 from = inside ? around(c, 1.6, ang, 2.4) : blade;
            d.beam(from, around(c, radius * easeOut(age / 6.0), ang, 0.6), 0.6, 0.0, 0xFFFFFF, burst, GOLD, 0.0F);
        }
        // Spears of light raining around the circle.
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
        // Every healed ally gets a column of soft light and a rising cross.
        for (int i = 1; i < p.length; i++) {
            Vec3 ally = p[i];
            float k = envelope(age - 4, 3, 16, 34);
            if (k <= 0.01F) continue;
            if (!RuneFxKit.cameraInside(ally, 0.9, 2.6)) d.wall(ally, 0.55, 2.4, 20, DIVINE, 0.35F * k, 0.0F);
            d.softRing(ally.add(0, 0.06, 0), 0.7, 0.2, 24, GOLD, k);
            Vec3 cross = ally.add(0, 2.3 + (age - 4) * 0.03, 0);
            d.beam(cross.add(0, -0.25, 0), cross.add(0, 0.25, 0), 0.08, 0xFFFFFF, k);
            d.beam(cross.add(-0.16, 0.08, 0), cross.add(0.16, 0.08, 0), 0.08, 0xFFFFFF, k);
            d.sprite(cross, 0.45, GOLD, k * 0.5F);
        }
    }

    // ------------------------------------------------------------------ Singularity

    private static void singularity(RuneVfxDraw d, RuneFx fx, double age, Vec3[] p) {
        Vec3 c = p[0];
        Vec3 plant = p.length > 1 ? p[1] : c.add(0, -1.5, 0);
        double pull = Math.min(400, fx.param(0, 40));
        double reach = fx.param(1, 9.0F);
        double blast = fx.param(2, 5.0F);
        double collapse = clamp01((age - pull) / 3.0);
        double size = (0.5 + 0.45 * easeOut(age / 10.0)) * (1.0 - collapse);
        float env = envelope(age, 4, 12, fx.life);
        // The void-infused sword stays planted under the black hole until it explodes.
        float swordA = fade(age, pull + 2, 8) * envelope(age, 2, 4, fx.life);
        ArcaneRuneFx.spectralSword(d, plant, 0.4, VOID, VOID_HOT, swordA, age);
        if (!d.glow) {
            float near = RuneFxKit.nearFade(c, size * 0.6, size + 1.5);
            if (size > 0.01 && near > 0.01F) d.sphere(c, size, BLACK, near, 10, 18);
            return;
        }
        if (age < pull + 3) {
            // The bond between the blade and the black hole.
            d.beam(plant.add(0, 1.3, 0), c, 0.3, 0.08, VOID, env * 0.7F, VOID_HOT, env);
            d.bolt(plant.add(0, 1.3, 0), c, fx.seed + (long) (age / 2), 0.15, 0.03, VOID_HOT, env * 0.8F, 0);
            // The accretion disc leans towards the viewer, so it reads as a ring from any side instead of
            // collapsing into one bright line when seen edge-on; the part behind the hole is hidden by it.
            Disc disc = new Disc(c, size);
            for (int ring = 0; ring < 5; ring++) {
                double r = size * (1.4 + ring * 0.45);
                int col = RuneVfxDraw.mix(0xFFFFFF, VOID, ring / 4.0);
                disc.ring(d, r, 0.3 + ring * 0.08, 56, col, env * (0.85F - ring * 0.13F));
            }
            disc.ring(d, size * 1.08, 0.08, 48, 0xFFFFFF, env);
            // Accretion arms turning around it.
            for (int arm = 0; arm < 6; arm++) {
                Vec3 prev = null;
                for (int i = 0; i <= 24; i++) {
                    double t = i / 24.0;
                    double r = size * 3.4 * (1.0 - t) + size;
                    double ang = age * 0.5 + arm * Math.PI / 3 + t * 3.2;
                    Vec3 pt = disc.at(r, ang, Math.sin(t * Math.PI) * 0.12);
                    if (prev != null && !disc.hidden(pt) && !disc.hidden(prev)) {
                        d.beam(prev, pt, 0.06 + 0.2 * t, RuneVfxDraw.mix(VOID, VOID_HOT, t), env * (float) (0.25 + 0.75 * t));
                    }
                    prev = pt;
                }
            }
            // Matter falling in from far away.
            for (int i = 0; i < 20; i++) {
                double phase = ((age * 0.05) + hash(fx.seed, i)) % 1.0;
                double r = reach * (1.0 - phase) + size;
                double ang = hash(fx.seed, i + 30) * Math.PI * 2 + phase * 2.0;
                double y = (hash(fx.seed, i + 60) - 0.5) * 2.0 * (1.0 - phase);
                Vec3 a = disc.at(r, ang, y);
                Vec3 b = disc.at(Math.max(size, r - 1.2), ang + 0.25, y * 0.8);
                if (!disc.hidden(b)) d.beam(a, b, 0.02, 0.12, VOID, 0.0F, VOID_HOT, (float) phase * env);
            }
            d.sprite(c, size * 3.0, VOID, env * 0.35F);
            d.sigil(plant, 3.4, age * 0.08, RuneFamily.VOID, VOID, env * 0.8F, easeOut(age / 8.0));
            float f = flash(age, 0.0, 8.0);
            d.flare(plant.add(0, 0.3, 0), 2.0 * f + 0.2, age * 0.3, VOID_HOT, f);
            RuneFxKit.cracks(d, plant, 2.6, 9, fx.seed, VOID, VOID_HOT, env * 0.8F, easeOut(age / 4.0));
        }
        if (age >= pull) {
            double t = age - pull;
            float k = fade(t, 2, 20);
            d.flare(c, 8.0 * fade(t, 0, 6) + 0.6, t * 0.2, 0xFFE8FF, fade(t, 0, 8));
            d.sphere(c, 1.0 + (blast + 1.0) * easeOut(t / 8.0), VOID, k * 0.7F, 10, 20);
            for (int w = 0; w < 3; w++) {
                double tw = (t - w * 2) / 12.0;
                if (tw < 0 || tw > 1) continue;
                d.softRing(c, (blast + 2.0) * easeOut(tw), 1.0, 64, w == 0 ? 0xFFFFFF : VOID, (float) (1.0 - tw));
            }
            RuneFxKit.shockwave(d, plant, (blast + 1.5) * easeOut(t / 7.0), 1.0, 1.5 * fade(t, 2, 10), VOID, VOID_HOT, fade(t, 2, 16));
            RuneFxKit.sparks(d, c, t, fx.seed + 17, 36, 0.9, 0.0, 16, Vec3.ZERO, VOID, VOID_HOT, 0.08, k);
        }
    }

    /**
     * The plane of a black hole's accretion disc, tilted about 30 degrees towards the camera ({@code centre} is
     * camera-relative), with a test for points the hole itself hides from the viewer.
     */
    private static final class Disc {
        private final Vec3 centre;
        private final double hole;
        private final Vec3 normal;
        private final Vec3 e1;
        private final Vec3 e2;

        Disc(Vec3 centre, double hole) {
            this.centre = centre;
            this.hole = hole;
            Vec3 toCam = new Vec3(-centre.x, 0.0, -centre.z);
            toCam = toCam.lengthSqr() < 1.0E-6 ? new Vec3(1, 0, 0) : toCam.normalize();
            this.normal = UP.add(toCam.scale(0.6)).normalize();
            this.e1 = normal.cross(toCam).normalize();
            this.e2 = e1.cross(normal).normalize();
        }

        Vec3 at(double r, double ang, double lift) {
            return centre.add(e1.scale(Math.cos(ang) * r)).add(e2.scale(Math.sin(ang) * r)).add(normal.scale(lift));
        }

        /** True when the black sphere stands between the camera and {@code p}. */
        boolean hidden(Vec3 p) {
            double len = p.length();
            if (len < 1.0E-6 || len <= centre.length()) return false;
            Vec3 dir = p.scale(1.0 / len);
            double along = centre.dot(dir);
            if (along <= 0.0) return false;
            return centre.subtract(dir.scale(along)).lengthSqr() < hole * hole;
        }

        void ring(RuneVfxDraw d, double radius, double width, int seg, int rgb, float alpha) {
            int hot = RuneVfxDraw.hot(rgb, 0.3);
            double in = radius - width * 0.5;
            double out = radius + width * 0.5;
            for (int i = 0; i < seg; i++) {
                double a0 = Math.PI * 2 * i / seg;
                double a1 = Math.PI * 2 * (i + 1) / seg;
                Vec3 m0 = at(radius, a0, 0), m1 = at(radius, a1, 0);
                float k0 = hidden(m0) ? 0.0F : alpha;
                float k1 = hidden(m1) ? 0.0F : alpha;
                if (k0 <= 0.0F && k1 <= 0.0F) continue;
                d.quad(at(in, a0, 0), hot, 0.0F, at(in, a1, 0), hot, 0.0F, m1, hot, k1, m0, hot, k0);
                d.quad(m0, hot, k0, m1, hot, k1, at(out, a1, 0), hot, 0.0F, at(out, a0, 0), hot, 0.0F);
            }
        }
    }

    // ------------------------------------------------------------------ Soul Wave

    private static void soulWave(RuneVfxDraw d, RuneFx fx, double age, Vec3[] p) {
        if (p.length < 2) return;
        Vec3 start = p[0];
        Vec3 end = p[1];
        double length = Math.max(0.5, start.distanceTo(end));
        double travel = Math.max(1.0, fx.param(1, 10));
        Vec3 dir = end.subtract(start).scale(1.0 / length);
        Vec3 side = dir.cross(UP);
        if (side.lengthSqr() < 1.0E-6) side = new Vec3(1, 0, 0);
        side = side.normalize();
        float env = envelope(age, 0, 14, fx.life);
        double front = length * clamp01(age / travel);
        // A tall wall of spirit flame, with the spectral echoes of the backhand cut following it.
        for (int ghost = 0; ghost < 4; ghost++) {
            double at = front - ghost * 1.6;
            if (at < 0) continue;
            float a = env * (1.0F - ghost * 0.22F);
            Vec3 center = start.add(dir.scale(at));
            for (int i = -6; i <= 6; i++) {
                double off = i * 0.34;
                double h = (1.2 + 0.6 * Math.sin(age * 0.9 + i * 1.7)) * (1.0 - Math.abs(i) / 8.0);
                Vec3 base = center.add(side.scale(off)).add(0, -1.0, 0);
                double phase = age * 0.9 + i * 1.7;
                if (d.glow) {
                    flameTongue(d, base, side, dir, h * 1.9, 0.45, phase, SOUL_PALE, SOUL, a);
                } else {
                    // The spirit flame's colour, in the solid pass, so it stays cyan in daylight.
                    flameTongue(d, base, side, dir, h * 1.75, 0.5, phase, SOUL, SOUL, a * 0.35F);
                }
            }
            if (!d.glow) continue;
            d.crescent(center.add(0, -0.9, 0).subtract(dir.scale(1.2)), dir, 1.5, 0.6, 1.1, SOUL, a * 0.7F);
            if (ghost == 0) d.crescent(center.add(0, -0.85, 0).subtract(dir.scale(1.2)), dir, 1.52, 0.2, 1.0, SOUL_PALE, a);
        }
        if (!d.glow) return;
        // Spirits drifting in its wake.
        for (int i = 0; i < 12; i++) {
            double s = hash(fx.seed, i) * front;
            Vec3 at = start.add(dir.scale(s)).add(side.scale((hash(fx.seed, i + 10) - 0.5) * 3.0))
                    .add(0, Math.sin(age * 0.3 + i) * 0.6, 0);
            Vec3 rise = at.add(0, 0.35 + 0.15 * Math.sin(age * 0.5 + i), 0);
            d.beam(at, rise, 0.18, 0.02, SOUL_PALE, env * 0.8F, SOUL, 0.0F);
            d.sprite(at, 0.2, SOUL, env * 0.7F);
        }
        d.flatLine(start.add(0, -1.05, 0), start.add(dir.scale(front)).add(0, -1.05, 0), UP, 1.2, SOUL, env * 0.25F);
        d.floatingGlyph(start.add(dir.scale(Math.min(front, 1.5))), RuneFamily.SOUL, 0.5, SOUL, fade(age, 2, 10));
    }

    /** One licking tongue of flame: it sways sideways and leans back from the way the wall travels. */
    private static void flameTongue(RuneVfxDraw d, Vec3 base, Vec3 side, Vec3 dir, double height, double width,
                                    double phase, int col, int tip, float alpha) {
        Vec3 mid = base.add(0, height * 0.5, 0).add(side.scale(Math.sin(phase) * 0.1 * height))
                .add(dir.scale(-0.06 * height));
        Vec3 top = base.add(0, height, 0).add(side.scale(Math.sin(phase * 1.3 + 1.1) * 0.2 * height))
                .add(dir.scale(-0.18 * height));
        d.beam(base, mid, width, width * 0.62, col, alpha, col, alpha * 0.85F);
        d.beam(mid, top, width * 0.62, 0.02, col, alpha * 0.85F, tip, 0.0F);
    }

    // ------------------------------------------------------------------ particles

    static void tick(ClientLevel level, RuneFx fx, int age, Vec3 follow) {
        RandomSource random = level.getRandom();
        Vec3 p0 = fx.point(0);
        switch (fx.type) {
            case CRIMSON_HARVEST -> {
                if (age == 1) {
                    for (int i = 2; i < fx.points.length; i++) {
                        RuneParticles.burst(level, new DustParticleOptions(BLOOD, 1.4F), fx.point(i), 14, 0.15, random);
                    }
                }
                // Blood shed along the rim of the sweeping wave, not around the reaper's own head.
                if (age >= 3 && age < 12 && fx.points.length > 1) {
                    Vec3 dir = RuneFxKit.flatDir(p0, fx.point(1));
                    Vec3 side = RuneFxKit.side(dir);
                    double radius = 1.5 + (fx.param(0, 6.0F) - 1.5) * easeOut(age / 7.0);
                    for (int i = 0; i < 3; i++) {
                        double ang = (random.nextDouble() - 0.5) * 1.5;
                        Vec3 at = p0.add(dir.scale(Math.cos(ang) * radius)).add(side.scale(Math.sin(ang) * radius))
                                .add(0, -0.35, 0);
                        RuneParticles.spawn(level, new DustParticleOptions(BLOOD_DARK, 1.2F), at, 0.3, random, 0, -0.02, 0);
                    }
                }
            }
            case RADIANT_JUDGMENT -> {
                if (age == 0) RuneParticles.burst(level, ParticleTypes.END_ROD, p0.add(0, 1, 0), 40, 0.4, random);
                if (age % 2 == 0 && age < 30) RuneParticles.spawn(level, ParticleTypes.END_ROD, p0.add(0, 6, 0), 1.0, random, 0, -0.3, 0);
            }
            case SINGULARITY -> {
                double pull = Math.min(400, fx.param(0, 40));
                Vec3 plant = fx.point(1);
                if (age == 0) RuneParticles.groundDebris(level, plant, 16, 0.2, random);
                if (age < pull) {
                    for (int i = 0; i < 3; i++) {
                        double ang = random.nextDouble() * Math.PI * 2;
                        double r = fx.param(1, 9) * (0.5 + random.nextDouble() * 0.5);
                        Vec3 at = around(p0, r, ang, (random.nextDouble() - 0.5) * 2.0);
                        Vec3 v = p0.subtract(at).scale(0.08);
                        RuneParticles.add(level, ParticleTypes.PORTAL, at, v.x, v.y, v.z);
                    }
                    RuneParticles.spawn(level, ParticleTypes.SQUID_INK, p0, 0.2, random, 0, 0, 0);
                }
                if ((int) pull == age) {
                    RuneParticles.burst(level, ParticleTypes.REVERSE_PORTAL, p0, 60, 0.6, random);
                    RuneVfxEffects.delayedShake(p0, 2.6F, 460, 120);
                }
            }
            case SOUL_WAVE -> {
                Vec3 end = fx.point(1);
                double travel = Math.max(1.0, fx.param(1, 10));
                if (age <= travel) {
                    Vec3 at = p0.add(end.subtract(p0).scale(age / travel));
                    // Only the cyan soul-fire: the brown soul-sand faces clash with the wave's colour.
                    for (int i = 0; i < 4; i++) RuneParticles.spawn(level, ParticleTypes.SOUL_FIRE_FLAME, at, 1.1, random, 0, 0.025, 0);
                }
            }
            default -> { }
        }
    }
}
