package com.github.ob_yekt.simpleskills.abyss;

import com.github.ob_yekt.simpleskills.prayer.PrayerAbility;
import com.github.ob_yekt.simpleskills.prayer.PrayerVisualEffects;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Seals the Royal Throne Hall while the Fallen King fights.
 *
 * <p>The hall is a fixed part of {@link AbyssalCastlePiece} (walls at dx = +-16, dz = -26 / 36,
 * a pitched roof up to dy = 47), with per-seed ruin damage on top: roof collapses, the fallen
 * Sovereign spire, broken windows. When the fight starts every opening in that shell (doorways,
 * the south portal, gable ends and roof holes) is closed by cracked abyssal rock that grows in from
 * the bottom up while the King's corruption spell arcs into each gap, and space rifts tear open
 * across the inner walls and floor (AbyssalKingVfxEntity, seeded from the castle position). While sealed no player can break or place blocks in the hall and an invisible
 * wall returns anyone who still finds a way out. Everything placed is air again once the King dies
 * or returns to his throne, and the placed positions are saved with the King so a restart in the
 * middle of the fight cannot leave the hall walled up.</p>
 */
final class AbyssalThroneHallSeal {
    // Hall shell, relative to the castle center (see AbyssalCastlePiece.buildRoyalThroneHall).
    private static final int WALL_X = 16;
    private static final int WALL_Z_NORTH = -26;
    private static final int WALL_Z_SOUTH = 36;
    private static final int WALL_TOP = 30;
    private static final int ROOF_RIDGE = 47;
    /** The King's feet on the throne are at castle center + (0, 4, -19). */
    static final int THRONE_OFFSET_Y = 4;
    static final int THRONE_OFFSET_Z = -19;

    private static final int SEAL_TICKS = 70;

    private static final int STATE_OPEN = 0;
    private static final int STATE_SEALING = 1;
    private static final int STATE_SEALED = 2;

    /** Every live seal, so the block-break guard can find them. */
    private static final Set<AbyssalThroneHallSeal> ACTIVE = new HashSet<>();
    private static boolean hooksRegistered = false;

    private final AbyssalFallenKingEntity king;
    private BlockPos center;
    private int state = STATE_OPEN;
    private int stateTicks = 0;
    /** Openings still to be closed, lowest first. */
    private final List<BlockPos> pending = new ArrayList<>();
    /** Every block this seal placed and must turn back into air. */
    private final List<BlockPos> placed = new ArrayList<>();
    /** The space rifts drawn on the hall's inner walls and floor while it is sealed. */
    private AbyssalKingVfxEntity rifts;
    private final Set<UUID> engaged = new HashSet<>();
    private int sealBatch = 1;
    /**
     * Cells the King's restoration will rebuild from the castle's own fragments: the rock seal
     * leaves them to it (two reconstructions never fight over a cell) and closes whatever is
     * still open once the rebuild is over ({@link #sealRemaining}).
     */
    @org.jetbrains.annotations.Nullable
    private java.util.function.Predicate<BlockPos> deferred;

    AbyssalThroneHallSeal(AbyssalFallenKingEntity king) {
        this.king = king;
    }

