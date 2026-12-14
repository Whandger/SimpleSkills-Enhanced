package com.github.ob_yekt.simpleskills.abyss.entity;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.github.ob_yekt.simpleskills.abyss.AbyssWorldgen;
import com.github.ob_yekt.simpleskills.summoning.ShadowSummonAccess;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * The Watcher (O Observador): a tall (~1.5x Steve), hunched Abyssal stalker that observes from
 * afar (~50 blocks), warns with eerie sounds and crimson glows, freezes & tilts its head when
 * stared at (retreating to darkness/cover if stared at too long), silently repositions to closer
 * vantage points out of sight, and erupts into a silent predatory sprint after 3 unheeded warnings.
 */
public final class TheWatcherEntity extends Monster {
    public static final int STATE_OBSERVING = 0;
    public static final int STATE_APPROACHING = 1;
    public static final int STATE_RETREATING = 2;
    public static final int STATE_HUNTING = 3;

    private static final double OBSERVE_RANGE = 100.0D;
    private static final double WARNING_RANGE = 50.0D;
    private static final int WARNING_INTERVAL_TICKS = 130; // ~6.5s between eerie warnings
    private static final int STARE_TILT_START_TICKS = 20;  // ~1.0s eerie head tilt + glow when spotted
    private static final int STARE_RETREAT_TICKS = 35;     // ~1.75s before backing away for 15s
    private static final int RETREAT_DURATION_TICKS = 300; // 15 seconds backing away before resuming pursuit
    private static final int REPOSITION_UNSEEN_TICKS = 150; // 7.5s out of sight before silent vantage move
    private static final double HUNT_SPEED_MODIFIER = 2.65D; // Fast predatory sprint with clean close-range braking

    public static final EntityType<TheWatcherEntity> TYPE = registerType();

