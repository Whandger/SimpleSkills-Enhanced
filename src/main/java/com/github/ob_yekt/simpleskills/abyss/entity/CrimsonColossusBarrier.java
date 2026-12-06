package com.github.ob_yekt.simpleskills.abyss.entity;

import com.github.ob_yekt.simpleskills.SimpleSkillsSounds;
import com.github.ob_yekt.simpleskills.abyss.AbyssContent;
import com.github.ob_yekt.simpleskills.prayer.PrayerVisualEffects;
import com.mojang.math.Transformation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Brightness;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The Crimson Colossus arena seal.
 *
 * <p>When a player steps into the arena, a ring of giant crimson crystals tears its way out of the
 * ground around it (block-display entities, so no terrain is touched) while the camera shakes.
 * Crystals only fire their red lightning at a player who comes close to them, and an invisible
 * wall at the ring keeps every engaged player inside until the fight ends. When the fight ends the
 * crystals sink back into the earth; if the Colossus dies they shatter.</p>
 */
final class CrimsonColossusBarrier {
    /** Barrier radius: a 35-block-wide circle (35x35). */
    static final double RADIUS = 17.5D;
    /** Players this close to the ring are zapped by the nearest crystal. */
    private static final double CRYSTAL_ZAP_BAND = 4.0D;
    /** Past this distance from the ring an engaged player is considered gone (death, teleport). */
    private static final double RELEASE_DISTANCE = 14.0D;
    private static final double HEIGHT_BELOW = 8.0D;
    private static final double HEIGHT_ABOVE = 48.0D;

    private static final int CRYSTAL_COUNT = 14;
    public static final int RISE_TICKS = 44;
    private static final int SINK_TICKS = 30;
    /** Ticks between spawning a display entity and starting its interpolation (client must know it first). */
    private static final int INTERPOLATION_LEAD_TICKS = 2;

    private static final float ZAP_DAMAGE = 5.0F;
    private static final int ZAP_COOLDOWN_TICKS = 16;
    private static final double WALL_PUSH = 0.9D;

    static final int STATE_DOWN = 0;
    static final int STATE_RISING = 1;
    static final int STATE_UP = 2;
    static final int STATE_SINKING = 3;

    private static final DustParticleOptions CRIMSON_ENERGY = new DustParticleOptions(0xF6384C, 1.45F);
    /** Two invisible red ColorLight cells per crystal (low and mid height). */
    private static final int LIGHT_CELLS = CRYSTAL_COUNT * 2;
    private static final DustParticleOptions CRIMSON_DUST_BIG = new DustParticleOptions(0xB5122A, 2.4F);

    /** One shard of a crystal formation: a scaled, tilted block display. */
    private record Shard(Display.BlockDisplay display, Transformation hidden, Transformation shown) { }

    /** One giant crystal formation standing on the ring. */
    private static final class Crystal {
        final Vec3 base;
        final double height;
        final BlockState groundState;
        final List<Shard> shards = new ArrayList<>();

        Crystal(Vec3 base, double height, BlockState groundState) {
            this.base = base;
            this.height = height;
            this.groundState = groundState;
        }

        /** Point roughly two thirds up the main shard: where the lightning leaves the crystal. */
        Vec3 emitter(double playerY) {
            double top = this.base.y + this.height * 0.8D;
            double y = Math.max(this.base.y + 2.0D, Math.min(top, playerY + 3.5D));
            return new Vec3(this.base.x, y, this.base.z);
        }
    }

    private final CrimsonColossusEntity owner;
    /** Light owner id for the crystal ring, separate from the Colossus' attack lights. */
    private final UUID lightId;
    private final List<Crystal> crystals = new ArrayList<>();
    private final Set<UUID> engaged = new HashSet<>();
    private final Map<UUID, Long> zapCooldown = new HashMap<>();
    private int state = STATE_DOWN;
    private int stateTicks = 0;
    private Vec3 center = Vec3.ZERO;

