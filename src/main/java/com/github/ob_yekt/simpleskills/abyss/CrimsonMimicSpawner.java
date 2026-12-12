package com.github.ob_yekt.simpleskills.abyss;

import com.github.ob_yekt.simpleskills.abyss.entity.CrimsonMimicEntity;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/**
 * Dedicated lightweight spawner that places Crimson Mimics EXCLUSIVELY on bare, exposed faces
 * (no pre-existing crystal bud/cluster) of plain RED_CRYSTAL_BLOCK formations in The Abyss —
 * never on Budding Red Crystal Blocks and never on ordinary stone floors.
 */
public final class CrimsonMimicSpawner {
    private static final int TICK_INTERVAL = 30; // Check every 1.5 seconds
    private static final int SAMPLES_PER_CHECK = 420; // Fast mutable lookups (< 0.05ms) to reliably hit crystal spires
    private static final int MAX_PER_PLAYER_AREA = 4;
    private static final double MIN_MIMIC_SPACING = 18.0D;

    // Prioritize visible top and lateral crystal faces before undersides
    private static final Direction[] PREFERRED_FACES = {
            Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST, Direction.DOWN
    };

    private static boolean registered;

    private CrimsonMimicSpawner() {}

    public static synchronized void register() {
        if (registered) return;
        registered = true;
        ServerTickEvents.END_LEVEL_TICK.register(CrimsonMimicSpawner::onWorldTick);
    }

    private static void onWorldTick(ServerLevel level) {
        if (!Level.OVERWORLD.equals(level.dimension())) return;
        if (level.getDifficulty() == Difficulty.PEACEFUL) return;
        if (level.getGameTime() % TICK_INTERVAL != 0L) return;

        RandomSource random = level.getRandom();
        for (ServerPlayer player : level.players()) {
            if (!player.isAlive() || player.isSpectator()) continue;
            if (!AbyssWorldgen.isAbyssY(player.getBlockY())) continue;

            int nearbyCount = level.getEntitiesOfClass(
                    CrimsonMimicEntity.class, player.getBoundingBox().inflate(52.0D)).size();
            if (nearbyCount >= MAX_PER_PLAYER_AREA) continue;

            trySpawnOnRedCrystal(level, player, random);
        }
    }

    private static void trySpawnOnRedCrystal(ServerLevel level, ServerPlayer player, RandomSource random) {
        BlockPos origin = player.blockPosition();
        BlockPos.MutableBlockPos crystalPos = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos airPos = new BlockPos.MutableBlockPos();

        for (int attempt = 0; attempt < SAMPLES_PER_CHECK; attempt++) {
            int dx = random.nextInt(73) - 36;
            int dz = random.nextInt(73) - 36;
            int dy = random.nextInt(33) - 16;
            int distSq = dx * dx + dy * dy + dz * dz;
            if (distSq < 11 * 11 || distSq > 42 * 42) continue;

            int cx = origin.getX() + dx;
            int cy = origin.getY() + dy;
            int cz = origin.getZ() + dz;
            if (!AbyssWorldgen.isAbyssY(cy)) continue;

            crystalPos.set(cx, cy, cz);
            if (!level.isLoaded(crystalPos)) continue;

            // STRICT: ONLY plain RED_CRYSTAL_BLOCK (NEVER Budding Red Crystal Block, NEVER stone!)
            if (!level.getBlockState(crystalPos).is(AbyssContent.RED_CRYSTAL_BLOCK)) continue;

            int startIdx = random.nextInt(PREFERRED_FACES.length);
            for (int i = 0; i < PREFERRED_FACES.length; i++) {
                Direction face = PREFERRED_FACES[(startIdx + i) % PREFERRED_FACES.length];
                airPos.setWithOffset(crystalPos, face);

                // Must be completely empty air (no crystal bud/cluster already formed on this face!)
                if (!level.getBlockState(airPos).isAir()) continue;
                if (face == Direction.UP && !level.getBlockState(airPos.above()).isAir()) continue;

                // Enforce healthy spacing between Mimics
                if (!level.getEntitiesOfClass(CrimsonMimicEntity.class,
                        new AABB(airPos).inflate(MIN_MIMIC_SPACING)).isEmpty()) {
                    continue;
                }

                CrimsonMimicEntity mimic = CrimsonMimicEntity.TYPE.create(level, EntitySpawnReason.NATURAL);
                if (mimic == null) return;
                mimic.attachToCrystalFace(airPos.immutable(), face);
                mimic.setYRot(random.nextFloat() * 360.0F);
                level.addFreshEntity(mimic);
                return;
            }
        }
    }
}
