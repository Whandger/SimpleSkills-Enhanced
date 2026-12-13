package com.github.ob_yekt.simpleskills.aetherial.client;

import com.github.ob_yekt.simpleskills.SimpleSkillsSounds;
import com.github.ob_yekt.simpleskills.aetherial.entity.CelestialSeraphimEntity;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;

/**
 * Adaptive boss music for the Celestial Seraphim, 100% client side, driven by the synced boss phase:
 * one seamless loop per phase (horizontal re-sequencing) with crossfades at each phase shift, a fade out
 * when the boss dies, then a short victory sting. Vanilla music is held back while the fight is on.
 */
public final class SeraphimMusic {
    private static final double RANGE = 160.0D;
    private static final int CROSSFADE_OUT_TICKS = 40;
    private static final int FADE_IN_TICKS = 24;
    private static final int VICTORY_TICK = 96;

    private static Track current;
    private static final List<Track> fading = new ArrayList<>();
    private static UUID victoryPlayedFor;
    private static int aliveCheck;

    private SeraphimMusic() {}

    /** A looping music stream whose volume can be faded every tick. */
    private static final class Track extends AbstractTickableSoundInstance {
        final SoundEvent event;
        float level;
        float target;
        float step;

        Track(SoundEvent event, boolean loop, float startLevel, float fadeInStep) {
            super(event, SoundSource.MUSIC, SoundInstance.createUnseededRandom());
            this.event = event;
            this.looping = loop;
            this.delay = 0;
            this.relative = true;
            this.attenuation = Attenuation.NONE;
            this.x = 0.0D;
            this.y = 0.0D;
            this.z = 0.0D;
            this.level = startLevel;
            this.target = 1.0F;
            this.step = fadeInStep;
            this.volume = Math.max(0.0001F, startLevel);
        }

        void fadeOut(int ticks) {
            target = 0.0F;
            step = 1.0F / Math.max(1, ticks);
        }

        boolean finished() {
            return isStopped() || (target <= 0.0F && level <= 0.0F);
        }

        @Override
        public void tick() {
            if (level < target) level = Math.min(target, level + step);
            else if (level > target) level = Math.max(target, level - step);
            volume = Math.max(0.0001F, level * level); // equal-power-ish curve
            if (target <= 0.0F && level <= 0.0F) stop();
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }
    }

    public static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            stopAll(mc);
            return;
        }
        fading.removeIf(Track::finished);
        if (current != null && current.finished()) current = null;

        CelestialSeraphimEntity boss = findBoss(mc);
        if (boss == null) {
            fadeCurrent(60);
            return;
        }

        if (boss.isDyingCinematic()) {
            fadeCurrent(CROSSFADE_OUT_TICKS);
            if (boss.stateTick() >= VICTORY_TICK && !boss.getUUID().equals(victoryPlayedFor)) {
                victoryPlayedFor = boss.getUUID();
                Track sting = new Track(SimpleSkillsSounds.SERAPHIM_VICTORY, false, 1.0F, 1.0F);
                mc.getSoundManager().play(sting);
                fading.add(sting); // tracked so it is cleaned up; it simply plays out
            }
            holdVanillaMusic(mc);
            return;
        }

        SoundEvent wanted = switch (boss.phase()) {
            case 3 -> SimpleSkillsSounds.SERAPHIM_PHASE3;
            case 2 -> SimpleSkillsSounds.SERAPHIM_PHASE2;
            default -> SimpleSkillsSounds.SERAPHIM_PHASE1;
        };
        // Re-check every 2 s that the stream is still alive (e.g. after /stopsound or a sound engine reload)
        boolean lost = current != null && (++aliveCheck % 40 == 0) && !mc.getSoundManager().isActive(current);
        if (current == null || current.event != wanted || lost) {
            fadeCurrent(CROSSFADE_OUT_TICKS);
            current = new Track(wanted, true, 0.0F, 1.0F / FADE_IN_TICKS);
            mc.getSoundManager().play(current);
        }
        holdVanillaMusic(mc);
    }

    private static void fadeCurrent(int ticks) {
        if (current != null) {
            current.fadeOut(ticks);
            fading.add(current);
            current = null;
        }
    }

    private static void holdVanillaMusic(Minecraft mc) {
        mc.getMusicManager().stopPlaying();
    }

    private static void stopAll(Minecraft mc) {
        if (current != null) mc.getSoundManager().stop(current);
        for (Iterator<Track> it = fading.iterator(); it.hasNext(); ) {
            mc.getSoundManager().stop(it.next());
            it.remove();
        }
        current = null;
    }

    private static CelestialSeraphimEntity findBoss(Minecraft mc) {
        CelestialSeraphimEntity best = null;
        double bestSq = RANGE * RANGE;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof CelestialSeraphimEntity s && !s.isRemoved()) {
                double d = s.distanceToSqr(mc.player);
                if (d < bestSq) {
                    bestSq = d;
                    best = s;
                }
            }
        }
        return best;
    }
}
