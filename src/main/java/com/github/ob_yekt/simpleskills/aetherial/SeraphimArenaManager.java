package com.github.ob_yekt.simpleskills.aetherial;

import com.github.ob_yekt.simpleskills.aetherial.entity.CelestialSeraphimEntity;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.FireChargeItem;
import net.minecraft.world.item.FlintAndSteelItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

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

    public static final int INACTIVITY_TIMEOUT_TICKS = 400; // 20 seconds without attacking/engaging a player

    private static final Map<UUID, ArenaInstance> ACTIVE = new HashMap<>();
    private static boolean registered;

    private SeraphimArenaManager() {}

    public static synchronized void register() {
        if (registered) return;
        registered = true;
        ServerTickEvents.END_LEVEL_TICK.register(SeraphimArenaManager::onWorldTick);
        registerBuildGuards();
    }

    /**
     * No breaking or placing blocks inside the sky arena while the fight is on: no pillars,
     * walls or holes in the floor. Creative and spectator players are exempt.
     */
    private static void registerBuildGuards() {
        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, blockEntity) -> {
            if (isExempt(player) || !isProtectedBlock(world, pos)) return true;
            warnBuild(player);
            return false;
        });
        // Stops the mining animation too (both sides), not only the final break.
        AttackBlockCallback.EVENT.register((player, world, hand, pos, direction) ->
                !isExempt(player) && isProtectedBlock(world, pos) ? InteractionResult.FAIL : InteractionResult.PASS);
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (isExempt(player) || !isPlacingItem(player.getItemInHand(hand).getItem())) return InteractionResult.PASS;
            BlockPos placeAt = hit.getBlockPos().relative(hit.getDirection());
            if (isProtectedBlock(world, placeAt) || isProtectedBlock(world, hit.getBlockPos())) {
                warnBuild(player);
                return InteractionResult.FAIL;
            }
            return InteractionResult.PASS;
        });
        // Buckets can also empty from a plain right-click.
        UseItemCallback.EVENT.register((player, world, hand) -> {
            if (isExempt(player) || !(player.getItemInHand(hand).getItem() instanceof BucketItem)) {
                return InteractionResult.PASS;
            }
            if (isProtectedBlock(world, player.blockPosition())) {
                warnBuild(player);
                return InteractionResult.FAIL;
            }
            return InteractionResult.PASS;
        });
    }

    private static boolean isExempt(Player player) {
        return player.isCreative() || player.isSpectator();
    }

    private static boolean isPlacingItem(Item item) {
        return item instanceof BlockItem || item instanceof BucketItem
                || item instanceof FlintAndSteelItem || item instanceof FireChargeItem;
    }

    private static void warnBuild(Player player) {
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.sendOverlayMessage(Component.translatable("message.simpleskills.seraphim.no_building")
                    .withStyle(ChatFormatting.GOLD));
        }
    }

    /**
     * True if the block is inside a sky arena whose fight is on. The server checks its live arenas;
     * the client checks Seraphim nearby that own a sky arena (their center and floor are synced).
     */
    public static boolean isProtectedBlock(Level world, BlockPos pos) {
        if (world instanceof ServerLevel server) {
            for (ArenaInstance arena : ACTIVE.values()) {
                if (arena.level == server && inArenaBox(pos, arena.cx, arena.floorY, arena.cz)) return true;
            }
            return false;
        }
        double reach = HALF * 2.0D + 8.0D;
        AABB around = new AABB(pos).inflate(reach, WALL_HEIGHT + 16.0D, reach);
        for (CelestialSeraphimEntity boss : world.getEntitiesOfClass(CelestialSeraphimEntity.class, around,
                e -> !e.isRemoved() && e.hasSkyArena())) {
            Vec3 c = boss.arenaCenter();
            if (inArenaBox(pos, (int) Math.floor(c.x), (int) boss.arenaFloorY(), (int) Math.floor(c.z))) return true;
        }
        return false;
    }

    /** The floor (floorY - 1), the walls, the ceiling and everything between them. */
    private static boolean inArenaBox(BlockPos pos, int cx, int floorY, int cz) {
        return Math.abs(pos.getX() - cx) <= HALF
                && Math.abs(pos.getZ() - cz) <= HALF
                && pos.getY() >= floorY - 1
                && pos.getY() <= floorY + WALL_HEIGHT;
    }

    public static boolean isArenaActiveNear(ServerLevel level, BlockPos pos) {
        for (ArenaInstance arena : ACTIVE.values()) {
            if (arena.level == level && arena.altarPos.distSqr(pos) < 200.0D * 200.0D) {
                return true;
            }
        }
        return false;
    }

    /** True if the world coordinate is inside any active 150x150 Seraphim sky arena. */
    public static boolean isInsideAnyArena(ServerLevel level, double x, double y, double z) {
        for (ArenaInstance arena : ACTIVE.values()) {
            if (arena.level == level
                    && Math.abs(x - arena.cx) <= HALF + 4
                    && Math.abs(z - arena.cz) <= HALF + 4
                    && y >= arena.floorY - 4
                    && y <= arena.floorY + WALL_HEIGHT + 4) {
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

        // 3. Teleport every player inside the Colosseum (plus the summoner) onto the sky arena
        int index = 0;
        for (ServerPlayer player : level.players()) {
            if (!player.isAlive() || player.isSpectator()) continue;
            if (player == summoner || isInsideColosseum(player, altarPos)) {
                pullToSkyArena(level, player, cx, floorY, cz, index++, "message.simpleskills.seraphim.summoned");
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
        boss.setPos(cx + 0.5D, floorY + 34.0D, cz - 6.5D); // Intro: descends from the sky
        boss.setSkyArena(new BlockPos(cx, floorY, cz));
        level.addFreshEntity(boss);

        ACTIVE.put(boss.getUUID(), new ArenaInstance(level, boss.getUUID(), altarPos, cx, floorY, cz, 6));
        return true;
    }

    /** The Colosseum around the altar: its full footprint plus the stands, from the lower plaza up to the rim. */
    private static boolean isInsideColosseum(ServerPlayer player, BlockPos altarPos) {
        double dx = player.getX() - (altarPos.getX() + 0.5D);
        double dz = player.getZ() - (altarPos.getZ() + 0.5D);
        double dy = player.getY() - altarPos.getY();
        double r = AetherialWorldgen.COLOSSEUM_OUTER_RADIUS + 16.0D;
        return dx * dx + dz * dz <= r * r && dy >= -24.0D && dy <= 48.0D;
    }

    /** Lifts a player onto the sky arena floor, spread along an arc facing the boss so nobody stacks up. */
    private static void pullToSkyArena(ServerLevel level, ServerPlayer player, int cx, int floorY, int cz,
                                       int index, String messageKey) {
        double ang = Math.PI * 0.5D + ((index % 9) - 4) * 0.16D; // arc on the south side (+Z)
        double r = 44.0D + (index / 9) * 3.0D;
        double x = cx + 0.5D + Math.cos(ang) * r;
        double z = cz + 0.5D + Math.sin(ang) * r;
        player.teleportTo(level, x, floorY + 0.2D, z, java.util.Set.of(), 180.0F, -12.0F, false);
        player.fallDistance = 0.0F;
        player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 40, 0, false, false));
        level.sendParticles(ParticleTypes.END_ROD, x, floorY + 1.0D, z, 30, 0.5, 1.2, 0.5, 0.08);
        level.playSound(null, BlockPos.containing(x, floorY + 1, z), SoundEvents.PLAYER_TELEPORT,
                SoundSource.PLAYERS, 1.0F, 1.4F);
        player.sendSystemMessage(Component.translatable(messageKey).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
    }

    /** Re-attaches a reloaded Celestial Seraphim to the arena manager so its Refractor box can never be orphaned. */
    public static void ensureTracked(ServerLevel level, CelestialSeraphimEntity boss, BlockPos anchor) {
        if (ACTIVE.containsKey(boss.getUUID())) return;
        ACTIVE.put(boss.getUUID(), new ArenaInstance(
                level, boss.getUUID(), anchor, anchor.getX(), anchor.getY(), anchor.getZ(), WALL_HEIGHT));
    }

    /** Immediately despawns the boss and tears down its entire 150x150 Refractor sky arena. */
    public static void despawnAndClear(ServerLevel level, CelestialSeraphimEntity boss) {
        ArenaInstance arena = ACTIVE.remove(boss.getUUID());
        if (!boss.isRemoved()) {
            boss.discard();
        }
        if (arena != null) {
            teardownArena(arena);
        } else {
            BlockPos anchor = boss.getArenaAnchor();
            if (anchor != null) {
                clearBox(level, anchor.getX(), anchor.getY(), anchor.getZ(), WALL_HEIGHT);
            }
        }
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

            // Kill/remove ANY non-player mob inside the 150x150 sky arena (except the Celestial Seraphim & its parts!)
            if ((level.getGameTime() % 5L) == 0L) {
                AABB arenaBox = new AABB(
                        arena.cx - HALF - 1, arena.floorY - 2, arena.cz - HALF - 1,
                        arena.cx + HALF + 1, arena.floorY + WALL_HEIGHT + 2, arena.cz + HALF + 1);
                for (LivingEntity mob : level.getEntitiesOfClass(
                        LivingEntity.class, arenaBox,
                        e -> !(e instanceof Player) && !(e instanceof CelestialSeraphimEntity))) {
                    mob.discard();
                }
            }

            // Check boss status & valid combat player presence
            Entity ent = level.getEntity(arena.bossUuid);
            boolean centerLoaded = level.isLoaded(new BlockPos(arena.cx, arena.floorY, arena.cz));
            CelestialSeraphimEntity boss = (ent instanceof CelestialSeraphimEntity s && !s.isRemoved()) ? s : null;

            // Late arrivals: anyone who walks into the Colosseum while the trial is on is called up to it
            if (boss != null && !boss.isDyingCinematic() && (level.getGameTime() % 10L) == 0L) {
                int index = 0;
                for (ServerPlayer player : level.players()) {
                    if (!player.isAlive() || player.isSpectator() || player.isCreative()) continue;
                    if (player.getY() < arena.floorY - 12 && isInsideColosseum(player, arena.altarPos)) {
                        pullToSkyArena(level, player, arena.cx, arena.floorY, arena.cz, index++,
                                "message.simpleskills.seraphim.called_up");
                    }
                }
            }
            boolean bossDefeatedOrGone = centerLoaded && boss == null;

            boolean anyValidCombatPlayer = false;
            for (ServerPlayer player : level.players()) {
                if (!player.isAlive() || player.isSpectator() || player.isCreative()) continue;
                if (Math.abs(player.getX() - arena.cx) <= HALF + 6
                        && Math.abs(player.getZ() - arena.cz) <= HALF + 6
                        && player.getY() >= arena.floorY - 8
                        && player.getY() <= arena.floorY + WALL_HEIGHT + 8) {
                    anyValidCombatPlayer = true;
                    break;
                }
            }

            if (anyValidCombatPlayer) {
                arena.emptyTicks = 0;
            } else {
                arena.emptyTicks++;
            }

            // Timeout triggers if:
            // 1. Boss is dead/removed while arena chunk is loaded, OR
            // 2. Boss went 20 full seconds (400 ticks) without attacking a player (while not in death cinematic), OR
            // 3. No valid targetable player is inside the arena for 20 full seconds (even if chunks unloaded!)
            boolean bossIdleTimeout = boss != null
                    && !boss.isDyingCinematic()
                    && boss.getTicksSinceLastAttack() >= INACTIVITY_TIMEOUT_TICKS;
            boolean arenaEmptyTimeout = arena.emptyTicks >= INACTIVITY_TIMEOUT_TICKS;

            if (bossDefeatedOrGone || bossIdleTimeout || arenaEmptyTimeout) {
                if (boss != null && !boss.isRemoved()) {
                    boss.discard();
                }
                // Also discard any Seraphim lingering in the arena box (e.g. if chunks just reloaded on timeout)
                if (arenaEmptyTimeout || bossIdleTimeout) {
                    AABB arenaBox = new AABB(
                            arena.cx - HALF - 4, arena.floorY - 8, arena.cz - HALF - 4,
                            arena.cx + HALF + 4, arena.floorY + WALL_HEIGHT + 8, arena.cz + HALF + 4);
                    for (CelestialSeraphimEntity leftover : level.getEntitiesOfClass(CelestialSeraphimEntity.class, arenaBox)) {
                        leftover.discard();
                    }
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
