package com.github.ob_yekt.simpleskills.aetherial;

import com.github.ob_yekt.simpleskills.Simpleskills;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;

/**
 * Deterministic archipelago layout, terrain elevation model, bridge geometry,
 * temple anchoring, and open-top Refractor veil envelope for the Aetherial Sanctuary.
 */
public final class AetherialWorldgen {
    public static final int MIN_Y = 176;
    public static final int MAX_Y = 318;
    public static final int VEIL_FLOOR_Y = 176;
    public static final int VEIL_TOP_Y = 316;
    public static final int VEIL_RX = 285;
    public static final int VEIL_RZ = 275;

    // 3x Main island & Giant Colosseum Temple anchor constants
    public static final int MAIN_RADIUS_X = 148;
    public static final int MAIN_RADIUS_Z = 142;
    public static final int MAIN_BASE_Y = 214;
    public static final int TEMPLE_OFFSET_Z = -12;
    public static final int TEMPLE_BASE_Y = 218;
    public static final int TEMPLE_HALF_X = 54;
    public static final int TEMPLE_MIN_DZ = -54;
    public static final int TEMPLE_MAX_DZ = 64;
    public static final int COLOSSEUM_OUTER_RADIUS = 48;
    public static final int COLOSSEUM_ARENA_RADIUS = 33;

    // Sky Boss Arena (150x150 Refractor box floating high above the Colosseum)
    public static final int BOSS_ARENA_FLOOR_Y = 250;
    public static final int BOSS_ARENA_HALF = 75;
    public static final int BOSS_ARENA_WALL_HEIGHT = 60;

    // Giant South reflecting Prismatic lagoon on the main island
    public static final int LAGOON_CENTER_DZ = 78;
    public static final int LAGOON_WATER_Y = 212;

    private static final ResourceKey<PlacedFeature> SANCTUARY = placed("aetherial_sanctuary");
    private static final ResourceKey<PlacedFeature> BIOME_PAINT = placed("aetherial_biome_painter");

