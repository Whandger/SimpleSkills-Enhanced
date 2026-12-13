package com.github.ob_yekt.simpleskills.aetherial;

import com.github.ob_yekt.simpleskills.aetherial.entity.AetherialHarpyEntity;
import com.github.ob_yekt.simpleskills.aetherial.entity.AetherialWispEntity;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/**
 * Deterministic sky-island spawner for the Aetherial Sanctuary:
 * - Aetherial Harpies spawn soaring in open air around the sky archipelago (Y 264..298).
 * - Elemental Wisps spawn hovering near the Prismatic Lake and spring waters.
 */
public final class AetherialMobSpawner {
    private static final int TICK_INTERVAL = 80; // Check every 4 seconds
    private static final int MAX_HARPIES = 3;
    private static final int MAX_WISPS = 3;

    private static boolean registered;

    private AetherialMobSpawner() {}

    public static synchronized void register() {
        if (registered) return;
        registered = true;
        ServerTickEvents.END_LEVEL_TICK.register(AetherialMobSpawner::onWorldTick);
    }

    private static void onWorldTick(ServerLevel level) {
        if (!Level.OVERWORLD.equals(level.dimension())) return;
        if (level.getDifficulty() == Difficulty.PEACEFUL) return;
        if (level.getGameTime() % TICK_INTERVAL != 0L) return;

        AetherialWorldgen.SanctuaryLayout layout = AetherialWorldgen.layout(level.getSeed());
        double cx = layout.centerX();
        double cz = layout.centerZ();

        ServerPlayer nearPlayer = null;
        for (ServerPlayer player : level.players()) {
            if (!player.isAlive() || player.isSpectator()) continue;
            if (player.getY() < AetherialWorldgen.MIN_Y - 12.0D) continue;
            if (SeraphimArenaManager.isInsideAnyArena(level, player.getX(), player.getY(), player.getZ())) continue;
            double dx = player.getX() - cx;
            double dz = player.getZ() - cz;
            if (dx * dx + dz * dz <= 320.0D * 320.0D) {
                nearPlayer = player;
                break;
            }
        }
        if (nearPlayer == null) return;

        RandomSource random = level.getRandom();
        AABB harpyBox = nearPlayer.getBoundingBox().inflate(95.0D, 50.0D, 95.0D);
        AABB wispBox = new AABB(cx - 300.0D, AetherialWorldgen.MIN_Y, cz - 300.0D,
                cx + 300.0D, AetherialWorldgen.BOSS_ARENA_FLOOR_Y - 2, cz + 300.0D);

        int harpies = level.getEntitiesOfClass(AetherialHarpyEntity.class, harpyBox).size();
        if (harpies < MAX_HARPIES && random.nextFloat() < 0.72F) {
            trySpawnHarpy(level, layout, nearPlayer, random);
        }

        int wisps = level.getEntitiesOfClass(AetherialWispEntity.class, wispBox).size();
        if (wisps < MAX_WISPS && random.nextFloat() < 0.50F) {
            trySpawnWispNearPrismaticLake(level, layout, nearPlayer, random, wisps);
        }
    }

    private static void trySpawnHarpy(ServerLevel level, AetherialWorldgen.SanctuaryLayout layout,
                                      ServerPlayer player, RandomSource random) {
        for (int attempt = 0; attempt < 24; attempt++) {
            double ang = random.nextDouble() * Math.PI * 2.0D;
            double rad = 26.0D + random.nextDouble() * 44.0D;
            int sx = (int) Math.round(player.getX() + Math.cos(ang) * rad);
            int sz = (int) Math.round(player.getZ() + Math.sin(ang) * rad);
            int sy = AetherialWorldgen.MAIN_BASE_Y + 8 + random.nextInt(20);
            BlockPos pos = new BlockPos(sx, sy, sz);

            if (!level.isLoaded(pos)) continue;
            if (!AetherialWorldgen.isIslandClusterXZ(sx, sz, level.getSeed())) continue;
            if (AetherialWorldgen.isInsideColosseum(level.getSeed(), sx, sy, sz)) continue;
            if (SeraphimArenaManager.isInsideAnyArena(level, sx, sy, sz)) continue;
            if (!level.getBlockState(pos).isAir() || !level.getBlockState(pos.above()).isAir()
                    || !level.getBlockState(pos.above(2)).isAir()) continue;
            if (!level.getEntitiesOfClass(AetherialHarpyEntity.class, new AABB(pos).inflate(26.0D)).isEmpty()) {
                continue;
            }

            AetherialHarpyEntity harpy = AetherialHarpyEntity.TYPE.create(level, EntitySpawnReason.NATURAL);
            if (harpy == null) return;
            harpy.setPos(sx + 0.5D, sy + 0.5D, sz + 0.5D);
            harpy.setYRot(random.nextFloat() * 360.0F);
            level.addFreshEntity(harpy);
            return;
        }
    }

    private static void trySpawnWispNearPrismaticLake(ServerLevel level, AetherialWorldgen.SanctuaryLayout layout,
                                                     ServerPlayer player, RandomSource random, int existingCount) {
        int lakeX = layout.centerX();
        int lakeZ = layout.centerZ() + AetherialWorldgen.LAGOON_CENTER_DZ;
        int lakeY = AetherialWorldgen.LAGOON_WATER_Y;

        for (int attempt = 0; attempt < 24; attempt++) {
            int ox = random.nextInt(85) - 42;
            int oz = random.nextInt(61) - 30;
            BlockPos waterPos = new BlockPos(lakeX + ox, lakeY, lakeZ + oz);
            if (!level.isLoaded(waterPos)) continue;
            if (!level.getBlockState(waterPos).is(AetherialContent.PRISMATIC_WATER_BLOCK)) continue;

            int sy = lakeY + 2 + random.nextInt(4);
            BlockPos airPos = new BlockPos(waterPos.getX(), sy, waterPos.getZ());
            if (SeraphimArenaManager.isInsideAnyArena(level, airPos.getX(), sy, airPos.getZ())) continue;
            if (!level.getBlockState(airPos).isAir() || !level.getBlockState(airPos.above()).isAir()) continue;
            if (player.distanceToSqr(airPos.getX() + 0.5, sy + 0.5, airPos.getZ() + 0.5) < 12.0D * 12.0D) continue;
            if (!level.getEntitiesOfClass(AetherialWispEntity.class, new AABB(airPos).inflate(14.0D)).isEmpty()) {
                continue;
            }

            AetherialWispEntity wisp = AetherialWispEntity.TYPE.create(level, EntitySpawnReason.NATURAL);
            if (wisp == null) return;
            // Spread variants evenly across all 4 elemental colors around the lake
            wisp.setVariant((existingCount + random.nextInt(AetherialWispEntity.VARIANT_COUNT))
                    % AetherialWispEntity.VARIANT_COUNT);
            wisp.setPos(airPos.getX() + 0.5D, sy + 0.2D, airPos.getZ() + 0.5D);
            wisp.setYRot(random.nextFloat() * 360.0F);
            level.addFreshEntity(wisp);
            return;
        }
    }
}
