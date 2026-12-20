package com.github.ob_yekt.simpleskills.imbuement.vfx;

import com.github.ob_yekt.simpleskills.SimpleSkillsSounds;
import com.github.ob_yekt.simpleskills.imbuement.RuneFamily;
import com.github.ob_yekt.simpleskills.imbuement.RuneMotion;
import com.github.ob_yekt.simpleskills.imbuement.anim.BladeTracker;
import com.github.ob_yekt.simpleskills.imbuement.anim.RuneMotionClient;
import com.github.ob_yekt.simpleskills.imbuement.anim.RuneMotionLibrary;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * The part of a rune that belongs to the sword itself: power gathering on the blade during the windup and
 * the elemental trail the blade leaves through the air during the strike, exactly along the path the
 * animation sweeps. The power the rune releases is drawn separately, from the server's impact message.
 */
final class RuneMotionFx {
    /** How long (ticks) the trail behind the blade lasts. */
    private static final double TRAIL = 2.6;
    private static final int SAMPLES = 22;

    private RuneMotionFx() {}

    static RuneMotion motion(RuneFx fx) {
        return RuneMotion.byOrdinal(fx.stage);
    }

    static boolean rightHanded(RuneFx fx) {
        return fx.params.length < 3 || fx.params[2] > 0.5F;
    }

    static void draw(RuneVfxDraw d, RuneFx fx, double age, Vec3 cam, float partial) {
        RuneMotion motion = motion(fx);
        Minecraft mc = Minecraft.getInstance();
        if (motion == null || mc.level == null) return;
        Entity caster = mc.level.getEntity(fx.follow);
        if (caster == null) return;
        RuneMotionLibrary.Clip clip = RuneMotionLibrary.clip(motion);
        if (clip == null) return;
        RuneFamily family = fx.type.family();
        boolean right = rightHanded(fx);
        boolean lightning = family == RuneFamily.LIGHTNING;

        // Seen from outside, the sword is where the game drew it (recorded frame by frame); in first person,
        // or when the swordsman is off screen, the technique's own sweep stands in for it.
        boolean tracked = !(caster == mc.player && mc.options.getCameraType().isFirstPerson());

        // Windup: power runs into the blade before the strike.
        double impact = motion.impactTick();
        if (age < impact + 1.0) {
            RuneMotionLibrary.Sweep sweep = clip.sweep();
            Vec3[] drawn = tracked ? BladeTracker.latest(caster.getId()) : null;
            Vec3 tip;
            if (drawn != null) {
                tip = drawn[1];
            } else if (sweep != null) {
                tip = RuneMotionClient.blade(sweep, caster, 0.0, right, partial)[1];
            } else {
                tip = RuneMotionClient.toWorld(caster, new Vec3(0.35, 1.15, 0.55), right, partial);
            }
            windup(d, fx, age, impact, tip.subtract(cam), caster.getPosition(partial).subtract(cam), family, !tracked);
        }
        if (lightning) lightningAura(d, fx, motion, age, caster, cam, partial);

        trail(d, fx, clip.sweep(), age, caster, cam, partial, right, family, tracked);
        if (clip.sweep2() != null) trail(d, fx, clip.sweep2(), age, caster, cam, partial, right, family, tracked);
    }

    private static void windup(RuneVfxDraw d, RuneFx fx, double age, double impact, Vec3 tip, Vec3 feet,
                               RuneFamily family, boolean ownView) {
        if (!d.glow) return;
        RuneFxKit.Palette pal = RuneFxKit.palette(family);
        double k = RuneFxKit.clamp01(age / Math.max(1.0, impact));
        float a = (float) (RuneFxKit.smooth(k) * (age > impact ? Math.max(0.0, 1.0 - (age - impact)) : 1.0));
        // Seen by the swordsman in first person the blade is a block from the eye: the same light, smaller.
        double scale = ownView ? 0.5 : 1.0;
        // Motes drawn in towards the blade.
        for (int i = 0; i < 14; i++) {
            double phase = (k * 1.6 + RuneFxKit.hash(fx.seed, i)) % 1.0;
            Vec3 dir = RuneFxKit.hashDir(fx.seed, i + 33);
            double r = (1.4 * (1.0 - phase) + 0.1) * scale;
            Vec3 at = tip.add(dir.scale(r));
            Vec3 tail = tip.add(dir.scale(r + 0.35));
            d.beam(tail, at, 0.01, 0.06, pal.edge(), 0.0F, pal.core(), (float) (a * phase));
        }
        d.sprite(tip, (0.15 + 0.35 * k) * scale, pal.main(), a * 0.7F);
        d.flare(tip, (0.2 + 0.4 * k) * scale, age * 0.5, pal.core(), a * 0.8F);
        // At the moment of the strike, a flash on the blade.
        float f = RuneFxKit.flash(age, impact, 4.0);
        if (f > 0.0F) d.flare(tip, (1.1 * f + 0.2) * scale, age * 0.3, pal.core(), f);
    }

