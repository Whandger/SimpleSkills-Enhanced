package com.github.ob_yekt.simpleskills.imbuement;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Real light from the rune effects, the same way the Prayer spells do it ({@code PrayerLighting}): while an
 * effect shines, a temporary invisible light block of its element follows it on the server, so the ground,
 * walls and mobs around it are lit in its colour on every client (with ColorLight). The cell's original
 * block comes back when the light moves on or fades out. Each light only changes its block every other tick
 * and there are never more than {@link #MAX_ACTIVE} at once, to keep the relighting cheap.
 */
public final class RunicLighting {
    private static final int MAX_ACTIVE = 10;
    private static final int UPDATE_EVERY_TICKS = 2;

    /** Where a light is, {@code t} ticks after it started shining. */
    @FunctionalInterface
    private interface Path {
        Vec3 at(int t);
    }

    private static final class Light {
        final ServerLevel level;
        final Block block;
        final Path path;
        final int peak;
        final int delay;
        final int rise;
        final int hold;
        final int fade;
        int age = -1;
        BlockPos cell;
        BlockState original;
        int shown = -1;
        int lastChange = -100;

        Light(ServerLevel level, Block block, Path path, int peak, int delay, int rise, int hold, int fade) {
            this.level = level;
            this.block = block;
            this.path = path;
            this.peak = Math.max(1, Math.min(LightBlock.MAX_LEVEL, peak));
            this.delay = Math.max(0, delay);
            this.rise = Math.max(0, rise);
            this.hold = Math.max(0, hold);
            this.fade = Math.max(1, fade);
        }

        boolean done() {
            return age >= delay + rise + hold + fade;
        }

        /** Light level now: up over the rise, flat while it holds, then down as it fades. */
        int level() {
            int t = age - delay;
            if (t < 0) return 0;
            double k;
            if (t < rise) {
                double p = (t + 1.0) / (rise + 1.0);
                k = p * p * (3.0 - 2.0 * p);
            } else if (t < rise + hold) {
                k = 1.0;
            } else {
                k = 1.0 - (t - rise - hold) / (double) fade;
            }
            return (int) Math.round(Math.max(0.0, Math.min(1.0, k)) * peak);
        }
    }

    private static final List<Light> LIGHTS = new ArrayList<>();

    private RunicLighting() {}

    /** A light standing at {@code at}: up to {@code peak} over {@code rise} ticks, held, then faded out. */
    public static void pulse(ServerLevel level, RuneFamily family, Vec3 at, int peak, int delay, int rise, int hold,
                             int fade) {
        add(level, family, t -> at, peak, delay, rise, hold, fade);
    }

    /** A light running from {@code from} to {@code to} in {@code travel} ticks, then fading where it stopped. */
    public static void travel(ServerLevel level, RuneFamily family, Vec3 from, Vec3 to, int peak, int delay,
                              int travel, int fade) {
        int ticks = Math.max(1, travel);
        add(level, family, t -> from.lerp(to, Math.min(1.0, t / (double) ticks)), peak, delay, 0, ticks, fade);
    }

    /** A light carried at the chest of {@code entity}; it stays where the entity was if it dies or leaves. */
    public static void follow(ServerLevel level, RuneFamily family, Entity entity, int peak, int delay, int rise,
                              int hold, int fade) {
        Vec3[] last = {chest(entity)};
        add(level, family, t -> {
            if (entity.isAlive() && !entity.isRemoved() && entity.level() == level) last[0] = chest(entity);
            return last[0];
        }, peak, delay, rise, hold, fade);
    }

    private static Vec3 chest(Entity entity) {
        return entity.position().add(0.0, entity.getBbHeight() * 0.6, 0.0);
    }

    private static void add(ServerLevel level, RuneFamily family, Path path, int peak, int delay, int rise, int hold,
                            int fade) {
        if (level == null || family == null || peak < 1 || LIGHTS.size() >= MAX_ACTIVE) return;
        Block block = RuneLightingBlocks.forFamily(family);
        if (block == null) return;
        LIGHTS.add(new Light(level, block, path, peak, delay, rise, hold, fade));
    }

    /** Moves and dims every light; called once per server tick. */
    static void tick() {
        if (LIGHTS.isEmpty()) return;
        Iterator<Light> it = LIGHTS.iterator();
        while (it.hasNext()) {
            Light l = it.next();
            l.age++;
            if (l.done()) {
                restore(l);
                it.remove();
                continue;
            }
            int wanted = l.level();
            if (wanted < 1) {
                restore(l);
                continue;
            }
            if (l.cell != null && l.age - l.lastChange < UPDATE_EVERY_TICKS) continue;
            Vec3 at = l.path.at(l.age - l.delay);
            BlockPos cell = usableCell(l.level, BlockPos.containing(at), l.cell);
            if (cell == null) continue;
            if (l.cell != null && !cell.equals(l.cell)) restore(l);
            if (l.cell == null) {
                l.original = l.level.getBlockState(cell);
                l.cell = cell;
                l.shown = -1;
            }
            if (wanted != l.shown) {
                l.level.setBlock(l.cell, l.block.defaultBlockState().setValue(LightBlock.LEVEL, wanted),
                        Block.UPDATE_CLIENTS);
                l.shown = wanted;
            }
            l.lastChange = l.age;
        }
    }

    /** Whether a rune effect is lighting this cell right now. */
    static boolean isLit(ServerLevel level, BlockPos pos) {
        for (Light l : LIGHTS) {
            if (l.level == level && pos.equals(l.cell)) return true;
        }
        return false;
    }

    /** Puts every lit cell back as it was (server stopping, rune state reset). */
    public static void clearAll() {
        for (Light l : LIGHTS) restore(l);
        LIGHTS.clear();
    }

    private static void restore(Light l) {
        if (l.cell != null && l.level.isLoaded(l.cell) && l.level.getBlockState(l.cell).is(l.block)) {
            l.level.setBlock(l.cell, l.original, Block.UPDATE_CLIENTS);
        }
        l.cell = null;
        l.original = null;
        l.shown = -1;
    }

    /** An air cell at {@code pos} or next to it, or the light's own cell while it is still there. */
    private static BlockPos usableCell(ServerLevel level, BlockPos pos, BlockPos own) {
        if (accept(level, pos, own)) return pos;
        for (Direction d : Direction.values()) {
            BlockPos n = pos.relative(d);
            if (accept(level, n, own)) return n;
        }
        return null;
    }

    private static boolean accept(ServerLevel level, BlockPos p, BlockPos own) {
        if (!level.isLoaded(p)) return false;
        return p.equals(own) || level.getBlockState(p).isAir();
    }
}
