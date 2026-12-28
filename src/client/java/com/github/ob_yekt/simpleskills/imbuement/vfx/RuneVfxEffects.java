package com.github.ob_yekt.simpleskills.imbuement.vfx;

import com.github.ob_yekt.simpleskills.imbuement.RuneFamily;
import com.github.ob_yekt.simpleskills.imbuement.RunicVfx;
import com.github.ob_yekt.simpleskills.prayer.PrayerImpactFeedback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.phys.Vec3;

/**
 * Dispatches every rune power to its element's effects. Each effect has two halves: {@code draw} builds the
 * light and solid geometry every frame from the effect's age, and {@code tick} adds a few particles (never
 * vanilla ones for the Lightning runes, which use only the mod's own effects).
 */
final class RuneVfxEffects {
    private RuneVfxEffects() {}

    static int life(RuneFx fx) {
        if (fx.kind == RunicVfx.ENGRAVE) return 44;
        if (fx.kind == RunicVfx.MOTION) {
            com.github.ob_yekt.simpleskills.imbuement.RuneMotion motion =
                    com.github.ob_yekt.simpleskills.imbuement.RuneMotion.byOrdinal(fx.stage);
            return motion == null ? 1 : motion.duration() + 10;
        }
        return switch (fx.type.family()) {
            case FIRE -> FireRuneFx.life(fx);
            case FROST -> FrostRuneFx.life(fx);
            case ARCANE -> ArcaneRuneFx.life(fx);
            case NATURE -> NatureRuneFx.life(fx);
            case LIGHTNING -> LightningRuneFx.life(fx);
            default -> SpecialRuneFx.life(fx);
        };
    }

    /** When an effect arrives: the camera feels the heaviest blows. */
    static void started(RuneFx fx) {
        if (fx.kind != RunicVfx.ABILITY || fx.points.length == 0) return;
        float degrees = 0.0F;
        long ms = 0L;
        long flash = 0L;
        switch (fx.type) {
            case FLAMEBURST -> { degrees = 1.6F; ms = 320; }
            case FROST_NOVA, THORN_PRISON -> { degrees = 1.1F; ms = 260; }
            case ARCANE_NOVA -> { degrees = 1.5F; ms = 300; }
            case EARTHSHATTER -> { degrees = 1.8F; ms = 380; }
            case ABSOLUTE_ZERO, GRAVITON -> { degrees = 1.5F; ms = 320; }
            case THUNDERCLAP -> { degrees = 1.8F; ms = 340; }
            case RADIANT_JUDGMENT -> { degrees = 1.4F; ms = 320; flash = 95; }
            case STORM_DASH -> { degrees = 0.8F; ms = 180; }
            case CHAIN_LIGHTNING -> {
                if (fx.stage == 2 && fx.param(1, 0) > 0.5F) { degrees = 2.2F; ms = 360; flash = 110; }
                else if (fx.stage == 2) { degrees = 0.9F; ms = 160; }
            }
            case OVERCHARGE -> {
                if (fx.stage == 0) { degrees = 1.2F; ms = 260; }
            }
            default -> { }
        }
        if (degrees > 0.0F) PrayerImpactFeedback.trigger(fx.point(0), degrees, ms, flash);
    }

    /** A delayed blow (a meteor landing, a black hole exploding), felt when it happens. */
    static void delayedShake(Vec3 at, float degrees, long ms, long flashMs) {
        PrayerImpactFeedback.triggerCue(at, degrees, ms, flashMs);
    }

    static void draw(RuneVfxDraw d, RuneFx fx, double age, Vec3 cam, Vec3 followWorld, float partial) {
        Vec3 follow = followWorld == null ? null : followWorld.subtract(cam);
        Vec3[] p = new Vec3[fx.points.length];
        for (int i = 0; i < p.length; i++) p[i] = fx.points[i].subtract(cam);
        if (p.length == 0) return;
        if (fx.kind == RunicVfx.ENGRAVE) {
            engrave(d, fx, age, p);
            return;
        }
        switch (fx.type.family()) {
            case FIRE -> FireRuneFx.draw(d, fx, age, p, follow, cam);
            case FROST -> FrostRuneFx.draw(d, fx, age, p, follow, cam);
            case ARCANE -> ArcaneRuneFx.draw(d, fx, age, p, follow, cam, partial);
            case NATURE -> NatureRuneFx.draw(d, fx, age, p, follow, cam, partial);
            case LIGHTNING -> LightningRuneFx.draw(d, fx, age, p, follow, cam, partial);
            default -> SpecialRuneFx.draw(d, fx, age, p, follow, cam, partial);
        }
    }

    static void tick(ClientLevel level, RuneFx fx, int age, Vec3 follow) {
        if (fx.kind == RunicVfx.ENGRAVE) {
            Vec3 p0 = fx.point(0);
            if (age < 20) {
                for (int i = 0; i < 4; i++) {
                    level.addParticle(ParticleTypes.ENCHANT, p0.x + (level.getRandom().nextDouble() - 0.5) * 1.2,
                            p0.y + level.getRandom().nextDouble() * 0.6, p0.z + (level.getRandom().nextDouble() - 0.5) * 1.2,
                            0.0, 0.25, 0.0);
                }
                level.addParticle(new DustParticleOptions(fx.type.family().color(), 1.2F), p0.x, p0.y, p0.z, 0, 0.05, 0);
            }
            return;
        }
        switch (fx.type.family()) {
            case FIRE -> FireRuneFx.tick(level, fx, age, follow);
            case FROST -> FrostRuneFx.tick(level, fx, age, follow);
            case ARCANE -> ArcaneRuneFx.tick(level, fx, age, follow);
            case NATURE -> NatureRuneFx.tick(level, fx, age, follow);
            case LIGHTNING -> LightningRuneFx.tick(level, fx, age, follow);
            default -> SpecialRuneFx.tick(level, fx, age, follow);
        }
    }

    // ---------------------------------------------------------------- engraving at the Rune Table

    private static void engrave(RuneVfxDraw d, RuneFx fx, double age, Vec3[] p) {
        if (!d.glow) return;
        RuneFamily family = fx.type.family();
        int col = family.color();
        Vec3 top = p[0].add(0, -0.08, 0);
        float env = RuneFxKit.envelope(age, 4, 18, fx.life);
        d.sigil(top, 0.95, age * 0.12, fx.type, col, env, RuneFxKit.easeOut(age / 8.0));
        double h = 4.0 * RuneFxKit.easeOut(age / 6.0);
        d.beam(top, top.add(0, h, 0), 0.9, 0.2, RuneVfxDraw.hot(col, 0.5), env * 0.8F, col, 0.0F);
        d.beam(top, top.add(0, h * 0.8, 0), 0.25, 0.05, 0xFFFFFF, env, col, 0.0F);
        double glyphY = age < 14 ? 0.4 + 1.4 * RuneFxKit.easeOut(age / 10.0) : Math.max(0.15, 1.8 - (age - 14) * 0.35);
        d.floatingGlyph(top.add(0, glyphY, 0), fx.type, 0.35, col, env);
        if (age > 18 && age < 30) {
            float k = RuneFxKit.fade(age, 18, 12);
            d.flare(top.add(0, 0.3, 0), 1.4 * k + 0.2, age * 0.2, col, k);
            d.softRing(top.add(0, 0.05, 0), 0.4 + (age - 18) * 0.25, 0.4, 40, col, k);
        }
    }

    /** Whether the local player is close enough to {@code at} to care about a camera reaction. */
    static boolean near(Vec3 at, double range) {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && mc.player.position().distanceToSqr(at) < range * range;
    }
}