    public static final ResourceKey<Biome> AETHERIAL_SANCTUARY_BIOME = ResourceKey.create(
            Registries.BIOME, Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "aetherial_sanctuary"));

    private static boolean registered;

    // Single-entry lock-free cache for fast per-chunk queries on the active world seed
    private static volatile SanctuaryLayout cachedLayout;

    private AetherialWorldgen() {}

    public enum IslandRole {
        MAIN,
        GAZEBO_WEST,
        GAZEBO_EAST,
        ROTUNDA_NW,
        ROTUNDA_NE,
        GROVE_SW,
        SPRING_SE,
        FLOATING_CRAG
    }

    public record Island(
            int id,
            int centerX,
            int centerZ,
            int radiusX,
            int radiusZ,
            int topY,
            int depth,
            IslandRole role,
            double phaseA,
            double phaseB,
            boolean hasWaterfall,
            double waterfallAngle
    ) {
        public boolean main() {
            return role == IslandRole.MAIN;
        }
    }

    public record Bridge(
            int x1, int y1, int z1,
            int x2, int y2, int z2,
            int halfWidth,
            int archRise
    ) {
        public int minX() { return Math.min(x1, x2) - halfWidth - 3; }
        public int maxX() { return Math.max(x1, x2) + halfWidth + 3; }
        public int minZ() { return Math.min(z1, z2) - halfWidth - 3; }
        public int maxZ() { return Math.max(z1, z2) + halfWidth + 3; }
    }

    public record SanctuaryLayout(
            long seed,
            int centerX,
            int centerZ,
            List<Island> islands,
            List<Bridge> bridges
    ) {}

    public static synchronized void register() {
        if (registered) return;
        registered = true;
        AetherialBiomePainterFeature.registerType();
        AetherialSanctuaryFeature.registerType();
        AetherialTempleStructure.register();
        BiomeModifications.addFeature(BiomeSelectors.foundInOverworld(),
                GenerationStep.Decoration.VEGETAL_DECORATION, BIOME_PAINT);
        BiomeModifications.addFeature(BiomeSelectors.foundInOverworld(),
                GenerationStep.Decoration.VEGETAL_DECORATION, SANCTUARY);
        Simpleskills.LOGGER.info("Registered Aetherial Sanctuary archipelago, trees, and Colossal Temple worldgen.");
    }

    public static SanctuaryLayout layout(long seed) {
        SanctuaryLayout cached = cachedLayout;
        if (cached != null && cached.seed() == seed) return cached;

        long h = mix64(seed ^ 0x41E7A3C9D2B5016DL);
        double angle = (Long.remainderUnsigned(h, 1_000_000L) / 1_000_000.0) * Math.PI * 2.0;
        int distance = 900 + (int) Long.remainderUnsigned(mix64(h + 0x9E3779B97F4A7C15L), 1_601L);
        int cx = (int) Math.round(Math.cos(angle) * distance);
        int cz = (int) Math.round(Math.sin(angle) * distance);

        List<Island> list = new ArrayList<>(13);
        // 0: 3x Grand Central Sanctuary Island (crowned by the Giant Colosseum Temple)
        list.add(makeIsland(seed, 0, cx, cz, MAIN_RADIUS_X, MAIN_RADIUS_Z, MAIN_BASE_Y, 34,
                IslandRole.MAIN, true, Math.PI * 0.5));

        // 1..6: Grand architectural & lush satellite islands (scaled ~3x around the central isle)
        list.add(makeIsland(seed, 1, cx - 186, cz + 14, 46, 42, 213, 24,
                IslandRole.GAZEBO_WEST, true, Math.PI * 0.85));
        list.add(makeIsland(seed, 2, cx + 184, cz - 8, 46, 40, 214, 24,
                IslandRole.GAZEBO_EAST, true, -Math.PI * 0.15));
        list.add(makeIsland(seed, 3, cx - 152, cz - 122, 40, 38, 218, 22,
                IslandRole.ROTUNDA_NW, true, Math.PI * 0.72));
        list.add(makeIsland(seed, 4, cx + 152, cz - 118, 40, 38, 219, 22,
                IslandRole.ROTUNDA_NE, true, Math.PI * 0.25));
        list.add(makeIsland(seed, 5, cx - 122, cz + 136, 44, 38, 211, 21,
                IslandRole.GROVE_SW, false, 0.0));
        list.add(makeIsland(seed, 6, cx + 122, cz + 132, 42, 38, 212, 21,
                IslandRole.SPRING_SE, true, Math.PI * 0.35));

        // 7..12: Drifting sky crags & miniature floating rock formations
        list.add(makeIsland(seed, 7, cx - 218, cz - 68, 16, 14, 222, 15, IslandRole.FLOATING_CRAG, false, 0.0));
        list.add(makeIsland(seed, 8, cx + 218, cz + 62, 16, 15, 220, 15, IslandRole.FLOATING_CRAG, false, 0.0));
        list.add(makeIsland(seed, 9, cx - 12, cz - 192, 18, 14, 224, 15, IslandRole.FLOATING_CRAG, false, 0.0));
        list.add(makeIsland(seed, 10, cx + 16, cz + 190, 16, 14, 206, 14, IslandRole.FLOATING_CRAG, false, 0.0));
        list.add(makeIsland(seed, 11, cx + 206, cz - 72, 14, 14, 210, 13, IslandRole.FLOATING_CRAG, false, 0.0));
        list.add(makeIsland(seed, 12, cx - 196, cz + 96, 14, 15, 206, 13, IslandRole.FLOATING_CRAG, false, 0.0));

        // 7 grand white-and-gold arched bridges dynamically anchored to exact island surface elevations
        Island mainIsle = list.get(0);
        Island westIsle = list.get(1);
        Island eastIsle = list.get(2);
        Island nwIsle = list.get(3);
        Island neIsle = list.get(4);
        Island swIsle = list.get(5);
        Island seIsle = list.get(6);

        List<Bridge> bridges = List.of(
                // Central lagoon ceremonial bridge approaching the Giant Colosseum arrival plaza
                new Bridge(cx, Math.max(213, surfaceY(mainIsle, cx, cz + 108)), cz + 108, cx, 214, cz + 52, 3, 5),
                // West Sanctuary Isle bridge
                anchoredBridge(mainIsle, cx - 124, cz + 10, westIsle, cx - 152, cz + 12, 3, 6),
                // East Overlook Isle bridge
                anchoredBridge(mainIsle, cx + 124, cz - 4, eastIsle, cx + 150, cz - 6, 3, 6),
                // NW Rotunda high sky-bridge
                anchoredBridge(mainIsle, cx - 96, cz - 76, nwIsle, cx - 128, cz - 102, 3, 6),
                // NE Rotunda high sky-bridge
                anchoredBridge(mainIsle, cx + 96, cz - 74, neIsle, cx + 128, cz - 98, 3, 6),
                // SW Orchard bridge
                anchoredBridge(mainIsle, cx - 76, cz + 94, swIsle, cx - 104, cz + 116, 3, 5),
                // SE Spring Isle bridge
                anchoredBridge(mainIsle, cx + 76, cz + 92, seIsle, cx + 104, cz + 112, 3, 5)
        );

        SanctuaryLayout built = new SanctuaryLayout(seed, cx, cz, List.copyOf(list), bridges);
        cachedLayout = built;
        return built;
    }

    private static Bridge anchoredBridge(Island a, int x1, int z1, Island b, int x2, int z2,
                                         int halfWidth, int archRise) {
        return new Bridge(x1, surfaceY(a, x1, z1), z1, x2, surfaceY(b, x2, z2), z2, halfWidth, archRise);
    }

    private static Island makeIsland(long seed, int id, int x, int z, int rx, int rz,
                                     int topY, int depth, IslandRole role,
                                     boolean hasWaterfall, double waterfallAngle) {
        long m = mix64(seed ^ (id * 0x9E3779B97F4A7C15L) ^ 0x517CC1B727220A95L);
        double phaseA = (Long.remainderUnsigned(m, 10000L) / 10000.0) * Math.PI * 2.0;
        double phaseB = (Long.remainderUnsigned(mix64(m), 10000L) / 10000.0) * Math.PI * 2.0;
        return new Island(id, x, z, rx, rz, topY, depth, role, phaseA, phaseB, hasWaterfall, waterfallAngle);
    }

    public static List<Island> islands(long seed) {
        return layout(seed).islands();
    }

    public static Island mainIsland(long seed) {
        return layout(seed).islands().getFirst();
    }

    /** Exact anchor center of the Colossal Aetherial Temple on the main island acropolis. */
    public static BlockPos templeCenter(long seed) {
        Island main = mainIsland(seed);
        return new BlockPos(main.centerX(), TEMPLE_BASE_Y, main.centerZ() + TEMPLE_OFFSET_Z);
    }

    /** Discovery coordinate shown in the final Abyss Lore page: grand arrival plaza before the Colosseum stairs. */
    public static BlockPos discoveryPosition(long seed) {
        Island main = mainIsland(seed);
        int x = main.centerX();
        int z = main.centerZ() + 54;
        return new BlockPos(x, Math.max(MAIN_BASE_Y, surfaceY(main, x, z) + 1), z);
    }

    /**
     * Normalized radial distance (< 1.0 = inside island) using multi-harmonic lobed coastlines
     * so every sky island has a dramatic organic silhouette rather than a plain oval.
     */
    public static double normalizedIslandDistance(Island island, int x, int z) {
        double dx = (x - island.centerX()) / (double) island.radiusX();
        double dz = (z - island.centerZ()) / (double) island.radiusZ();
        double dist = Math.hypot(dx, dz);
        if (dist < 1e-4) return 0.0;
        double theta = Math.atan2(dz, dx);
        double lobeAmp = island.main() ? 0.11 : (island.role() == IslandRole.FLOATING_CRAG ? 0.18 : 0.14);
        double coastScale = 1.0
                + lobeAmp * Math.sin(theta * 3.0 + island.phaseA())
                + (lobeAmp * 0.55) * Math.cos(theta * 5.0 + island.phaseB())
                + (lobeAmp * 0.30) * Math.sin(theta * 7.0 - island.phaseA());
        return dist / coastScale;
    }

    /**
     * Deterministic surface elevation for each island:
     * main island gently steps up to the Temple acropolis plateau in the north-center
     * and dips into a crystalline reflecting lagoon on the south flank.
     */
    public static int surfaceY(Island island, int x, int z) {
        int dx = x - island.centerX();
        int dz = z - island.centerZ();

        double gentleWaves = Math.sin(dx * 0.11 + island.phaseA()) * 1.15
                + Math.cos(dz * 0.13 + island.phaseB()) * 1.15
                + Math.sin((dx + dz) * 0.07) * 0.7;

        if (!island.main()) {
            double norm = normalizedIslandDistance(island, x, z);
            // Flatten small crown slightly for satellite pavilions/rotundas
            double crownLift = norm < 0.45 ? (1.0 - norm / 0.45) * 1.2 : 0.0;
            double rimDrop = norm > 0.78 ? ((norm - 0.78) / 0.22) * 1.8 : 0.0;
            return island.topY() + (int) Math.round(gentleWaves * 0.65 + crownLift - rimDrop);
        }

        // Main island: elevated acropolis plateau for the Giant Colosseum + terraced flanks + giant southern lagoon
        double tdx = (x - island.centerX()) / 56.0;
        double tdz = (z - (island.centerZ() + TEMPLE_OFFSET_Z)) / 56.0;
        double templeDist = Math.hypot(tdx, tdz);
        double acropolisBlend = smoothstep(1.30, 0.85, templeDist);

        double baseElevation = island.topY() + gentleWaves;
        double sculpted = Mth.lerp(acropolisBlend, baseElevation, TEMPLE_BASE_Y);

        // Giant southern reflecting Prismatic lagoon basin (between main rim and Colosseum approach)
        double ldx = dx / 42.0;
        double ldz = (dz - LAGOON_CENTER_DZ) / 28.0;
        double lagoonDist = Math.hypot(ldx, ldz);
        if (lagoonDist < 1.15 && acropolisBlend < 0.35) {
            double basin = smoothstep(1.15, 0.55, lagoonDist);
            sculpted = Mth.lerp(basin, sculpted, LAGOON_WATER_Y - 4.0);
        }

        // Gentle taper near the outermost cliff lip
        double norm = normalizedIslandDistance(island, x, z);
        if (norm > 0.86) {
            sculpted -= ((norm - 0.86) / 0.14) * 2.0;
        }
        return (int) Math.round(sculpted);
    }

    /** Sculpted craggy rock keel with dramatic hanging stalactite ribs underneath each island. */
    public static int bottomY(Island island, int x, int z, int topY, double normDist) {
        double clamped = Mth.clamp(normDist, 0.0, 1.0);
        // Sharp convex taper + craggy hanging spires
        double core = Math.pow(1.0 - clamped * clamped, 0.68);
        double spireA = Math.sin(x * 0.27 + island.phaseA()) * Math.cos(z * 0.29 + island.phaseB());
        double spireB = Math.sin((x * 0.19 - z * 0.23) + island.phaseB());
        double crag = (0.76 + 0.24 * Math.max(0.0, spireA * 0.65 + spireB * 0.35))
                + (spireA > 0.55 && clamped < 0.65 ? 0.22 * (1.0 - clamped) : 0.0);
        int thickness = 3 + (int) Math.round(island.depth() * core * crag);
        return Math.max(VEIL_FLOOR_Y + 3, topY - thickness);
    }

    /** True if (x, z) sits inside or immediately around the Giant Colosseum Temple's main footprint. */
    public static boolean isInsideTempleFootprint(long seed, int x, int z, int margin) {
        BlockPos tc = templeCenter(seed);
        int dx = x - tc.getX();
        int dz = z - tc.getZ();
        return dx >= -(TEMPLE_HALF_X + margin) && dx <= (TEMPLE_HALF_X + margin)
                && dz >= (TEMPLE_MIN_DZ - margin) && dz <= (TEMPLE_MAX_DZ + margin);
    }

    /** True if a player/entity is inside the Colosseum safe sanctuary (Harpies & Wisps will not attack). */
    public static boolean isInsideColosseum(long seed, double x, double y, double z) {
        if (y < TEMPLE_BASE_Y - 4 || y > BOSS_ARENA_FLOOR_Y - 2) return false;
        BlockPos tc = templeCenter(seed);
        double dx = x - (tc.getX() + 0.5D);
        double dz = z - (tc.getZ() + 0.5D);
        double r = COLOSSEUM_OUTER_RADIUS + 4.0D;
        return dx * dx + dz * dz <= r * r;
    }

    /** True inside the horizontal ellipse covered by the Sanctuary biome & open-top Refractor veil. */
    public static boolean isIslandClusterXZ(int x, int z, long seed) {
        SanctuaryLayout layout = layout(seed);
        double dx = (x - layout.centerX()) / (double) (VEIL_RX + 4);
        double dz = (z - layout.centerZ()) / (double) (VEIL_RZ + 4);
        return dx * dx + dz * dz <= 1.0;
    }

    /** Normalized distance (<= 1.0 inside) relative to the Sanctuary's open-top Refractor veil cup. */
    public static double veilNormalizedDist(int x, int z, long seed) {
        SanctuaryLayout layout = layout(seed);
        double dx = (x - layout.centerX()) / (double) VEIL_RX;
        double dz = (z - layout.centerZ()) / (double) VEIL_RZ;
        return Math.hypot(dx, dz);
    }

    public static boolean isSkyY(int y) {
        return y >= MIN_Y && y <= MAX_Y;
    }

    public static boolean isOverworld(LevelAccessor level) {
        if (level instanceof ServerLevel serverLevel) return Level.OVERWORLD.equals(serverLevel.dimension());
        if (level instanceof ServerLevelAccessor accessor) {
            return Level.OVERWORLD.equals(accessor.getLevel().dimension());
        }
        return level instanceof Level world && Level.OVERWORLD.equals(world.dimension());
    }

    private static double smoothstep(double edge0, double edge1, double x) {
        double t = Mth.clamp((x - edge0) / (edge1 - edge0), 0.0, 1.0);
        return t * t * (3.0 - 2.0 * t);
    }

    private static ResourceKey<PlacedFeature> placed(String path) {
        return ResourceKey.create(Registries.PLACED_FEATURE,
                Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, path));
    }

    public static long mix64(long value) {
        value = (value ^ (value >>> 30)) * 0xBF58476D1CE4E5B9L;
        value = (value ^ (value >>> 27)) * 0x94D049BB133111EBL;
        return value ^ (value >>> 31);
    }
}
