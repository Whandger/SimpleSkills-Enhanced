package com.github.ob_yekt.simpleskills.aetherial;

import com.github.ob_yekt.simpleskills.aetherial.entity.CelestialSeraphimEntity;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Manages the 150x150 Refractor Sky Arena floated directly above the Colosseum during
 * the Celestial Seraphim boss fight so the temple below is never damaged.
 *
 * - On summon (tick 0): teleports players in the Colosseum up onto the sky arena floor (Y=250),
 *   immediately places the 150x150 Refractor floor + initial 6-block rim wall so nobody can escape,
 *   and spawns the Celestial Seraphim above the center.
 * - Rapidly builds the remaining Refractor walls upward over the next ~18 ticks (3 layers/tick)
 *   up to +60 blocks height, plus a sky Refractor ceiling cap.
 * - On victory or defeat/abandonment: tears down every arena Refractor block cleanly back to AIR
 *   and grants Slow Falling so players glide safely back to the Colosseum.
 */
public final class SeraphimArenaManager {
    private static final int HALF = AetherialWorldgen.BOSS_ARENA_HALF; // 75 -> 150x150
    private static final int WALL_HEIGHT = AetherialWorldgen.BOSS_ARENA_WALL_HEIGHT; // 60 blocks high

    private static final Map<UUID, ArenaInstance> ACTIVE = new HashMap<>();
    private static boolean registered;

    private SeraphimArenaManager() {}

    public static synchronized void register() {
        if (registered) return;
        registered = true;
        ServerTickEvents.END_LEVEL_TICK.register(SeraphimArenaManager::onWorldTick);
    }

    public static boolean isArenaActiveNear(ServerLevel level, BlockPos pos) {
        for (ArenaInstance arena : ACTIVE.values()) {
            if (arena.level == level && arena.altarPos.distSqr(pos) < 200.0D * 200.0D) {
                return true;
            }
        }
        return false;
    }

    public static boolean startEncounter(ServerLevel level, BlockPos altarPos, ServerPlayer summoner) {
        if (isArenaActiveNear(level, altarPos)) return false;

        int cx = altarPos.getX();
        int cz = altarPos.getZ();
        int floorY = Math.min(319 - WALL_HEIGHT - 2, Math.max(altarPos.getY() + 30, AetherialWorldgen.BOSS_ARENA_FLOOR_Y));

        BlockState refractor = AetherialContent.REFRACTOR_BLOCK.defaultBlockState()
                .setValue(RefractorBlock.OCCLUDE_MODE, RefractorBlock.MODE_SOLID);

        // 1. Place the 150x150 floor (at floorY - 1) immediately so players stand safely on solid sky-glass
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dx = -HALF; dx <= HALF; dx++) {
            for (int dz = -HALF; dz <= HALF; dz++) {
                cursor.set(cx + dx, floorY - 1, cz + dz);
                if (level.getBlockState(cursor).isAir()) {
                    level.setBlock(cursor, refractor, 2);
                }
            }
        }

        // 2. Immediately raise the first 6 wall layers so players cannot jump/fly out at the start
        for (int dy = 0; dy < 6; dy++) {
            placeWallRing(level, cx, floorY + dy, cz, refractor);
        }

        // 3. Teleport all alive players inside the Colosseum (plus summoner) onto the sky arena
        int tpZ = cz + 44;
        for (ServerPlayer player : level.players()) {
            if (!player.isAlive() || player.isSpectator()) continue;
            if (player == summoner || player.blockPosition().distSqr(altarPos) <= 68.0D * 68.0D) {
                player.teleportTo(level, cx + 0.5D, floorY + 0.2D, tpZ + 0.5D,
                        java.util.Set.of(), 180.0F, -12.0F, false);
                player.fallDistance = 0.0F;
                player.sendSystemMessage(Component.translatable("message.simpleskills.seraphim.summoned")
                        .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
            }
        }

        level.playSound(null, new BlockPos(cx, floorY + 6, cz), SoundEvents.BEACON_ACTIVATE,
                SoundSource.HOSTILE, 2.0F, 0.72F);
        level.playSound(null, new BlockPos(cx, floorY + 6, cz), SoundEvents.END_PORTAL_SPAWN,
                SoundSource.HOSTILE, 1.4F, 1.25F);

        // 4. Spawn the Celestial Seraphim hovering majestically over the arena center
        CelestialSeraphimEntity boss = CelestialSeraphimEntity.TYPE.create(level, EntitySpawnReason.EVENT);
        if (boss == null) {
            clearBox(level, cx, floorY, cz, 6);
            return false;
        }
        boss.setPos(cx + 0.5D, floorY + 19.0D, cz - 10.5D);
        boss.setArenaAnchor(new BlockPos(cx, floorY, cz));
        level.addFreshEntity(boss);

        ACTIVE.put(boss.getUUID(), new ArenaInstance(level, boss.getUUID(), altarPos, cx, floorY, cz, 6));
        return true;
    }

