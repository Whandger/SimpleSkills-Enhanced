package com.github.ob_yekt.simpleskills.abyss;

import com.github.ob_yekt.simpleskills.prayer.PrayerAbility;
import com.github.ob_yekt.simpleskills.prayer.PrayerVisualEffects;
import com.mojang.math.Transformation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Brightness;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The Fallen King's awakening magic over his throne hall, driven by the castle's own blueprint
 * ({@link AbyssalCastlePiece#planThroneHall}): the same seed that ruined the hall tells exactly
 * which blocks belong to the castle, which ones fell and where every one of them came from.
 *
 * <ol>
 *   <li><b>Purge</b>: a wave expanding from the King breaks every Abyss block (terrain, crystals,
 *       ores) that grew inside the hall and is not part of the castle. Castle blocks, fallen
 *       castle rubble and anything of unknown origin are never touched.</li>
 *   <li><b>Rebuild</b>: every missing castle block, highest first (spire, roof, chandeliers,
 *       then lower parts), is restored by a real fallen fragment of that hall: the rubble block
 *       is lifted from the floor, wrapped in void energy, flown along a route checked block by
 *       block (straight through the open hall, or up through the breach and over the roof, never
 *       through walls, roofs or cells already rebuilt or about to be) and reforged into the
 *       design block as it slots in. Only when no fragment is left (or none can reach a cell) is
 *       that single block forged from energy at its place.</li>
 *   <li><b>Cleanup</b>: unused rubble rises and is absorbed by the King, so nothing is left lying
 *       on the arena floor.</li>
 * </ol>
 *
 * <p>Every phase reports completion from its real state. Flights are block displays moved by
 * waypoints with client-side interpolation (a handful of packets per fragment), launched in
 * bounded waves; route checks share a per-tick budget.</p>
 */
final class AbyssalThroneHallRestoration {
    /** Hall interior relative to the castle center. */
    private static final int IN_X = 15;
    private static final int IN_Z_MIN = -25;
    private static final int IN_Z_MAX = 35;
    private static final int IN_Y_MAX = 46;
    /** Flight lane above the nave ridge (dy = 47). */
    private static final int LANE_DY = 50;

    private static final int MAX_FLIGHTS = 300;
    private static final int MAX_DEBRIS = 60;
    private static final int RUBBLE_LAUNCHES_PER_TICK = 35;
    private static final int FORGED_PER_TICK = 100;
    private static final int ABSORB_PER_TICK = 35;
    private static final int PURGE_PER_TICK = 350;
    private static final int ROUTE_SAMPLE_BUDGET = 28000;
    private static final int SOURCE_RETRY_TICKS = 16;
    private static final double PURGE_SPEED = 3.2D;
    private static final int PURGE_MIN_TICKS = 6;

    private static final int KIND_BUILD = 0;
    private static final int KIND_ABSORB = 1;
    private static final int KIND_DEBRIS = 2;

    private static final DustParticleOptions VOID_DUST = new DustParticleOptions(0x9B3CFF, 1.1F);
    private static final DustParticleOptions VOID_DUST_BRIGHT = new DustParticleOptions(0xE3B8FF, 0.8F);

    private static final Map<Long, AbyssalCastlePiece.ThroneHallPlan> PLAN_CACHE = new HashMap<>();

    private final AbyssalFallenKingEntity king;
    private final BlockPos center;
    @Nullable
    private final AbyssalCastlePiece.ThroneHallPlan plan;

    private final List<BlockPos> foreign = new ArrayList<>();
    private Vec3 purgeOrigin = Vec3.ZERO;
    private double purgeRadius = 0.0D;
    private int purgeTicks = 0;

    private final List<BlockPos> targets = new ArrayList<>();
    private int targetCursor = 0;
    private final List<BlockPos> sources = new ArrayList<>();
    private final Map<BlockPos, Long> sourceRetryAt = new HashMap<>();
    /** Cells that in-flight fragments are about to fill: routes must avoid them. */
    private final Set<Long> reserved = new HashSet<>();
    private final List<Flight> flights = new ArrayList<>();
    private int debrisCount = 0;
    private int totalTargets = 0;
    private int doneTargets = 0;
    private int routeBudget = 0;
    private int soundsThisTick = 0;
    private boolean rebuildStarted = false;
    /** Reforged blocks whose cell someone is standing in: placed as soon as it is clear. */
    private final Map<BlockPos, BlockState> waiting = new HashMap<>();
    private final Map<BlockPos, Integer> waitingTicks = new HashMap<>();
    /** Per-tick cache of route cell checks (cleared after the tick's placements). */
    private final Map<Long, Boolean> solidCache = new HashMap<>();

    private static final class Flight {
        final Display.BlockDisplay display;
        final Vec3[] points;
        final int[] durations;
        final Transformation[] poses;
        final int kind;
        @Nullable final BlockPos target;
        @Nullable final BlockState finalState;
        int segment = 0;
        long segmentEnd;

        Flight(Display.BlockDisplay display, Vec3[] points, int[] durations, Transformation[] poses, int kind,
               @Nullable BlockPos target, @Nullable BlockState finalState) {
            this.display = display;
            this.points = points;
            this.durations = durations;
            this.poses = poses;
            this.kind = kind;
            this.target = target;
            this.finalState = finalState;
        }

        Vec3 approximatePosition(long now) {
            if (this.segment <= 0) return this.points[0];
            Vec3 from = this.points[this.segment - 1];
            Vec3 to = this.points[this.segment];
            int dur = Math.max(1, this.durations[this.segment]);
            double t = 1.0D - Math.max(0L, this.segmentEnd - now) / (double) dur;
            return from.lerp(to, Math.max(0.0D, Math.min(1.0D, t)));
        }
    }

    AbyssalThroneHallRestoration(AbyssalFallenKingEntity king, BlockPos center, @Nullable Long seed) {
        this.king = king;
        this.center = center;
        this.plan = seed == null ? null : planFor(center, seed);
    }

    boolean hasBlueprint() {
        return this.plan != null;
    }

    /** Every missing block has been launched toward its slot (some may still be in the air). */
    boolean allLaunched() {
        return this.rebuildStarted && this.targetCursor >= this.targets.size();
    }

    /** A slot a fragment in flight (or waiting for a player to step out) will fill. */
    boolean isPendingCell(BlockPos pos) {
        return this.reserved.contains(pos.asLong()) || this.waiting.containsKey(pos);
    }

    /** 0..1 progress of the rebuild, for the King's energy intensity. */
    float rebuildProgress() {
        return this.totalTargets == 0 ? 1.0F : Math.min(1.0F, this.doneTargets / (float) this.totalTargets);
    }

    // ------------------------------------------------------------------------------------------
    // Phase 1: purge of the Abyss growth inside the hall
    // ------------------------------------------------------------------------------------------

    /** True for a cell the rebuild will restore (a non-air block of the castle's design). */
    boolean isRebuildCell(BlockPos pos) {
        if (this.plan == null) return false;
        BlockState design = this.plan.intact().get(pos);
        return design != null && !design.isAir();
    }

    /** True when the box overlaps a design block (the King must never hover where one will be). */
    boolean overlapsDesign(net.minecraft.world.phys.AABB box) {
        if (this.plan == null) return false;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = (int) Math.floor(box.minX); x <= (int) Math.floor(box.maxX - 1.0E-4D); x++) {
            for (int y = (int) Math.floor(box.minY); y <= (int) Math.floor(box.maxY - 1.0E-4D); y++) {
                for (int z = (int) Math.floor(box.minZ); z <= (int) Math.floor(box.maxZ - 1.0E-4D); z++) {
                    if (isRebuildCell(pos.set(x, y, z))) return true;
                }
            }
        }
        return false;
    }

    void beginPurge(ServerLevel level, Vec3 origin, Set<BlockPos> protectedCells) {
        this.purgeOrigin = origin;
        this.purgeRadius = 0.0D;
        this.purgeTicks = 0;
        this.foreign.clear();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dy = 1; dy <= IN_Y_MAX; dy++) {
            int halfX = dy < 30 ? IN_X : Math.min(IN_X, 15 - (dy - 30));
            if (halfX < 0) continue;
            for (int dx = -halfX; dx <= halfX; dx++) {
                for (int dz = IN_Z_MIN; dz <= IN_Z_MAX; dz++) {
                    pos.set(this.center.getX() + dx, this.center.getY() + dy, this.center.getZ() + dz);
                    if (!level.isLoaded(pos)) continue;
                    BlockState state = level.getBlockState(pos);
                    if (state.isAir() || !isAbyssGrowth(state)) continue;
                    BlockPos immutable = pos.immutable();
                    if (protectedCells.contains(immutable)) continue;
                    if (isForeign(level, this.plan, immutable, state)) this.foreign.add(immutable);
                }
            }
        }
        this.foreign.sort(Comparator.comparingDouble(p -> Vec3.atCenterOf(p).distanceToSqr(origin)));
    }

    /** Advances the purge wave; true once every intruding block is gone and its debris has landed. */
    boolean tickPurge(ServerLevel level) {
        long now = level.getGameTime();
        this.soundsThisTick = 0;
        this.purgeTicks++;
        this.purgeRadius += PURGE_SPEED;
        int broken = 0;
        RandomSource random = this.king.getRandom();
        Iterator<BlockPos> it = this.foreign.iterator();
        while (it.hasNext() && broken < PURGE_PER_TICK) {
            BlockPos pos = it.next();
            Vec3 c = Vec3.atCenterOf(pos);
            if (c.distanceTo(this.purgeOrigin) > this.purgeRadius) break;
            it.remove();
            if (!level.isLoaded(pos)) continue;
            BlockState state = level.getBlockState(pos);
            if (state.isAir() || !isAbyssGrowth(state)) continue;
            // Clients only: no neighbour cascade (falling gravel, dripstone) across the whole hall.
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            broken++;
            if (broken % 6 == 0) {
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), c.x, c.y, c.z,
                        4, 0.35D, 0.35D, 0.35D, 0.12D);
            }
            if (broken % 9 == 0) {
                level.sendParticles(ParticleTypes.REVERSE_PORTAL, c.x, c.y, c.z, 4, 0.3D, 0.3D, 0.3D, 0.08D);
            }
            if (this.debrisCount < MAX_DEBRIS && random.nextInt(3) == 0) {
                launchDebris(level, pos, state, now, random);
            }
            if (this.soundsThisTick < 2 && random.nextInt(6) == 0) {
                this.soundsThisTick++;
                level.playSound(null, pos, SoundEvents.DEEPSLATE_BREAK, SoundSource.BLOCKS, 1.4F,
                        0.6F + random.nextFloat() * 0.3F);
            }
        }
        tickFlights(level, now);
        return this.foreign.isEmpty() && this.debrisCount == 0 && this.purgeTicks >= PURGE_MIN_TICKS;
    }

    /** A broken intruder block is hurled outward by the blast and crumbles away. */
    private void launchDebris(ServerLevel level, BlockPos pos, BlockState state, long now, RandomSource random) {
        Vec3 c = Vec3.atCenterOf(pos);
        Vec3 out = c.subtract(this.purgeOrigin);
        out = new Vec3(out.x, 0.0D, out.z);
        out = out.lengthSqr() < 1.0E-4D ? new Vec3(1.0D, 0.0D, 0.0D) : out.normalize();
        double push = 2.5D + random.nextDouble() * 2.5D;
        Vec3 p1 = c.add(out.scale(push)).add(0.0D, 1.5D + random.nextDouble() * 2.0D, 0.0D);
        Vec3 p2 = c.add(out.scale(push * 1.8D)).add(0.0D, -0.5D, 0.0D);
        Vec3[] points = {c, p1, p2};
        int[] durations = {0, 7, 9};
        Transformation[] poses = {
                pose(randomRotation(random, 0.0F), 1.0F),
                pose(randomRotation(random, 2.2F), 0.75F),
                pose(randomRotation(random, 4.4F), 0.05F)
        };
        spawnFlight(level, state, points, durations, poses, KIND_DEBRIS, null, null, now);
        this.debrisCount++;
    }

    // ------------------------------------------------------------------------------------------
    // Phase 2: rebuild from the castle's own fragments
    // ------------------------------------------------------------------------------------------

    /** Compares the blueprint with the world: what is missing, and which fallen fragments remain. */
    void beginRebuild(ServerLevel level) {
        this.rebuildStarted = true;
        this.targets.clear();
        this.sources.clear();
        this.targetCursor = 0;
        this.doneTargets = 0;
        if (this.plan == null) {
            this.totalTargets = 0;
            return;
        }
        for (Map.Entry<BlockPos, BlockState> e : this.plan.rubble().entrySet()) {
            BlockPos pos = e.getKey();
            if (!level.isLoaded(pos)) continue;
            if (level.getBlockState(pos).is(e.getValue().getBlock())) this.sources.add(pos);
        }
        Set<BlockPos> sourceSet = new HashSet<>(this.sources);
        for (Map.Entry<BlockPos, BlockState> e : this.plan.intact().entrySet()) {
            BlockState design = e.getValue();
            if (design.isAir()) continue;
            BlockPos pos = e.getKey();
            if (!level.isLoaded(pos)) continue;
            BlockState world = level.getBlockState(pos);
            if (world.is(design.getBlock())) continue;
            if (isFree(world) || sourceSet.contains(pos)) this.targets.add(pos);
        }
        // Top-down: spire and roof first, then the rest; inside a layer, sweep along the nave.
        this.targets.sort(Comparator.<BlockPos>comparingInt(p -> -p.getY())
                .thenComparingInt(p -> Math.abs(p.getX() - this.center.getX()))
                .thenComparingInt(BlockPos::getZ));
        this.totalTargets = this.targets.size();
    }

    /** True once the hall is whole again, no fragment is in the air and no rubble is left. */
    boolean tickRebuild(ServerLevel level) {
        long now = level.getGameTime();
        this.routeBudget = ROUTE_SAMPLE_BUDGET;
        this.soundsThisTick = 0;
        tickFlights(level, now);
        this.solidCache.clear();
        if (!this.rebuildStarted) beginRebuild(level);
        tickWaiting(level);

        int rubbleLaunches = 0;
        int forged = 0;
        while (this.targetCursor < this.targets.size()
                && this.flights.size() < MAX_FLIGHTS && this.routeBudget > 0) {
            BlockPos target = this.targets.get(this.targetCursor);
            BlockState design = this.plan.intact().get(target);
            BlockState world = level.getBlockState(target);

            // The cell is buried under its own fallen rubble: that fragment rises and resettles reforged.
            BlockState fallen = this.plan.rubble().get(target);
            if (fallen != null && world.is(fallen.getBlock())) {
                if (rubbleLaunches >= RUBBLE_LAUNCHES_PER_TICK) break;
                this.sources.remove(target);
                launchResettle(level, target, world, design, now);
                rubbleLaunches++;
                this.targetCursor++;
                continue;
            }
            if (!isFree(world) || world.is(design.getBlock())) {
                this.targetCursor++;
                this.doneTargets++;
                continue;
            }

            boolean rubbleLeft = hasUsableSource(now);
            if (rubbleLeft) {
                if (rubbleLaunches >= RUBBLE_LAUNCHES_PER_TICK) break;
                if (launchFromRubble(level, target, design, now)) {
                    rubbleLaunches++;
                    this.targetCursor++;
                    continue;
                }
            }
            if (forged >= FORGED_PER_TICK) break;
            launchForged(level, target, design, now);
            forged++;
            this.targetCursor++;
        }

        boolean targetsDone = this.targetCursor >= this.targets.size();
        if (targetsDone) {
            absorbLeftovers(level, now);
        }

        if (now % 6 == 0 && !this.flights.isEmpty()) {
            Flight f = this.flights.get(this.king.getRandom().nextInt(this.flights.size()));
            if (f.kind == KIND_BUILD) {
                PrayerVisualEffects.playConnection(level, kingHand(), f.approximatePosition(now), PrayerAbility.CORRUPTION);
            }
        }
        // The hall is whole once every slot is filled: unused rubble is absorbed in the background.
        return targetsDone && !hasBuildInFlight();
    }

    /** Background cleanup after the rebuild: absorbs leftover rubble; true once nothing remains. */
    boolean tickCleanup(ServerLevel level) {
        long now = level.getGameTime();
        this.soundsThisTick = 0;
        tickFlights(level, now);
        this.solidCache.clear();
        tickWaiting(level);
        if (this.plan != null) absorbLeftovers(level, now);
        return this.sources.isEmpty() && this.flights.isEmpty() && this.waiting.isEmpty();
    }

    private boolean hasBuildInFlight() {
        for (Flight f : this.flights) {
            if (f.kind == KIND_BUILD) return true;
        }
        return false;
    }

    private void tickWaiting(ServerLevel level) {
        if (this.waiting.isEmpty()) return;
        Iterator<Map.Entry<BlockPos, BlockState>> it = this.waiting.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<BlockPos, BlockState> e = it.next();
            BlockPos pos = e.getKey();
            int waited = this.waitingTicks.merge(pos, 1, Integer::sum);
            if (!level.isLoaded(pos) || !isFree(level.getBlockState(pos))) {
                it.remove();
                this.waitingTicks.remove(pos);
                continue;
            }
            if (occupied(level, pos)) {
                if (waited % 8 == 0) {
                    Vec3 c = Vec3.atCenterOf(pos);
                    level.sendParticles(VOID_DUST, c.x, c.y, c.z, 4, 0.35D, 0.35D, 0.35D, 0.0D);
                }
                // Someone camps in the slot: after 15 s the seal closes it instead.
                if (waited > 300) {
                    it.remove();
                    this.waitingTicks.remove(pos);
                }
                continue;
            }
            it.remove();
            this.waitingTicks.remove(pos);
            level.setBlock(pos, e.getValue(), Block.UPDATE_ALL);
        }
    }

    private static boolean occupied(ServerLevel level, BlockPos pos) {
        return !level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                new net.minecraft.world.phys.AABB(pos), net.minecraft.world.entity.Entity::isAlive).isEmpty();
    }

    private boolean hasUsableSource(long now) {
        for (BlockPos source : this.sources) {
            Long retry = this.sourceRetryAt.get(source);
            if (retry == null || retry <= now) return true;
        }
        return false;
    }

    /** Lifts a fallen fragment and flies it into the target cell along a verified route. */
    private boolean launchFromRubble(ServerLevel level, BlockPos target, BlockState design, long now) {
        Vec3 t = Vec3.atCenterOf(target);
        // Nearest fragments first, with the same material preferred.
        List<BlockPos> candidates = new ArrayList<>(4);
        double[] scores = new double[4];
        for (int i = 0; i < this.sources.size(); i++) {
            BlockPos s = this.sources.get(i);
            Long retry = this.sourceRetryAt.get(s);
            if (retry != null && retry > now) continue;
            BlockState fallen = this.plan.rubble().get(s);
            double score = Vec3.atCenterOf(s).distanceToSqr(t)
                    + (fallen != null && fallen.is(design.getBlock()) ? 0.0D : 400.0D);
            insertCandidate(candidates, scores, s, score);
        }
        RandomSource random = this.king.getRandom();
        for (BlockPos source : candidates) {
            BlockState fallen = level.getBlockState(source);
            BlockState expected = this.plan.rubble().get(source);
            if (expected == null || !fallen.is(expected.getBlock())) {
                this.sources.remove(source);
                continue;
            }
            List<Vec3> route = planRoute(level, Vec3.atCenterOf(source), source, target);
            if (route == null) {
                this.sourceRetryAt.put(source, now + SOURCE_RETRY_TICKS);
                continue;
            }
            this.sources.remove(source);
            this.sourceRetryAt.remove(source);
            level.setBlock(source, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, fallen),
                    source.getX() + 0.5D, source.getY() + 0.2D, source.getZ() + 0.5D, 5, 0.3D, 0.1D, 0.3D, 0.05D);
            buildFlight(level, route, fallen, design, target, now, random);
            return true;
        }
        return false;
    }

    private static void insertCandidate(List<BlockPos> list, double[] scores, BlockPos pos, double score) {
        int size = list.size();
        if (size == scores.length && score >= scores[size - 1]) return;
        int at = size;
        while (at > 0 && scores[at - 1] > score) at--;
        if (size < scores.length) {
            list.add(null);
            size++;
        }
        for (int i = size - 1; i > at; i--) {
            list.set(i, list.get(i - 1));
            scores[i] = scores[i - 1];
        }
        list.set(at, pos);
        scores[at] = score;
    }

    /** Route: lift, a short hover, then either an arc through the open hall or the lane over the roof. */
    private void buildFlight(ServerLevel level, List<Vec3> route, BlockState carried, BlockState design,
                             BlockPos target, long now, RandomSource random) {
        int n = route.size() + 1;
        Vec3[] points = new Vec3[n];
        int[] durations = new int[n];
        Transformation[] poses = new Transformation[n];
        points[0] = route.get(0);
        poses[0] = pose(new Quaternionf(), 1.0F);
        // Lift slowly off the floor, then hold for a heartbeat while the aura takes it.
        points[1] = route.get(1);
        durations[1] = 3 + random.nextInt(2);
        poses[1] = pose(randomRotation(random, 0.35F), 0.92F);
        points[2] = route.get(1);
        durations[2] = 1;
        poses[2] = pose(randomRotation(random, 0.6F), 0.9F);
        double speed = 2.0D;
        for (int i = 2; i < route.size(); i++) {
            Vec3 from = route.get(i - 1);
            Vec3 to = route.get(i);
            boolean last = i == route.size() - 1;
            speed = Math.min(5.5D, speed + 1.25D);
            int dur = last ? 2 : (int) Math.ceil(from.distanceTo(to) / speed);
            points[i + 1] = to;
            durations[i + 1] = Math.max(1, dur);
            poses[i + 1] = last ? pose(new Quaternionf(), 1.0F) : pose(randomRotation(random, 1.9F), 0.86F);
        }
        Flight flight = spawnFlight(level, carried, splitLong(points, durations, poses), KIND_BUILD, target, design, now);
        if (flight != null) this.reserved.add(target.asLong());
    }

    /** A fragment lying on its own design cell rises, turns and settles back reforged. */
    private void launchResettle(ServerLevel level, BlockPos target, BlockState fallen, BlockState design, long now) {
        RandomSource random = this.king.getRandom();
        level.setBlock(target, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        Vec3 c = Vec3.atCenterOf(target);
        Vec3[] points = {c, c.add(0.0D, 1.6D, 0.0D), c.add(0.0D, 1.8D, 0.0D), c};
        int[] durations = {0, 4, 2, 2};
        Transformation[] poses = {
                pose(new Quaternionf(), 1.0F),
                pose(randomRotation(random, 0.8F), 0.9F),
                pose(randomRotation(random, 1.6F), 0.9F),
                pose(new Quaternionf(), 1.0F)
        };
        if (spawnFlight(level, fallen, new Plan(points, durations, poses), KIND_BUILD, target, design, now) != null) {
            this.reserved.add(target.asLong());
        }
    }

    /**
     * No fragment can serve this cell: the single missing block is forged from void energy just
     * outside its slot and drawn in.
     */
    private void launchForged(ServerLevel level, BlockPos target, BlockState design, long now) {
        RandomSource random = this.king.getRandom();
        Vec3 t = Vec3.atCenterOf(target);
        Vec3 from = t;
        for (Vec3 dir : approachDirections(target)) {
            Vec3 candidate = t.add(dir.scale(3.0D));
            if (segmentClear(level, candidate, t, null, target)) {
                from = candidate;
                break;
            }
        }
        Vec3[] points = {from, from, t};
        int[] durations = {0, 2, 3};
        Transformation[] poses = {
                pose(randomRotation(random, 1.0F), 0.05F),
                pose(randomRotation(random, 2.0F), 0.55F),
                pose(new Quaternionf(), 1.0F)
        };
        if (spawnFlight(level, design, new Plan(points, durations, poses), KIND_BUILD, target, design, now) != null) {
            this.reserved.add(target.asLong());
        }
    }

    /** Unused rubble rises and streams into the King; if it cannot reach him it dissolves in place. */
    private void absorbLeftovers(ServerLevel level, long now) {
        RandomSource random = this.king.getRandom();
        Vec3 hand = kingHand();
        int launched = 0;
        Iterator<BlockPos> it = this.sources.iterator();
        while (it.hasNext() && launched < ABSORB_PER_TICK && this.flights.size() < MAX_FLIGHTS) {
            BlockPos source = it.next();
            it.remove();
            launched++;
            if (!level.isLoaded(source)) continue;
            BlockState fallen = level.getBlockState(source);
            BlockState expected = this.plan.rubble().get(source);
            if (expected == null || !fallen.is(expected.getBlock())) continue;
            level.setBlock(source, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            Vec3 c = Vec3.atCenterOf(source);
            Vec3 lift = c.add(0.0D, 1.3D, 0.0D);
            if (segmentClear(level, c, lift, source, null) && segmentClear(level, lift, hand, null, null)) {
                Vec3[] points = {c, lift, hand};
                int[] durations = {0, 5, Math.max(3, (int) Math.ceil(lift.distanceTo(hand) / 2.75D))};
                Transformation[] poses = {
                        pose(new Quaternionf(), 1.0F),
                        pose(randomRotation(random, 0.7F), 0.85F),
                        pose(randomRotation(random, 3.0F), 0.05F)
                };
                spawnFlight(level, fallen, splitLong(points, durations, poses), KIND_ABSORB, null, null, now);
            } else {
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, fallen), c.x, c.y, c.z,
                        8, 0.3D, 0.3D, 0.3D, 0.05D);
                level.sendParticles(ParticleTypes.REVERSE_PORTAL, c.x, c.y, c.z, 10, 0.3D, 0.3D, 0.3D, 0.1D);
            }
        }
    }

    // ------------------------------------------------------------------------------------------
    // Routing
    // ------------------------------------------------------------------------------------------

    /**
     * A collision-free route from a fragment to its slot, or null. Returns waypoints:
     * start, lift, [arc or lane points...], approach, target.
     */
    @Nullable
    private List<Vec3> planRoute(ServerLevel level, Vec3 start, BlockPos startCell, BlockPos target) {
        Vec3 t = Vec3.atCenterOf(target);
        Vec3 lift = start.add(0.0D, 1.4D, 0.0D);
        if (!segmentClear(level, start, lift, startCell, target)) return null;

        int tried = 0;
        for (Vec3 dir : approachDirections(target)) {
            if (tried >= 3 || this.routeBudget <= 0) break;
            Vec3 approach = t.add(dir.scale(2.5D));
            if (!segmentClear(level, approach, t, null, target)) continue;
            tried++;

            // Straight through the open hall, in a gentle arc.
            Vec3 mid = lift.lerp(approach, 0.5D);
            double arc = Math.max(1.0D, Math.min(5.0D, lift.distanceTo(approach) * 0.22D));
            Vec3 arcPoint = mid.add(0.0D, arc, 0.0D);
            if (segmentClear(level, lift, arcPoint, null, null) && segmentClear(level, arcPoint, approach, null, null)) {
                return List.of(start, lift, arcPoint, approach, t);
            }
            // Up through the breach, along the lane over the roof, down onto the slot from outside.
            double laneY = Math.max(this.center.getY() + LANE_DY + 0.5D, approach.y + 1.0D);
            Vec3 exit = new Vec3(lift.x, laneY, lift.z);
            Vec3 over = new Vec3(approach.x, laneY, approach.z);
            if (!segmentClear(level, lift, exit, null, null)) continue;
            if (!segmentClear(level, over, approach, null, null)) continue;
            if (segmentClear(level, exit, over, null, null)) {
                return List.of(start, lift, exit, over, approach, t);
            }
            Vec3 along = over.subtract(exit);
            Vec3 side = new Vec3(-along.z, 0.0D, along.x);
            if (side.lengthSqr() < 1.0E-4D) continue;
            side = side.normalize().scale(12.0D);
            for (int sign = -1; sign <= 1; sign += 2) {
                Vec3 detour = exit.lerp(over, 0.5D).add(side.scale(sign));
                if (segmentClear(level, exit, detour, null, null) && segmentClear(level, detour, over, null, null)) {
                    return List.of(start, lift, exit, detour, over, approach, t);
                }
            }
        }
        return null;
    }

    /** Directions to come into a cell from, best first, following the architecture around it. */
    private List<Vec3> approachDirections(BlockPos target) {
        int dx = target.getX() - this.center.getX();
        int dy = target.getY() - this.center.getY();
        int dz = target.getZ() - this.center.getZ();
        List<Vec3> dirs = new ArrayList<>(8);
        Vec3 up = new Vec3(0.0D, 1.0D, 0.0D);
        Vec3 down = new Vec3(0.0D, -1.0D, 0.0D);
        if (dy >= 44) {
            // Sovereign spire: radially out from its axis (dz = 6), and from above.
            Vec3 radial = new Vec3(dx, 0.0D, dz - 6);
            radial = radial.lengthSqr() < 1.0E-4D ? new Vec3(0.0D, 0.0D, 1.0D) : radial.normalize();
            dirs.add(radial.add(0.0D, 0.6D, 0.0D).normalize());
            dirs.add(radial);
            dirs.add(up);
            dirs.add(down);
        } else if (dy >= 30) {
            // Nave roof: along the slope normals (inside from below, outside from above), then vertical.
            double sx = dx == 0 ? 0.0D : Math.signum(dx);
            if (sx != 0.0D) {
                dirs.add(new Vec3(-sx, -1.0D, 0.0D).normalize());
                dirs.add(new Vec3(sx, 1.0D, 0.0D).normalize());
            }
            dirs.add(down);
            dirs.add(up);
        } else {
            dirs.add(down);
            dirs.add(new Vec3(dx >= 0 ? -1.0D : 1.0D, 0.0D, 0.0D));
            dirs.add(new Vec3(0.0D, 0.0D, 1.0D));
            dirs.add(new Vec3(0.0D, 0.0D, -1.0D));
            dirs.add(up);
        }
        return dirs;
    }

    /**
     * True when the straight segment crosses no collidable block and no cell an in-flight
     * fragment will fill. {@code ignoreA}/{@code ignoreB} are the segment's own end cells.
     */
    private boolean segmentClear(ServerLevel level, Vec3 a, Vec3 b, @Nullable BlockPos ignoreA, @Nullable BlockPos ignoreB) {
        double length = a.distanceTo(b);
        int steps = Math.max(1, (int) Math.ceil(length / 0.45D));
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        long last = Long.MIN_VALUE;
        for (int i = 0; i <= steps; i++) {
            double f = i / (double) steps;
            pos.set(Math.floor(a.x + (b.x - a.x) * f), Math.floor(a.y + (b.y - a.y) * f), Math.floor(a.z + (b.z - a.z) * f));
            long key = pos.asLong();
            if (key == last) continue;
            last = key;
            this.routeBudget--;
            if ((ignoreA != null && pos.equals(ignoreA)) || (ignoreB != null && pos.equals(ignoreB))) continue;
            if (this.reserved.contains(key)) return false;
            Boolean solid = this.solidCache.get(key);
            if (solid == null) {
                if (!level.isLoaded(pos)) {
                    solid = Boolean.TRUE;
                } else {
                    BlockState state = level.getBlockState(pos);
                    solid = !state.isAir() && !state.getCollisionShape(level, pos).isEmpty();
                }
                this.solidCache.put(key, solid);
            }
            if (solid) return false;
        }
        return true;
    }

    // ------------------------------------------------------------------------------------------
    // Flights
    // ------------------------------------------------------------------------------------------

    private record Plan(Vec3[] points, int[] durations, Transformation[] poses) { }

    /** Display position interpolation is capped near 60 ticks: long legs are split. */
    private static Plan splitLong(Vec3[] points, int[] durations, Transformation[] poses) {
        List<Vec3> p = new ArrayList<>();
        List<Integer> d = new ArrayList<>();
        List<Transformation> q = new ArrayList<>();
        p.add(points[0]);
        d.add(0);
        q.add(poses[0]);
        for (int i = 1; i < points.length; i++) {
            int parts = Math.max(1, (int) Math.ceil(durations[i] / 50.0D));
            for (int k = 1; k <= parts; k++) {
                p.add(points[i - 1].lerp(points[i], k / (double) parts));
                d.add(Math.max(1, Math.round(durations[i] / (float) parts)));
                q.add(poses[i]);
            }
        }
        int[] dur = new int[d.size()];
        for (int i = 0; i < dur.length; i++) dur[i] = d.get(i);
        return new Plan(p.toArray(new Vec3[0]), dur, q.toArray(new Transformation[0]));
    }

    @Nullable
    private Flight spawnFlight(ServerLevel level, BlockState state, Vec3[] points, int[] durations,
                               Transformation[] poses, int kind, @Nullable BlockPos target,
                               @Nullable BlockState finalState, long now) {
        return spawnFlight(level, state, new Plan(points, durations, poses), kind, target, finalState, now);
    }

    @Nullable
    private Flight spawnFlight(ServerLevel level, BlockState state, Plan plan, int kind, @Nullable BlockPos target,
                               @Nullable BlockState finalState, long now) {
        Display.BlockDisplay display = new Display.BlockDisplay(EntityTypes.BLOCK_DISPLAY, level) {
            @Override
            public boolean shouldBeSaved() {
                return false;
            }
        };
        Vec3 start = plan.points()[0];
        display.setPos(start.x, start.y, start.z);
        display.setBlockState(state);
        display.setTransformation(plan.poses()[0]);
        display.setBrightnessOverride(Brightness.FULL_BRIGHT);
        display.setViewRange(3.0F);
        display.setShadowRadius(0.0F);
        if (plan.points().length > 1) display.setPosRotInterpolationDuration(Math.min(59, plan.durations()[1]));
        display.addTag("simpleskills_king_fragment");
        if (!level.addFreshEntity(display)) {
            if (kind == KIND_BUILD && target != null && finalState != null) {
                placeFinal(level, target, finalState);
            }
            return null;
        }
        Flight flight = new Flight(display, plan.points(), plan.durations(), plan.poses(), kind, target, finalState);
        // One tick for the client to receive the display at its start before the first move.
        flight.segmentEnd = now + 1;
        this.flights.add(flight);
        return flight;
    }

    private void tickFlights(ServerLevel level, long now) {
        int particleCalls = 0;
        RandomSource random = this.king.getRandom();
        Iterator<Flight> it = this.flights.iterator();
        while (it.hasNext()) {
            Flight f = it.next();
            if (f.display.isRemoved()) {
                finishFlight(level, f);
                it.remove();
                continue;
            }
            if (now >= f.segmentEnd) {
                f.segment++;
                if (f.segment >= f.points.length) {
                    finishFlight(level, f);
                    it.remove();
                    continue;
                }
                Vec3 to = f.points[f.segment];
                int dur = f.durations[f.segment];
                f.display.setPos(to.x, to.y, to.z);
                f.display.setTransformationInterpolationDelay(0);
                f.display.setTransformationInterpolationDuration(dur);
                f.display.setTransformation(f.poses[f.segment]);
                int next = f.segment + 1 < f.points.length ? f.durations[f.segment + 1] : 1;
                f.display.setPosRotInterpolationDuration(Math.min(59, Math.max(1, next)));
                f.segmentEnd = now + dur;
                if (f.kind == KIND_BUILD && f.segment == f.points.length - 1 && f.finalState != null) {
                    // Reforged into the design block as it slots in.
                    f.display.setBlockState(f.finalState);
                    level.sendParticles(ParticleTypes.END_ROD, to.x, to.y, to.z, 2, 0.2D, 0.2D, 0.2D, 0.02D);
                }
            }
            if (f.kind != KIND_DEBRIS && particleCalls < 12 && random.nextInt(5) == 0) {
                Vec3 p = f.approximatePosition(now);
                level.sendParticles(random.nextBoolean() ? VOID_DUST : ParticleTypes.WITCH, p.x, p.y, p.z,
                        2, 0.25D, 0.25D, 0.25D, 0.0D);
                particleCalls++;
                if (random.nextInt(3) == 0) {
                    level.sendParticles(ParticleTypes.REVERSE_PORTAL, p.x, p.y, p.z, 2, 0.2D, 0.2D, 0.2D, 0.02D);
                    particleCalls++;
                }
            }
        }
    }

    private void finishFlight(ServerLevel level, Flight f) {
        if (!f.display.isRemoved()) f.display.discard();
        switch (f.kind) {
            case KIND_BUILD -> {
                if (f.target != null && f.finalState != null) {
                    this.reserved.remove(f.target.asLong());
                    placeFinal(level, f.target, f.finalState);
                }
            }
            case KIND_ABSORB -> {
                Vec3 p = f.points[f.points.length - 1];
                level.sendParticles(VOID_DUST_BRIGHT, p.x, p.y, p.z, 3, 0.3D, 0.3D, 0.3D, 0.0D);
            }
            case KIND_DEBRIS -> {
                this.debrisCount = Math.max(0, this.debrisCount - 1);
                Vec3 p = f.points[f.points.length - 1];
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, f.display.getBlockState()),
                        p.x, p.y, p.z, 4, 0.2D, 0.2D, 0.2D, 0.05D);
            }
            default -> { }
        }
    }

    /** Sets the design block, unless something else took the cell meanwhile (never duplicates). */
    private void placeFinal(ServerLevel level, BlockPos target, BlockState design) {
        this.doneTargets++;
        if (!level.isLoaded(target)) return;
        BlockState current = level.getBlockState(target);
        if (!isFree(current)) return;
        if (!design.getCollisionShape(level, target).isEmpty() && occupied(level, target)) {
            this.waiting.put(target, design);
            return;
        }
        level.setBlock(target, design, Block.UPDATE_ALL);
        Vec3 c = Vec3.atCenterOf(target);
        RandomSource random = this.king.getRandom();
        if (random.nextInt(3) == 0) {
            level.sendParticles(VOID_DUST_BRIGHT, c.x, c.y, c.z, 3, 0.4D, 0.4D, 0.4D, 0.0D);
        }
        if (this.soundsThisTick < 3 && random.nextInt(4) == 0) {
            this.soundsThisTick++;
            level.playSound(null, target, design.getSoundType().getPlaceSound(), SoundSource.BLOCKS, 0.9F,
                    0.55F + random.nextFloat() * 0.25F);
        }
    }

    /**
     * Interruption (reset, unload): every fragment in the air lands in its slot at once and the
     * purge list is dropped, so no block is ever lost or duplicated.
     */
    void finishInstantly(ServerLevel level) {
        for (Flight f : this.flights) {
            if (!f.display.isRemoved()) f.display.discard();
            if (f.kind == KIND_BUILD && f.target != null && f.finalState != null) {
                placeFinal(level, f.target, f.finalState);
            }
        }
        this.flights.clear();
        this.reserved.clear();
        this.debrisCount = 0;
        this.foreign.clear();
        for (Map.Entry<BlockPos, BlockState> e : this.waiting.entrySet()) {
            if (level.isLoaded(e.getKey()) && isFree(level.getBlockState(e.getKey())) && !occupied(level, e.getKey())) {
                level.setBlock(e.getKey(), e.getValue(), Block.UPDATE_ALL);
            }
        }
        this.waiting.clear();
        this.waitingTicks.clear();
        if (this.rebuildStarted && this.targetCursor >= this.targets.size() && this.plan != null) {
            // Interrupted during the cleanup: the remaining rubble crumbles away at once.
            for (BlockPos source : this.sources) {
                if (!level.isLoaded(source)) continue;
                BlockState fallen = level.getBlockState(source);
                BlockState expected = this.plan.rubble().get(source);
                if (expected == null || !fallen.is(expected.getBlock())) continue;
                level.setBlock(source, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            }
            this.sources.clear();
        }
    }

    /** Client-safe teardown when the level is gone. */
    void discardDisplays() {
        for (Flight f : this.flights) {
            if (!f.display.isRemoved()) f.display.discard();
        }
        this.flights.clear();
        this.reserved.clear();
    }

    // ------------------------------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------------------------------

    private Vec3 kingHand() {
        return this.king.position().add(0.0D, this.king.getBbHeight() * 0.62D, 0.0D);
    }

    private static boolean isFree(BlockState state) {
        return state.isAir() || state.canBeReplaced();
    }

    private static Transformation pose(Quaternionf rotation, float scale) {
        Matrix4f matrix = new Matrix4f()
                .rotate(rotation)
                .scale(scale)
                .translate(-0.5F, -0.5F, -0.5F);
        return new Transformation(matrix);
    }

    private static Quaternionf randomRotation(RandomSource random, float maxAngle) {
        float ax = random.nextFloat() - 0.5F;
        float ay = random.nextFloat() - 0.5F;
        float az = random.nextFloat() - 0.5F;
        float len = (float) Math.sqrt(ax * ax + ay * ay + az * az);
        if (len < 1.0E-3F) return new Quaternionf();
        return new Quaternionf().rotateAxis(maxAngle * (0.5F + random.nextFloat() * 0.5F), ax / len, ay / len, az / len);
    }

    /** Terrain, crystals and ores of the Abyss: what its worldgen grows into the hall. */
    static boolean isAbyssGrowth(BlockState state) {
        if (state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(BlockTags.DIRT)) return true;
        if (state.is(Blocks.GRAVEL) || state.is(Blocks.COBBLED_DEEPSLATE) || state.is(Blocks.BLACKSTONE)
                || state.is(Blocks.BASALT) || state.is(Blocks.SMOOTH_BASALT) || state.is(Blocks.DRIPSTONE_BLOCK)
                || state.is(Blocks.POINTED_DRIPSTONE) || state.is(Blocks.CALCITE) || state.is(Blocks.MAGMA_BLOCK)
                || state.is(Blocks.AMETHYST_BLOCK) || state.is(Blocks.BUDDING_AMETHYST)
                || state.is(Blocks.AMETHYST_CLUSTER) || state.is(Blocks.LARGE_AMETHYST_BUD)
                || state.is(Blocks.MEDIUM_AMETHYST_BUD) || state.is(Blocks.SMALL_AMETHYST_BUD)) {
            return true;
        }
        return state.is(AbyssContent.ABYSSAL_STONE)
                || state.is(AbyssContent.CRACKED_ABYSSAL_STONE)
                || state.is(AbyssContent.AMETHYST_CORRUPTED_STONE)
                || state.is(AbyssContent.CRIMSON_CORRUPTED_STONE)
                || state.is(AbyssContent.HEAVY_CRIMSON_CORRUPTED_STONE)
                || state.is(AbyssContent.RED_CRYSTAL_BLOCK)
                || state.is(AbyssContent.BUDDING_RED_CRYSTAL_BLOCK)
                || state.is(AbyssContent.RED_CRYSTAL_CLUSTER)
                || state.is(AbyssContent.LARGE_RED_CRYSTAL_BUD)
                || state.is(AbyssContent.MEDIUM_RED_CRYSTAL_BUD)
                || state.is(AbyssContent.SMALL_RED_CRYSTAL_BUD)
                || state.is(AbyssContent.ABYSSAL_POINTED_STALACTITE)
                || state.is(AbyssContent.ABYSSAL_COAL_ORE)
                || state.is(AbyssContent.ABYSSAL_COPPER_ORE)
                || state.is(AbyssContent.ABYSSAL_IRON_ORE)
                || state.is(AbyssContent.ABYSSAL_GOLD_ORE)
                || state.is(AbyssContent.ABYSSAL_REDSTONE_ORE)
                || state.is(AbyssContent.ABYSSAL_LAPIS_ORE)
                || state.is(AbyssContent.ABYSSAL_DIAMOND_ORE)
                || state.is(AbyssContent.ABYSSAL_EMERALD_ORE)
                || state.is(AbyssContent.ABYSSAL_RUNE_ORE);
    }

    /** The blueprint of a castle hall, shared with the King's other checks. */
    static AbyssalCastlePiece.ThroneHallPlan planFor(BlockPos center, long seed) {
        AbyssalCastlePiece.ThroneHallPlan plan = PLAN_CACHE.computeIfAbsent(center.asLong() ^ seed * 31L,
                key -> AbyssalCastlePiece.planThroneHall(center, seed));
        if (PLAN_CACHE.size() > 8) PLAN_CACHE.clear();
        return plan;
    }

    /**
     * True for Abyss growth that is not part of the castle.
     * <ul>
     *   <li>A block matching its design cell, or the castle rubble lying there, is the castle's.</li>
     *   <li>Crystals, ores, vanilla stone and abyssal stone (the Abyss terrain; the castle never
     *       builds with it inside the hall) are foreign.</li>
     *   <li>Cracked and crimson-corrupted stone are also castle masonry (the hall's inner galleries
     *       mix them with bricks): they are foreign only where the blueprint carved air, or when
     *       no castle masonry touches them. Anything touching the castle stays: if unsure, keep.</li>
     * </ul>
     */
    static boolean isForeign(net.minecraft.world.level.Level level, @Nullable AbyssalCastlePiece.ThroneHallPlan plan,
                             BlockPos pos, BlockState state) {
        if (state.isAir() || !isAbyssGrowth(state)) return false;
        BlockState design = null;
        if (plan != null) {
            BlockState fallen = plan.rubble().get(pos);
            if (fallen != null && state.is(fallen.getBlock())) return false;
            design = plan.intact().get(pos);
            if (design != null && design.isAir()) return true;
            if (design != null && state.is(design.getBlock())) return false;
        }
        if (!isMasonryLikeStone(state)) return true;
        if (design != null) return false;
        // Castle pillars stack several of these stones between bricks: follow them a few steps.
        List<BlockPos> frontier = new ArrayList<>(List.of(pos));
        Set<BlockPos> seen = new HashSet<>(frontier);
        for (int depth = 0; depth < 4 && !frontier.isEmpty(); depth++) {
            List<BlockPos> next = new ArrayList<>();
            for (BlockPos cell : frontier) {
                for (net.minecraft.core.Direction direction : net.minecraft.core.Direction.values()) {
                    BlockPos near = cell.relative(direction);
                    if (!seen.add(near)) continue;
                    BlockState nearState = level.getBlockState(near);
                    if (isCastleMasonry(nearState)) return false;
                    if (plan != null) {
                        BlockState nearDesign = plan.intact().get(near);
                        if (nearDesign != null && !nearDesign.isAir()) return false;
                    }
                    if (isMasonryLikeStone(nearState)) next.add(near);
                }
            }
            frontier = next;
        }
        return true;
    }

    /** Stone the castle's masonry shares with the Abyss terrain (abyssal stone is terrain only). */
    private static boolean isMasonryLikeStone(BlockState state) {
        return state.is(AbyssContent.CRACKED_ABYSSAL_STONE) || state.is(AbyssContent.CRIMSON_CORRUPTED_STONE);
    }

    /** Blocks only the castle uses. */
    private static boolean isCastleMasonry(BlockState state) {
        return state.is(AbyssContent.ABYSSAL_BRICKS) || state.is(AbyssContent.CRACKED_ABYSSAL_BRICKS)
                || state.is(AbyssContent.POLISHED_ABYSSAL_STONE) || state.is(AbyssContent.CHISELED_ABYSSAL_STONE)
                || state.is(AbyssContent.GILDED_ABYSSAL_BRICKS) || state.is(AbyssContent.ABYSSAL_TILES)
                || state.is(AbyssContent.CRACKED_ABYSSAL_TILES) || state.is(AbyssContent.ABYSSAL_PILLAR)
                || state.is(AbyssContent.ABYSSAL_BRICK_STAIRS) || state.is(AbyssContent.ABYSSAL_BRICK_SLAB)
                || state.is(AbyssContent.ABYSSAL_BRICK_WALL) || state.is(AbyssContent.ABYSSAL_TILE_STAIRS)
                || state.is(AbyssContent.ABYSSAL_TILE_SLAB) || state.is(Blocks.SHROOMLIGHT)
                || state.is(net.minecraft.tags.BlockTags.IMPERMEABLE);
    }

}