    /** Lightning techniques crackle on the swordsman's whole body, not only on the blade. */
    private static void lightningAura(RuneVfxDraw d, RuneFx fx, RuneMotion motion, double age, Entity caster, Vec3 cam,
                                      float partial) {
        if (!d.glow) return;
        RuneFxKit.Palette pal = RuneFxKit.palette(RuneFamily.LIGHTNING);
        double strength;
        if (motion == RuneMotion.MARK_STANCE) {
            strength = 0.35 + 0.65 * RuneFxKit.clamp01(age / 60.0);
            strength *= RuneFxKit.fade(age, 60.0, 4.0);
        } else if (motion == RuneMotion.FLASH) {
            strength = RuneFxKit.clamp01(age / 2.5) * RuneFxKit.fade(age, 4.0, 5.0);
        } else if (motion == RuneMotion.THUNDER_RAISE) {
            strength = RuneFxKit.clamp01(age / 5.0) * RuneFxKit.fade(age, 8.0, 10.0);
        } else {
            strength = RuneFxKit.fade(age, 2.0, 5.0);
        }
        if (strength <= 0.02) return;
        Vec3 feet = caster.getPosition(partial).subtract(cam);
        double h = caster.getBbHeight();
        long flicker = (long) (age * 2.0);
        int arcs = 3 + (int) (strength * 5);
        for (int i = 0; i < arcs; i++) {
            long s = fx.seed + flicker * 131L + i * 17L;
            double a0 = RuneFxKit.hash(s, 1) * Math.PI * 2;
            double a1 = a0 + (RuneFxKit.hash(s, 2) - 0.5) * 1.8;
            Vec3 from = RuneFxKit.around(feet, 0.35 + 0.15 * RuneFxKit.hash(s, 3), a0, h * RuneFxKit.hash(s, 4));
            Vec3 to = RuneFxKit.around(feet, 0.4 + 0.25 * RuneFxKit.hash(s, 5), a1, h * RuneFxKit.hash(s, 6));
            d.bolt(from, to, s, 0.18, 0.035, pal.main(), (float) (0.9 * strength), 0);
        }
        d.sprite(feet.add(0, h * 0.5, 0), 0.9 + 0.3 * Math.sin(age * 1.7), pal.main(), (float) (0.18 * strength));
        if (motion == RuneMotion.MARK_STANCE || motion == RuneMotion.FLASH) {
            // The ground under the stance glows and crackles.
            d.softRing(feet.add(0, 0.05, 0), 0.9 + 0.08 * Math.sin(age * 3.0), 0.35, 40, pal.main(), (float) (0.7 * strength));
            d.disc(feet.add(0, 0.04, 0), 1.1, 32, pal.edge(), (float) (0.22 * strength), 0.0F);
        }
    }

