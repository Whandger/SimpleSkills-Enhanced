package com.github.ob_yekt.simpleskills.aetherial;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.util.random.WeightedList;
import net.minecraft.util.valueproviders.ConstantInt;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.util.valueproviders.WeightedListInt;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.TreeFeature;
import net.minecraft.world.level.levelgen.feature.featuresize.TwoLayersFeatureSize;
import net.minecraft.world.level.levelgen.feature.foliageplacers.CherryFoliagePlacer;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;
import net.minecraft.world.level.levelgen.feature.trunkplacers.CherryTrunkPlacer;

/**
 * Chunk-safe deterministic generator for the Aetherial Sanctuary archipelago:
 * <ul>
 *   <li>Multi-harmonic terraced floating islands with sculpted undersides, southern reflecting
 *       lagoon, cascading waterfalls, and solid Refractor hulls attached directly beneath and
 *       along the outer cliff flanks.</li>
 *   <li>Arched white-and-gold marble bridges linking the islands and spanning the lagoon.</li>
 *   <li>Classical satellite gazebos and circular marble rotundas.</li>
 *   <li>Vanilla Minecraft 26.3 {@link CherryTrunkPlacer} + {@link CherryFoliagePlacer} golden trees
 *       with Ivory Log trunks and luminous Golden Leaves.</li>
 * </ul>
 */
public record AetherialSanctuaryFeature() implements Feature {
    public static final MapCodec<AetherialSanctuaryFeature> CODEC =
            MapCodec.unit(new AetherialSanctuaryFeature());

    // Cached vanilla Cherry-style TreeFeature adapted to Ivory Logs + Golden Leaves + Seraphic Dirt
    private static volatile TreeFeature goldenCherryTree;

