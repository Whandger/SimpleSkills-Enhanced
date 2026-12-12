package com.github.ob_yekt.simpleskills.aetherial;

import com.github.ob_yekt.simpleskills.Simpleskills;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.storage.loot.LootTable;

/**
 * Giant Celestial Colosseum Temple — monumental circular 3-tier marble-and-gold amphitheater
 * crowning the 3x Aetherial Sanctuary main island, with:
 * - Solid terrain-adapted marble podium & sunlit 67-block-diameter circular mosaic arena
 * - Central stepped Summoning Dais holding the Seraphim Altar (triggers sky arena boss fight)
 * - 3-tier outer colonnaded arcades, recessed amphitheater seating, 4 grand cardinal archways
 * - Monumental South Grand Staircase descending toward the giant Prismatic Lagoon plaza
 * - Safe sanctuary zone (Harpies & Wisps do not attack players inside the Colosseum)
 */
public final class AetherialTemplePiece extends StructurePiece {
    public static final int HALF_X = AetherialWorldgen.TEMPLE_HALF_X;
    public static final int MIN_Z = AetherialWorldgen.TEMPLE_MIN_DZ;
    public static final int MAX_Z = AetherialWorldgen.TEMPLE_MAX_DZ;
    public static final int BELOW_DEPTH = 14;
    public static final int MAX_HEIGHT = 34;

    private static final int OUTER_R = AetherialWorldgen.COLOSSEUM_OUTER_RADIUS; // 48
    private static final int ARENA_R = AetherialWorldgen.COLOSSEUM_ARENA_RADIUS; // 33

