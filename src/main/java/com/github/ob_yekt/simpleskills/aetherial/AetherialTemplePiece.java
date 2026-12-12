package com.github.ob_yekt.simpleskills.aetherial;

import com.github.ob_yekt.simpleskills.Simpleskills;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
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
 * Colossal Aetherial Sanctuary Temple — deterministic, chunk-clipped, terrain-adapting
 * classical white-and-gold monument built using the modular {@link StructurePiece} architecture
 * established by {@code AbyssalCastlePiece}.
 *
 * <p>Layout (relative to {@code center = (CX, TEMPLE_BASE_Y, CZ - 6)}):
 * <ul>
 *   <li>Terrain-adapted 3-step marble stylobate podium anchored cleanly into the island's relief.</li>
 *   <li>Monumental 11-block-wide South Grand Staircase with stepped balustrades, lantern sentinels,
 *       and twin flanking garden pavilions meeting the southern reflecting lagoon terrace.</li>
 *   <li>Soaring 12-block fluted peristyle colonnade, gilded entablature, stepped triangular classical
 *       pediments with golden sunburst reliefs, coffered roof, and luminous cupola crest.</li>
 *   <li>Symmetrical West (Hall of Starlight) and East (Hall of Dawn) colonnaded wings with pitched
 *       marble roofs, reflecting basins, offering plinths, and treasure alcoves.</li>
 *   <li>Open-sky Central Sanctum with circular stepped marble dais, 8 inner gilded columns,
 *       North Apse Exedra, radiant celestial altar, and soaring golden light column.</li>
 * </ul>
 */
public final class AetherialTemplePiece extends StructurePiece {
    public static final int HALF_X = AetherialWorldgen.TEMPLE_HALF_X;
    public static final int MIN_Z = AetherialWorldgen.TEMPLE_MIN_DZ;
    public static final int MAX_Z = AetherialWorldgen.TEMPLE_MAX_DZ;
    public static final int BELOW_DEPTH = 14;
    public static final int MAX_HEIGHT = 44;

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

        // 1. Terrain-adapted stepped podium, mosaic floor decks & marble foundations anchored into island relief
        buildPodiumAndFoundations(level, box, mainIsland);

        // 2. Monumental South Grand Staircase, balustrades, sentinel pillars & twin approach pavilions
        buildMonumentalSouthEntrance(level, box, mainIsland);

        // 3. Central Peristyle Nave: towering fluted columns, gilded entablature, pediments & cupola roof
        buildCentralPeristyleAndPediments(level, box);

        // 4. Symmetrical West & East Colonnaded Wings (Hall of Starlight & Hall of Dawn)
        buildSideWings(level, box);

        // 5. North Apse Exedra & Central Sanctum (stepped dais, inner ring, celestial altar & light shaft)
        buildCentralSanctumAndApse(level, box);