    private static void trail(RuneVfxDraw d, RuneFx fx, RuneMotionLibrary.Sweep sweep, double age, Entity caster,
                              Vec3 cam, float partial, boolean right, RuneFamily family, boolean tracked) {
        if (sweep == null || age < sweep.start || age > sweep.end + 6.0) return;
        double head = Math.min(age, sweep.end + 0.05);
        double tail = Math.max(sweep.start, age - TRAIL);
        if (age > sweep.end) tail = Math.max(tail, sweep.start + (age - sweep.end) * 0.9);
        if (head - tail < 0.02) return;
        float alpha = RuneFxKit.fade(age, sweep.end + 1.5, 4.5);
        Vec3[] inner = new Vec3[SAMPLES];
        Vec3[] outer = new Vec3[SAMPLES];
        double[] life = new double[SAMPLES];
        // The drawn blade, when its history covers the trail: the light runs from just above the hilt to well
        // past the tip, as the energy of the cut.
        boolean drawn = tracked && BladeTracker.covers(caster.getId(), fx.startTick + tail, fx.startTick + head);
        for (int k = 0; k < SAMPLES; k++) {
            double t = tail + (head - tail) * k / (SAMPLES - 1);
            Vec3[] blade = drawn ? BladeTracker.at(caster.getId(), fx.startTick + t) : null;
            if (blade != null) {
                Vec3 along = blade[1].subtract(blade[0]);
                inner[k] = blade[0].add(along.scale(0.3)).subtract(cam);
                outer[k] = blade[1].add(along.scale(0.75)).subtract(cam);
            } else {
                blade = RuneMotionClient.blade(sweep, caster, sweep.progress(t), right, partial);
                inner[k] = blade[0].subtract(cam);
                outer[k] = blade[1].subtract(cam);
            }
            life[k] = k / (double) (SAMPLES - 1);
        }
        if (sweep.straight()) {
            // Thrusts and stabs: a spear of light from where the point started to where it is.
            RuneFxKit.Palette pal = RuneFxKit.palette(family);
            if (!d.glow) return;
            Vec3 from = outer[0];
            Vec3 to = outer[SAMPLES - 1];
            d.beam(from, to, 0.05, 0.42, pal.edge(), 0.0F, pal.main(), alpha * 0.55F);
            d.beam(from, to, 0.02, 0.16, pal.main(), 0.0F, pal.core(), alpha);
            d.flare(to, 0.45, age, pal.core(), alpha);
            return;
        }
        RuneFxKit.slash(d, inner, outer, life, family, alpha, fx.seed, age);
    }

    // ------------------------------------------------------------------ ticking (sound, a few motes)

    static void tick(ClientLevel level, RuneFx fx, int age) {
        RuneMotion motion = motion(fx);
        if (motion == null) return;
        Entity caster = level.getEntity(fx.follow);
        if (caster == null) return;
        RuneMotionLibrary.Clip clip = RuneMotionLibrary.clip(motion);
        if (clip == null) return;
        RuneFamily family = fx.type.family();
        boolean lightning = family == RuneFamily.LIGHTNING;
        RuneMotionLibrary.Sweep sweep = clip.sweep();
        // The swish of the blade as the strike starts.
        if (sweep != null && age == (int) Math.floor(sweep.start)) {
            SoundEvent sound = lightning ? SimpleSkillsSounds.RUNE_LIGHTNING_SLASH : SoundEvents.PLAYER_ATTACK_SWEEP;
            float pitch = lightning ? 1.1F : swingPitch(motion);
            level.playLocalSound(caster.getX(), caster.getY() + 1.0, caster.getZ(), sound, SoundSource.PLAYERS,
                    lightning ? 0.7F : 0.55F, pitch, false);
        }
        if (lightning || age > motion.impactTick()) return;
        // A few element motes rise from the caster during the windup (vanilla particles only for the other
        // elements; the Lightning runes use the mod's own effects alone).
        RandomSource random = level.getRandom();
        if (random.nextInt(2) != 0) return;
        Vec3 at = caster.position().add((random.nextDouble() - 0.5) * 1.2, 0.2 + random.nextDouble() * 1.6,
                (random.nextDouble() - 0.5) * 1.2);
        RuneParticles.add(level, windupParticle(family), at, 0.0, 0.03, 0.0);
    }

    private static float swingPitch(RuneMotion motion) {
        return switch (motion) {
            case SLAM, LEAP_SLAM, SPIN_SLAM, REAP -> 0.65F;
            case THRUST, LUNGE, BLINK -> 1.3F;
            case SLASH_VERTICAL, SLASH_DIAGONAL -> 0.85F;
            default -> 1.0F;
        };
    }

    private static ParticleOptions windupParticle(RuneFamily family) {
        return new DustParticleOptions(RuneFxKit.palette(family).main(), 0.8F);
    }
}