    CrimsonColossusBarrier(CrimsonColossusEntity owner) {
        this.owner = owner;
        this.lightId = UUID.nameUUIDFromBytes(("colossus_barrier:" + owner.getUUID()).getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    int state() {
        return this.state;
    }

    boolean isSealed() {
        return this.state == STATE_RISING || this.state == STATE_UP;
    }

    /**
     * Server tick. {@code fightActive} is false while the Colossus is returning home or has no
     * home anchor; the seal then opens.
     */
    void tick(ServerLevel level, Vec3 arenaCenter, boolean fightActive) {
        this.stateTicks++;
        if (this.state == STATE_DOWN) {
            this.center = arenaCenter;
            if (fightActive && this.owner.getTarget() instanceof Player && anyPlayerInside(level)) {
                raise(level);
            }
            return;
        }

        if (this.state == STATE_SINKING) {
            tickSinking(level);
            return;
        }

        refreshEngaged(level);
        if (!fightActive || this.engaged.isEmpty()) {
            lower(level);
            return;
        }

        if (this.state == STATE_RISING) {
            tickRising(level);
            updateLight(level, Math.min(1.0D, (double) this.stateTicks / RISE_TICKS));
            if (this.stateTicks >= RISE_TICKS) {
                this.state = STATE_UP;
                this.stateTicks = 0;
            }
        } else {
            tickIdleShimmer(level);
            updateLight(level, 1.0D);
        }
        enforceWall(level);
    }

    /** The Colossus died: the crystals burst apart instead of sinking. */
    void shatter(ServerLevel level) {
        if (this.state == STATE_DOWN) return;
        for (Crystal crystal : this.crystals) {
            Vec3 mid = crystal.base.add(0.0D, crystal.height * 0.45D, 0.0D);
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,
                            AbyssContent.RED_CRYSTAL_BLOCK.defaultBlockState()),
                    mid.x, mid.y, mid.z, 60, 0.9D, crystal.height * 0.3D, 0.9D, 0.15D);
            level.sendParticles(CRIMSON_DUST_BIG, mid.x, mid.y, mid.z, 18, 0.8D, crystal.height * 0.3D, 0.8D, 0.02D);
            level.playSound(null, mid.x, mid.y, mid.z, SoundEvents.AMETHYST_BLOCK_BREAK,
                    SoundSource.HOSTILE, 2.2F, 0.55F);
        }
        discardAll();
    }

    /** Removes every crystal immediately (chunk unload, server stop, boss removed). */
    void discardAll() {
        CrimsonColossusLighting.release(this.lightId);
        for (Crystal crystal : this.crystals) {
            for (Shard shard : crystal.shards) shard.display.discard();
        }
        this.crystals.clear();
        this.engaged.clear();
        this.zapCooldown.clear();
        this.state = STATE_DOWN;
        this.stateTicks = 0;
    }

    // ------------------------------------------------------------------------------------------
    // State changes
    // ------------------------------------------------------------------------------------------

    private void raise(ServerLevel level) {
        discardAll();
        this.state = STATE_RISING;
        this.stateTicks = 0;

        for (Player player : playersNear(level)) {
            if (horizontalDistance(player) <= RADIUS - 1.0D) this.engaged.add(player.getUUID());
        }

        RandomSource random = this.owner.getRandom();
        double phase = random.nextDouble() * Math.PI * 2.0D;
        for (int i = 0; i < CRYSTAL_COUNT; i++) {
            double angle = phase + i * (Math.PI * 2.0D / CRYSTAL_COUNT);
            double x = this.center.x + Math.cos(angle) * (RADIUS + 0.6D);
            double z = this.center.z + Math.sin(angle) * (RADIUS + 0.6D);
            BlockPos ground = findGround(level, x, z);
            Vec3 base = new Vec3(x, ground.getY() + 1.0D, z);
            double height = 10.0D + random.nextDouble() * 5.0D;
            Crystal crystal = new Crystal(base, height, level.getBlockState(ground));
            buildShards(level, crystal, angle, random);
            this.crystals.add(crystal);
        }

        level.playSound(null, this.center.x, this.center.y, this.center.z, SoundEvents.WARDEN_EMERGE,
                SoundSource.HOSTILE, 3.0F, 0.6F);
        level.playSound(null, this.center.x, this.center.y, this.center.z, SimpleSkillsSounds.COLOSSUS_SLAM,
                SoundSource.HOSTILE, 2.5F, 0.55F);
    }

