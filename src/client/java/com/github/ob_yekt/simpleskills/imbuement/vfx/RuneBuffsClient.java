package com.github.ob_yekt.simpleskills.imbuement.vfx;

import com.github.ob_yekt.simpleskills.SimpleSkillsSounds;
import com.github.ob_yekt.simpleskills.imbuement.RuneFamily;
import com.github.ob_yekt.simpleskills.imbuement.RunicLightningState;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * Lasting rune states on the client: Thunder God (the electric aura on the swordsman, the hum of the charged
 * blade and the client half of the attack cooldown rule) and Nature's Embrace (for the blade's aura).
 */
public final class RuneBuffsClient {
    /** Entity id to {start, end} in game ticks. */
    private static final Map<Integer, double[]> THUNDER_GOD = new HashMap<>();
    private static final Map<Integer, double[]> EMBRACE = new HashMap<>();
    private static final Map<Integer, HumSound> HUMS = new HashMap<>();

    private RuneBuffsClient() {}

    static void register() {
        RunicLightningState.setClientThunderGod(player -> thunderGod(player.getId()));
    }

    static void clear() {
        THUNDER_GOD.clear();
        EMBRACE.clear();
        HUMS.values().forEach(HumSound::finish);
        HUMS.clear();
    }

    static boolean isEmpty() {
        return THUNDER_GOD.isEmpty();
    }

    static void startThunderGod(int entity, float ticks) {
        double now = RuneClock.now();
        THUNDER_GOD.put(entity, new double[]{now, now + ticks});
    }

    static void endThunderGod(int entity) {
        THUNDER_GOD.remove(entity);
        HumSound hum = HUMS.remove(entity);
        if (hum != null) hum.finish();
    }

    static void startEmbrace(int entity, float ticks) {
        double now = RuneClock.now();
        EMBRACE.put(entity, new double[]{now, now + ticks});
    }

    public static boolean thunderGod(int entity) {
        double[] t = THUNDER_GOD.get(entity);
        return t != null && t[1] > RuneClock.now();
    }

    /** Ticks since Thunder God started on this entity, or -1. */
    public static double thunderGodAge(int entity) {
        double[] t = THUNDER_GOD.get(entity);
        return t == null ? -1.0 : RuneClock.now() - t[0];
    }

    /** Ticks left of Thunder God on this entity, or -1. */
    public static double thunderGodLeft(int entity) {
        double[] t = THUNDER_GOD.get(entity);
        return t == null ? -1.0 : t[1] - RuneClock.now();
    }

    public static double embraceAge(int entity) {
        double[] t = EMBRACE.get(entity);
        return t == null || t[1] < RuneClock.now() ? -1.0 : RuneClock.now() - t[0];
    }