    private static void onWorldTick(ServerLevel level) {
        if (ACTIVE.isEmpty()) return;
        BlockState refractor = AetherialContent.REFRACTOR_BLOCK.defaultBlockState()
                .setValue(RefractorBlock.OCCLUDE_MODE, RefractorBlock.MODE_SOLID);

        Iterator<Map.Entry<UUID, ArenaInstance>> it = ACTIVE.entrySet().iterator();
        while (it.hasNext()) {
            ArenaInstance arena = it.next().getValue();
            if (arena.level != level) continue;

            // Progressively raise the 150x150 Refractor enclosure rapidly (3 layers/tick)
            if (arena.builtWallHeight < WALL_HEIGHT) {
                int targetH = Math.min(WALL_HEIGHT, arena.builtWallHeight + 3);
                for (int dy = arena.builtWallHeight; dy < targetH; dy++) {
                    placeWallRing(level, arena.cx, arena.floorY + dy, arena.cz, refractor);
                }
                arena.builtWallHeight = targetH;
                if (arena.builtWallHeight == WALL_HEIGHT) {
                    // Place ceiling cap so nobody flies out the top
                    placeCeiling(level, arena.cx, arena.floorY + WALL_HEIGHT, arena.cz, refractor);
                }
                if ((level.getGameTime() & 1L) == 0L) {
                    level.playSound(null, new BlockPos(arena.cx, arena.floorY + arena.builtWallHeight, arena.cz),
                            SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.AMBIENT, 1.4F,
                            0.85F + (arena.builtWallHeight / (float) WALL_HEIGHT) * 0.85F);
                }
            }

            // Check boss status & player presence
            var ent = level.getEntity(arena.bossUuid);
            boolean bossGone = !(ent instanceof CelestialSeraphimEntity boss) || boss.isRemoved();
            boolean anyPlayerInside = false;
            for (ServerPlayer player : level.players()) {
                if (!player.isAlive() || player.isSpectator()) continue;
                if (Math.abs(player.getX() - arena.cx) <= HALF + 4
                        && Math.abs(player.getZ() - arena.cz) <= HALF + 4
                        && player.getY() >= arena.floorY - 4
                        && player.getY() <= arena.floorY + WALL_HEIGHT + 6) {
                    anyPlayerInside = true;
                    break;
                }
            }

            if (anyPlayerInside) {
                arena.emptyTicks = 0;
            } else {
                arena.emptyTicks++;
            }

            if (bossGone || arena.emptyTicks > 160) {
                if (!bossGone && ent instanceof CelestialSeraphimEntity boss) {
                    boss.discard();
                }
                teardownArena(arena);
                it.remove();
            }
        }
    }