    public static void registerType() {
        Registry.register(BuiltInRegistries.FEATURE_TYPE,
                Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "aetherial_sanctuary"), CODEC);
    }

    @Override
    public MapCodec<? extends Feature> codec() { return CODEC; }

    private static TreeFeature goldenCherryTree() {
        TreeFeature tree = goldenCherryTree;
        if (tree != null) return tree;
        tree = new TreeFeature.Builder(
                BlockStateProvider.of(AetherialContent.IVORY_LOG),
                new CherryTrunkPlacer(
                        7, 1, 0,
                        new WeightedListInt(WeightedList.<IntProvider>builder()
                                .add(ConstantInt.of(1), 1)
                                .add(ConstantInt.of(2), 1)
                                .add(ConstantInt.of(3), 1)
                                .build()),
                        UniformInt.of(2, 4),
                        UniformInt.of(-4, -3),
                        UniformInt.of(-1, 0)
                ),
                BlockStateProvider.of(AetherialContent.GOLDEN_LEAVES),
                new CherryFoliagePlacer(
                        ConstantInt.of(4),
                        ConstantInt.of(0),
                        ConstantInt.of(5),
                        0.25F, 0.5F, 0.16666667F, 0.33333334F
                ),
                new TwoLayersFeatureSize(1, 0, 2),
                Holder.direct(BlockStateProvider.of(AetherialContent.SERAPHIC_DIRT))
        ).ignoreVines().build();
        goldenCherryTree = tree;
        return tree;
    }

    @Override
    public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
        if (!AetherialWorldgen.isOverworld(level) || !AetherialWorldgen.isSkyY(origin.getY())) return false;

        long seed = level.getSeed();
        AetherialWorldgen.SanctuaryLayout layout = AetherialWorldgen.layout(seed);

        int chunkX = origin.getX() >> 4;
        int chunkZ = origin.getZ() >> 4;
        int minX = chunkX << 4;
        int minZ = chunkZ << 4;

        // Fast bounding-box rejection outside the Sanctuary veil envelope
        if (minX + 15 < layout.centerX() - AetherialWorldgen.VEIL_RX - 4
                || minX > layout.centerX() + AetherialWorldgen.VEIL_RX + 4
                || minZ + 15 < layout.centerZ() - AetherialWorldgen.VEIL_RZ - 4
                || minZ > layout.centerZ() + AetherialWorldgen.VEIL_RZ + 4) {
            return false;
        }

        boolean changed = false;

        // 1. Sculpted floating islands (terrain, lagoon, waterfalls, solid Refractor underside)
        for (AetherialWorldgen.Island island : layout.islands()) {
            int maxR = Math.max(island.radiusX(), island.radiusZ()) + 10;
            if (minX + 15 < island.centerX() - maxR || minX > island.centerX() + maxR
                    || minZ + 15 < island.centerZ() - maxR || minZ > island.centerZ() + maxR) {
                continue;
            }
            changed |= generateIslandTerrain(level, seed, island, chunkX, chunkZ);
        }

        // 2. Arched white-and-gold marble bridges connecting islands & crossing the reflecting lagoon
        for (AetherialWorldgen.Bridge bridge : layout.bridges()) {
            if (minX + 15 < bridge.minX() || minX > bridge.maxX()
                    || minZ + 15 < bridge.minZ() || minZ > bridge.maxZ()) {
                continue;
            }
            changed |= generateArchedBridge(level, bridge, chunkX, chunkZ);
        }

        // 3. Classical satellite gazebos, circular rotundas, and golden cherry-style groves
        for (AetherialWorldgen.Island island : layout.islands()) {
            int maxR = Math.max(island.radiusX(), island.radiusZ()) + 12;
            if (minX + 15 < island.centerX() - maxR || minX > island.centerX() + maxR
                    || minZ + 15 < island.centerZ() - maxR || minZ > island.centerZ() + maxR) {
                continue;
            }
            changed |= decorateIsland(level, generator, seed, island, chunkX, chunkZ);
        }

        return changed;
    }

    private static boolean generateIslandTerrain(WorldGenLevel level, long seed,
                                                 AetherialWorldgen.Island island,
                                                 int chunkX, int chunkZ) {
        int minX = chunkX << 4;
        int minZ = chunkZ << 4;
        boolean placed = false;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

        BlockState grass = AetherialContent.SERAPHIC_GRASS_BLOCK.defaultBlockState();
        BlockState dirt = AetherialContent.SERAPHIC_DIRT.defaultBlockState();
        BlockState stone = Blocks.STONE.defaultBlockState();
        BlockState calcite = Blocks.CALCITE.defaultBlockState();
        BlockState diorite = Blocks.DIORITE.defaultBlockState();
        BlockState marble = AetherialContent.CELESTIAL_MARBLE.defaultBlockState();
        BlockState lantern = AetherialContent.AETHERIAL_LANTERN.defaultBlockState();
        BlockState refractorSolid = AetherialContent.REFRACTOR_BLOCK.defaultBlockState()
                .setValue(RefractorBlock.OCCLUDE_MODE, RefractorBlock.MODE_SOLID);
        BlockState water = AetherialContent.PRISMATIC_WATER_BLOCK.defaultBlockState();

        for (int x = minX; x < minX + 16; x++) {
            for (int z = minZ; z < minZ + 16; z++) {
                double norm = AetherialWorldgen.normalizedIslandDistance(island, x, z);
                if (norm > 1.0) continue;

                int topY = AetherialWorldgen.surfaceY(island, x, z);
                int botY = Math.min(AetherialWorldgen.bottomY(island, x, z, topY, norm), topY - 1);
                boolean inTemple = island.main() && AetherialWorldgen.isInsideTempleFootprint(seed, x, z, 0);

                // Check giant lagoon basin on the 3x main island
                boolean isLagoon = island.main() && !inTemple
                        && topY < AetherialWorldgen.LAGOON_WATER_Y
                        && (z - island.centerZ()) > 40;

                // Check spring pool on SE satellite island
                boolean isSpringPool = island.role() == AetherialWorldgen.IslandRole.SPRING_SE
                        && Math.hypot(x - island.centerX(), z - island.centerZ()) <= 4.6;
                if (isSpringPool) {
                    topY = island.topY() - 2;
                    botY = Math.min(botY, topY - 1);
                }

                // Inspect 8 neighbors to make the Refractor underside & outer border cladding 100% watertight
                boolean onOuterBorder = false;
                int highestNeighborBotY = botY;
                int highestNeighborTopY = topY;
                for (int ox = -1; ox <= 1; ox++) {
                    for (int oz = -1; oz <= 1; oz++) {
                        if (ox == 0 && oz == 0) continue;
                        int nx = x + ox;
                        int nz = z + oz;
                        double nNorm = AetherialWorldgen.normalizedIslandDistance(island, nx, nz);
                        if (nNorm > 1.0) {
                            onOuterBorder = true;
                        } else {
                            int nTop = AetherialWorldgen.surfaceY(island, nx, nz);
                            boolean nSpring = island.role() == AetherialWorldgen.IslandRole.SPRING_SE
                                    && Math.hypot(nx - island.centerX(), nz - island.centerZ()) <= 4.6;
                            if (nSpring) nTop = island.topY() - 1;
                            else if (island.main()
                                    && !AetherialWorldgen.isInsideTempleFootprint(seed, nx, nz, 0)
                                    && nTop < AetherialWorldgen.LAGOON_WATER_Y
                                    && (nz - island.centerZ()) > 12) {
                                nTop = AetherialWorldgen.LAGOON_WATER_Y;
                            }
                            int nBot = Math.min(AetherialWorldgen.bottomY(island, nx, nz, nTop, nNorm), nTop - 1);
                            highestNeighborBotY = Math.max(highestNeighborBotY, nBot);
                            highestNeighborTopY = Math.max(highestNeighborTopY, nTop);
                        }
                    }
                }

                int colTopY = onOuterBorder ? Math.max(topY, highestNeighborTopY) : topY;

                for (int y = botY; y <= colTopY; y++) {
                    pos.set(x, y, z);
                    // Preserve Colossal Temple blocks already generated during SURFACE_STRUCTURES
                    if (inTemple && isTempleBlock(level.getBlockState(pos))) continue;

                    boolean onBottomHull = (y <= botY + 1) || (y < highestNeighborBotY);
                    boolean onSideHull = onOuterBorder || (norm >= 0.88 && y < topY);

                    BlockState state;
                    if (onBottomHull || onSideHull) {
                        state = refractorSolid;
                    } else if (y == topY) {
                        if (isLagoon || isSpringPool) {
                            state = ((x + z) % 5 == 0 && norm < 0.75) ? lantern : marble;
                        } else {
                            state = grass;
                        }
                    } else if (y >= topY - 3) {
                        state = dirt;
                    } else {
                        // Stratified pale celestial stone/calcite/diorite interior
                        long h = AetherialWorldgen.mix64(seed ^ (x * 341873128712L) ^ (y * 132897987541L) ^ (z * 42317861L));
                        int band = (int) Math.floorMod(h, 10);
                        if (y <= botY + 4 || band < 3) state = calcite;
                        else if (band < 6) state = diorite;
                        else state = stone;
                    }
                    level.setBlock(pos, state, 2);
                    placed = true;
                }

                // Fill reflecting lagoon & spring pool water
                if (!onOuterBorder && isLagoon) {
                    for (int y = topY + 1; y <= AetherialWorldgen.LAGOON_WATER_Y; y++) {
                        pos.set(x, y, z);
                        if (!isTempleBlock(level.getBlockState(pos))) {
                            level.setBlock(pos, water, 2);
                            placed = true;
                        }
                    }
                } else if (!onOuterBorder && isSpringPool) {
                    for (int y = topY + 1; y <= island.topY() - 1; y++) {
                        pos.set(x, y, z);
                        level.setBlock(pos, water, 2);
                        placed = true;
                    }
                }

                // Waterfalls spilling gracefully inside the rim without poking through the outer Refractor hull
                if (island.hasWaterfall() && norm >= 0.84 && norm <= 0.94 && !onOuterBorder) {
                    double theta = Math.atan2(z - island.centerZ(), x - island.centerX());
                    double angDiff = Math.abs(wrapAngle(theta - island.waterfallAngle()));
                    if (angDiff < (island.main() ? 0.10 : 0.16)) {
                        int fallTop = island.main() ? AetherialWorldgen.LAGOON_WATER_Y : topY;
                        int fallBottom = Math.max(botY + 2, fallTop - 10);
                        for (int y = fallTop; y >= fallBottom; y--) {
                            pos.set(x, y, z);
                            BlockState cur = level.getBlockState(pos);
                            if (cur.isAir() || cur.is(AetherialContent.SERAPHIC_GRASS_BLOCK)
                                    || cur.is(AetherialContent.SERAPHIC_DIRT)) {
                                level.setBlock(pos, water, 2);
                                placed = true;
                            }
                        }
                    }
                }
            }
        }
        return placed;
    }

    private static boolean generateArchedBridge(WorldGenLevel level, AetherialWorldgen.Bridge b,
                                                int chunkX, int chunkZ) {
        double dx = b.x2() - b.x1();
        double dz = b.z2() - b.z1();
        double len = Math.hypot(dx, dz);
        if (len < 1.0) return false;

        double ux = dx / len;
        double uz = dz / len;
        double px = -uz; // perpendicular
        double pz = ux;

        BlockState marble = AetherialContent.CELESTIAL_MARBLE.defaultBlockState();
        BlockState marbleBricks = AetherialContent.CELESTIAL_MARBLE_BRICKS.defaultBlockState();
        BlockState gilded = AetherialContent.GILDED_CELESTIAL_BRICKS.defaultBlockState();
        BlockState wall = AetherialContent.CELESTIAL_MARBLE_BRICK_WALL.defaultBlockState();
        BlockState slabTop = AetherialContent.CELESTIAL_MARBLE_SLAB.defaultBlockState()
                .setValue(SlabBlock.TYPE, SlabType.TOP);
        BlockState pillar = AetherialContent.CELESTIAL_QUARTZ_PILLAR.defaultBlockState();
        BlockState lantern = AetherialContent.AETHERIAL_LANTERN.defaultBlockState();
        BlockState refractorSolid = AetherialContent.REFRACTOR_BLOCK.defaultBlockState()
                .setValue(RefractorBlock.OCCLUDE_MODE, RefractorBlock.MODE_SOLID);

        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        boolean placed = false;

        int steps = (int) Math.ceil(len * 2.5);
        for (int s = 0; s <= steps; s++) {
            double t = s / (double) steps;
            double cx = Mth.lerp(t, b.x1(), b.x2());
            double cz = Mth.lerp(t, b.z1(), b.z2());
            double arch = 4.0 * t * (1.0 - t) * b.archRise();
            int deckY = (int) Math.round(Mth.lerp(t, b.y1(), b.y2()) + arch);

            for (int w = -b.halfWidth(); w <= b.halfWidth(); w++) {
                int wx = (int) Math.round(cx + px * w);
                int wz = (int) Math.round(cz + pz * w);
                if (!inChunk(wx, wz, chunkX, chunkZ)) continue;

                boolean edge = Math.abs(w) == b.halfWidth();
                // Clear headroom above deck
                for (int clearY = deckY + 1; clearY <= deckY + 4; clearY++) {
                    pos.set(wx, clearY, wz);
                    BlockState cur = level.getBlockState(pos);
                    if (!cur.isAir() && !AetherialContent.isTempleArchitecture(cur.getBlock())) {
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                    }
                }

                // Deck block
                pos.set(wx, deckY, wz);
                level.setBlock(pos, edge ? gilded : marble, 2);

                // Under-arch structural rib + Refractor underside/flank cladding
                pos.set(wx, deckY - 1, wz);
                level.setBlock(pos, edge ? marbleBricks : slabTop, 2);
                pos.set(wx, deckY - 2, wz);
                if (level.getBlockState(pos).isAir()) {
                    level.setBlock(pos, refractorSolid, 2);
                }
                if (edge) {
                    int outerW = w < 0 ? w - 1 : w + 1;
                    int owx = (int) Math.round(cx + px * outerW);
                    int owz = (int) Math.round(cz + pz * outerW);
                    if (inChunk(owx, owz, chunkX, chunkZ)) {
                        for (int ry = deckY - 2; ry <= deckY - 1; ry++) {
                            pos.set(owx, ry, owz);
                            if (level.getBlockState(pos).isAir()) {
                                level.setBlock(pos, refractorSolid, 2);
                            }
                        }
                    }
                }

                // Classical balustrade railing + end lantern posts
                if (edge) {
                    boolean endPost = (s <= 2 || s >= steps - 2);
                    boolean midPost = (s == steps / 2);
                    if (endPost || midPost) {
                        pos.set(wx, deckY + 1, wz);
                        level.setBlock(pos, pillar, 2);
                        pos.set(wx, deckY + 2, wz);
                        level.setBlock(pos, lantern, 2);
                    } else {
                        pos.set(wx, deckY + 1, wz);
                        level.setBlock(pos, wall, 2);
                    }
                }
                placed = true;
            }
        }
        return placed;
    }

    private static boolean decorateIsland(WorldGenLevel level, ChunkGenerator generator, long seed,
                                          AetherialWorldgen.Island island, int chunkX, int chunkZ) {
        boolean changed = false;

        // 1. Satellite architectural follies (Gazebos & Circular Rotundas matching the reference image!)
        switch (island.role()) {
            case GAZEBO_WEST, GAZEBO_EAST ->
                    changed |= buildGazeboPavilion(level, island, chunkX, chunkZ);
            case ROTUNDA_NW, ROTUNDA_NE ->
                    changed |= buildCircularRotunda(level, island, chunkX, chunkZ);
            default -> {}
        }

        // 2. Natural golden cherry-style tree distribution (using vanilla CherryTrunkPlacer + CherryFoliagePlacer!)
        if (island.role() != AetherialWorldgen.IslandRole.FLOATING_CRAG) {
            changed |= placeGoldenCherryGrove(level, generator, seed, island, chunkX, chunkZ);
            changed |= placeWildflowersAndLanterns(level, seed, island, chunkX, chunkZ);
        }
        return changed;
    }

    private static boolean buildGazeboPavilion(WorldGenLevel level, AetherialWorldgen.Island island,
                                               int chunkX, int chunkZ) {
        int cx = island.centerX();
        int cz = island.centerZ();
        int floorY = AetherialWorldgen.surfaceY(island, cx, cz) + 1;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        boolean placed = false;

        BlockState marble = AetherialContent.CELESTIAL_MARBLE.defaultBlockState();
        BlockState bricks = AetherialContent.CELESTIAL_MARBLE_BRICKS.defaultBlockState();
        BlockState gilded = AetherialContent.GILDED_CELESTIAL_BRICKS.defaultBlockState();
        BlockState pillar = AetherialContent.CELESTIAL_QUARTZ_PILLAR.defaultBlockState();
        BlockState chiseled = AetherialContent.CHISELED_CELESTIAL_GOLD.defaultBlockState();
        BlockState slab = AetherialContent.CELESTIAL_MARBLE_SLAB.defaultBlockState();
        BlockState lantern = AetherialContent.AETHERIAL_LANTERN.defaultBlockState();

        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                int x = cx + dx;
                int z = cz + dz;
                if (!inChunk(x, z, chunkX, chunkZ)) continue;

                int ax = Math.abs(dx);
                int az = Math.abs(dz);
                // Ground-anchored plinth
                int ground = AetherialWorldgen.surfaceY(island, x, z);
                for (int y = ground; y < floorY; y++) {
                    pos.set(x, y, z);
                    level.setBlock(pos, bricks, 2);
                }
                pos.set(x, floorY, z);
                level.setBlock(pos, (ax == 4 || az == 4) ? gilded : (dx == 0 && dz == 0 ? chiseled : marble), 2);

                // Clear interior air
                for (int dy = 1; dy <= 7; dy++) {
                    pos.set(x, floorY + dy, z);
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                }

                // 4 corner fluted columns + mid-span pillars
                boolean col = (ax == 3 && az == 3);
                if (col) {
                    for (int dy = 1; dy <= 5; dy++) {
                        pos.set(x, floorY + dy, z);
                        level.setBlock(pos, pillar, 2);
                    }
                }
                // Stepped pyramidal white-and-gold roof
                if (ax <= 4 && az <= 4 && (ax == 4 || az == 4)) {
                    pos.set(x, floorY + 6, z);
                    level.setBlock(pos, gilded, 2);
                }
                if (ax <= 3 && az <= 3) {
                    pos.set(x, floorY + 6, z);
                    level.setBlock(pos, marble, 2);
                }
                if (ax <= 2 && az <= 2) {
                    pos.set(x, floorY + 7, z);
                    level.setBlock(pos, (ax == 2 || az == 2) ? gilded : marble, 2);
                }
                if (ax <= 1 && az <= 1) {
                    pos.set(x, floorY + 8, z);
                    level.setBlock(pos, (dx == 0 && dz == 0) ? lantern : slab, 2);
                }
                if (dx == 0 && dz == 0) {
                    pos.set(x, floorY + 1, z);
                    level.setBlock(pos, chiseled, 2);
                    pos.set(x, floorY + 2, z);
                    level.setBlock(pos, lantern, 2);
                }
                placed = true;
            }
        }
        return placed;
    }

    private static boolean buildCircularRotunda(WorldGenLevel level, AetherialWorldgen.Island island,
                                                int chunkX, int chunkZ) {
        int cx = island.centerX();
        int cz = island.centerZ();
        int floorY = AetherialWorldgen.surfaceY(island, cx, cz) + 1;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        boolean placed = false;

        BlockState marble = AetherialContent.CELESTIAL_MARBLE.defaultBlockState();
        BlockState bricks = AetherialContent.CELESTIAL_MARBLE_BRICKS.defaultBlockState();
        BlockState gilded = AetherialContent.GILDED_CELESTIAL_BRICKS.defaultBlockState();
        BlockState pillar = AetherialContent.CELESTIAL_QUARTZ_PILLAR.defaultBlockState();
        BlockState chiseled = AetherialContent.CHISELED_CELESTIAL_GOLD.defaultBlockState();
        BlockState slab = AetherialContent.CELESTIAL_MARBLE_SLAB.defaultBlockState();
        BlockState lantern = AetherialContent.AETHERIAL_LANTERN.defaultBlockState();

        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -5; dz <= 5; dz++) {
                double r = Math.hypot(dx, dz);
                if (r > 5.3) continue;
                int x = cx + dx;
                int z = cz + dz;
                if (!inChunk(x, z, chunkX, chunkZ)) continue;

                int ground = AetherialWorldgen.surfaceY(island, x, z);
                for (int y = ground; y < floorY; y++) {
                    pos.set(x, y, z);
                    level.setBlock(pos, bricks, 2);
                }
                pos.set(x, floorY, z);
                level.setBlock(pos, r > 4.2 ? gilded : (r < 1.5 ? chiseled : marble), 2);

                for (int dy = 1; dy <= 9; dy++) {
                    pos.set(x, floorY + dy, z);
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                }

                // 8 circular ring columns
                boolean isCol = (Math.abs(dx) == 4 && dz == 0) || (dx == 0 && Math.abs(dz) == 4)
                        || (Math.abs(dx) == 3 && Math.abs(dz) == 3);
                if (isCol) {
                    for (int dy = 1; dy <= 5; dy++) {
                        pos.set(x, floorY + dy, z);
                        level.setBlock(pos, pillar, 2);
                    }
                }
                // Ring entablature & graceful domed tholos roof
                if (r >= 3.5 && r <= 4.8) {
                    pos.set(x, floorY + 6, z);
                    level.setBlock(pos, gilded, 2);
                }
                if (r <= 4.1) {
                    pos.set(x, floorY + 7, z);
                    level.setBlock(pos, r > 2.8 ? marble : Blocks.AIR.defaultBlockState(), 2);
                }
                if (r <= 3.1) {
                    pos.set(x, floorY + 8, z);
                    level.setBlock(pos, r > 1.8 ? gilded : marble, 2);
                }
                if (r <= 1.8) {
                    pos.set(x, floorY + 9, z);
                    level.setBlock(pos, r < 0.8 ? lantern : slab, 2);
                }
                if (dx == 0 && dz == 0) {
                    pos.set(x, floorY + 5, z);
                    level.setBlock(pos, lantern, 2);
                }
                placed = true;
            }
        }
        return placed;
    }

    /**
     * Distributes golden cherry-style trees across the island using deterministic grid jitter
     * and invokes vanilla MC 26.3's {@link CherryTrunkPlacer} + {@link CherryFoliagePlacer}
     * from the owning chunk so trees look authentically like vanilla cherry trees in Ivory & Gold.
     */
    private static boolean placeGoldenCherryGrove(WorldGenLevel level, ChunkGenerator generator, long seed,
                                                  AetherialWorldgen.Island island, int chunkX, int chunkZ) {
        int step = island.main() ? 11 : 10;
        int minCellX = Math.floorDiv(island.centerX() - island.radiusX(), step);
        int maxCellX = Math.floorDiv(island.centerX() + island.radiusX(), step);
        int minCellZ = Math.floorDiv(island.centerZ() - island.radiusZ(), step);
        int maxCellZ = Math.floorDiv(island.centerZ() + island.radiusZ(), step);

        boolean placedAny = false;
        BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();
        TreeFeature cherryTree = goldenCherryTree();

        for (int gx = minCellX; gx <= maxCellX; gx++) {
            for (int gz = minCellZ; gz <= maxCellZ; gz++) {
                long h = AetherialWorldgen.mix64(seed ^ (gx * 0x9E3779B97F4A7C15L) ^ (gz * 0xBF58476D1CE4E5B9L) ^ island.id());
                // Natural grove spacing (~65% occupancy on meadows)
                if (Long.remainderUnsigned(h, 100L) >= (island.main() ? 68L : 62L)) continue;

                int jitterX = (int) Long.remainderUnsigned(h >>> 8, Math.max(1, step - 3));
                int jitterZ = (int) Long.remainderUnsigned(h >>> 16, Math.max(1, step - 3));
                int tx = gx * step + 1 + jitterX;
                int tz = gz * step + 1 + jitterZ;

                // Place each tree strictly from the chunk that owns its trunk origin!
                if (!inChunk(tx, tz, chunkX, chunkZ)) continue;

                // Keep generous clearance from cliff edges, Colossal Temple, pavilions, and lagoon
                double norm = AetherialWorldgen.normalizedIslandDistance(island, tx, tz);
                if (norm > 0.65) continue;
                if (AetherialWorldgen.normalizedIslandDistance(island, tx + 5, tz) > 0.95
                        || AetherialWorldgen.normalizedIslandDistance(island, tx - 5, tz) > 0.95
                        || AetherialWorldgen.normalizedIslandDistance(island, tx, tz + 5) > 0.95
                        || AetherialWorldgen.normalizedIslandDistance(island, tx, tz - 5) > 0.95) {
                    continue;
                }
                if (island.main()) {
                    if (AetherialWorldgen.isInsideTempleFootprint(seed, tx, tz, 6)) continue;
                    // Keep clear of giant 3x lagoon & south bridge approach
                    double ldx = (tx - island.centerX()) / 46.0;
                    double ldz = (tz - (island.centerZ() + AetherialWorldgen.LAGOON_CENTER_DZ)) / 32.0;
                    if (ldx * ldx + ldz * ldz < 1.0) continue;
                    if (Math.abs(tx - island.centerX()) <= 9 && tz > island.centerZ() + 40) continue;
                } else if (island.role() == AetherialWorldgen.IslandRole.GAZEBO_WEST
                        || island.role() == AetherialWorldgen.IslandRole.GAZEBO_EAST
                        || island.role() == AetherialWorldgen.IslandRole.ROTUNDA_NW
                        || island.role() == AetherialWorldgen.IslandRole.ROTUNDA_NE
                        || island.role() == AetherialWorldgen.IslandRole.SPRING_SE) {
                    if (Math.hypot(tx - island.centerX(), tz - island.centerZ()) < 8.5) continue;
                }

                int groundY = AetherialWorldgen.surfaceY(island, tx, tz);
                probe.set(tx, groundY, tz);
                if (!level.getBlockState(probe).is(AetherialContent.SERAPHIC_GRASS_BLOCK)) continue;
                if (!level.getBlockState(probe.above()).isAir()) continue;

                RandomSource treeRng = RandomSource.create(AetherialWorldgen.mix64(h ^ 0x243F6A8885A308D3L));
                if (cherryTree.place(level, generator, treeRng, probe.above().immutable())) {
                    placedAny = true;
                }
            }
        }
        return placedAny;
    }

    private static boolean placeWildflowersAndLanterns(WorldGenLevel level, long seed,
                                                       AetherialWorldgen.Island island,
                                                       int chunkX, int chunkZ) {
        int minX = chunkX << 4;
        int minZ = chunkZ << 4;
        boolean placed = false;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

        for (int x = minX; x < minX + 16; x++) {
            for (int z = minZ; z < minZ + 16; z++) {
                double norm = AetherialWorldgen.normalizedIslandDistance(island, x, z);
                if (norm > 0.86) continue;
                if (island.main() && AetherialWorldgen.isInsideTempleFootprint(seed, x, z, 2)) continue;

                long h = AetherialWorldgen.mix64(seed ^ (x * 73856093L) ^ (z * 19349663L) ^ 0x1A2B3C4DL);
                int roll = (int) Long.remainderUnsigned(h, 100L);
                if (roll >= 16) continue;

                int groundY = AetherialWorldgen.surfaceY(island, x, z);
                pos.set(x, groundY, z);
                if (!level.getBlockState(pos).is(AetherialContent.SERAPHIC_GRASS_BLOCK)) continue;
                pos.set(x, groundY + 1, z);
                if (!level.getBlockState(pos).isAir()) continue;

                BlockState plant = switch (roll) {
                    case 0, 1, 2 -> Blocks.DANDELION.defaultBlockState();
                    case 3, 4 -> Blocks.OXEYE_DAISY.defaultBlockState();
                    case 5 -> Blocks.WHITE_TULIP.defaultBlockState();
                    case 6 -> Blocks.AZURE_BLUET.defaultBlockState();
                    default -> Blocks.SHORT_GRASS.defaultBlockState();
                };
                level.setBlock(pos, plant, 2);
                placed = true;
            }
        }
        return placed;
    }

    private static boolean isTempleBlock(BlockState state) {
        return !state.isAir() && (AetherialContent.isTempleArchitecture(state.getBlock())
                || state.is(Blocks.GOLD_BLOCK)
                || state.is(Blocks.SEA_LANTERN)
                || state.is(Blocks.CHEST)
                || state.is(Blocks.LECTERN)
                || state.is(Blocks.BOOKSHELF)
                || state.is(AetherialContent.PRISMATIC_WATER_BLOCK)
                || state.is(Blocks.WATER));
    }

    private static double wrapAngle(double radians) {
        while (radians > Math.PI) radians -= Math.PI * 2.0;
        while (radians < -Math.PI) radians += Math.PI * 2.0;
        return radians;
    }

    private static boolean inChunk(int x, int z, int chunkX, int chunkZ) {
        return (x >> 4) == chunkX && (z >> 4) == chunkZ;
    }
}