    private void lower(ServerLevel level) {
        if (this.state == STATE_SINKING || this.state == STATE_DOWN) return;
        this.state = STATE_SINKING;
        this.stateTicks = 0;
        this.engaged.clear();
        this.zapCooldown.clear();
        for (Crystal crystal : this.crystals) {
            for (Shard shard : crystal.shards) {
                shard.display.setTransformationInterpolationDelay(0);
                shard.display.setTransformationInterpolationDuration(SINK_TICKS);
                shard.display.setTransformation(shard.hidden);
            }
        }
        level.playSound(null, this.center.x, this.center.y, this.center.z, SoundEvents.BEACON_DEACTIVATE,
                SoundSource.HOSTILE, 2.5F, 0.6F);
    }

    // ------------------------------------------------------------------------------------------
    // Per-state ticking
    // ------------------------------------------------------------------------------------------

    private void tickRising(ServerLevel level) {
        if (this.stateTicks == INTERPOLATION_LEAD_TICKS) {
            // The displays now exist on the client at their buried pose: start the climb.
            for (Crystal crystal : this.crystals) {
                for (Shard shard : crystal.shards) {
                    shard.display.setTransformationInterpolationDelay(0);
                    shard.display.setTransformationInterpolationDuration(RISE_TICKS - INTERPOLATION_LEAD_TICKS);
                    shard.display.setTransformation(shard.shown);
                }
            }
        }

        // Earth bursting around each crystal while it climbs.
        if (this.stateTicks % 2 == 0) {
            for (Crystal crystal : this.crystals) {
                BlockParticleOption debris = new BlockParticleOption(ParticleTypes.BLOCK, crystal.groundState);
                level.sendParticles(debris, crystal.base.x, crystal.base.y + 0.2D, crystal.base.z,
                        14, 1.1D, 0.25D, 1.1D, 0.18D);
                level.sendParticles(CRIMSON_ENERGY, crystal.base.x, crystal.base.y + 0.6D, crystal.base.z,
                        4, 0.9D, 0.4D, 0.9D, 0.02D);
            }
        }
        if (this.stateTicks % 8 == 0) {
            float progress = (float) this.stateTicks / RISE_TICKS;
            for (int i = 0; i < this.crystals.size(); i += 3) {
                Vec3 base = this.crystals.get(i).base;
                level.playSound(null, base.x, base.y, base.z, SoundEvents.AMETHYST_BLOCK_RESONATE,
                        SoundSource.HOSTILE, 1.8F, 0.5F + progress * 0.4F);
            }
        }
        if (this.stateTicks == RISE_TICKS - 1) {
            level.playSound(null, this.center.x, this.center.y, this.center.z, SoundEvents.BEACON_ACTIVATE,
                    SoundSource.HOSTILE, 3.0F, 0.5F);
        }
    }

    private void tickSinking(ServerLevel level) {
        updateLight(level, 1.0D - Math.min(1.0D, (double) this.stateTicks / SINK_TICKS));
        if (this.stateTicks % 3 == 0) {
            for (Crystal crystal : this.crystals) {
                BlockParticleOption debris = new BlockParticleOption(ParticleTypes.BLOCK, crystal.groundState);
                level.sendParticles(debris, crystal.base.x, crystal.base.y + 0.2D, crystal.base.z,
                        8, 0.9D, 0.2D, 0.9D, 0.1D);
            }
        }
        if (this.stateTicks >= SINK_TICKS + 2) {
            discardAll();
        }
    }