        // 6. Sanctuary treasure chests & ceremonial details
        placeSanctuaryChests(level, box);
    }

    // =========================================================================
    // 1. TERRAIN-ADAPTED PODIUM & FOUNDATIONS
    // =========================================================================

    private void buildPodiumAndFoundations(WorldGenLevel level, BoundingBox box, AetherialWorldgen.Island mainIsland) {
        BlockState marble = AetherialContent.CELESTIAL_MARBLE.defaultBlockState();
        BlockState bricks = AetherialContent.CELESTIAL_MARBLE_BRICKS.defaultBlockState();
        BlockState quartz = AetherialContent.CELESTIAL_QUARTZ_BLOCK.defaultBlockState();
        BlockState gilded = AetherialContent.GILDED_CELESTIAL_BRICKS.defaultBlockState();
        BlockState chiseled = AetherialContent.CHISELED_CELESTIAL_GOLD.defaultBlockState();
        BlockState lantern = AetherialContent.AETHERIAL_LANTERN.defaultBlockState();
        BlockState air = Blocks.AIR.defaultBlockState();

        // Main central stylobate (dx in -15..15, dz in -17..12) + West/East wings (dx in -24..-15 & 15..24, dz in -11..8)
        int minDx = Math.max(-HALF_X, box.minX() - center.getX());
        int maxDx = Math.min(HALF_X, box.maxX() - center.getX());
        int minDz = Math.max(-20, box.minZ() - center.getZ());
        int maxDz = Math.min(13, box.maxZ() - center.getZ());

        for (int dx = minDx; dx <= maxDx; dx++) {
            for (int dz = minDz; dz <= maxDz; dz++) {
                int ax = Math.abs(dx);
                boolean inCentral = ax <= 15 && dz >= -17 && dz <= 12;
                boolean inWing = ax >= 15 && ax <= 24 && dz >= -11 && dz <= 8;
                boolean inApse = dz < -15 && (dx * dx + (dz + 15) * (dz + 15)) <= 81; // semicircular north apse R=9
                if (!inCentral && !inWing && !inApse) continue;

                int wx = center.getX() + dx;
                int wz = center.getZ() + dz;
                int terrainY = AetherialWorldgen.surfaceY(mainIsland, wx, wz);
                int floorDy = inCentral || inApse ? 2 : 1; // Central nave elevated 1 step above side wings
                int foundationBottomDy = Math.min(-3, terrainY - center.getY() - 4);

                // Solid marble foundation descending seamlessly into the island terrain
                for (int dy = foundationBottomDy; dy < floorDy; dy++) {
                    boolean perimeter = (inCentral && (ax == 15 || dz == -17 || dz == 12))
                            || (inWing && (ax == 24 || dz == -11 || dz == 8));
                    BlockState fillState = (perimeter && dy == floorDy - 1) ? gilded : bricks;
                    put(level, box, dx, dy, dz, fillState);
                }

                // Clear interior headroom above deck
                for (int dy = floorDy + 1; dy <= floorDy + 16; dy++) {
                    put(level, box, dx, dy, dz, air);
                }

                // Ornate inlaid white-and-gold mosaic floor
                BlockState floor;
                if (inCentral || inApse) {
                    boolean border = ax == 14 || ax == 15 || dz == -16 || dz == -17 || dz == 11 || dz == 12;
                    boolean runner = ax <= 2 && dz >= -8 && dz <= 11;
                    boolean gridGold = (ax % 4 == 0 && (dz + 16) % 4 == 0);
                    if (border) floor = (ax == 15 || dz == -17 || dz == 12) ? gilded : quartz;
                    else if (runner) floor = ax == 2 ? gilded : (dz % 3 == 0 ? quartz : marble);
                    else if (gridGold) floor = chiseled;
                    else if ((dx + dz) % 2 == 0) floor = marble;
                    else floor = quartz;
                } else {
                    boolean wingBorder = ax == 24 || ax == 23 || dz == -11 || dz == 8;
                    if (wingBorder) floor = (ax == 24 || dz == -11 || dz == 8) ? gilded : quartz;
                    else if (ax == 19 && dz == -1) floor = lantern;
                    else floor = ((dx + dz) & 1) == 0 ? marble : quartz;
                }
                put(level, box, dx, floorDy, dz, floor);
            }
        }

        // Stepped marble stylobate skirts around the central podium and wings
        for (int dx = -15; dx <= 15; dx++) {
            if (Math.abs(dx) > 5) { // leave South Grand Staircase opening clear
                put(level, box, dx, 2, 12, stairs(AetherialContent.CELESTIAL_MARBLE_STAIRS, Direction.NORTH, Half.BOTTOM));
                put(level, box, dx, 1, 13, stairs(AetherialContent.CELESTIAL_MARBLE_BRICK_STAIRS, Direction.NORTH, Half.BOTTOM));
            }
            if (Math.abs(dx) > 8) { // north flanks beside apse
                put(level, box, dx, 2, -17, stairs(AetherialContent.CELESTIAL_MARBLE_STAIRS, Direction.SOUTH, Half.BOTTOM));
            }
        }
        // Subtle connecting steps from Central Nave (dy=2) down to West & East Wings (dy=1)
        for (int dz = -6; dz <= 4; dz++) {
            put(level, box, -15, 2, dz, stairs(AetherialContent.CELESTIAL_MARBLE_STAIRS, Direction.EAST, Half.BOTTOM));
            put(level, box, 15, 2, dz, stairs(AetherialContent.CELESTIAL_MARBLE_STAIRS, Direction.WEST, Half.BOTTOM));
        }
    }

    // =========================================================================
    // 2. MONUMENTAL SOUTH ENTRANCE, GRAND STAIRCASE & FLANKING PAVILIONS
    // =========================================================================

    private void buildMonumentalSouthEntrance(WorldGenLevel level, BoundingBox box, AetherialWorldgen.Island mainIsland) {
        BlockState marble = AetherialContent.CELESTIAL_MARBLE.defaultBlockState();
        BlockState bricks = AetherialContent.CELESTIAL_MARBLE_BRICKS.defaultBlockState();
        BlockState gilded = AetherialContent.GILDED_CELESTIAL_BRICKS.defaultBlockState();
        BlockState quartz = AetherialContent.CELESTIAL_QUARTZ_BLOCK.defaultBlockState();
        BlockState pillar = AetherialContent.CELESTIAL_QUARTZ_PILLAR.defaultBlockState();
        BlockState chiseled = AetherialContent.CHISELED_CELESTIAL_GOLD.defaultBlockState();
        BlockState lantern = AetherialContent.AETHERIAL_LANTERN.defaultBlockState();
        BlockState wall = AetherialContent.CELESTIAL_MARBLE_BRICK_WALL.defaultBlockState();
        BlockState marbleStairN = stairs(AetherialContent.CELESTIAL_MARBLE_STAIRS, Direction.NORTH, Half.BOTTOM);
        BlockState gildedStairN = stairs(AetherialContent.GILDED_CELESTIAL_BRICK_STAIRS, Direction.NORTH, Half.BOTTOM);
        BlockState slab = AetherialContent.CELESTIAL_MARBLE_SLAB.defaultBlockState();
        BlockState air = Blocks.AIR.defaultBlockState();

        // Sweeping 11-block-wide Grand Ceremonial Staircase: climbs from dy=-4 (Y=258) at dz=24 up to dy=+2 (Y=264) at dz=12
        // Includes a stately mid-landing at dz=17..18!
        for (int dz = 12; dz <= 25; dz++) {
            int stepY;
            boolean isLanding;
            if (dz <= 16) {
                stepY = 2 - (dz - 12); // dz=12 -> 2, dz=16 -> -2
                isLanding = (dz == 12);
            } else if (dz <= 18) {
                stepY = -2;
                isLanding = true;
            } else if (dz <= 21) {
                stepY = -2 - (dz - 18); // dz=19 -> -3, dz=20 -> -4, dz=21 -> -5
                isLanding = false;
            } else {
                stepY = -4; // lower arrival plaza meeting the lagoon bridge cleanly at Y=258
                isLanding = true;
            }

            for (int dx = -7; dx <= 7; dx++) {
                int ax = Math.abs(dx);
                int wx = center.getX() + dx;
                int wz = center.getZ() + dz;
                int groundDy = AetherialWorldgen.surfaceY(mainIsland, wx, wz) - center.getY() - 3;

                // Anchor staircase masonry cleanly into island slope
                for (int y = Math.min(groundDy, stepY - 3); y < stepY; y++) {
                    put(level, box, dx, y, dz, ax >= 6 ? gilded : bricks);
                }
                for (int y = stepY + 1; y <= stepY + 9; y++) {
                    put(level, box, dx, y, dz, air);
                }

                if (ax <= 5) {
                    if (isLanding) {
                        BlockState tile = ax == 5 ? gilded : (ax <= 1 && dz == 23 ? chiseled : ((dx + dz) % 2 == 0 ? marble : quartz));
                        put(level, box, dx, stepY, dz, tile);
                    } else {
                        put(level, box, dx, stepY, dz, ax == 5 ? gildedStairN : marbleStairN);
                    }
                } else if (ax == 6) {
                    // Stepped marble-and-gold flanking rampart & balustrade
                    put(level, box, dx, stepY, dz, gilded);
                    put(level, box, dx, stepY + 1, dz, bricks);
                    if (dz == 12 || dz == 17 || dz == 22 || dz == 25) {
                        put(level, box, dx, stepY + 2, dz, pillar);
                        put(level, box, dx, stepY + 3, dz, chiseled);
                        put(level, box, dx, stepY + 4, dz, lantern);
                        put(level, box, dx, stepY + 5, dz, slab);
                    } else {
                        put(level, box, dx, stepY + 2, dz, wall);
                    }
                } else {
                    // Outer buttress step
                    put(level, box, dx, stepY, dz, bricks);
                    put(level, box, dx, stepY + 1, dz, slab);
                }
            }
        }

        // Twin flanking approach pavilions beside the Grand Staircase (at dx = ±12, dz = 18..24)
        for (int side : new int[]{-1, 1}) {
            buildApproachPavilion(level, box, mainIsland, side * 12, 20);
        }
    }

    private void buildApproachPavilion(WorldGenLevel level, BoundingBox box,
                                       AetherialWorldgen.Island mainIsland, int ox, int oz) {
        BlockState marble = AetherialContent.CELESTIAL_MARBLE.defaultBlockState();
        BlockState bricks = AetherialContent.CELESTIAL_MARBLE_BRICKS.defaultBlockState();
        BlockState gilded = AetherialContent.GILDED_CELESTIAL_BRICKS.defaultBlockState();
        BlockState pillar = AetherialContent.CELESTIAL_QUARTZ_PILLAR.defaultBlockState();
        BlockState chiseled = AetherialContent.CHISELED_CELESTIAL_GOLD.defaultBlockState();
        BlockState lantern = AetherialContent.AETHERIAL_LANTERN.defaultBlockState();
        BlockState slab = AetherialContent.CELESTIAL_MARBLE_SLAB.defaultBlockState();
        BlockState air = Blocks.AIR.defaultBlockState();

        int floorDy = -2;
        for (int lx = -3; lx <= 3; lx++) {
            for (int lz = -3; lz <= 3; lz++) {
                int dx = ox + lx;
                int dz = oz + lz;
                int ax = Math.abs(lx);
                int az = Math.abs(lz);
                int groundDy = AetherialWorldgen.surfaceY(mainIsland, center.getX() + dx, center.getZ() + dz) - center.getY() - 3;
                for (int y = Math.min(groundDy, floorDy - 3); y < floorDy; y++) {
                    put(level, box, dx, y, dz, bricks);
                }
                put(level, box, dx, floorDy, dz, (ax == 3 || az == 3) ? gilded : marble);
                for (int y = floorDy + 1; y <= floorDy + 8; y++) {
                    put(level, box, dx, y, dz, air);
                }
                if (ax == 2 && az == 2) {
                    for (int y = floorDy + 1; y <= floorDy + 5; y++) {
                        put(level, box, dx, y, dz, pillar);
                    }
                }
                if (ax == 3 || az == 3) {
                    put(level, box, dx, floorDy + 6, dz, gilded);
                } else {
                    put(level, box, dx, floorDy + 6, dz, marble);
                }
                if (ax <= 2 && az <= 2) {
                    put(level, box, dx, floorDy + 7, dz, (ax == 2 || az == 2) ? slab : gilded);
                }
                if (lx == 0 && lz == 0) {
                    put(level, box, dx, floorDy + 1, dz, chiseled);
                    put(level, box, dx, floorDy + 2, dz, lantern);
                    put(level, box, dx, floorDy + 8, dz, lantern);
                }
            }
        }
    }

    // =========================================================================
    // 3. GRAND PERISTYLE COLONNADE, ENTABLATURE, CLASSICAL PEDIMENTS & CUPOLA
    // =========================================================================

    private void buildCentralPeristyleAndPediments(WorldGenLevel level, BoundingBox box) {
        BlockState marble = AetherialContent.CELESTIAL_MARBLE.defaultBlockState();
        BlockState bricks = AetherialContent.CELESTIAL_MARBLE_BRICKS.defaultBlockState();
        BlockState quartz = AetherialContent.CELESTIAL_QUARTZ_BLOCK.defaultBlockState();
        BlockState gilded = AetherialContent.GILDED_CELESTIAL_BRICKS.defaultBlockState();
        BlockState chiseled = AetherialContent.CHISELED_CELESTIAL_GOLD.defaultBlockState();
        BlockState lantern = AetherialContent.AETHERIAL_LANTERN.defaultBlockState();
        BlockState wall = AetherialContent.CELESTIAL_MARBLE_BRICK_WALL.defaultBlockState();
        BlockState slab = AetherialContent.CELESTIAL_MARBLE_SLAB.defaultBlockState();
        BlockState goldSlab = AetherialContent.GILDED_CELESTIAL_BRICK_SLAB.defaultBlockState();

        // 18 Monumental Fluted Peristyle Columns (dy = 3..15) around the grand deck (dx = ±13, dz = -15..+10)
        // South & North Portico Facades (6 columns across each facade, wider central entrance span!)
        int[] facadeXs = {-13, -8, -4, 4, 8, 13};
        for (int cx : facadeXs) {
            buildClassicalColumn(level, box, cx, 3, 10, 12);
            buildClassicalColumn(level, box, cx, 3, -15, 12);
        }
        // West & East Peristyle Side Colonnades (columns along dz = -10, -5, 0, 5)
        int[] sideZs = {-10, -5, 0, 5};
        for (int cz : sideZs) {
            buildClassicalColumn(level, box, -13, 3, cz, 12);
            buildClassicalColumn(level, box, 13, 3, cz, 12);
        }

        // Low carved marble balustrades between outer portico corner bays (leaving grand walkways wide open!)
        for (int dz = -14; dz <= 9; dz++) {
            if (Math.abs(dz) <= 4) continue; // open doorway into West & East wings
            if (dz == -10 || dz == -5 || dz == 0 || dz == 5) continue;
            put(level, box, -13, 3, dz, wall);
            put(level, box, 13, 3, dz, wall);
        }

        // Grand Entablature & Gilded Frieze (dy = 16..19) wrapping perimeter dx = -14..14, dz = -16..11
        for (int dx = -14; dx <= 14; dx++) {
            for (int dz = -16; dz <= 11; dz++) {
                int ax = Math.abs(dx);
                boolean outerRing = ax == 14 || dz == -16 || dz == 11;
                boolean innerBeam = ax == 13 || dz == -15 || dz == 10;
                if (!outerRing && !innerBeam) continue;

                if (innerBeam) {
                    put(level, box, dx, 16, dz, marble);
                    put(level, box, dx, 17, dz, ((dx + dz) % 4 == 0) ? chiseled : gilded);
                    put(level, box, dx, 18, dz, bricks);
                    put(level, box, dx, 19, dz, gilded);
                }
                if (outerRing) {
                    // Projecting classical cornice with upside-down marble stairs & golden trim
                    put(level, box, dx, 18, dz, gilded);
                    Direction outDir = (dz == 11) ? Direction.NORTH : (dz == -16 ? Direction.SOUTH : (dx == 14 ? Direction.WEST : Direction.EAST));
                    put(level, box, dx, 19, dz, stairs(AetherialContent.CELESTIAL_MARBLE_STAIRS, outDir, Half.TOP));
                    if ((ax == 14 && (dz == 11 || dz == -16)) || ((dx == 0) && (dz == 11 || dz == -16))) {
                        put(level, box, dx, 20, dz, lantern);
                    }
                }
            }
        }

        // Soaring Classical Pitched Marble Roof & South/North Triangular Pediments (dy = 20..30)
        // Leaves an open celestial sky-well / oculus above the Central Sanctum (dx in -5..5, dz in -9..1)!
        for (int tier = 0; tier <= 11; tier++) {
            int dy = 20 + tier;
            int halfSpan = 14 - tier;
            if (halfSpan < 3) break;

            for (int dz = -16; dz <= 11; dz++) {
                boolean isSouthFront = dz == 11 || dz == 10;
                boolean isNorthBack = dz == -16 || dz == -15;

                // Sloping marble & gold roof flanks on West & East
                put(level, box, -halfSpan, dy, dz,
                        stairs(tier % 3 == 0 ? AetherialContent.GILDED_CELESTIAL_BRICK_STAIRS : AetherialContent.CELESTIAL_MARBLE_STAIRS,
                                Direction.EAST, Half.BOTTOM));
                put(level, box, halfSpan, dy, dz,
                        stairs(tier % 3 == 0 ? AetherialContent.GILDED_CELESTIAL_BRICK_STAIRS : AetherialContent.CELESTIAL_MARBLE_STAIRS,
                                Direction.WEST, Half.BOTTOM));

                // Backing block under raking roof
                if (halfSpan > 3) {
                    put(level, box, -(halfSpan - 1), dy, dz, bricks);
                    put(level, box, (halfSpan - 1), dy, dz, bricks);
                }

                // Ornate Triangular Classical Pediment Tympanum on South & North Facades
                if (isSouthFront || isNorthBack) {
                    for (int dx = -(halfSpan - 1); dx <= (halfSpan - 1); dx++) {
                        int ax = Math.abs(dx);
                        boolean rim = ax == halfSpan - 1 || tier == 0;
                        boolean sunburst = tier >= 2 && tier <= 7 && ax <= (7 - Math.abs(tier - 4));
                        BlockState block;
                        if (dz == 11 || dz == -16) {
                            // Recessed shadow relief on outer pediment face
                            if (rim) block = gilded;
                            else if (ax == 0 && tier == 5) block = lantern;
                            else if (ax <= 1 && tier >= 4 && tier <= 6) block = chiseled;
                            else continue;
                        } else {
                            if (rim) block = gilded;
                            else if (ax == 0 && tier == 5) block = lantern;
                            else if (sunburst && (ax + tier) % 2 == 0) block = chiseled;
                            else block = quartz;
                        }
                        put(level, box, dx, dy, dz, block);
                    }
                }
            }
        }

        // Grand Ridge Beam & Sky-Well Coffered Ceiling Ring (dy = 29..31)
        for (int dz = -16; dz <= 11; dz++) {
            boolean overOculus = dz >= -9 && dz <= 1;
            for (int dx = -4; dx <= 4; dx++) {
                int ax = Math.abs(dx);
                if (overOculus && ax <= 2) continue; // open-sky celestial oculus over the Central Altar!
                if (ax == 4) {
                    put(level, box, dx, 29, dz, gilded);
                } else if (ax == 3) {
                    put(level, box, dx, 30, dz, marble);
                } else if (!overOculus) {
                    put(level, box, dx, 30, dz, ax == 0 ? gilded : marble);
                    put(level, box, dx, 31, dz, ax == 0 ? goldSlab : slab);
                }
            }
        }

        // Crowning Golden Celestial Cupola & Finial above the Central Sanctum Oculus (dy = 31..40, Y = 293..302)
        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -10; dz <= 2; dz++) {
                double r = Math.hypot(dx, dz + 4);
                if (r > 5.4) continue;
                boolean ring = r >= 3.8 && r <= 5.2;
                if (ring) {
                    put(level, box, dx, 31, dz, gilded);
                    if ((Math.abs(dx) == 4 && dz == -4) || (dx == 0 && (dz == 0 || dz == -8))
                            || (Math.abs(dx) == 3 && (dz == -1 || dz == -7))) {
                        for (int y = 32; y <= 36; y++) {
                            put(level, box, dx, y, dz, AetherialContent.CELESTIAL_QUARTZ_PILLAR.defaultBlockState());
                        }
                    }
                    put(level, box, dx, 37, dz, gilded);
                }
                if (r <= 4.3 && r >= 2.3) put(level, box, dx, 38, dz, marble);
                if (r <= 2.8) put(level, box, dx, 39, dz, r > 1.3 ? gilded : chiseled);
                if (r <= 1.2) put(level, box, dx, 40, dz, lantern);
            }
        }
        // Soaring golden pinnacle tip (dy = 41 -> Y = 303, cleanly below VEIL_TOP_Y = 308!)
        put(level, box, 0, 41, -4, AetherialContent.CELESTIAL_QUARTZ_PILLAR.defaultBlockState());
        put(level, box, 0, 42, -4, lantern);
    }

    private void buildClassicalColumn(WorldGenLevel level, BoundingBox box, int dx, int baseDy, int dz, int height) {
        BlockState gilded = AetherialContent.GILDED_CELESTIAL_BRICKS.defaultBlockState();
        BlockState chiseled = AetherialContent.CHISELED_CELESTIAL_GOLD.defaultBlockState();
        BlockState pillar = AetherialContent.CELESTIAL_QUARTZ_PILLAR.defaultBlockState();

        // Stepped marble-and-gold base plinth
        put(level, box, dx, baseDy, dz, gilded);
        put(level, box, dx, baseDy + 1, dz, chiseled);
        // Tall fluted alabaster shaft
        for (int i = 2; i < height - 1; i++) {
            put(level, box, dx, baseDy + i, dz, pillar);
        }
        // Ornate Corinthian-style golden capital with flared inverted stair brackets
        int capY = baseDy + height - 1;
        put(level, box, dx, capY, dz, chiseled);
        put(level, box, dx, capY + 1, dz, gilded);
        put(level, box, dx - 1, capY + 1, dz, stairs(AetherialContent.CELESTIAL_MARBLE_STAIRS, Direction.EAST, Half.TOP));
        put(level, box, dx + 1, capY + 1, dz, stairs(AetherialContent.CELESTIAL_MARBLE_STAIRS, Direction.WEST, Half.TOP));
        put(level, box, dx, capY + 1, dz - 1, stairs(AetherialContent.CELESTIAL_MARBLE_STAIRS, Direction.SOUTH, Half.TOP));
        put(level, box, dx, capY + 1, dz + 1, stairs(AetherialContent.CELESTIAL_MARBLE_STAIRS, Direction.NORTH, Half.TOP));
    }

    // =========================================================================
    // 4. SYMMETRICAL WEST & EAST COLONNADED WINGS
    // =========================================================================

    private void buildSideWings(WorldGenLevel level, BoundingBox box) {
        for (int side : new int[]{-1, 1}) {
            buildOneWing(level, box, side);
        }
    }

    private void buildOneWing(WorldGenLevel level, BoundingBox box, int side) {
        BlockState marble = AetherialContent.CELESTIAL_MARBLE.defaultBlockState();
        BlockState bricks = AetherialContent.CELESTIAL_MARBLE_BRICKS.defaultBlockState();
        BlockState gilded = AetherialContent.GILDED_CELESTIAL_BRICKS.defaultBlockState();
        BlockState chiseled = AetherialContent.CHISELED_CELESTIAL_GOLD.defaultBlockState();
        BlockState lantern = AetherialContent.AETHERIAL_LANTERN.defaultBlockState();
        BlockState wall = AetherialContent.CELESTIAL_MARBLE_BRICK_WALL.defaultBlockState();
        BlockState slab = AetherialContent.CELESTIAL_MARBLE_SLAB.defaultBlockState();
        BlockState water = AetherialContent.PRISMATIC_WATER_BLOCK.defaultBlockState();

        int innerX = side * 16;
        int outerX = side * 23;
        int minX = Math.min(innerX, outerX);
        int maxX = Math.max(innerX, outerX);

        // Wing colonnade columns along south (dz=7), north (dz=-10), and outer gable end (dx=±23)
        int[] colXs = {side * 17, side * 20, side * 23};
        for (int cx : colXs) {
            buildWingColumn(level, box, cx, 2, 7, 8);
            buildWingColumn(level, box, cx, 2, -10, 8);
        }
        buildWingColumn(level, box, outerX, 2, -5, 8);
        buildWingColumn(level, box, outerX, 2, 2, 8);

        // Sculpted low walls / balustrades along the wing perimeter
        for (int dx = minX; dx <= maxX; dx++) {
            int ax = Math.abs(dx);
            if (ax != 17 && ax != 20 && ax != 23) {
                put(level, box, dx, 2, 7, wall);
                put(level, box, dx, 2, -10, wall);
            }
        }
        for (int dz = -9; dz <= 6; dz++) {
            if (dz == -5 || dz == 2 || (dz >= -2 && dz <= 0)) continue; // open scenic balcony view
            put(level, box, outerX, 2, dz, wall);
        }

        // Wing Entablature (dy = 10..12) and Pitched Marble-and-Gold Roof (dy = 13..18)
        for (int dx = minX - 1; dx <= maxX + 1; dx++) {
            int ax = Math.abs(dx);
            if (ax < 14 || ax > 24) continue;
            for (int dz = -11; dz <= 8; dz++) {
                boolean rim = (ax == 24 || dz == -11 || dz == 8);
                boolean beam = (ax == 23 || dz == -10 || dz == 7);
                if (beam) {
                    put(level, box, dx, 10, dz, marble);
                    put(level, box, dx, 11, dz, gilded);
                }
                if (rim) {
                    put(level, box, dx, 11, dz, gilded);
                    if (ax == 24 && (dz == -11 || dz == 8)) {
                        put(level, box, dx, 12, dz, lantern);
                    }
                }
            }
        }

        // Pitched wing roof running E-W (ridge centered at dz = -1..-2)
        for (int step = 0; step <= 6; step++) {
            int dy = 12 + step;
            int zNorth = -11 + step;
            int zSouth = 8 - step;
            for (int dx = minX - 1; dx <= maxX + 1; dx++) {
                int ax = Math.abs(dx);
                if (ax < 14 || ax > 24) continue;
                Block stairBlock = (step % 2 == 0) ? AetherialContent.CELESTIAL_MARBLE_STAIRS : AetherialContent.GILDED_CELESTIAL_BRICK_STAIRS;
                put(level, box, dx, dy, zNorth, stairs(stairBlock, Direction.SOUTH, Half.BOTTOM));
                put(level, box, dx, dy, zSouth, stairs(stairBlock, Direction.NORTH, Half.BOTTOM));
                // Outer wing gable tympanum at dx = ±23
                if (ax == 23 && step > 0) {
                    for (int dz = zNorth + 1; dz < zSouth; dz++) {
                        put(level, box, dx, dy, dz, (dz == -1 || dz == -2) && step == 4 ? lantern : bricks);
                    }
                }
            }
        }
        // Wing roof ridge cap
        for (int dx = minX - 1; dx <= maxX + 1; dx++) {
            int ax = Math.abs(dx);
            if (ax < 14 || ax > 24) continue;
            put(level, box, dx, 18, -2, gilded);
            put(level, box, dx, 18, -1, gilded);
            put(level, box, dx, 19, -2, slab);
            put(level, box, dx, 19, -1, slab);
        }

        // Wing interior feature: West Wing = Hall of Starlight (reflecting basin + archive lecterns);
        // East Wing = Hall of Dawn (sunlit offering altar + golden braziers)
        int midX = side * 19;
        if (side < 0) {
            // Reflecting Starlight Basin
            for (int lx = -2; lx <= 2; lx++) {
                for (int lz = -2; lz <= 2; lz++) {
                    int ax = Math.abs(lx);
                    int az = Math.abs(lz);
                    if (ax == 2 || az == 2) {
                        put(level, box, midX + lx, 2, -1 + lz, slab);
                    } else {
                        put(level, box, midX + lx, 1, -1 + lz, (lx == 0 && lz == 0) ? lantern : marble);
                        put(level, box, midX + lx, 2, -1 + lz, water);
                    }
                }
            }
            // Flanking archive lecterns
            put(level, box, side * 21, 2, -7, Blocks.BOOKSHELF.defaultBlockState());
            put(level, box, side * 20, 2, -7, Blocks.BOOKSHELF.defaultBlockState());
            put(level, box, side * 18, 2, -7, Blocks.LECTERN.defaultBlockState());
        } else {
            // Sunlit Dawn Offering Pedestal
            for (int lx = -1; lx <= 1; lx++) {
                for (int lz = -1; lz <= 1; lz++) {
                    put(level, box, midX + lx, 2, -1 + lz, (lx == 0 && lz == 0) ? chiseled : gilded);
                }
            }
            put(level, box, midX, 3, -1, Blocks.GOLD_BLOCK.defaultBlockState());
            put(level, box, midX, 4, -1, lantern);
            put(level, box, side * 21, 2, -7, chiseled);
            put(level, box, side * 21, 3, -7, lantern);
        }
        // Hanging chandelier lantern in each wing
        put(level, box, midX, 15, -1, AetherialContent.CELESTIAL_QUARTZ_PILLAR.defaultBlockState());
        put(level, box, midX, 14, -1, lantern);
    }

    private void buildWingColumn(WorldGenLevel level, BoundingBox box, int dx, int baseDy, int dz, int height) {
        put(level, box, dx, baseDy, dz, AetherialContent.GILDED_CELESTIAL_BRICKS.defaultBlockState());
        for (int i = 1; i < height - 1; i++) {
            put(level, box, dx, baseDy + i, dz, AetherialContent.CELESTIAL_QUARTZ_PILLAR.defaultBlockState());
        }
        put(level, box, dx, baseDy + height - 1, dz, AetherialContent.CHISELED_CELESTIAL_GOLD.defaultBlockState());
    }

    // =========================================================================
    // 5. CENTRAL SANCTUM, CIRCULAR DAIS, SOLAR LIGHT COLUMN & NORTH APSE EXEDRA
    // =========================================================================

    private void buildCentralSanctumAndApse(WorldGenLevel level, BoundingBox box) {
        BlockState marble = AetherialContent.CELESTIAL_MARBLE.defaultBlockState();
        BlockState quartz = AetherialContent.CELESTIAL_QUARTZ_BLOCK.defaultBlockState();
        BlockState gilded = AetherialContent.GILDED_CELESTIAL_BRICKS.defaultBlockState();
        BlockState pillar = AetherialContent.CELESTIAL_QUARTZ_PILLAR.defaultBlockState();
        BlockState chiseled = AetherialContent.CHISELED_CELESTIAL_GOLD.defaultBlockState();
        BlockState lantern = AetherialContent.AETHERIAL_LANTERN.defaultBlockState();
        BlockState goldSlab = AetherialContent.GILDED_CELESTIAL_BRICK_SLAB.defaultBlockState();
        BlockState slab = AetherialContent.CELESTIAL_MARBLE_SLAB.defaultBlockState();
        BlockState glass = Blocks.STAINED_GLASS.pick(DyeColor.YELLOW).defaultBlockState();
        BlockState lightGlass = Blocks.STAINED_GLASS.pick(DyeColor.WHITE).defaultBlockState();

        // Central Sanctum centered at (dx = 0, dz = -4) directly beneath the open celestial oculus
        int sanctumZ = -4;
        for (int dx = -8; dx <= 8; dx++) {
            for (int lz = -8; lz <= 8; lz++) {
                double r = Math.hypot(dx, lz);
                if (r > 8.2) continue;
                int dz = sanctumZ + lz;

                // 3-step circular ceremonial dais rising to dy = 5
                if (r <= 7.8) {
                    put(level, box, dx, 3, dz, r > 6.8 ? slab : (r > 5.8 ? gilded : marble));
                }
                if (r <= 5.6) {
                    put(level, box, dx, 4, dz, r > 4.6 ? goldSlab : quartz);
                }
                if (r <= 3.4) {
                    put(level, box, dx, 5, dz, r > 2.4 ? gilded : (r < 1.2 ? chiseled : marble));
                }
            }
        }

        // 8 Tall Inner Sanctuary Columns encircling the Central Dais (at radius ~7)
        int[][] innerCols = {
                {-7, 0}, {7, 0}, {0, -7}, {0, 7},
                {-5, -5}, {5, -5}, {-5, 5}, {5, 5}
        };
        for (int[] c : innerCols) {
            if (c[0] == 0 && c[1] == 7) continue; // keep southern ceremonial approach open!
            buildWingColumn(level, box, c[0], 4, sanctumZ + c[1], 14);
            put(level, box, c[0], 18, sanctumZ + c[1], lantern);
        }

        // Grand Celestial Altar & Radiant Vertical Light Pillar rising through the open oculus
        put(level, box, 0, 6, sanctumZ, chiseled);
        put(level, box, -1, 6, sanctumZ, stairs(AetherialContent.GILDED_CELESTIAL_BRICK_STAIRS, Direction.EAST, Half.BOTTOM));
        put(level, box, 1, 6, sanctumZ, stairs(AetherialContent.GILDED_CELESTIAL_BRICK_STAIRS, Direction.WEST, Half.BOTTOM));
        put(level, box, 0, 6, sanctumZ - 1, stairs(AetherialContent.GILDED_CELESTIAL_BRICK_STAIRS, Direction.SOUTH, Half.BOTTOM));
        put(level, box, 0, 6, sanctumZ + 1, stairs(AetherialContent.GILDED_CELESTIAL_BRICK_STAIRS, Direction.NORTH, Half.BOTTOM));
        put(level, box, 0, 7, sanctumZ, Blocks.GOLD_BLOCK.defaultBlockState());
        put(level, box, 0, 8, sanctumZ, lantern);

        // Luminous vertical etheric light beam rising up into the golden cupola (echoing the reference image!)
        for (int dy = 9; dy <= 38; dy++) {
            put(level, box, 0, dy, sanctumZ, (dy % 4 == 0) ? lantern : (dy % 2 == 0 ? glass : lightGlass));
        }

        // Semicircular North Apse Exedra (curved sanctuary colonnade behind the Central Altar, dz = -16..-21)
        for (int dx = -8; dx <= 8; dx++) {
            for (int dz = -21; dz <= -15; dz++) {
                double r = Math.hypot(dx, dz + 15);
                if (r < 6.4 || r > 8.6) continue;
                if (r >= 7.2) {
                    // Curved marble apse wall with glowing golden niches
                    boolean niche = (Math.abs(dx) == 0 || Math.abs(dx) == 4) && dz <= -18;
                    for (int dy = 3; dy <= 14; dy++) {
                        BlockState st;
                        if (niche && dy >= 5 && dy <= 11) {
                            st = dy == 8 ? lantern : Blocks.AIR.defaultBlockState();
                        } else if (dy == 3 || dy == 14) {
                            st = gilded;
                        } else if (dy == 9) {
                            st = chiseled;
                        } else {
                            st = (dx + dz) % 2 == 0 ? marble : AetherialContent.CELESTIAL_MARBLE_BRICKS.defaultBlockState();
                        }
                        put(level, box, dx, dy, dz, st);
                    }
                    put(level, box, dx, 15, dz, gilded);
                    put(level, box, dx, 16, dz, slab);
                } else {
                    // Half-dome apse vaulting
                    put(level, box, dx, 15, dz, marble);
                }
            }
        }
        // Horizontal golden lintel accent pillars framing the North Apse opening
        for (int dy = 3; dy <= 14; dy++) {
            put(level, box, -7, dy, -15, pillar);
            put(level, box, 7, dy, -15, pillar);
        }
        // Horizontal gilded beam across apse crown
        for (int dx = -6; dx <= 6; dx++) {
            put(level, box, dx, 15, -15, pillar.setValue(RotatedPillarBlock.AXIS, Direction.Axis.X));
        }
    }

    // =========================================================================
    // 6. SANCTUARY TREASURE CHESTS
    // =========================================================================

    private void placeSanctuaryChests(WorldGenLevel level, BoundingBox box) {
        // 6 ceremonial treasure chests in the North Apse niches and West/East Wings
        placeChest(level, box, 0, 3, -19, Direction.SOUTH, 11L);
        placeChest(level, box, -4, 3, -18, Direction.SOUTH, 23L);
        placeChest(level, box, 4, 3, -18, Direction.SOUTH, 37L);
        placeChest(level, box, -21, 2, 5, Direction.NORTH, 53L);
        placeChest(level, box, 21, 2, 5, Direction.NORTH, 71L);
        placeChest(level, box, 19, 2, -7, Direction.SOUTH, 89L);
    }

    private void placeChest(WorldGenLevel level, BoundingBox box, int dx, int dy, int dz,
                            Direction facing, long salt) {
        BlockPos pos = center.offset(dx, dy, dz);
        if (!box.isInside(pos)) return;
        level.setBlock(pos, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, facing), 2);
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof RandomizableContainerBlockEntity container) {
            container.setLootTable(LOOT_TEMPLE, this.seed ^ (dx * 31L + dz * 17L + dy * 13L + salt));
        }
    }

    // =========================================================================
    // CHUNK-CLIPPED BLOCK HELPERS (same pattern as AbyssalCastlePiece)
    // =========================================================================

    private void put(WorldGenLevel level, BoundingBox box, int dx, int dy, int dz, BlockState state) {
        BlockPos pos = center.offset(dx, dy, dz);
        if (box.isInside(pos)) {
            level.setBlock(pos, state, 2);
        }
    }

    private static BlockState stairs(Block stairBlock, Direction facing, Half half) {
        return stairBlock.defaultBlockState()
                .setValue(StairBlock.FACING, facing)
                .setValue(StairBlock.HALF, half);
    }

    private static BlockState slab(Block slabBlock, SlabType type) {
        return slabBlock.defaultBlockState().setValue(SlabBlock.TYPE, type);
    }
}
