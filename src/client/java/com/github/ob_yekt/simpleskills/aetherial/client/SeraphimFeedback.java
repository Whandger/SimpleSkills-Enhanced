package com.github.ob_yekt.simpleskills.aetherial.client;

import com.github.ob_yekt.simpleskills.aetherial.entity.CelestialSeraphimEntity;
import com.github.ob_yekt.simpleskills.prayer.PrayerImpactFeedback;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Camera shake and screen flashes for the Celestial Seraphim. No network packet: the client reads the
 * synced boss state and state tick and fires feedback when a beat of an attack is crossed (same tick
 * numbers the server uses). Arena-wide beats are cued at the player so the distance falloff in
 * {@link PrayerImpactFeedback} does not swallow them on a 150x150 arena.
 */
public final class SeraphimFeedback {
    private static final double SCAN_RADIUS = 150.0D;
    private static final Map<Integer, Track> TRACKS = new HashMap<>();

    private static final class Track {
        boolean known;
        int state;
        int tick;
        int eyes = 0xFF;
        int phase = 1;
    }

    private SeraphimFeedback() {}

    public static void tick(Minecraft client) {
        ClientLevel level = client.level;
        if (level == null || client.player == null) {
            TRACKS.clear();
            return;
        }
        AABB box = client.player.getBoundingBox().inflate(SCAN_RADIUS);
        List<CelestialSeraphimEntity> bosses = level.getEntitiesOfClass(CelestialSeraphimEntity.class, box);
        Map<Integer, Track> next = new HashMap<>();
        for (CelestialSeraphimEntity boss : bosses) {
            Track t = TRACKS.getOrDefault(boss.getId(), new Track());
            observe(client, boss, t);
            next.put(boss.getId(), t);
        }
        TRACKS.clear();
        TRACKS.putAll(next);
    }

    private static void observe(Minecraft mc, CelestialSeraphimEntity boss, Track t) {
        int state = boss.bossState();
        int tick = boss.stateTick();
        boolean newState = state != t.state || tick < t.tick;
        if (t.known) {
            int from = newState ? 0 : t.tick;
            // Cap catch-up so a lag spike does not fire a burst of stale beats
            for (int k = Math.max(from + 1, tick - 6); k <= tick; k++) {
                onBeat(mc, boss, state, k);
            }
            // An eye shattering: short crisp jolt where it happened
            int lost = t.eyes & ~boss.activeEyesMask();
            if (lost != 0 && state != CelestialSeraphimEntity.STATE_DYING) {
                atPlayer(mc, 1.2F, 160L, 0L);
            }
        }
        t.known = true;
        t.state = state;
        t.tick = tick;
        t.eyes = boss.activeEyesMask();
        t.phase = boss.phase();
    }

    private static void onBeat(Minecraft mc, CelestialSeraphimEntity boss, int state, int k) {
        switch (state) {
            case CelestialSeraphimEntity.STATE_INTRO -> {
                if (k < CelestialSeraphimEntity.INTRO_BURST_TICK && k % 10 == 0) atPlayer(mc, 0.4F + k * 0.012F, 300L, 0L);
                if (k == CelestialSeraphimEntity.INTRO_BURST_TICK) atPlayer(mc, 5.0F, 900L, 260L);
            }
            case CelestialSeraphimEntity.STATE_PHASE_SHIFT -> {
                int nova = CelestialSeraphimEntity.PHASE_SHIFT_NOVA_TICK;
                if (k < nova && k % 4 == 0) atPlayer(mc, 0.5F + 2.0F * k / nova, 220L, 0L);
                if (k == nova) atPlayer(mc, 6.0F, 1100L, 320L);
            }
            case CelestialSeraphimEntity.STATE_SERAPHIC_DIVE -> {
                int tele = CelestialSeraphimEntity.diveTelegraphTicks(boss.phase());
                int dashEnd = tele + CelestialSeraphimEntity.DIVE_DASH_TICKS;
                if (k == tele + 1) cueAt(mc, boss.diveStart(), 2.0F, 260L);
                if (k > tele && k < dashEnd && k % 2 == 0) cueAt(mc, boss.position(), 1.6F, 160L);
                if (k == dashEnd) cueAt(mc, boss.diveEnd(), 4.4F, 600L);
            }
            case CelestialSeraphimEntity.STATE_JUDGMENT_CROSS -> {
                if (k == CelestialSeraphimEntity.JUDGMENT_WARN_TICKS) atPlayer(mc, 3.2F, 520L, 140L);
                if (k > CelestialSeraphimEntity.JUDGMENT_WARN_TICKS && k % 8 == 0) atPlayer(mc, 0.6F, 200L, 0L);
            }
            case CelestialSeraphimEntity.STATE_FINAL_LIGHT -> {
                int end = CelestialSeraphimEntity.FINAL_LIGHT_TICKS;
                if (k % 5 == 0) atPlayer(mc, 0.3F + 2.2F * k / end, 260L, 0L);
                if (k == end) atPlayer(mc, 8.0F, 1400L, 600L);
            }
            case CelestialSeraphimEntity.STATE_ASTROLABE_CHARGE -> {
                if (k == 35) atPlayer(mc, 2.4F, 420L, 0L);
                if (k == CelestialSeraphimEntity.ASTROLABE_CHARGE_TICKS) atPlayer(mc, 2.0F, 300L, 120L);
            }
            case CelestialSeraphimEntity.STATE_ASTROLABE_FIRE -> {
                if (k < 64 && k % 4 == 0) atPlayer(mc, 1.0F, 180L, 0L);
                if (k == 60) atPlayer(mc, 6.0F, 1000L, 300L);
            }
            case CelestialSeraphimEntity.STATE_SWEEPING_PILLARS -> {
                if ((k - 1) % 32 == 0) atPlayer(mc, 1.8F, 320L, 0L);
            }
            case CelestialSeraphimEntity.STATE_PRISMATIC_STARFALL -> {
                for (int i = 0; i < 12; i++) {
                    if (k == 20 + i * 4) {
                        Vec3 off = CelestialSeraphimEntity.prismaticStarOffset(boss.attackParam(), i);
                        cueAt(mc, boss.starCenter().add(off.x, 0.0D, off.z), 2.4F, 260L);
                    }
                }
            }
            case CelestialSeraphimEntity.STATE_SPIN_EYE_LASERS -> {
                if (k == 10) atPlayer(mc, 2.2F, 360L, 90L);
            }
            case CelestialSeraphimEntity.STATE_DYING -> {
                if (k == 1) atPlayer(mc, 5.0F, 900L, 300L);
                if (k == 100) atPlayer(mc, 4.0F, 800L, 500L);
            }
            default -> {
            }
        }
    }

    /** Arena-wide beat: felt at full strength anywhere inside the arena. */
    private static void atPlayer(Minecraft mc, float degrees, long durationMs, long flashMs) {
        if (mc.player == null) return;
        PrayerImpactFeedback.triggerCue(mc.player.position(), degrees, durationMs, flashMs);
    }

    /** Local beat: falls off with distance from where it happened. */
    private static void cueAt(Minecraft mc, Vec3 pos, float degrees, long durationMs) {
        PrayerImpactFeedback.triggerCue(pos, degrees, durationMs, 0L);
    }
}