    /**
     * Invisible red block light (ColorLight emitter) where each crystal stands, so the ring lights the
     * arena crimson. {@code strength} follows the crystals rising (0..1) and sinking (1..0).
     */
    private void updateLight(ServerLevel level, double strength) {
        if (this.crystals.isEmpty() || strength <= 0.0D) {
            CrimsonColossusLighting.release(this.lightId);
            return;
        }
        int lightLevel = (int) Math.round(15.0D * strength);
        List<CrimsonColossusLighting.Glow> glows = new ArrayList<>(this.crystals.size() * 2);
        for (Crystal crystal : this.crystals) {
            // Slightly inside the ring so the cell sits in the arena's open air, next to the crystal.
            double inX = this.center.x - crystal.base.x;
            double inZ = this.center.z - crystal.base.z;
            double len = Math.sqrt(inX * inX + inZ * inZ);
            if (len > 1.0E-4D) {
                inX /= len;
                inZ /= len;
            }
            double visible = crystal.height * strength;
            glows.add(new CrimsonColossusLighting.Glow(
                    crystal.base.add(inX * 1.6D, Math.min(1.5D, visible), inZ * 1.6D), lightLevel));
            glows.add(new CrimsonColossusLighting.Glow(
                    crystal.base.add(inX * 1.2D, Math.max(1.5D, visible * 0.6D), inZ * 1.2D), lightLevel));
        }
        CrimsonColossusLighting.update(this.lightId, level, glows, LIGHT_CELLS);
    }

    private void tickIdleShimmer(ServerLevel level) {
        if (this.stateTicks % 5 != 0 || this.crystals.isEmpty()) return;
        Crystal crystal = this.crystals.get(this.owner.getRandom().nextInt(this.crystals.size()));
        Vec3 p = crystal.base.add(0.0D, crystal.height * (0.3D + this.owner.getRandom().nextDouble() * 0.5D), 0.0D);
        level.sendParticles(CRIMSON_ENERGY, p.x, p.y, p.z, 3, 0.5D, 0.8D, 0.5D, 0.01D);
    }

    // ------------------------------------------------------------------------------------------
    // Wall and lightning
    // ------------------------------------------------------------------------------------------

    private void enforceWall(ServerLevel level) {
        long now = level.getGameTime();
        for (Player player : playersNear(level)) {
            if (!this.engaged.contains(player.getUUID())) continue;

            double dx = player.getX() - this.center.x;
            double dz = player.getZ() - this.center.z;
            double distance = Math.sqrt(dx * dx + dz * dz);
            if (distance < RADIUS - CRYSTAL_ZAP_BAND) continue;

            double norm = distance < 1.0E-5D ? 1.0D : distance;
            double outX = dx / norm;
            double outZ = dz / norm;

            // Lightning from the nearest crystal, only once the player is close to the ring.
            Crystal nearest = nearestCrystal(player.position());
            boolean zapReady = now >= this.zapCooldown.getOrDefault(player.getUUID(), 0L);
            if (nearest != null && zapReady) {
                this.zapCooldown.put(player.getUUID(), now + ZAP_COOLDOWN_TICKS);
                Vec3 from = nearest.emitter(player.getY());
                Vec3 to = player.position().add(0.0D, player.getBbHeight() * 0.55D, 0.0D);
                PrayerVisualEffects.playCrimsonConnection(level, from, to, 8);
                player.hurtServer(level, this.owner.damageSources().mobAttack(this.owner), ZAP_DAMAGE);
                level.playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE, 2.0F, 0.6F);
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, to.x, to.y, to.z,
                        16, 0.35D, 0.45D, 0.35D, 0.10D);
                knockInward(player, outX, outZ, 0.55D);
            }

