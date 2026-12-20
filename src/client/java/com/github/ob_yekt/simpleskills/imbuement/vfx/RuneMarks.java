package com.github.ob_yekt.simpleskills.imbuement.vfx;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Thunder Execution marks: every marked creature burns with a red aura and a lock-on reticle (custom
 * geometry, not the vanilla glowing outline) until the execution is over or the technique is cancelled.
 */
public final class RuneMarks {
    private record Mark(int target, int caster, int index, double start, double until, long seed) {}

    private static final Map<Integer, Mark> MARKS = new HashMap<>();
    private static final int RED = 0xFF2A2A;
    private static final int CRIMSON = 0xB00010;
    private static final int HOT = 0xFFC8B8;

    private RuneMarks() {}

    static void mark(int target, int caster, int index, int lifeTicks) {
        double now = RuneClock.now();
        MARKS.put(target, new Mark(target, caster, index, now, now + Math.max(20, lifeTicks),
                target * 7919L + caster * 104729L));
    }

    /** The execution ended or was cancelled: the caster's marks fade out quickly. */
    static void clearFor(int caster) {
        double now = RuneClock.now();
        MARKS.replaceAll((id, m) -> m.caster() == caster && m.until() > now + 5
                ? new Mark(m.target(), m.caster(), m.index(), m.start(), now + 5, m.seed()) : m);
    }

    static void clear() {
        MARKS.clear();
    }

    static boolean isEmpty() {
        return MARKS.isEmpty();
    }

    static void tick(ClientLevel level) {
        if (MARKS.isEmpty()) return;
        double now = RuneClock.now();
        Iterator<Mark> it = MARKS.values().iterator();
        while (it.hasNext()) {
            Mark m = it.next();
            Entity e = level.getEntity(m.target());
            if (now > m.until() || e == null || !e.isAlive()) it.remove();
        }
    }

    static void draw(RuneVfxDraw d, Vec3 cam, float partial) {
        if (MARKS.isEmpty() || !d.glow) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        double now = RuneClock.now();
        for (Mark m : MARKS.values()) {
            Entity e = mc.level.getEntity(m.target());
            if (e == null) continue;
            double age = now - m.start();
            float a = (float) Math.min(RuneFxKit.clamp01(age / 2.0), RuneFxKit.clamp01((m.until() - now) / 5.0));
            if (a <= 0.01F) continue;
            AABB box = e.getBoundingBox();
            Vec3 lerped = e.getPosition(partial);
            Vec3 feet = lerped.subtract(cam);
            double w = Math.max(0.5, e.getBbWidth());
            double h = e.getBbHeight();
            drawAura(d, m, age, feet, w, h, a);
        }
    }

    private static void drawAura(RuneVfxDraw d, Mark m, double age, Vec3 feet, double w, double h, float a) {
        double pulse = 0.75 + 0.25 * Math.sin(age * 0.9);
        double r = w * 0.62 + 0.12;
        // Flames of red light licking up around the body.
        int tongues = 12;
        for (int i = 0; i < tongues; i++) {
            double ang = i * Math.PI * 2 / tongues + age * 0.05;
            double flick = 0.55 + 0.45 * Math.sin(age * 1.9 + i * 2.3 + m.seed() % 7);
            Vec3 base = RuneFxKit.around(feet, r, ang, h * 0.05);
            Vec3 tip = RuneFxKit.around(feet, r * 0.85, ang + 0.15, h * (0.65 + 0.55 * flick));
            d.beam(base, tip, 0.32, 0.02, RED, a * 0.55F, CRIMSON, 0.0F);
        }
        // Shell: two rings that breathe, one at the feet, one around the chest.
        d.softRing(feet.add(0, 0.05, 0), r + 0.25 * pulse, 0.3, 40, RED, a * 0.9F);
        d.disc(feet.add(0, 0.04, 0), r + 0.3, 32, CRIMSON, a * 0.35F, 0.0F);
        double spin = age * 0.12;
        Vec3 chest = feet.add(0, h * 0.55, 0);
        Vec3 prev = null;
        for (int i = 0; i <= 36; i++) {
            double ang = i * Math.PI * 2 / 36 + spin;
            Vec3 pt = chest.add(Math.cos(ang) * (r + 0.25), Math.sin(ang * 2.0 + age * 0.3) * 0.06, Math.sin(ang) * (r + 0.25));
            if (prev != null) d.beam(prev, pt, 0.06, RED, a * 0.85F);
            prev = pt;
        }
        // Lock-on reticle: three brackets facing the camera, closing in when the mark lands.
        double lock = RuneFxKit.easeOut(age / 4.0);
        double rr = (r + 0.55) + (1.0 - lock) * 1.6;
        Vec3 view = chest.lengthSqr() < 1.0E-6 ? new Vec3(0, 0, 1) : chest.normalize();
        Vec3 right = view.cross(RuneFxKit.UP);
        if (right.lengthSqr() < 1.0E-6) right = new Vec3(1, 0, 0);
        right = right.normalize();
        Vec3 up = right.cross(view).normalize();
        double rot = -age * 0.08;
        for (int i = 0; i < 3; i++) {
            double ang = rot + i * Math.PI * 2 / 3;
            Vec3 dir = right.scale(Math.cos(ang)).add(up.scale(Math.sin(ang)));
            Vec3 perp = right.scale(Math.cos(ang + Math.PI / 2)).add(up.scale(Math.sin(ang + Math.PI / 2)));
            Vec3 p0 = chest.add(dir.scale(rr));
            Vec3 tipIn = chest.add(dir.scale(rr - 0.28));
            d.beam(p0.add(perp.scale(0.22)), tipIn, 0.07, RED, a);
            d.beam(p0.subtract(perp.scale(0.22)), tipIn, 0.07, RED, a);
        }
        if (age < 6.0) {
            float f = RuneFxKit.flash(age, 0.0, 6.0);
            d.flare(chest, 1.4 * f + 0.2, age * 0.4, HOT, f * a);
        }
        // The order of the mark: one diamond over the head for the first, two for the second, and so on.
        Vec3 over = feet.add(0, h + 0.45 + 0.05 * Math.sin(age * 0.6), 0);
        for (int i = 0; i < m.index(); i++) {
            double off = (i - (m.index() - 1) * 0.5) * 0.28;
            Vec3 c = over.add(right.scale(off));
            Vec3 dx = right.scale(0.09);
            Vec3 dy = up.scale(0.13);
            d.quad(c.add(dy), c.add(dx), c.subtract(dy), c.subtract(dx), RED, a);
            d.sprite(c, 0.16, RED, a * 0.6F);
        }
    }
}
