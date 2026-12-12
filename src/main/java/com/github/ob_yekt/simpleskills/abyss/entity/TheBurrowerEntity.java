package com.github.ob_yekt.simpleskills.abyss.entity;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.github.ob_yekt.simpleskills.abyss.AbyssContent;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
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
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * The Burrower (O Escavador): a subterranean Abyssal quadruped predator that lurks beneath the
 * rock, detects player vibrations, stalks underground with stone tremors and shifting particles,
 * erupts violently in a knockback claw ambush (inflicting Crimson Blight), stays exposed and
 * vulnerable to counterattack, and eventually burrows back into the terrain to ambush again.
 */
public final class TheBurrowerEntity extends Monster {
    public static final int STATE_BURROWED = 0;
    public static final int STATE_STALKING = 1;
    public static final int STATE_EMERGING = 2;
    public static final int STATE_EXPOSED = 3;
    public static final int STATE_RETREATING = 4;
    public static final int STATE_DASH_WINDUP = 5;
    public static final int STATE_DASHING = 6;

    public static final int EMERGE_DURATION = 14;
    public static final int EXPOSED_DURATION = 165; // ~8.25s vulnerable combat window
    public static final int RETREAT_DURATION = 24;
    public static final int DASH_WINDUP_DURATION = 9;
    public static final int DASH_DURATION = 13;

    public static final EntityType<TheBurrowerEntity> TYPE = registerType();