    private static final EntityDataAccessor<Integer> DATA_WATCHER_STATE =
            SynchedEntityData.defineId(TheWatcherEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_WARNINGS =
            SynchedEntityData.defineId(TheWatcherEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_STARE_TICKS =
            SynchedEntityData.defineId(TheWatcherEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_GLOW_TICKS =
            SynchedEntityData.defineId(TheWatcherEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_ATTACK_TICK =
            SynchedEntityData.defineId(TheWatcherEntity.class, EntityDataSerializers.INT);

    private int approachTimer;
    private int unseenTicks;
    private int repositionCooldown;
    private int retreatTicksRemaining;
    private int pillarLeapCooldown;
    private boolean warningActive;
    @Nullable private BlockPos retreatTargetPos;
    @Nullable private UUID focusedPlayerUuid;
    /**
     * Natural Watchers belong to the Abyss: they only stalk players inside it and are removed if they end up
     * above it. Spawn-egg, command and spawner Watchers are free to stay wherever they were placed.
     */
    private boolean abyssBound = true;
    /** Small margin above the layer so crystal formations poking over the boundary still count. */
    private static final int ABYSS_MARGIN = 3;

    public TheWatcherEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 35;
    }

    private static EntityType<TheWatcherEntity> registerType() {
        Identifier id = Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "the_watcher");
        ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, id);
        EntityType<TheWatcherEntity> type = Registry.register(
                BuiltInRegistries.ENTITY_TYPE,
                id,
                EntityType.Builder.<TheWatcherEntity>of(TheWatcherEntity::new, MobCategory.MONSTER)
                        .sized(0.78F, 2.75F) // ~1.5x Steve's 1.8m height
                        .clientTrackingRange(12)
                        .updateInterval(2)
                        .build(key)
        );
        FabricDefaultAttributeRegistry.register(type, createAttributes());
        return type;
    }

    public static void register() {}

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 80.0D)          // 2x Enderman HP (40 -> 80)
                .add(Attributes.MOVEMENT_SPEED, 0.25D)
                .add(Attributes.ATTACK_DAMAGE, 21.0D)       // 1.5x buffed damage (14 -> 21)
                .add(Attributes.ATTACK_KNOCKBACK, 0.8D)
                .add(Attributes.ARMOR, 6.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.45D)
                .add(Attributes.FOLLOW_RANGE, 100.0D)
                .add(Attributes.STEP_HEIGHT, 1.25D);
    }

    public static boolean checkWatcherSpawnRules(EntityType<TheWatcherEntity> type, ServerLevelAccessor level,
                                                 EntitySpawnReason reason, BlockPos pos, RandomSource random) {
        if (!AbyssMobUtils.canSpawnInAbyss(level, pos, reason)) return false;
        if (reason == EntitySpawnReason.SPAWN_ITEM_USE || reason == EntitySpawnReason.COMMAND) return true;
        if (!level.getBlockState(pos.below()).isSolidRender()) return false;
        // Strict maximum of 1 Watcher per 100-block radius
        List<TheWatcherEntity> nearby = level.getEntitiesOfClass(
                TheWatcherEntity.class, new AABB(pos).inflate(100.0D));
        return nearby.isEmpty();
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_WATCHER_STATE, STATE_OBSERVING);
        builder.define(DATA_WARNINGS, 0);
        builder.define(DATA_STARE_TICKS, 0);
        builder.define(DATA_GLOW_TICKS, 0);
        builder.define(DATA_ATTACK_TICK, 0);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        // Close-range melee goal uses controlled speed to prevent 1-block overshoot jitter;
        // long-range hunting sprint speed (HUNT_SPEED_MODIFIER) is driven by tickHunting().
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.05D, true) {
            @Override
            public boolean canUse() {
                return getWatcherState() == STATE_HUNTING && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                return getWatcherState() == STATE_HUNTING && super.canContinueToUse();
            }
        });
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
    }

    public int getWatcherState() { return this.entityData.get(DATA_WATCHER_STATE); }
    public int getWarnings() { return this.entityData.get(DATA_WARNINGS); }
    public int getStareTicks() { return this.entityData.get(DATA_STARE_TICKS); }
    public int getGlowTicks() { return this.entityData.get(DATA_GLOW_TICKS); }
    public int getAttackTick() { return this.entityData.get(DATA_ATTACK_TICK); }
    @Nullable public UUID getFocusedPlayerUuid() { return this.focusedPlayerUuid; }

    private void clearFocus() {
        this.focusedPlayerUuid = null;
        this.setTarget(null);
    }

    private void setWatcherState(int state) {
        this.entityData.set(DATA_WATCHER_STATE, state);
    }

    public float getCrimsonGlowIntensity(float partialTick) {
        int state = getWatcherState();
        int glow = getGlowTicks();
        int stare = getStareTicks();
        float pulse = 0.0F;
        if (glow > 0) {
            pulse = Math.max(pulse, Mth.clamp((glow - partialTick) / 30.0F, 0.0F, 1.0F));
        }
        if (stare > STARE_TILT_START_TICKS) {
            float stareRamp = Mth.clamp((stare - STARE_TILT_START_TICKS) / 60.0F, 0.0F, 0.72F);
            pulse = Math.max(pulse, stareRamp * (0.75F + 0.25F * Mth.sin((this.tickCount + partialTick) * 0.18F)));
        }
        if (state == STATE_HUNTING) {
            pulse = Math.max(pulse, 0.78F + 0.22F * Mth.sin((this.tickCount + partialTick) * 0.35F));
        }
        return pulse;
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide() || !(this.level() instanceof ServerLevel serverLevel)) return;

        int glow = getGlowTicks();
        if (glow > 0) this.entityData.set(DATA_GLOW_TICKS, glow - 1);
        int atk = getAttackTick();
        if (atk > 0) this.entityData.set(DATA_ATTACK_TICK, atk - 1);
        if (this.repositionCooldown > 0) this.repositionCooldown--;
        if (this.pillarLeapCooldown > 0) this.pillarLeapCooldown--;

        if (this.abyssBound && this.tickCount % 40 == 0 && !isInAbyss(serverLevel, this.getY())
                && !this.isPersistenceRequired() && !isShadowSummon()) {
            this.discard();
            return;
        }

        Player subject = findTrackedPlayer(serverLevel);
        if (subject == null) {
            clearFocus();
            if (getWatcherState() != STATE_OBSERVING) {
                setWatcherState(STATE_OBSERVING);
                this.entityData.set(DATA_WARNINGS, 0);
                this.entityData.set(DATA_STARE_TICKS, 0);
                this.approachTimer = 0;
                this.warningActive = false;
                this.retreatTargetPos = null;
                this.retreatTicksRemaining = 0;
            }
            this.getNavigation().stop();
            return;
        }

        int state = getWatcherState();
        if (state == STATE_HUNTING) {
            tickHunting(serverLevel, subject);
            return;
        }

        // Always keep head fixed on the player within its 100-block awareness
        this.getLookControl().setLookAt(subject, 30.0F, 30.0F);
        double distSq = this.distanceToSqr(subject);

        // If player walks right up into melee range (< 5.2 blocks), snap into Hunting!
        if (distSq <= 5.2D * 5.2D && this.hasLineOfSight(subject)) {
            beginHunting(subject);
            return;
        }

        boolean lookedAt = isPlayerLookingAtMe(subject);
        boolean hasLos = this.hasLineOfSight(subject);

        if (lookedAt) {
            this.unseenTicks = 0;
            int stare = getStareTicks() + 1;
            this.entityData.set(DATA_STARE_TICKS, stare);

            // Direct gaze halts approach & pauses warnings
            this.approachTimer = Math.max(0, this.approachTimer - 2);
            if (stare % 65 == 0 && getWarnings() > 0) {
                this.entityData.set(DATA_WARNINGS, getWarnings() - 1);
            }

            // If player stared it back outside the 50-block warning radius, silence warnings
            if (distSq > WARNING_RANGE * WARNING_RANGE && this.warningActive) {
                this.warningActive = false;
                this.entityData.set(DATA_WARNINGS, 0);
                this.approachTimer = 0;
            }

            if (stare < STARE_RETREAT_TICKS) {
                // Frozen motionless briefly while tilting its head & glowing red
                this.getNavigation().stop();
                if (state == STATE_APPROACHING) {
                    setWatcherState(STATE_OBSERVING);
                }
            } else {
                // Spotted -> retreat backward for ~15 seconds before resuming pursuit!
                if (state != STATE_RETREATING) {
                    setWatcherState(STATE_RETREATING);
                    this.retreatTargetPos = findCoverOrDarkSpot(serverLevel, subject);
                }
                this.retreatTicksRemaining = RETREAT_DURATION_TICKS;
                tickRetreating(serverLevel, subject);
            }
            return;
        }

        // Player is NOT looking directly at The Watcher
        if (getStareTicks() > 0) {
            this.entityData.set(DATA_STARE_TICKS, Math.max(0, getStareTicks() - 3));
        }

        // Continue backing away for the full ~15-second retreat window before stalking again!
        if (state == STATE_RETREATING && this.retreatTicksRemaining > 0) {
            this.retreatTicksRemaining--;
            tickRetreating(serverLevel, subject);
            if (distSq > WARNING_RANGE * WARNING_RANGE && this.warningActive) {
                this.warningActive = false;
                this.entityData.set(DATA_WARNINGS, 0);
                this.approachTimer = 0;
            }
            if (this.retreatTicksRemaining <= 0) {
                setWatcherState(STATE_APPROACHING);
                this.retreatTargetPos = null;
            }
            return;
        }

        if (!hasLos) {
            this.unseenTicks++;
            if (!this.warningActive && this.unseenTicks >= REPOSITION_UNSEEN_TICKS
                    && this.repositionCooldown <= 0 && distSq > 54.0D * 54.0D) {
                if (trySilentVantageReposition(serverLevel, subject)) {
                    this.unseenTicks = 0;
                    this.repositionCooldown = 320;
                    setWatcherState(STATE_OBSERVING);
                    return;
                }
            }
        } else {
            this.unseenTicks = 0;
        }

        if (state == STATE_RETREATING) {
            setWatcherState(STATE_APPROACHING);
            this.retreatTargetPos = null;
        }

        // Entering 50 blocks activates the persistent warning sequence — fleeing does NOT cancel it!
        if (!this.warningActive && distSq <= WARNING_RANGE * WARNING_RANGE) {
            this.warningActive = true;
            this.approachTimer = WARNING_INTERVAL_TICKS - 10; // Emit first warning promptly upon reaching 50m
        }

        // Creep slowly & stealthily toward the player whenever they aren't looking directly at it
        if (getWatcherState() != STATE_APPROACHING) {
            setWatcherState(STATE_APPROACHING);
        }
        if (this.tickCount % 10 == 0 && distSq > 6.5D * 6.5D) {
            // Very slow stealthy creep while unseen (0.56x base speed)
            this.getNavigation().moveTo(subject, 0.56D);
        }

        // Only emit warnings & escalate to hunt once warningActive (entered 30-block range)
        if (this.warningActive) {
            this.approachTimer++;
            int warnings = getWarnings();
            if (this.approachTimer >= WARNING_INTERVAL_TICKS) {
                this.approachTimer = 0;
                int nextWarnings = warnings + 1;
                this.entityData.set(DATA_WARNINGS, nextWarnings);

                if (nextWarnings >= 3) {
                    beginHunting(subject);
                } else {
                    emitWarningCue(serverLevel, subject, nextWarnings);
                }
            }
        }
    }

    private void tickRetreating(ServerLevel level, Player subject) {
        if (this.retreatTargetPos == null || this.blockPosition().distSqr(this.retreatTargetPos) < 2.5D
                || this.tickCount % 30 == 0) {
            this.retreatTargetPos = findCoverOrDarkSpot(level, subject);
        }
        if (this.retreatTargetPos != null) {
            this.getNavigation().moveTo(
                    this.retreatTargetPos.getX() + 0.5D,
                    this.retreatTargetPos.getY(),
                    this.retreatTargetPos.getZ() + 0.5D,
                    0.78D);
        }
    }

    private void tickHunting(ServerLevel level, Player subject) {
        if (this.getTarget() != subject) {
            this.setTarget(subject);
        }
        // Keep relentless chase pressure across its 100-block territory; release focus if player escapes
        // the territory or climbs out of the Abyss.
        if (this.distanceToSqr(subject) > 96.0D * 96.0D || !canStalk(level, subject)) {
            setWatcherState(STATE_OBSERVING);
            this.entityData.set(DATA_WARNINGS, 0);
            this.warningActive = false;
            clearFocus();
            return;
        }

        double dx = subject.getX() - this.getX();
        double dy = subject.getY() - this.getY();
        double dz = subject.getZ() - this.getZ();
        double horizDistSq = dx * dx + dz * dz;

        this.getLookControl().setLookAt(subject, 60.0F, 60.0F);

        // Anti-pillar leap: if the player builds a 2–4 block tower above The Watcher, leap straight up onto them!
        if (dy > 1.35D && horizDistSq <= 6.5D * 6.5D && this.onGround() && this.pillarLeapCooldown <= 0) {
            double clampedRise = Mth.clamp(dy + 0.95D, 2.2D, 5.2D);
            double vy = Math.sqrt(2.0D * 0.08D * clampedRise);
            double hLen = Math.max(0.001D, Math.sqrt(horizDistSq));
            double hSpeed = Mth.clamp(hLen * 0.14D, 0.20D, 0.48D);
            this.setDeltaMovement(dx / hLen * hSpeed, vy, dz / hLen * hSpeed);
            this.needsSync = true;
            this.pillarLeapCooldown = 32;
            this.getNavigation().stop();
        } else if (this.isWithinMeleeAttackRange(subject) && horizDistSq <= 2.15D * 2.15D && Math.abs(dy) <= 1.8D) {
            // Stop rapid side-to-side overshoot/jitter once solidly inside melee reach so combat feels clean
            this.getNavigation().stop();
            Vec3 vel = this.getDeltaMovement();
            this.setDeltaMovement(vel.x * 0.25D, vel.y, vel.z * 0.25D);
        } else if ((!this.isWithinMeleeAttackRange(subject) || horizDistSq > 2.35D * 2.35D) && this.tickCount % 4 == 0) {
            this.getNavigation().moveTo(subject, HUNT_SPEED_MODIFIER);
        }

        // Faint dark smoke trail while sprinting silently
        if (this.tickCount % 6 == 0) {
            level.sendParticles(ParticleTypes.SMOKE,
                    this.getX(), this.getY() + 0.9D, this.getZ(),
                    1, 0.20D, 0.45D, 0.20D, 0.005D);
        }
    }

    // --- Transcendent Legs ("Phantom Stride") innate mobility on The Watcher ---

    @Override
    public float maxUpStep() {
        return Math.max(super.maxUpStep(), 1.25F);
    }

    @Override
    protected float getBlockSpeedFactor() {
        BlockPos below = BlockPos.containing(this.getX(), this.getBoundingBox().minY - 0.2D, this.getZ());
        BlockState state = this.level().getBlockState(below);
        if (state.is(Blocks.SOUL_SAND) || state.is(Blocks.HONEY_BLOCK)) {
            return 1.0F;
        }
        return super.getBlockSpeedFactor();
    }

    @Override
    public void makeStuckInBlock(BlockState state, Vec3 motionMultiplier) {
        if (state.is(Blocks.COBWEB) || state.is(Blocks.POWDER_SNOW) || state.is(Blocks.SWEET_BERRY_BUSH)) {
            return;
        }
        super.makeStuckInBlock(state, motionMultiplier);
    }

    private void beginHunting(Player target) {
        this.focusedPlayerUuid = target.getUUID();
        setWatcherState(STATE_HUNTING);
        this.entityData.set(DATA_STARE_TICKS, 0);
        this.entityData.set(DATA_GLOW_TICKS, 0);
        this.setTarget(target);
        // Deliberately NO sound on hunt start or during chase for pure psychological dread!
    }

    private void emitWarningCue(ServerLevel level, Player subject, int warningStage) {
        this.entityData.set(DATA_GLOW_TICKS, 34);
        // Unsettling low sound audible across the cavern as a warning clue
        SoundEvent sound = warningStage == 1 ? SoundEvents.WARDEN_NEARBY_CLOSER : SoundEvents.WARDEN_NEARBY_CLOSEST;
        level.playSound(null, this.getX(), this.getY() + 1.8D, this.getZ(),
                sound, SoundSource.HOSTILE, 2.2F, warningStage == 1 ? 0.65F : 0.52F);
        if (subject instanceof ServerPlayer sp && this.distanceToSqr(sp) > 22.0D * 22.0D) {
            // Subtle directional echo so the player can hear warnings even at ~50 blocks
            sp.level().playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                    SoundEvents.AMBIENT_CAVE.value(), SoundSource.HOSTILE, 0.55F, 0.6F);
        }
        level.sendParticles(ParticleTypes.CRIMSON_SPORE,
                this.getX(), this.getY() + 1.8D, this.getZ(),
                8, 0.35D, 0.70D, 0.35D, 0.015D);
    }

    /** Finds a nearby shadowy or line-of-sight-breaking position away from the player. */
    @Nullable
    private BlockPos findCoverOrDarkSpot(ServerLevel level, Player subject) {
        Vec3 away = this.position().subtract(subject.position());
        double len = Math.max(0.001D, Math.hypot(away.x, away.z));
        double ax = away.x / len;
        double az = away.z / len;

        BlockPos best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < 14; i++) {
            double angle = (this.random.nextDouble() - 0.5D) * 1.9D;
            double dist = 5.0D + this.random.nextDouble() * 8.0D;
            double dx = ax * Math.cos(angle) - az * Math.sin(angle);
            double dz = ax * Math.sin(angle) + az * Math.cos(angle);
            int tx = Mth.floor(this.getX() + dx * dist);
            int tz = Mth.floor(this.getZ() + dz * dist);
            BlockPos stand = findStandableY(level, tx, Mth.floor(this.getY()), tz, 5);
            if (stand == null) continue;

            int light = level.getMaxLocalRawBrightness(stand);
            double score = (15 - light) * 2.5D + stand.distToCenterSqr(subject.position()) * 0.05D;
            // Big bonus if this spot actually breaks line of sight to the player
            Vec3 eye = Vec3.atCenterOf(stand).add(0.0D, 2.2D, 0.0D);
            if (!level.clip(new net.minecraft.world.level.ClipContext(
                    subject.getEyePosition(), eye,
                    net.minecraft.world.level.ClipContext.Block.VISUAL,
                    net.minecraft.world.level.ClipContext.Fluid.NONE, this)).getType()
                    .equals(net.minecraft.world.phys.HitResult.Type.MISS)) {
                score += 25.0D;
            }
            if (score > bestScore) {
                bestScore = score;
                best = stand;
            }
        }
        return best;
    }

    /**
     * Silently repositions The Watcher to a valid closer rock ledge/perch completely outside
     * every player's field of view (never used during Stage 3 Hunting).
     */
    private boolean trySilentVantageReposition(ServerLevel level, Player subject) {
        double currentDist = Math.sqrt(this.distanceToSqr(subject));
        double targetMin = Math.max(14.0D, currentDist * 0.45D);
        double targetMax = Math.min(36.0D, Math.max(20.0D, currentDist * 0.85D));

        Vec3 look = subject.getLookAngle();
        for (int attempt = 0; attempt < 20; attempt++) {
            double angle = this.random.nextDouble() * Math.PI * 2.0D;
            double dist = Mth.lerp(this.random.nextDouble(), targetMin, targetMax);
            int tx = Mth.floor(subject.getX() + Math.cos(angle) * dist);
            int tz = Mth.floor(subject.getZ() + Math.sin(angle) * dist);
            // Prefer slightly elevated rock outcrops (+0 to +8 blocks above player)
            int baseY = Mth.floor(subject.getY()) + this.random.nextInt(9) - 2;
            BlockPos perch = findStandableY(level, tx, baseY, tz, 6);
            if (perch == null) continue;
            // Never pop out of the Abyss: a perch must stay inside the layer.
            if (this.abyssBound && !AbyssWorldgen.isAbyssY(perch.getY())) continue;

            Vec3 toPerch = Vec3.atCenterOf(perch).add(0.0D, 1.8D, 0.0D).subtract(subject.getEyePosition()).normalize();
            // Must be outside the player's forward cone so it never pops into view
            if (look.dot(toPerch) > 0.25D) continue;

            // Also ensure no other player is looking directly at the destination
            boolean seenByAnyone = false;
            for (Player p : level.players()) {
                if (!p.isAlive() || p.isSpectator()) continue;
                Vec3 dir = Vec3.atCenterOf(perch).add(0.0D, 1.8D, 0.0D).subtract(p.getEyePosition());
                if (dir.lengthSqr() < 10.0D * 10.0D || p.getLookAngle().dot(dir.normalize()) > 0.35D) {
                    seenByAnyone = true;
                    break;
                }
            }
            if (seenByAnyone) continue;

            this.getNavigation().stop();
            this.setPos(perch.getX() + 0.5D, perch.getY(), perch.getZ() + 0.5D);
            this.getLookControl().setLookAt(subject, 180.0F, 90.0F);
            return true;
        }
        return false;
    }

    @Nullable
    private static BlockPos findStandableY(ServerLevel level, int x, int centerY, int z, int radiusY) {
        for (int dy = 0; dy <= radiusY; dy++) {
            for (int sign : new int[]{1, -1}) {
                int y = centerY + dy * sign;
                BlockPos pos = new BlockPos(x, y, z);
                if (level.getBlockState(pos.below()).isSolidRender()
                        && level.getBlockState(pos).isAir()
                        && level.getBlockState(pos.above()).isAir()
                        && level.getBlockState(pos.above(2)).isAir()) {
                    return pos;
                }
                if (dy == 0) break;
            }
        }
        return null;
    }

    private boolean isPlayerLookingAtMe(Player player) {
        if (!this.hasLineOfSight(player)) return false;
        Vec3 look = player.getLookAngle().normalize();
        Vec3 toHead = new Vec3(this.getX(), this.getY() + 2.15D, this.getZ())
                .subtract(player.getEyePosition());
        double dist = toHead.length();
        if (dist < 0.001D) return true;
        double dot = look.dot(toHead.scale(1.0D / dist));
        // Slightly wider cone at close range, tighter cone at 50m (matching vanilla Enderman feel)
        double threshold = 1.0D - (0.045D / Math.max(1.0D, dist * 0.14D));
        return dot > Math.min(0.985D, Math.max(0.90D, threshold));
    }

    private boolean isPlayerFocusedByAnotherWatcher(ServerLevel level, Player player) {
        UUID playerUuid = player.getUUID();
        List<TheWatcherEntity> nearby = level.getEntitiesOfClass(
                TheWatcherEntity.class,
                player.getBoundingBox().inflate(OBSERVE_RANGE),
                other -> other != this && other.isAlive() && !other.isRemoved()
        );
        for (TheWatcherEntity other : nearby) {
            if (!playerUuid.equals(other.focusedPlayerUuid)) continue;
            if (!playerUuid.equals(this.focusedPlayerUuid) || other.getId() < this.getId()) {
                return true;
            }
        }
        return false;
    }

    @Nullable
    private Player findTrackedPlayer(ServerLevel level) {
        // Keep focus on our already-claimed player until they leave 100 blocks or die
        if (this.focusedPlayerUuid != null) {
            Player focused = level.getPlayerByUUID(this.focusedPlayerUuid);
            if (focused != null && focused.isAlive() && !focused.isCreative() && !focused.isSpectator()
                    && canStalk(level, focused) && this.distanceToSqr(focused) <= OBSERVE_RANGE * OBSERVE_RANGE
                    && !isPlayerFocusedByAnotherWatcher(level, focused)) {
                return focused;
            }
            this.focusedPlayerUuid = null;
        }

        LivingEntity current = this.getTarget();
        if (current instanceof Player p && p.isAlive() && !p.isCreative() && !p.isSpectator()
                && canStalk(level, p) && this.distanceToSqr(p) <= OBSERVE_RANGE * OBSERVE_RANGE
                && !isPlayerFocusedByAnotherWatcher(level, p)) {
            this.focusedPlayerUuid = p.getUUID();
            return p;
        }

        // Only 1 Watcher within 100 blocks may focus a given player at a time
        Player closest = null;
        double best = OBSERVE_RANGE * OBSERVE_RANGE;
        for (Player p : level.players()) {
            if (!p.isAlive() || p.isCreative() || p.isSpectator() || !canStalk(level, p)) continue;
            double d = this.distanceToSqr(p);
            if (d < best && !isPlayerFocusedByAnotherWatcher(level, p)) {
                best = d;
                closest = p;
            }
        }
        if (closest != null) {
            this.focusedPlayerUuid = closest.getUUID();
        }
        return closest;
    }

    /** A natural Watcher only notices players who are inside the Abyss, never miners in the deepslate above it. */
    private boolean canStalk(ServerLevel level, Player player) {
        return !this.abyssBound || isInAbyss(level, player.getY());
    }

    private static boolean isInAbyss(ServerLevel level, double y) {
        return AbyssWorldgen.isOverworld(level)
                && y >= AbyssWorldgen.MIN_Y && y <= AbyssWorldgen.MAX_Y + ABYSS_MARGIN;
    }

    private boolean isShadowSummon() {
        return (Object) this instanceof ShadowSummonAccess shadow && shadow.simpleskills$isShadowSummon();
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                        EntitySpawnReason reason, @Nullable SpawnGroupData groupData) {
        this.abyssBound = reason == EntitySpawnReason.NATURAL || reason == EntitySpawnReason.CHUNK_GENERATION;
        return super.finalizeSpawn(level, difficulty, reason, groupData);
    }

    @Override
    protected AABB getAttackBoundingBox(double horizontalExpansion) {
        // Extended melee sweep matching The Watcher's long Abyssal arms (~2.9 blocks reach + vertical margin)
        return super.getAttackBoundingBox(horizontalExpansion * 2.65D).inflate(0.0D, 0.55D, 0.0D);
    }

    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        this.entityData.set(DATA_ATTACK_TICK, 12);
        boolean hit = super.doHurtTarget(level, target);
        if (hit && target instanceof LivingEntity living) {
            AbyssMobUtils.applyCrimsonBlight(living, this, 140, 1);
        }
        return hit;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        boolean hurt = super.hurtServer(level, source, amount);
        if (hurt && source.getEntity() instanceof Player attacker
                && !attacker.isCreative() && !attacker.isSpectator()
                && !isPlayerFocusedByAnotherWatcher(level, attacker)) {
            beginHunting(attacker);
        }
        return hurt;
    }

    @Override
    public void die(DamageSource damageSource) {
        clearFocus();
        super.die(damageSource);
    }

    @Override
    public void remove(Entity.RemovalReason reason) {
        clearFocus();
        super.remove(reason);
    }

    @Override
    protected SoundEvent getAmbientSound() {
        // Completely silent during Stage 3 chase!
        return null;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.WARDEN_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.WARDEN_DEATH;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        // Silent during the hunting sprint!
        if (getWatcherState() != STATE_HUNTING) {
            this.playSound(SoundEvents.DEEPSLATE_STEP, 0.25F, 0.55F);
        }
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("WatcherState", getWatcherState());
        output.putInt("Warnings", getWarnings());
        output.putBoolean("WarningActive", this.warningActive);
        output.putBoolean("AbyssBound", this.abyssBound);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        setWatcherState(input.getIntOr("WatcherState", STATE_OBSERVING));
        this.entityData.set(DATA_WARNINGS, input.getIntOr("Warnings", 0));
        this.warningActive = input.getBooleanOr("WarningActive", false);
        this.abyssBound = input.getBooleanOr("AbyssBound", true);
    }
}