    private static final ResourceKey<LootTable> LOOT_TEMPLE = ResourceKey.create(
            Registries.LOOT_TABLE, Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "chests/aetherial_temple"));

    public static final StructurePieceType TYPE = (context, tag) -> new AetherialTemplePiece(tag);

    private final BlockPos center;
    private final long seed;

    public AetherialTemplePiece(BlockPos center, long seed) {
        super(TYPE, 0, createBoundingBox(center));
        this.center = center;
        this.seed = seed;
    }

    public AetherialTemplePiece(CompoundTag tag) {
        this(
                new BlockPos(tag.getIntOr("cx", 0), tag.getIntOr("cy", AetherialWorldgen.TEMPLE_BASE_Y), tag.getIntOr("cz", 0)),
                tag.getLongOr("seed", 0L)
        );
    }

    private static BoundingBox createBoundingBox(BlockPos c) {
        return new BoundingBox(
                c.getX() - HALF_X, Math.max(AetherialWorldgen.MIN_Y, c.getY() - BELOW_DEPTH), c.getZ() + MIN_Z,
                c.getX() + HALF_X, Math.min(319, c.getY() + MAX_HEIGHT), c.getZ() + MAX_Z
        );
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putInt("cx", center.getX());
        tag.putInt("cy", center.getY());
        tag.putInt("cz", center.getZ());
        tag.putLong("seed", seed);
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator,
                            RandomSource random, BoundingBox box, ChunkPos chunkPos, BlockPos pivot) {
        AetherialWorldgen.Island mainIsland = AetherialWorldgen.mainIsland(this.seed);

        buildColosseumBaseAndTiers(level, box, mainIsland);
        buildSouthGrandStaircase(level, box, mainIsland);
        buildCentralSeraphimDais(level, box);
        placeColosseumChests(level, box);
    }

    private void buildColosseumBaseAndTiers(WorldGenLevel level, BoundingBox box, AetherialWorldgen.Island mainIsland) {
        BlockState marble = AetherialContent.CELESTIAL_MARBLE.defaultBlockState();
        BlockState bricks = AetherialContent.CELESTIAL_MARBLE_BRICKS.defaultBlockState();
        BlockState quartz = AetherialContent.CELESTIAL_QUARTZ_BLOCK.defaultBlockState();
        BlockState pillar = AetherialContent.CELESTIAL_QUARTZ_PILLAR.defaultBlockState()
                .setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y);
        BlockState gilded = AetherialContent.GILDED_CELESTIAL_BRICKS.defaultBlockState();
        BlockState chiseled = AetherialContent.CHISELED_CELESTIAL_GOLD.defaultBlockState();
        BlockState lantern = AetherialContent.AETHERIAL_LANTERN.defaultBlockState();
        BlockState goldBlock = Blocks.GOLD_BLOCK.defaultBlockState();
        BlockState marbleSlab = AetherialContent.CELESTIAL_MARBLE_SLAB.defaultBlockState()
                .setValue(SlabBlock.TYPE, SlabType.BOTTOM);
        BlockState air = Blocks.AIR.defaultBlockState();

        int minDx = Math.max(-OUTER_R - 2, box.minX() - center.getX());
        int maxDx = Math.min(OUTER_R + 2, box.maxX() - center.getX());
        int minDz = Math.max(-OUTER_R - 2, box.minZ() - center.getZ());
        int maxDz = Math.min(OUTER_R + 2, box.maxZ() - center.getZ());

        for (int dx = minDx; dx <= maxDx; dx++) {
            for (int dz = minDz; dz <= maxDz; dz++) {
                double r = Math.hypot(dx, dz);
                if (r > OUTER_R + 1.5D) continue;

                int wx = center.getX() + dx;
                int wz = center.getZ() + dz;
                int terrainY = AetherialWorldgen.surfaceY(mainIsland, wx, wz);
                int floorDy = 2;
                int foundationBottom = Math.min(-3, terrainY - center.getY() - 4);

                // Solid marble foundation descending cleanly into the island relief
                for (int dy = foundationBottom; dy < floorDy; dy++) {
                    BlockState fill = (r >= OUTER_R - 1.5D && dy == floorDy - 1) ? gilded : bricks;
                    put(level, box, dx, dy, dz, fill);
                }

                // Clear open sky headroom above Colosseum floor
                for (int dy = floorDy + 1; dy <= 28; dy++) {
                    put(level, box, dx, dy, dz, air);
                }

                // Grand Sunburst Mosaic Arena Floor (r <= ARENA_R)
                double angle = Math.atan2(dz, dx);
                int raySector = (int) Math.floor(((angle + Math.PI) / (Math.PI * 2.0D)) * 24.0D);
                boolean inCardinalArch = (Math.abs(dx) <= 5 || Math.abs(dz) <= 5);

                if (r <= ARENA_R) {
                    BlockState floor;
                    if (Math.abs(r - 12.0D) < 0.85D || Math.abs(r - 24.0D) < 0.85D || Math.abs(r - ARENA_R) < 1.1D) {
                        floor = gilded;
                    } else if (Math.abs(dx) <= 2 || Math.abs(dz) <= 2) {
                        floor = (Math.abs(dx) == 2 || Math.abs(dz) == 2) ? gilded : quartz;
                    } else if ((raySector & 1) == 0 && r > 12.0D && r < 24.0D) {
                        floor = quartz;
                    } else if (((dx + dz) & 1) == 0) {
                        floor = marble;
                    } else {
                        floor = quartz;
                    }
                    // Recessed glowing floor lanterns along the sunburst rings
                    if (Math.abs(r - 18.0D) < 0.7D && (Math.abs(dx) == 18 || Math.abs(dz) == 18
                            || (Math.abs(Math.abs(dx) - 13) <= 1 && Math.abs(Math.abs(dz) - 13) <= 1))) {
                        floor = lantern;
                    }
                    put(level, box, dx, floorDy, dz, floor);
                    continue;
                }

                // Floor under seating & outer galleries
                put(level, box, dx, floorDy, dz, ((dx + dz) & 1) == 0 ? bricks : marble);

                // 4 Cardinal Grand Entrance Gateways (open corridors straight into the arena!)
                if (inCardinalArch) {
                    int archDist = Math.min(Math.abs(dx), Math.abs(dz));
                    if (r >= OUTER_R - 4.0D && r <= OUTER_R + 0.5D) {
                        // Tall vaulted triumphal arch frame (open height dy=3..12)
                        if (archDist == 5) {
                            for (int dy = floorDy + 1; dy <= 16; dy++) {
                                put(level, box, dx, dy, dz, dy % 4 == 0 ? gilded : pillar);
                            }
                            put(level, box, dx, 17, dz, chiseled);
                            put(level, box, dx, 18, dz, lantern);
                        } else {
                            // Arch lintel & crowning pediment beam overhead
                            int archClearance = 13 - (archDist * archDist) / 5;
                            for (int dy = archClearance; dy <= 16; dy++) {
                                put(level, box, dx, dy, dz, dy == 16 ? gilded : quartz);
                            }
                        }
                    }
                    continue;
                }

                // Tiered Amphitheater Seating Steps (ARENA_R < r < OUTER_R - 5)
                if (r > ARENA_R && r < OUTER_R - 5.0D) {
                    int stepIndex = (int) Math.floor((r - ARENA_R) * 0.72D);
                    int seatTop = floorDy + 1 + stepIndex;
                    for (int dy = floorDy + 1; dy < seatTop; dy++) {
                        put(level, box, dx, dy, dz, bricks);
                    }
                    put(level, box, dx, seatTop, dz, (stepIndex % 3 == 0) ? gilded : marble);
                    if (stepIndex % 2 == 1) {
                        put(level, box, dx, seatTop + 1, dz, marbleSlab);
                    }
                    continue;
                }

                // Monumental 3-Tier Colosseum Outer Arcade Wall (OUTER_R - 5 <= r <= OUTER_R + 0.6)
                double arcadePhase = ((angle + Math.PI) / (Math.PI * 2.0D)) * 32.0D;
                double frac = arcadePhase - Math.floor(arcadePhase);
                boolean isPilaster = frac < 0.24D || frac > 0.76D;
                boolean isOuterSkin = r >= OUTER_R - 1.5D;
                boolean isInnerWall = r <= OUTER_R - 3.6D;

                // Tier 1 (dy 3..10), Tier 2 (dy 11..18), Tier 3 (dy 19..24)
                for (int dy = floorDy + 1; dy <= 24; dy++) {
                    boolean cornice = (dy == 10 || dy == 18 || dy == 24);
                    boolean windowBand = (dy >= 4 && dy <= 8) || (dy >= 12 && dy <= 16) || (dy >= 20 && dy <= 22);

                    if (cornice) {
                        BlockState cState = (dy == 24) ? gilded : (isOuterSkin ? chiseled : quartz);
                        put(level, box, dx, dy, dz, cState);
                    } else if (isPilaster) {
                        if (isOuterSkin || isInnerWall) {
                            put(level, box, dx, dy, dz, isOuterSkin ? pillar : bricks);
                        }
                    } else if (isOuterSkin && !windowBand) {
                        put(level, box, dx, dy, dz, marble);
                    } else if (isInnerWall && (dy == 3 || dy == 11 || dy == 19)) {
                        // Gallery walkway floor ledges
                        put(level, box, dx, dy, dz, quartz);
                    }
                }

                // Crowning gilded merlons & 8 sentinel spires around the Colosseum rim (dy 25..28)
                if (isOuterSkin && isPilaster) {
                    int pierIdx = (int) Math.floor(arcadePhase) & 31;
                    put(level, box, dx, 25, dz, chiseled);
                    if (pierIdx % 4 == 0) {
                        put(level, box, dx, 26, dz, pillar);
                        put(level, box, dx, 27, dz, goldBlock);
                        put(level, box, dx, 28, dz, lantern);
                    } else {
                        put(level, box, dx, 26, dz, marbleSlab);
                    }
                }
            }
        }
    }

    private void buildSouthGrandStaircase(WorldGenLevel level, BoundingBox box, AetherialWorldgen.Island mainIsland) {
        BlockState stair = AetherialContent.CELESTIAL_MARBLE_STAIRS.defaultBlockState()
                .setValue(StairBlock.FACING, Direction.NORTH)
                .setValue(StairBlock.HALF, Half.BOTTOM);
        BlockState gilded = AetherialContent.GILDED_CELESTIAL_BRICKS.defaultBlockState();
        BlockState bricks = AetherialContent.CELESTIAL_MARBLE_BRICKS.defaultBlockState();
        BlockState pillar = AetherialContent.CELESTIAL_QUARTZ_PILLAR.defaultBlockState()
                .setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y);
        BlockState lantern = AetherialContent.AETHERIAL_LANTERN.defaultBlockState();
        BlockState air = Blocks.AIR.defaultBlockState();

        for (int dz = OUTER_R; dz <= MAX_Z; dz++) {
            int step = dz - OUTER_R;
            int stepDy = 2 - (step / 2);
            for (int dx = -7; dx <= 7; dx++) {
                int wx = center.getX() + dx;
                int wz = center.getZ() + dz;
                int terrainDy = AetherialWorldgen.surfaceY(mainIsland, wx, wz) - center.getY();
                int topDy = Math.max(terrainDy, stepDy);

                for (int dy = terrainDy - 2; dy < topDy; dy++) {
                    put(level, box, dx, dy, dz, bricks);
                }
                for (int dy = topDy + 1; dy <= topDy + 8; dy++) {
                    put(level, box, dx, dy, dz, air);
                }
                if (Math.abs(dx) == 7) {
                    put(level, box, dx, topDy, dz, gilded);
                    put(level, box, dx, topDy + 1, dz, (step % 4 == 0) ? pillar : gilded);
                    if (step % 4 == 0) {
                        put(level, box, dx, topDy + 2, dz, lantern);
                    }
                } else {
                    put(level, box, dx, topDy, dz, (step % 2 == 0) ? stair : bricks);
                }
            }
        }
    }

    private void buildCentralSeraphimDais(WorldGenLevel level, BoundingBox box) {
        BlockState quartz = AetherialContent.CELESTIAL_QUARTZ_BLOCK.defaultBlockState();
        BlockState gilded = AetherialContent.GILDED_CELESTIAL_BRICKS.defaultBlockState();
        BlockState chiseled = AetherialContent.CHISELED_CELESTIAL_GOLD.defaultBlockState();
        BlockState pillar = AetherialContent.CELESTIAL_QUARTZ_PILLAR.defaultBlockState()
                .setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y);
        BlockState lantern = AetherialContent.AETHERIAL_LANTERN.defaultBlockState();
        BlockState gold = Blocks.GOLD_BLOCK.defaultBlockState();

        // Stepped circular golden dais at the dead center of the Colosseum
        for (int dx = -6; dx <= 6; dx++) {
            for (int dz = -6; dz <= 6; dz++) {
                double r = Math.hypot(dx, dz);
                if (r <= 6.2D) {
                    put(level, box, dx, 3, dz, r >= 5.1D ? gilded : quartz);
                }
                if (r <= 3.6D) {
                    put(level, box, dx, 4, dz, r >= 2.5D ? chiseled : gold);
                }
            }
        }

        // 4 Gilded corner obelisks framing the Seraphim Summoning Altar
        int[][] obelisks = { {-5, -5}, {5, -5}, {-5, 5}, {5, 5} };
        for (int[] o : obelisks) {
            put(level, box, o[0], 3, o[1], gilded);
            put(level, box, o[0], 4, o[1], pillar);
            put(level, box, o[0], 5, o[1], pillar);
            put(level, box, o[0], 6, o[1], chiseled);
            put(level, box, o[0], 7, o[1], lantern);
        }

        // THE SERAPHIM SUMMONING ALTAR right at (0, 5, 0)
        put(level, box, 0, 5, 0, AetherialContent.SERAPHIM_ALTAR.defaultBlockState());
    }

    private void placeColosseumChests(WorldGenLevel level, BoundingBox box) {
        int[][] locs = {
                {-26, 3, -26}, {26, 3, -26}, {-26, 3, 26}, {26, 3, 26}
        };
        Direction[] facings = { Direction.SOUTH, Direction.SOUTH, Direction.NORTH, Direction.NORTH };
        for (int i = 0; i < locs.length; i++) {
            int dx = locs[i][0], dy = locs[i][1], dz = locs[i][2];
            BlockPos worldPos = center.offset(dx, dy, dz);
            if (!box.isInside(worldPos)) continue;
            put(level, box, dx, dy, dz, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, facings[i]));
            BlockEntity be = level.getBlockEntity(worldPos);
            if (be instanceof RandomizableContainerBlockEntity chest) {
                chest.setLootTable(LOOT_TEMPLE, this.seed ^ (i * 0x9E3779B97F4A7C15L));
            }
        }
    }

    private void put(WorldGenLevel level, BoundingBox box, int dx, int dy, int dz, BlockState state) {
        BlockPos p = center.offset(dx, dy, dz);
        if (box.isInside(p) && p.getY() >= level.getMinY() && p.getY() < level.getMaxY()) {
            level.setBlock(p, state, 2);
        }
    }
}