    private static final EntityDataAccessor<Integer> DATA_BURROW_STATE =
            SynchedEntityData.defineId(TheBurrowerEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_STATE_TICK =
            SynchedEntityData.defineId(TheBurrowerEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_ATTACK_TICK =
            SynchedEntityData.defineId(TheBurrowerEntity.class, EntityDataSerializers.INT);

    private int ambushCooldownTicks;
    private int dashCooldownTicks;
    private int exposedElapsedTicks;
    private boolean ambushStrikeDone;
    private boolean dashHitLanded;
    private double dashDirX;
    private double dashDirZ;
    private float clientBurrowDepth = 1.0F;
    private float prevClientBurrowDepth = 1.0F;

    public TheBurrowerEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 26;
    }

    private static EntityType<TheBurrowerEntity> registerType() {
        Identifier id = Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "the_burrower");
        ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, id);
        EntityType<TheBurrowerEntity> type = Registry.register(
                BuiltInRegistries.ENTITY_TYPE,
                id,
                EntityType.Builder.<TheBurrowerEntity>of(TheBurrowerEntity::new, MobCategory.MONSTER)
                        .sized(1.55F, 0.95F)
                        .clientTrackingRange(10)
                        .updateInterval(2)
                        .build(key)
        );
        FabricDefaultAttributeRegistry.register(type, createAttributes());
        return type;
    }

    public static void register() {}

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 240.0D)         // 4x buffed HP (60 -> 240)
                .add(Attributes.MOVEMENT_SPEED, 0.31D)
                .add(Attributes.ATTACK_DAMAGE, 18.0D)       // 1.7x buffed ambush damage (10.5 -> 18.0)
                .add(Attributes.ATTACK_KNOCKBACK, 1.4D)
                .add(Attributes.ARMOR, 8.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.65D)
                .add(Attributes.FOLLOW_RANGE, 28.0D)
                .add(Attributes.STEP_HEIGHT, 1.25D);
    }

    public static boolean checkBurrowerSpawnRules(EntityType<TheBurrowerEntity> type, ServerLevelAccessor level,
                                                  EntitySpawnReason reason, BlockPos pos, RandomSource random) {
        if (!AbyssMobUtils.canSpawnInAbyss(level, pos, reason)) return false;
        if (reason == EntitySpawnReason.SPAWN_ITEM_USE || reason == EntitySpawnReason.COMMAND) return true;
        if (!level.getBlockState(pos.below()).isSolidRender()) return false;
        // Strict territorial cap: max 1 Burrower per 52-block radius (never swarms 6 together)
        return level.getEntitiesOfClass(TheBurrowerEntity.class,
                new net.minecraft.world.phys.AABB(pos).inflate(52.0D)).isEmpty();
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_BURROW_STATE, STATE_BURROWED);
        builder.define(DATA_STATE_TICK, 0);
        builder.define(DATA_ATTACK_TICK, 0);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.12D, true) {
            @Override
            public boolean canUse() {
                return getBurrowState() == STATE_EXPOSED && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                return getBurrowState() == STATE_EXPOSED && super.canContinueToUse();
            }
        });
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
    }

    public int getBurrowState() { return this.entityData.get(DATA_BURROW_STATE); }
    public int getStateTick() { return this.entityData.get(DATA_STATE_TICK); }
    public int getAttackTick() { return this.entityData.get(DATA_ATTACK_TICK); }

    public boolean isUnderground() {
        int s = getBurrowState();
        return s == STATE_BURROWED || s == STATE_STALKING;
    }

    private void setBurrowState(int state) {
        this.entityData.set(DATA_BURROW_STATE, state);
        this.entityData.set(DATA_STATE_TICK, 0);
    }

    /** 1.0 = fully buried underground, 0.0 = fully surfaced above ground. */
    public float getBurrowDepth(float partialTick) {
        return Mth.lerp(partialTick, this.prevClientBurrowDepth, this.clientBurrowDepth);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) {
            this.prevClientBurrowDepth = this.clientBurrowDepth;
            int s = getBurrowState();
            int st = getStateTick();
            float target = switch (s) {
                case STATE_BURROWED -> 0.96F;
                case STATE_STALKING -> 0.88F;
                case STATE_EMERGING -> Mth.clamp(1.0F - (st / (float) EMERGE_DURATION), 0.0F, 1.0F);
                case STATE_EXPOSED, STATE_DASH_WINDUP, STATE_DASHING -> 0.0F;
                case STATE_RETREATING -> Mth.clamp(st / (float) RETREAT_DURATION, 0.0F, 1.0F);
                default -> 0.0F;
            };
            this.clientBurrowDepth = Mth.lerp(0.32F, this.clientBurrowDepth, target);
            return;
        }

        if (!(this.level() instanceof ServerLevel serverLevel)) return;
        int state = getBurrowState();
        int stateTick = getStateTick() + 1;
        this.entityData.set(DATA_STATE_TICK, stateTick);
        int atk = getAttackTick();
        if (atk > 0) this.entityData.set(DATA_ATTACK_TICK, atk - 1);
        if (this.ambushCooldownTicks > 0) this.ambushCooldownTicks--;
        if (this.dashCooldownTicks > 0) this.dashCooldownTicks--;

        switch (state) {
            case STATE_BURROWED -> tickBurrowed(serverLevel);
            case STATE_STALKING -> tickStalking(serverLevel, stateTick);
            case STATE_EMERGING -> tickEmerging(serverLevel, stateTick);
            case STATE_EXPOSED -> tickExposed(serverLevel, stateTick);
            case STATE_RETREATING -> tickRetreating(serverLevel, stateTick);
            case STATE_DASH_WINDUP -> tickDashWindup(serverLevel, stateTick);
            case STATE_DASHING -> tickDashing(serverLevel, stateTick);
        }
    }

    private void tickBurrowed(ServerLevel level) {
        this.getNavigation().stop();
        if (this.ambushCooldownTicks > 0 || this.tickCount % 5 != 0) return;

        Player detected = detectVibratingPlayer(level);
        if (detected != null) {
            this.setTarget(detected);
            setBurrowState(STATE_STALKING);
            spawnGroundTremor(level, 6, true);
        }
    }

    private void tickStalking(ServerLevel level, int stateTick) {
        LivingEntity target = this.getTarget();
        if (!(target instanceof Player player) || !player.isAlive() || player.isCreative() || player.isSpectator()
                || this.distanceToSqr(player) > 30.0D * 30.0D) {
            this.setTarget(null);
            setBurrowState(STATE_BURROWED);
            return;
        }

        // Track the player underground
        if (stateTick % 5 == 0) {
            this.getNavigation().moveTo(player, 1.08D);
        }

        // Environmental clues: shifting stone particles & subterranean rumble along its tunneling path
        if (stateTick % 4 == 0) {
            spawnGroundTremor(level, 5, stateTick % 12 == 0);
        }

        // Within ambush range -> erupt violently from the ground!
        if (this.distanceToSqr(player) <= 3.4D * 3.4D && this.onGround()) {
            this.ambushStrikeDone = false;
            this.getNavigation().stop();
            setBurrowState(STATE_EMERGING);
            this.entityData.set(DATA_ATTACK_TICK, 16);

            BlockState floor = getFloorState(level);
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, floor),
                    this.getX(), this.getY() + 0.35D, this.getZ(),
                    28, 0.75D, 0.45D, 0.75D, 0.22D);
            level.sendParticles(ParticleTypes.CRIMSON_SPORE,
                    this.getX(), this.getY() + 0.55D, this.getZ(),
                    10, 0.55D, 0.35D, 0.55D, 0.03D);
            level.playSound(null, this.getX(), this.getY(), this.getZ(),
                    SoundEvents.WARDEN_EMERGE, SoundSource.HOSTILE, 1.1F, 1.15F);
            level.playSound(null, this.getX(), this.getY(), this.getZ(),
                    SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 0.75F, 0.65F);

            // Surge slightly upward & toward the player
            Vec3 toTarget = player.position().subtract(this.position());
            double hLen = Math.max(0.001D, Math.hypot(toTarget.x, toTarget.z));
            this.setDeltaMovement(toTarget.x / hLen * 0.42D, 0.36D, toTarget.z / hLen * 0.42D);
            this.needsSync = true;
        }
    }

    private void tickEmerging(ServerLevel level, int stateTick) {
        LivingEntity target = this.getTarget();
        if (target != null && target.isAlive()) {
            this.getLookControl().setLookAt(target, 45.0F, 30.0F);
        }

        if (stateTick == 6 && !this.ambushStrikeDone) {
            this.ambushStrikeDone = true;
            // Sweeping ambush claw strike with heavy knockback + Crimson Blight!
            float ambushDmg = (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE) * 1.15F;
            for (Player victim : level.players()) {
                if (!victim.isAlive() || victim.isCreative() || victim.isSpectator()) continue;
                if (this.distanceToSqr(victim) <= 4.1D * 4.1D) {
                    if (victim.hurtServer(level, this.damageSources().mobAttack(this), ambushDmg)) {
                        AbyssMobUtils.applyCrimsonBlight(victim, this, 120, 0);
                        Vec3 knock = victim.position().subtract(this.position());
                        double kLen = Math.max(0.001D, Math.hypot(knock.x, knock.z));
                        victim.push(knock.x / kLen * 1.05D, 0.42D, knock.z / kLen * 1.05D);
                        victim.syncVelocity = true;
                    }
                }
            }
            this.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.1F, 0.55F);
        }

        if (stateTick >= EMERGE_DURATION) {
            this.exposedElapsedTicks = 0;
            this.dashCooldownTicks = 35;
            setBurrowState(STATE_EXPOSED);
        }
    }

    private void tickExposed(ServerLevel level, int stateTick) {
        this.exposedElapsedTicks++;
        LivingEntity target = this.getTarget();
        if (target == null || !target.isAlive() || (target instanceof Player p && (p.isCreative() || p.isSpectator()))) {
            if (this.exposedElapsedTicks >= 40) {
                beginBurrowRetreat(level);
            }
            return;
        }

        // Dash gap-closer skill: if player tries to kite at mid-range (4.8..16.5 blocks), charge & dash right into them!
        double distSq = this.distanceToSqr(target);
        if (this.dashCooldownTicks <= 0 && this.onGround()
                && distSq >= 4.8D * 4.8D && distSq <= 16.5D * 16.5D
                && this.hasLineOfSight(target)) {
            Vec3 diff = target.position().subtract(this.position());
            double hLen = Math.max(0.001D, Math.hypot(diff.x, diff.z));
            this.dashDirX = diff.x / hLen;
            this.dashDirZ = diff.z / hLen;
            this.dashHitLanded = false;
            this.getNavigation().stop();
            setBurrowState(STATE_DASH_WINDUP);
            level.playSound(null, this.getX(), this.getY(), this.getZ(),
                    SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 0.85F, 0.78F);
            return;
        }

        // After the vulnerable combat window expires, dig back underground to reset the ambush loop!
        if (this.exposedElapsedTicks >= EXPOSED_DURATION && this.onGround()) {
            beginBurrowRetreat(level);
        }
    }

    private void tickDashWindup(ServerLevel level, int stateTick) {
        this.exposedElapsedTicks++;
        this.getNavigation().stop();
        this.setDeltaMovement(0.0D, Math.min(0.0D, this.getDeltaMovement().y), 0.0D);

        LivingEntity target = this.getTarget();
        if (target != null && target.isAlive()) {
            this.getLookControl().setLookAt(target, 60.0F, 40.0F);
            Vec3 diff = target.position().subtract(this.position());
            double hLen = Math.max(0.001D, Math.hypot(diff.x, diff.z));
            this.dashDirX = diff.x / hLen;
            this.dashDirZ = diff.z / hLen;
        }

        if (stateTick % 2 == 0) {
            spawnGroundTremor(level, 6, false);
        }

        if (stateTick >= DASH_WINDUP_DURATION) {
            setBurrowState(STATE_DASHING);
            this.dashCooldownTicks = 95;
            this.entityData.set(DATA_ATTACK_TICK, 14);
            this.setDeltaMovement(this.dashDirX * 1.15D, 0.16D, this.dashDirZ * 1.15D);
            this.needsSync = true;
            level.playSound(null, this.getX(), this.getY(), this.getZ(),
                    SoundEvents.RAVAGER_ATTACK, SoundSource.HOSTILE, 1.0F, 0.72F);
        }
    }

    private void tickDashing(ServerLevel level, int stateTick) {
        this.exposedElapsedTicks++;
        // Maintain fierce forward charge momentum
        double speed = stateTick < 9 ? 1.12D : 0.72D;
        this.setDeltaMovement(this.dashDirX * speed, this.getDeltaMovement().y, this.dashDirZ * speed);
        this.needsSync = true;

        if (stateTick % 2 == 0) {
            spawnGroundTremor(level, 7, stateTick % 4 == 0);
        }

        if (!this.dashHitLanded) {
            float dashDmg = (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE) * 1.10F;
            for (Player victim : level.players()) {
                if (!victim.isAlive() || victim.isCreative() || victim.isSpectator()) continue;
                if (this.distanceToSqr(victim) <= 2.65D * 2.65D) {
                    this.dashHitLanded = true;
                    if (victim.hurtServer(level, this.damageSources().mobAttack(this), dashDmg)) {
                        AbyssMobUtils.applyCrimsonBlight(victim, this, 120, 0);
                        victim.push(this.dashDirX * 0.95D, 0.34D, this.dashDirZ * 0.95D);
                        victim.syncVelocity = true;
                    }
                    this.playSound(SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.0F, 0.65F);
                    setBurrowState(STATE_EXPOSED);
                    return;
                }
            }
        }

        if (stateTick >= DASH_DURATION || this.horizontalCollision) {
            setBurrowState(STATE_EXPOSED);
        }
    }

    private void beginBurrowRetreat(ServerLevel level) {
        this.getNavigation().stop();
        setBurrowState(STATE_RETREATING);
        level.playSound(null, this.getX(), this.getY(), this.getZ(),
                SoundEvents.WARDEN_DIG, SoundSource.HOSTILE, 0.95F, 1.1F);
    }

    private void tickRetreating(ServerLevel level, int stateTick) {
        this.getNavigation().stop();
        this.setDeltaMovement(0.0D, Math.min(0.0D, this.getDeltaMovement().y), 0.0D);
        if (stateTick % 3 == 0) {
            spawnGroundTremor(level, 8, false);
        }
        if (stateTick >= RETREAT_DURATION) {
            this.ambushCooldownTicks = 95; // ~4.75s before next underground stalk
            setBurrowState(STATE_BURROWED);
        }
    }

    /** Detects players via ground vibrations: running/walking has wide reach; sneaking is stealthier. */
    @Nullable
    private Player detectVibratingPlayer(ServerLevel level) {
        Player closest = null;
        double bestDistSq = Double.MAX_VALUE;
        for (Player player : level.players()) {
            if (!player.isAlive() || player.isCreative() || player.isSpectator()) continue;
            double distSq = this.distanceToSqr(player);
            double horizSpeed = Math.hypot(player.getDeltaMovement().x, player.getDeltaMovement().z);
            double detectRadius;
            if (player.isSprinting()) {
                detectRadius = 24.0D;
            } else if (player.isShiftKeyDown()) {
                detectRadius = 5.5D; // Sneaking dampens ground vibrations!
            } else if (horizSpeed > 0.02D || !player.onGround()) {
                detectRadius = 18.0D;
            } else {
                detectRadius = 10.0D;
            }
            if (distSq <= detectRadius * detectRadius && distSq < bestDistSq) {
                bestDistSq = distSq;
                closest = player;
            }
        }
        return closest;
    }

    private void spawnGroundTremor(ServerLevel level, int particleCount, boolean playSound) {
        BlockState floor = getFloorState(level);
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, floor),
                this.getX(), this.getY() + 0.12D, this.getZ(),
                particleCount, 0.55D, 0.10D, 0.55D, 0.08D);
        level.sendParticles(ParticleTypes.CRIMSON_SPORE,
                this.getX(), this.getY() + 0.16D, this.getZ(),
                2, 0.35D, 0.08D, 0.35D, 0.01D);
        if (playSound) {
            level.playSound(null, this.getX(), this.getY(), this.getZ(),
                    SoundEvents.DEEPSLATE_BREAK, SoundSource.HOSTILE, 0.65F, 0.52F);
        }
    }

    private BlockState getFloorState(ServerLevel level) {
        BlockState below = level.getBlockState(this.blockPosition().below());
        return below.isAir() ? AbyssContent.ABYSSAL_STONE.defaultBlockState() : below;
    }

    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        this.entityData.set(DATA_ATTACK_TICK, 14);
        boolean hit = super.doHurtTarget(level, target);
        if (hit && target instanceof LivingEntity living) {
            AbyssMobUtils.applyCrimsonBlight(living, this, 120, 0);
        }
        return hit;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        int state = getBurrowState();
        // High damage resistance while buried; increased vulnerability while exposed above ground!
        float adjusted = switch (state) {
            case STATE_BURROWED, STATE_STALKING -> amount * 0.25F;
            case STATE_EXPOSED -> amount * 1.30F;
            default -> amount;
        };
        boolean hurt = super.hurtServer(level, source, adjusted);
        if (hurt && state == STATE_BURROWED && source.getEntity() instanceof LivingEntity attacker) {
            this.setTarget(attacker);
            this.ambushCooldownTicks = 0;
            setBurrowState(STATE_STALKING);
        }
        return hurt;
    }

    @Override
    public boolean isPushable() {
        return !isUnderground();
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return isUnderground() ? null : SoundEvents.RAVAGER_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.DEEPSLATE_HIT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.RAVAGER_DEATH;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        if (!isUnderground()) {
            this.playSound(SoundEvents.DEEPSLATE_STEP, 0.55F, 0.72F);
        }
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("BurrowState", getBurrowState());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        int saved = input.getIntOr("BurrowState", STATE_BURROWED);
        setBurrowState(saved == STATE_EXPOSED ? STATE_EXPOSED : STATE_BURROWED);
    }
}