    static void tick(Minecraft mc) {
        if (mc.level == null) return;
        double now = RuneClock.now();
        EMBRACE.values().removeIf(t -> t[1] < now);
        Iterator<Map.Entry<Integer, double[]>> it = THUNDER_GOD.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, double[]> entry = it.next();
            Entity entity = mc.level.getEntity(entry.getKey());
            // The server ends it with a message; this only covers a lost message or an entity gone away.
            if (entity == null || entry.getValue()[1] + 40 < now) {
                it.remove();
                HumSound hum = HUMS.remove(entry.getKey());
                if (hum != null) hum.finish();
                continue;
            }
            if (!HUMS.containsKey(entry.getKey())) {
                HumSound hum = new HumSound(entity);
                HUMS.put(entry.getKey(), hum);
                mc.getSoundManager().play(hum);
            }
        }
    }

    static void draw(RuneVfxDraw d, Vec3 cam, float partial) {
        if (THUNDER_GOD.isEmpty() || !d.glow) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        double now = RuneClock.now();
        RuneFxKit.Palette pal = RuneFxKit.palette(RuneFamily.LIGHTNING);
        for (Map.Entry<Integer, double[]> entry : THUNDER_GOD.entrySet()) {
            Entity e = mc.level.getEntity(entry.getKey());
            if (e == null) continue;
            double age = now - entry.getValue()[0];
            double left = entry.getValue()[1] - now;
            if (left < -2.0) continue;
            boolean self = e == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson();
            float a = (float) Math.min(RuneFxKit.clamp01(age / 3.0), RuneFxKit.clamp01((left + 2.0) / 6.0));
            // In the last second the aura stutters, a warning that the overdrive is ending.
            if (left < 20.0 && ((long) (left * 0.8)) % 2 == 0) a *= 0.55F;
            Vec3 feet = e.getPosition(partial).subtract(cam);
            double h = e.getBbHeight();
            long flicker = (long) (age * 2.2);
            int arcs = self ? 4 : 11;
            for (int i = 0; i < arcs; i++) {
                long s = entry.getKey() * 7919L + flicker * 131L + i * 17L;
                double a0 = RuneFxKit.hash(s, 1) * Math.PI * 2;
                double a1 = a0 + (RuneFxKit.hash(s, 2) - 0.5) * 2.2;
                double r = self ? 0.75 : 0.42;
                Vec3 from = RuneFxKit.around(feet, r + 0.12 * RuneFxKit.hash(s, 3), a0, h * RuneFxKit.hash(s, 4));
                Vec3 to = RuneFxKit.around(feet, r + 0.2 * RuneFxKit.hash(s, 5), a1, h * RuneFxKit.hash(s, 6));
                // A yellow arc with a white-hot core along the same path.
                d.bolt(from, to, s, 0.2, 0.05, pal.main(), a * 0.85F, 0);
                d.bolt(from, to, s, 0.2, 0.018, pal.core(), a, 0);
            }
            if (!self) {
                // Lightning crawling up the whole body, head to feet.
                for (int j = 0; j < 3; j++) {
                    long s = entry.getKey() * 104729L + flicker * 37L + j * 101L;
                    double ang = RuneFxKit.hash(s, 1) * Math.PI * 2;
                    Vec3 top = RuneFxKit.around(feet, 0.28, ang, h * (0.85 + 0.15 * RuneFxKit.hash(s, 2)));
                    Vec3 low = RuneFxKit.around(feet, 0.34, ang + (RuneFxKit.hash(s, 3) - 0.5) * 1.4, h * 0.08);
                    d.bolt(top, low, s, 0.16, 0.035, pal.main(), a * 0.7F, 1);
                }
                // Now and then a discharge leaps from the body to the ground, with a spark where it lands.
                long beat = (long) (age / 5.0);
                double since = age - beat * 5.0;
                if (since < 2.0) {
                    long s = entry.getKey() * 31L + beat * 977L;
                    double ang = RuneFxKit.hash(s, 1) * Math.PI * 2;
                    Vec3 ground = RuneFxKit.around(feet, 1.1 + 0.6 * RuneFxKit.hash(s, 2), ang, 0.05);
                    Vec3 body = RuneFxKit.around(feet, 0.3, ang, h * (0.4 + 0.4 * RuneFxKit.hash(s, 3)));
                    float k = (float) (1.0 - since / 2.0) * a;
                    d.bolt(body, ground, s + flicker, 0.3, 0.05, pal.main(), k, 1);
                    d.bolt(body, ground, s + flicker, 0.3, 0.02, pal.core(), k, 0);
                    d.flare(ground, 0.45 * k + 0.05, age, pal.core(), k);
                }
                d.sprite(feet.add(0, h * 0.55, 0), 1.15 + 0.2 * Math.sin(age * 2.3), pal.main(), a * 0.3F);
                d.wall(feet, 0.55, h * 1.05, 24, pal.main(), a * 0.16F, 0.0F);
            }
            d.softRing(feet.add(0, 0.05, 0), 0.75 + 0.1 * Math.sin(age * 4.0), 0.25, 36, pal.main(), a * 0.8F);
            RuneFxKit.sparks(d, feet.add(0, h * 0.5, 0), age % 6.0, entry.getKey() * 31L + (long) (age / 6.0) * 7L,
                    self ? 5 : 10, 0.35, 0.01, 6.0, new Vec3(0, 0.6, 0), pal.edge(), pal.core(), 0.05, a);
            // The activation: a pillar of lightning and a burst on the swordsman.
            if (age < 10.0) {
                float f = RuneFxKit.flash(age, 0.0, 10.0);
                d.flare(feet.add(0, h * 0.6, 0), 2.6 * f + 0.3, age * 0.3, pal.core(), f);
                RuneFxKit.shockwave(d, feet, 0.6 + age * 0.45, 0.6, 1.2 * f, pal.main(), pal.core(), f);
            }
        }
    }

    /** The hum of the charged blade, following the swordsman until Thunder God ends. */
    private static final class HumSound extends AbstractTickableSoundInstance {
        private final Entity entity;

        HumSound(Entity entity) {
            super(SimpleSkillsSounds.RUNE_THUNDER_GOD_LOOP, SoundSource.PLAYERS, RandomSource.create());
            this.entity = entity;
            this.looping = true;
            this.delay = 0;
            this.volume = 0.55F;
            this.pitch = 1.0F;
            this.attenuation = SoundInstance.Attenuation.LINEAR;
            this.x = entity.getX();
            this.y = entity.getY() + 1.0;
            this.z = entity.getZ();
        }

        @Override
        public void tick() {
            if (entity.isRemoved() || !thunderGod(entity.getId())) {
                stop();
                return;
            }
            this.x = entity.getX();
            this.y = entity.getY() + 1.0;
            this.z = entity.getZ();
        }

        void finish() {
            stop();
        }
    }
}