    /** Registers the block-break and block-place guards once. */
    static void registerHooks() {
        if (hooksRegistered) return;
        hooksRegistered = true;
        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, blockEntity) -> {
            if (player.isCreative() || player.isSpectator()) return true;
            if (isSealedHallBlock(world, pos)) {
                warn(player);
                return false;
            }
            return true;
        });
        // Stops the mining animation itself (both sides), not only the final break.
        AttackBlockCallback.EVENT.register((player, world, hand, pos, direction) -> {
            if (player.isCreative() || player.isSpectator()) return InteractionResult.PASS;
            return isSealedHallBlock(world, pos) ? InteractionResult.FAIL : InteractionResult.PASS;
        });
        // No building inside the sealed hall: blocks, buckets, anything that places from the hand.
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (player.isCreative() || player.isSpectator()) return InteractionResult.PASS;
            ItemStack stack = player.getItemInHand(hand);
            if (!(stack.getItem() instanceof BlockItem) && !(stack.getItem() instanceof BucketItem)) {
                return InteractionResult.PASS;
            }
            BlockPos placeAt = hit.getBlockPos().relative(hit.getDirection());
            if (isSealedHallBlock(world, placeAt) || isSealedHallBlock(world, hit.getBlockPos())) {
                warn(player);
                return InteractionResult.FAIL;
            }
            return InteractionResult.PASS;
        });
    }

    /**
     * True when the position belongs to a sealed throne hall. The server checks its live seals;
     * the client checks the rift effect entity, which exists exactly while a hall is sealed.
     */
    static boolean isSealedHallBlock(Level world, BlockPos pos) {
        if (!world.isClientSide()) {
            for (AbyssalThroneHallSeal seal : ACTIVE) {
                if (seal.king.level() == world && seal.state != STATE_OPEN && seal.containsBlock(pos)) return true;
            }
            return false;
        }
        AABB around = new AABB(pos).inflate(64.0D);
        for (AbyssalKingVfxEntity vfx : world.getEntitiesOfClass(AbyssalKingVfxEntity.class, around,
                e -> e.kind() == AbyssalKingVfxEntity.KIND_RIFTS)) {
            if (hallContains(vfx.blockPosition(), pos)) return true;
        }
        return false;
    }

    private static void warn(Player player) {
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.sendOverlayMessage(Component.translatable(
                    "message.simpleskills.throne_hall_sealed").withStyle(ChatFormatting.DARK_PURPLE));
        }
    }

    void deferTo(@org.jetbrains.annotations.Nullable java.util.function.Predicate<BlockPos> rebuiltCells) {
        this.deferred = rebuiltCells;
    }

    /** Rock seal positions currently standing: never mistaken for Abyss growth. */
    Set<BlockPos> placedCells() {
        return new HashSet<>(this.placed);
    }

    /**
     * After the rebuild: seals every exit still open (doors, wing passages and any cell the
     * restoration could not reach), with the usual bottom-up rock wave.
     */
    void sealRemaining(ServerLevel level,
                       @org.jetbrains.annotations.Nullable java.util.function.Predicate<BlockPos> stillPending) {
        this.deferred = stillPending;
        if (this.state == STATE_OPEN) return;
        Set<BlockPos> queued = new HashSet<>(this.pending);
        List<BlockPos> before = new ArrayList<>(this.pending);
        this.pending.clear();
        collectOpenings(level);
        for (BlockPos pos : before) {
            if (!this.pending.contains(pos)) this.pending.add(pos);
        }
        if (this.pending.isEmpty()) return;
        this.pending.sort(Comparator.comparingInt(BlockPos::getY));
        if (this.state == STATE_SEALED || queued.size() != this.pending.size()) {
            this.state = STATE_SEALING;
            this.stateTicks = 0;
            this.sealBatch = Math.max(1, (this.pending.size() + SEAL_TICKS - 1) / SEAL_TICKS);
        }
    }

    boolean isSealed() {
        return this.state != STATE_OPEN;
    }

    /**
     * Server tick. {@code throneFeet} is the King's saved throne position; {@code fighting} is true
     * while the King is awake and fighting.
     */
    void tick(ServerLevel level, BlockPos throneFeet, boolean fighting, boolean hallVerified) {
        this.stateTicks++;
        BlockPos newCenter = throneFeet.offset(0, -THRONE_OFFSET_Y, -THRONE_OFFSET_Z);

        if (this.state == STATE_OPEN) {
            // Blocks saved from a fight that was interrupted by a restart: put the hall back.
            if (!this.placed.isEmpty() && !fighting) {
                restore(level, false);
            }
            if (!this.placed.isEmpty() && fighting) {
                this.center = newCenter;
                this.state = STATE_SEALED;
                ACTIVE.add(this);
                spawnRifts(level);
                return;
            }
            if (fighting && anyPlayerInside(level, newCenter) && (hallVerified || isThroneHall(level, newCenter))) {
                this.center = newCenter;
                beginSeal(level);
            }
            return;
        }

        if (!fighting) {
            restore(level, true);
            return;
        }

        refreshEngaged(level);
        if (this.state == STATE_SEALING) {
            tickSealing(level);
        }
        enforceWall(level);
    }

    /** The King died: the rock seal crumbles. */
    void breakOpen(ServerLevel level) {
        if (this.state == STATE_OPEN && this.placed.isEmpty()) return;
        restore(level, true);
    }

    /** Chunk unload / discard: just forget the live registration; saved positions stay for restore. */
    void detach() {
        ACTIVE.remove(this);
        removeRifts();
    }

    // ------------------------------------------------------------------------------------------
    // Sealing
    // ------------------------------------------------------------------------------------------

    private void beginSeal(ServerLevel level) {
        this.state = STATE_SEALING;
        this.stateTicks = 0;
        this.pending.clear();
        collectOpenings(level);
        this.pending.sort(Comparator.comparingInt(BlockPos::getY));
        this.sealBatch = Math.max(1, (this.pending.size() + SEAL_TICKS - 1) / SEAL_TICKS);
        ACTIVE.add(this);
        spawnRifts(level);

        for (Player player : playersNear(level)) {
            if (isInside(player.position())) {
                this.engaged.add(player.getUUID());
                if (player instanceof ServerPlayer serverPlayer) showLockedTitle(serverPlayer);
            }
        }

        Vec3 mid = Vec3.atCenterOf(this.center.offset(0, 6, 4));
        level.playSound(null, mid.x, mid.y, mid.z, SoundEvents.WITHER_BREAK_BLOCK, SoundSource.HOSTILE, 3.0F, 0.5F);
        level.playSound(null, mid.x, mid.y, mid.z, SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, SoundSource.HOSTILE, 3.0F, 0.45F);
    }

    private void tickSealing(ServerLevel level) {
        RandomSource random = this.king.getRandom();
        int count = Math.min(this.sealBatch, this.pending.size());
        BlockPos lastPlaced = null;
        for (int i = 0; i < count; i++) {
            BlockPos pos = this.pending.remove(0);
            if (!level.isLoaded(pos) || !level.getBlockState(pos).isAir()) continue;
            BlockState rock = sealRock(random);
            level.setBlock(pos, rock, 3);
            this.placed.add(pos);
            lastPlaced = pos;
            if (random.nextInt(3) == 0) {
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, rock),
                        pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D, 6, 0.4D, 0.4D, 0.4D, 0.08D);
            }
        }

        if (lastPlaced != null && this.stateTicks % 4 == 0) {
            // The King's corruption reaches out and drags the rock shut: the same spell visual he casts.
            Vec3 hand = this.king.position().add(0.0D, this.king.getBbHeight() * 0.7D, 0.0D);
            PrayerVisualEffects.playConnection(level, hand, Vec3.atCenterOf(lastPlaced), PrayerAbility.CORRUPTION);
            level.sendParticles(ParticleTypes.REVERSE_PORTAL, lastPlaced.getX() + 0.5D, lastPlaced.getY() + 0.5D,
                    lastPlaced.getZ() + 0.5D, 10, 0.6D, 0.6D, 0.6D, 0.04D);
            level.playSound(null, lastPlaced, SoundEvents.DEEPSLATE_BRICKS_PLACE, SoundSource.BLOCKS,
                    1.6F, 0.55F + random.nextFloat() * 0.2F);
        }

        if (this.pending.isEmpty()) {
            this.state = STATE_SEALED;
            this.stateTicks = 0;
            Vec3 mid = Vec3.atCenterOf(this.center.offset(0, 6, 4));
            level.playSound(null, mid.x, mid.y, mid.z, SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 2.0F, 0.4F);
        }
    }

    private static BlockState sealRock(RandomSource random) {
        return switch (random.nextInt(4)) {
            case 0 -> AbyssContent.CRACKED_ABYSSAL_STONE.defaultBlockState();
            case 1 -> AbyssContent.ABYSSAL_STONE.defaultBlockState();
            default -> AbyssContent.CRACKED_ABYSSAL_BRICKS.defaultBlockState();
        };
    }

    private static boolean isSealRock(BlockState state) {
        return state.is(AbyssContent.CRACKED_ABYSSAL_STONE)
                || state.is(AbyssContent.ABYSSAL_STONE)
                || state.is(AbyssContent.CRACKED_ABYSSAL_BRICKS);
    }

    /** Every air block in the hall's shell: walls, gable ends, pitched roof and floor. */
    private void collectOpenings(ServerLevel level) {
        Set<BlockPos> found = new HashSet<>();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

        // Side and end walls.
        for (int dy = 1; dy <= WALL_TOP; dy++) {
            for (int dz = WALL_Z_NORTH; dz <= WALL_Z_SOUTH; dz++) {
                addIfAir(level, found, pos, -WALL_X, dy, dz);
                addIfAir(level, found, pos, WALL_X, dy, dz);
            }
            for (int dx = -WALL_X; dx <= WALL_X; dx++) {
                addIfAir(level, found, pos, dx, dy, WALL_Z_NORTH);
                addIfAir(level, found, pos, dx, dy, WALL_Z_SOUTH);
            }
        }
        // Pitched roof surface (stairs layer and the tiles beneath it) and the triangular gables.
        for (int step = 0; step <= ROOF_RIDGE - WALL_TOP; step++) {
            int dy = WALL_TOP + step;
            int halfW = 17 - step;
            for (int dz = WALL_Z_NORTH - 1; dz <= WALL_Z_SOUTH + 1; dz++) {
                if (halfW > 0) {
                    addIfAir(level, found, pos, -halfW, dy, dz);
                    addIfAir(level, found, pos, halfW, dy, dz);
                    if (halfW > 1) {
                        addIfAir(level, found, pos, -halfW + 1, dy, dz);
                        addIfAir(level, found, pos, halfW - 1, dy, dz);
                    }
                } else {
                    addIfAir(level, found, pos, 0, dy, dz);
                }
            }
            for (int dx = -halfW + 1; dx <= halfW - 1; dx++) {
                if (step == 0) continue;
                addIfAir(level, found, pos, dx, dy, WALL_Z_NORTH);
                addIfAir(level, found, pos, dx, dy, WALL_Z_SOUTH);
            }
        }
        // Floor holes leading down into the dungeons.
        for (int dx = -WALL_X + 1; dx <= WALL_X - 1; dx++) {
            for (int dz = WALL_Z_NORTH + 1; dz <= WALL_Z_SOUTH - 1; dz++) {
                addIfAir(level, found, pos, dx, 0, dz);
            }
        }
        this.pending.addAll(found);
    }

    private void addIfAir(ServerLevel level, Set<BlockPos> found, BlockPos.MutableBlockPos pos, int dx, int dy, int dz) {
        pos.set(this.center.getX() + dx, this.center.getY() + dy, this.center.getZ() + dz);
        if (level.isLoaded(pos) && level.getBlockState(pos).isAir()) {
            BlockPos cell = pos.immutable();
            if (this.deferred != null && this.deferred.test(cell)) return;
            found.add(cell);
        }
    }

    // ------------------------------------------------------------------------------------------
    // Space rifts and the "locked in" title
    // ------------------------------------------------------------------------------------------

    private void spawnRifts(ServerLevel level) {
        if (this.rifts != null && !this.rifts.isRemoved()) return;
        // Placed exactly on the castle center: the rift pattern is seeded from this block.
        this.rifts = AbyssalKingVfxEntity.spawn(level, AbyssalKingVfxEntity.KIND_RIFTS,
                new Vec3(this.center.getX(), this.center.getY(), this.center.getZ()), 0, this.king.getId());
    }

    private void removeRifts() {
        if (this.rifts != null) this.rifts.discard();
        this.rifts = null;
    }

    private static void showLockedTitle(ServerPlayer player) {
        player.connection.send(new ClientboundSetTitlesAnimationPacket(10, 60, 20));
        player.connection.send(new ClientboundSetTitleTextPacket(Component.translatable(
                "title.simpleskills.throne_hall_locked").withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD)));
        player.connection.send(new ClientboundSetSubtitleTextPacket(Component.translatable(
                "subtitle.simpleskills.throne_hall_locked").withStyle(ChatFormatting.LIGHT_PURPLE)));
    }

    // ------------------------------------------------------------------------------------------
    // Opening the hall again
    // ------------------------------------------------------------------------------------------

    private void restore(ServerLevel level, boolean dramatic) {
        RandomSource random = this.king.getRandom();
        int i = 0;
        for (BlockPos pos : this.placed) {
            if (!level.isLoaded(pos)) continue;
            BlockState state = level.getBlockState(pos);
            if (!isSealRock(state)) continue;
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            if (dramatic && (i++ % 3 == 0)) {
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state),
                        pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D, 5, 0.35D, 0.35D, 0.35D, 0.1D);
            }
        }
        if (dramatic && !this.placed.isEmpty()) {
            BlockPos any = this.placed.get(random.nextInt(this.placed.size()));
            level.playSound(null, any, SoundEvents.WITHER_BREAK_BLOCK, SoundSource.BLOCKS, 2.0F, 0.6F);
        }
        removeRifts();
        this.placed.clear();
        this.pending.clear();
        this.engaged.clear();
        this.state = STATE_OPEN;
        this.stateTicks = 0;
        ACTIVE.remove(this);
    }

    // ------------------------------------------------------------------------------------------
    // Invisible wall
    // ------------------------------------------------------------------------------------------

    private void enforceWall(ServerLevel level) {
        for (Player player : playersNear(level)) {
            if (!this.engaged.contains(player.getUUID())) continue;
            Vec3 p = player.position();
            if (isInside(p)) continue;

            double minX = this.center.getX() - WALL_X + 1.3D;
            double maxX = this.center.getX() + WALL_X - 0.3D;
            double minZ = this.center.getZ() + WALL_Z_NORTH + 1.3D;
            double maxZ = this.center.getZ() + WALL_Z_SOUTH - 0.3D;
            double x = Math.max(minX, Math.min(maxX, p.x));
            double z = Math.max(minZ, Math.min(maxZ, p.z));
            double y = Math.max(this.center.getY() + 1.0D, Math.min(this.center.getY() + ROOF_RIDGE - 2.0D, p.y));
            player.teleportTo(x, y, z);
            Vec3 toCenter = Vec3.atCenterOf(this.center.offset(0, 1, 5)).subtract(x, y, z);
            Vec3 push = new Vec3(toCenter.x, 0.0D, toCenter.z);
            if (push.lengthSqr() > 1.0E-4D) push = push.normalize().scale(0.6D);
            player.setDeltaMovement(push.x, 0.15D, push.z);
            player.needsSync = true;
            if (player instanceof ServerPlayer serverPlayer) serverPlayer.syncVelocity = true;
            level.sendParticles(ParticleTypes.REVERSE_PORTAL, x, y + 1.0D, z, 20, 0.4D, 0.8D, 0.4D, 0.05D);
            level.playSound(null, x, y, z, SoundEvents.DEEPSLATE_PLACE, SoundSource.HOSTILE, 1.4F, 0.5F);
        }
    }

    private void refreshEngaged(ServerLevel level) {
        Set<UUID> present = new HashSet<>();
        for (Player player : playersNear(level)) {
            present.add(player.getUUID());
            if (isInside(player.position())) this.engaged.add(player.getUUID());
        }
        Iterator<UUID> it = this.engaged.iterator();
        while (it.hasNext()) {
            if (!present.contains(it.next())) it.remove();
        }
    }

    /** Hall interior, in world coordinates (block-corner based: wall at dx = 16 spans [16, 17)). */
    private boolean isInside(Vec3 p) {
        double lx = p.x - this.center.getX();
        double ly = p.y - this.center.getY();
        double lz = p.z - this.center.getZ();
        return lx >= -WALL_X + 0.9D && lx <= WALL_X + 0.1D
                && lz >= WALL_Z_NORTH + 0.9D && lz <= WALL_Z_SOUTH + 0.1D
                && ly >= -1.5D && ly <= ROOF_RIDGE;
    }

    private boolean containsBlock(BlockPos pos) {
        return hallContains(this.center, pos);
    }

    private static boolean hallContains(BlockPos center, BlockPos pos) {
        int dx = pos.getX() - center.getX();
        int dy = pos.getY() - center.getY();
        int dz = pos.getZ() - center.getZ();
        return dx >= -WALL_X - 1 && dx <= WALL_X + 1
                && dz >= WALL_Z_NORTH - 1 && dz <= WALL_Z_SOUTH + 1
                && dy >= -1 && dy <= ROOF_RIDGE + 1;
    }

    private List<Player> playersNear(ServerLevel level) {
        BlockPos c = this.center;
        AABB box = new AABB(c.getX() - WALL_X - 40, c.getY() - 20, c.getZ() + WALL_Z_NORTH - 40,
                c.getX() + WALL_X + 40, c.getY() + ROOF_RIDGE + 20, c.getZ() + WALL_Z_SOUTH + 40);
        return level.getEntitiesOfClass(Player.class, box,
                player -> player.isAlive() && !player.isCreative() && !player.isSpectator());
    }

    private boolean anyPlayerInside(ServerLevel level, BlockPos hallCenter) {
        BlockPos previous = this.center;
        this.center = hallCenter;
        try {
            for (Player player : playersNear(level)) {
                if (isInside(player.position())) return true;
            }
            return false;
        } finally {
            this.center = previous;
        }
    }

    /**
     * Only a King standing in a generated castle seals anything: the gold aisle in front of the
     * throne must be there, so a command-spawned King never walls up random terrain.
     */
    static boolean isThroneHall(Level level, BlockPos hallCenter) {
        int gold = 0;
        for (int dz : new int[]{-10, -2, 6, 14, 22, 30}) {
            if (level.getBlockState(hallCenter.offset(0, 0, dz)).is(Blocks.GOLD_BLOCK)) gold++;
        }
        return gold >= 2;
    }

    // ------------------------------------------------------------------------------------------
    // Persistence
    // ------------------------------------------------------------------------------------------

    void save(ValueOutput output) {
        List<BlockPos> all = new ArrayList<>(this.placed);
        int[] data = new int[all.size() * 3];
        for (int i = 0; i < all.size(); i++) {
            BlockPos pos = all.get(i);
            data[i * 3] = pos.getX();
            data[i * 3 + 1] = pos.getY();
            data[i * 3 + 2] = pos.getZ();
        }
        output.putIntArray("ThroneHallSeal", data);
    }

    void load(ValueInput input) {
        this.placed.clear();
        int[] data = input.getIntArray("ThroneHallSeal").orElse(new int[0]);
        for (int i = 0; i + 2 < data.length; i += 3) {
            this.placed.add(new BlockPos(data[i], data[i + 1], data[i + 2]));
        }
    }
}