    private static void teardownArena(ArenaInstance arena) {
        // Grant Slow Falling to players still on the sky arena before removing the Refractor floor
        for (ServerPlayer player : arena.level.players()) {
            if (!player.isAlive() || player.isSpectator()) continue;
            if (Math.abs(player.getX() - arena.cx) <= HALF + 6
                    && Math.abs(player.getZ() - arena.cz) <= HALF + 6
                    && player.getY() >= arena.floorY - 4) {
                player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 160, 0, false, true));
                arena.level.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY(), player.getZ(),
                        12, 0.6, 0.4, 0.6, 0.04);
            }
        }
        clearBox(arena.level, arena.cx, arena.floorY, arena.cz, arena.builtWallHeight);
    }

    public static void clearAll() {
        for (ArenaInstance arena : ACTIVE.values()) {
            clearBox(arena.level, arena.cx, arena.floorY, arena.cz, arena.builtWallHeight);
        }
        ACTIVE.clear();
    }

    private static void placeWallRing(ServerLevel level, int cx, int y, int cz, BlockState state) {
        if (y < level.getMinY() || y >= level.getMaxY()) return;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dx = -HALF; dx <= HALF; dx++) {
            p.set(cx + dx, y, cz - HALF);
            if (level.getBlockState(p).isAir()) level.setBlock(p, state, 2);
            p.set(cx + dx, y, cz + HALF);
            if (level.getBlockState(p).isAir()) level.setBlock(p, state, 2);
        }
        for (int dz = -HALF + 1; dz <= HALF - 1; dz++) {
            p.set(cx - HALF, y, cz + dz);
            if (level.getBlockState(p).isAir()) level.setBlock(p, state, 2);
            p.set(cx + HALF, y, cz + dz);
            if (level.getBlockState(p).isAir()) level.setBlock(p, state, 2);
        }
    }

    private static void placeCeiling(ServerLevel level, int cx, int y, int cz, BlockState state) {
        if (y < level.getMinY() || y >= level.getMaxY()) return;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dx = -HALF; dx <= HALF; dx++) {
            for (int dz = -HALF; dz <= HALF; dz++) {
                p.set(cx + dx, y, cz + dz);
                if (level.getBlockState(p).isAir()) level.setBlock(p, state, 2);
            }
        }
    }

    private static void clearBox(ServerLevel level, int cx, int floorY, int cz, int wallHeight) {
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        // Remove floor & ceiling
        for (int dx = -HALF; dx <= HALF; dx++) {
            for (int dz = -HALF; dz <= HALF; dz++) {
                p.set(cx + dx, floorY - 1, cz + dz);
                if (level.getBlockState(p).is(AetherialContent.REFRACTOR_BLOCK)) level.setBlock(p, air, 2);
                int ceilY = floorY + WALL_HEIGHT;
                if (ceilY < level.getMaxY()) {
                    p.set(cx + dx, ceilY, cz + dz);
                    if (level.getBlockState(p).is(AetherialContent.REFRACTOR_BLOCK)) level.setBlock(p, air, 2);
                }
            }
        }
        // Remove walls
        for (int dy = 0; dy < wallHeight; dy++) {
            int y = floorY + dy;
            if (y < level.getMinY() || y >= level.getMaxY()) continue;
            for (int dx = -HALF; dx <= HALF; dx++) {
                p.set(cx + dx, y, cz - HALF);
                if (level.getBlockState(p).is(AetherialContent.REFRACTOR_BLOCK)) level.setBlock(p, air, 2);
                p.set(cx + dx, y, cz + HALF);
                if (level.getBlockState(p).is(AetherialContent.REFRACTOR_BLOCK)) level.setBlock(p, air, 2);
            }
            for (int dz = -HALF + 1; dz <= HALF - 1; dz++) {
                p.set(cx - HALF, y, cz + dz);
                if (level.getBlockState(p).is(AetherialContent.REFRACTOR_BLOCK)) level.setBlock(p, air, 2);
                p.set(cx + HALF, y, cz + dz);
                if (level.getBlockState(p).is(AetherialContent.REFRACTOR_BLOCK)) level.setBlock(p, air, 2);
            }
        }
    }

    private static final class ArenaInstance {
        final ServerLevel level;
        final UUID bossUuid;
        final BlockPos altarPos;
        final int cx, floorY, cz;
        int builtWallHeight;
        int emptyTicks;

        ArenaInstance(ServerLevel level, UUID bossUuid, BlockPos altarPos, int cx, int floorY, int cz, int built) {
            this.level = level;
            this.bossUuid = bossUuid;
            this.altarPos = altarPos;
            this.cx = cx;
            this.floorY = floorY;
            this.cz = cz;
            this.builtWallHeight = built;
        }
    }
}