            // The invisible wall itself: nobody engaged walks, dashes or flies past the ring.
            if (distance >= RADIUS - 1.0D) {
                if (distance > RADIUS + 0.25D) {
                    double inside = RADIUS - 1.4D;
                    double tx = this.center.x + outX * inside;
                    double tz = this.center.z + outZ * inside;
                    player.teleportTo(tx, player.getY(), tz);
                }
                knockInward(player, outX, outZ, WALL_PUSH);
                level.sendParticles(CRIMSON_ENERGY,
                        this.center.x + outX * RADIUS, player.getY() + 1.0D, this.center.z + outZ * RADIUS,
                        8, 0.25D, 0.8D, 0.25D, 0.01D);
            }
        }
    }

    private static void knockInward(Player player, double outX, double outZ, double strength) {
        player.setDeltaMovement(-outX * strength, Math.max(player.getDeltaMovement().y, 0.2D), -outZ * strength);
        player.needsSync = true;
        if (player instanceof ServerPlayer serverPlayer) serverPlayer.syncVelocity = true;
    }

    private Crystal nearestCrystal(Vec3 pos) {
        Crystal best = null;
        double bestSqr = Double.MAX_VALUE;
        for (Crystal crystal : this.crystals) {
            double dx = crystal.base.x - pos.x;
            double dz = crystal.base.z - pos.z;
            double sqr = dx * dx + dz * dz;
            if (sqr < bestSqr) {
                bestSqr = sqr;
                best = crystal;
            }
        }
        return best;
    }

    // ------------------------------------------------------------------------------------------
    // Player bookkeeping
    // ------------------------------------------------------------------------------------------

    private void refreshEngaged(ServerLevel level) {
        List<Player> near = playersNear(level);
        Set<UUID> present = new HashSet<>();
        for (Player player : near) {
            double distance = horizontalDistance(player);
            if (distance <= RADIUS - 1.0D) this.engaged.add(player.getUUID());
            if (distance <= RADIUS + RELEASE_DISTANCE) present.add(player.getUUID());
        }
        // Dead, disconnected, creative or far-away players no longer hold the seal.
        Iterator<UUID> it = this.engaged.iterator();
        while (it.hasNext()) {
            UUID id = it.next();
            if (!present.contains(id)) {
                it.remove();
                this.zapCooldown.remove(id);
            }
        }
    }

    private boolean anyPlayerInside(ServerLevel level) {
        for (Player player : playersNear(level)) {
            if (horizontalDistance(player) <= RADIUS - 1.5D) return true;
        }
        return false;
    }

    private List<Player> playersNear(ServerLevel level) {
        double r = RADIUS + RELEASE_DISTANCE;
        AABB box = new AABB(this.center.x - r, this.center.y - HEIGHT_BELOW, this.center.z - r,
                this.center.x + r, this.center.y + HEIGHT_ABOVE, this.center.z + r);
        return level.getEntitiesOfClass(Player.class, box,
                player -> player.isAlive() && !player.isCreative() && !player.isSpectator());
    }

    private double horizontalDistance(Player player) {
        double dx = player.getX() - this.center.x;
        double dz = player.getZ() - this.center.z;
        return Math.sqrt(dx * dx + dz * dz);
    }

    // ------------------------------------------------------------------------------------------
    // Crystal construction
    // ------------------------------------------------------------------------------------------

    /** Topmost solid block with open space above it near the arena floor height. */
    private BlockPos findGround(ServerLevel level, double x, double z) {
        int bx = (int) Math.floor(x);
        int bz = (int) Math.floor(z);
        int floorY = (int) Math.floor(this.center.y) - 1;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = floorY + 10; y >= floorY - 8; y--) {
            pos.set(bx, y, bz);
            BlockState here = level.getBlockState(pos);
            BlockState above = level.getBlockState(pos.above());
            if (!here.isAir() && here.isSolid() && !above.isSolid()) {
                return pos.immutable();
            }
        }
        return new BlockPos(bx, floorY, bz);
    }

    private void buildShards(ServerLevel level, Crystal crystal, double angle, RandomSource random) {
        // Outward radial and tangent directions: crystals lean away from the arena like a crown.
        Vector3f tangent = new Vector3f((float) -Math.sin(angle), 0.0F, (float) Math.cos(angle));
        float outX = (float) Math.cos(angle);
        float outZ = (float) Math.sin(angle);

        BlockState core = AbyssContent.RED_CRYSTAL_BLOCK.defaultBlockState();
        BlockState budding = AbyssContent.BUDDING_RED_CRYSTAL_BLOCK.defaultBlockState();

        float h = (float) crystal.height;
        // Main monolith.
        addShard(level, crystal, core, 0.0F, 0.0F, h, 2.1F, tangent,
                (float) Math.toRadians(-9.0D), (float) (angle + Math.PI / 4.0D));
        // Flanking shards on either side, shorter and leaning harder.
        float side = 1.5F + random.nextFloat() * 0.4F;
        addShard(level, crystal, budding, tangent.x * side + outX * 0.4F, tangent.z * side + outZ * 0.4F,
                h * (0.5F + random.nextFloat() * 0.12F), 1.25F, rotateAround(tangent, 0.45D),
                (float) Math.toRadians(-20.0D), (float) (angle + 0.3D));
        addShard(level, crystal, core, -tangent.x * side + outX * 0.3F, -tangent.z * side + outZ * 0.3F,
                h * (0.38F + random.nextFloat() * 0.1F), 1.05F, rotateAround(tangent, -0.45D),
                (float) Math.toRadians(-24.0D), (float) (angle - 0.4D));
        // A small inner shard pointing into the arena for depth.
        addShard(level, crystal, budding, -outX * 1.1F, -outZ * 1.1F,
                h * 0.26F, 0.8F, tangent, (float) Math.toRadians(14.0D), (float) angle);
    }

    /** Tilts the tilt axis around Y so side shards splay away from the main monolith. */
    private static Vector3f rotateAround(Vector3f tangent, double yaw) {
        return new Vector3f(tangent).rotateY((float) yaw);
    }

    private void addShard(ServerLevel level, Crystal crystal, BlockState state, float offsetX, float offsetZ,
                          float height, float thickness, Vector3f tiltAxis, float tilt, float spin) {
        Transformation shown = shardTransform(offsetX, offsetZ, -1.2F, height, thickness, tiltAxis, tilt, spin);
        Transformation hidden = shardTransform(offsetX, offsetZ, -height - 2.5F, height, thickness, tiltAxis, tilt, spin);

        Display.BlockDisplay display = new Display.BlockDisplay(EntityTypes.BLOCK_DISPLAY, level) {
            @Override
            public boolean shouldBeSaved() {
                // Pure combat visuals: never written to disk, so no orphan crystals after a restart.
                return false;
            }
        };
        display.setPos(crystal.base.x, crystal.base.y, crystal.base.z);
        display.setBlockState(state);
        display.setTransformation(hidden);
        display.setBrightnessOverride(Brightness.FULL_BRIGHT);
        display.setViewRange(2.5F);
        display.setShadowRadius(0.0F);
        display.addTag("simpleskills_colossus_barrier");
        level.addFreshEntity(display);
        crystal.shards.add(new Shard(display, hidden, shown));
    }

    private static Transformation shardTransform(float offsetX, float offsetZ, float baseY, float height,
                                                 float thickness, Vector3f tiltAxis, float tilt, float spin) {
        Matrix4f matrix = new Matrix4f()
                .translate(offsetX, baseY, offsetZ)
                .rotate(new Quaternionf().rotateAxis(tilt, tiltAxis.x, tiltAxis.y, tiltAxis.z))
                .rotateY(spin)
                .scale(thickness, height, thickness)
                .translate(-0.5F, 0.0F, -0.5F);
        return new Transformation(matrix);
    }
}
