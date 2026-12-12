package com.github.ob_yekt.simpleskills.abyss.entity;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.github.ob_yekt.simpleskills.abyss.AbyssContent;
import java.util.List;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * Crimson Mimic (A Aranha Carmesim): disguises itself as a natural Abyssal crimson crystal
 * formation until a player approaches, glows through scarlet fissures, pounces violently,
 * then reveals its full crystalline arachnid form to pursue and inflict Crimson Blight.
 */
public final class CrimsonMimicEntity extends Monster {
    public static final int STATE_CAMOUFLAGED = 0;
    public static final int STATE_PREPARING = 1;
    public static final int STATE_POUNCING = 2;
    public static final int STATE_REVEALED = 3;

    public static final int PREPARE_DURATION = 18;
    private static final double AMBUSH_TRIGGER_RANGE = 6.5D;
    private static final double RECAMOUFLAGE_DELAY = 240; // 12s without target

    public static final EntityType<CrimsonMimicEntity> TYPE = registerType();

    private static final EntityDataAccessor<Integer> DATA_MIMIC_STATE =
            SynchedEntityData.defineId(CrimsonMimicEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_STATE_TICK =
            SynchedEntityData.defineId(CrimsonMimicEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Direction> DATA_ATTACH_FACE =
            SynchedEntityData.defineId(CrimsonMimicEntity.class, EntityDataSerializers.DIRECTION);

    private int idleRevealedTicks;
    private int pounceCooldownTicks;
    private boolean pounceHitLanded;
    private boolean attachInitialized;
    private float clientRevealProgress;
    private float prevClientRevealProgress;
    private BlockPos lastLightBlockPos;
    private int lastLightLevel = -1;

    public CrimsonMimicEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 14;
    }

    private static EntityType<CrimsonMimicEntity> registerType() {
        Identifier id = Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "crimson_mimic");
        ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, id);
        EntityType<CrimsonMimicEntity> type = Registry.register(
                BuiltInRegistries.ENTITY_TYPE,
                id,
                EntityType.Builder.<CrimsonMimicEntity>of(CrimsonMimicEntity::new, MobCategory.MONSTER)
                        .sized(1.15F, 0.85F)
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
                .add(Attributes.MAX_HEALTH, 54.0D)          // 3x buffed HP (18 -> 54)
                .add(Attributes.MOVEMENT_SPEED, 0.34D)
                .add(Attributes.ATTACK_DAMAGE, 12.0D)       // 2x buffed damage (6 -> 12)
                .add(Attributes.ARMOR, 4.0D)
                .add(Attributes.FOLLOW_RANGE, 24.0D)
                .add(Attributes.STEP_HEIGHT, 1.1D);
    }

    /** Strictly plain Red Crystal Block only — NEVER Budding Red Crystal Block and NEVER plain stone! */
    private static boolean isPlainRedCrystalBlock(BlockState state) {
        return state != null && state.is(AbyssContent.RED_CRYSTAL_BLOCK);
    }

    public static boolean checkMimicSpawnRules(EntityType<CrimsonMimicEntity> type, ServerLevelAccessor level,
                                               EntitySpawnReason reason, BlockPos pos, RandomSource random) {
        if (!AbyssMobUtils.canSpawnInAbyss(level, pos, reason)) return false;
        if (reason == EntitySpawnReason.SPAWN_ITEM_USE || reason == EntitySpawnReason.COMMAND) return true;
        // Strict: ONLY on plain RED_CRYSTAL_BLOCK (never budding crystal, never stone!)
        if (!isPlainRedCrystalBlock(level.getBlockState(pos.below()))) return false;
        return level.getEntitiesOfClass(CrimsonMimicEntity.class,
                new net.minecraft.world.phys.AABB(pos).inflate(26.0D)).isEmpty();
    }

    /** Directly places and latches this Mimic flush onto a specific plain RED_CRYSTAL_BLOCK face. */
    public void attachToCrystalFace(BlockPos airPos, Direction outwardFace) {
        setAttachFace(outwardFace);
        this.attachInitialized = true;
        this.setMimicState(STATE_CAMOUFLAGED);
        this.setNoGravity(outwardFace != Direction.UP);
        this.setPos(airPos.getX() + 0.5D, airPos.getY(), airPos.getZ() + 0.5D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_MIMIC_STATE, STATE_CAMOUFLAGED);
        builder.define(DATA_STATE_TICK, 0);
        builder.define(DATA_ATTACH_FACE, Direction.UP);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.15D, true) {
            @Override
            public boolean canUse() {
                return getMimicState() == STATE_REVEALED && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                return getMimicState() == STATE_REVEALED && super.canContinueToUse();
            }
        });
        this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.75D) {
            @Override
            public boolean canUse() {
                return getMimicState() == STATE_REVEALED && getTarget() == null && super.canUse();
            }
        });
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
    }

    public int getMimicState() {
        return this.entityData.get(DATA_MIMIC_STATE);
    }

    public int getStateTick() {
        return this.entityData.get(DATA_STATE_TICK);
    }

    /** Surface outward normal: UP = growing on floor, NORTH/SOUTH/EAST/WEST = side of crystal/wall, DOWN = ceiling. */
    public Direction getAttachFace() {
        return this.entityData.get(DATA_ATTACH_FACE);
    }

    private void setAttachFace(Direction face) {
        this.entityData.set(DATA_ATTACH_FACE, face != null ? face : Direction.UP);
    }

    private void setMimicState(int state) {
        this.entityData.set(DATA_MIMIC_STATE, state);
        this.entityData.set(DATA_STATE_TICK, 0);
        if (state != STATE_CAMOUFLAGED) {
            this.setNoGravity(false);
        }
    }

    public boolean isCamouflaged() {
        return getMimicState() == STATE_CAMOUFLAGED;
    }

    public float getRevealProgress(float partialTick) {
        return Mth.lerp(partialTick, this.prevClientRevealProgress, this.clientRevealProgress);
    }

    public float getFissureGlow(float partialTick) {
        int state = getMimicState();
        int tick = getStateTick();
        if (state == STATE_CAMOUFLAGED) return 0.0F;
        if (state == STATE_PREPARING) {
            float p = Mth.clamp((tick + partialTick) / (float) PREPARE_DURATION, 0.0F, 1.0F);
            return p * (0.75F + 0.25F * Mth.sin((tick + partialTick) * 0.9F));
        }
        if (state == STATE_POUNCING) return 1.0F;
        return 0.55F + 0.25F * Mth.sin((this.tickCount + partialTick) * 0.22F);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) {
            this.prevClientRevealProgress = this.clientRevealProgress;
            float target = switch (getMimicState()) {
                case STATE_CAMOUFLAGED -> 0.0F;
                case STATE_PREPARING -> Mth.clamp(getStateTick() / (float) PREPARE_DURATION, 0.0F, 0.75F);
                default -> 1.0F;
            };
            this.clientRevealProgress = Mth.lerp(0.28F, this.clientRevealProgress, target);
            return;
        }

        if (!(this.level() instanceof ServerLevel serverLevel)) return;
        int state = getMimicState();
        int stateTick = getStateTick() + 1;
        this.entityData.set(DATA_STATE_TICK, stateTick);
        if (this.pounceCooldownTicks > 0) this.pounceCooldownTicks--;

        switch (state) {
            case STATE_CAMOUFLAGED -> tickCamouflaged(serverLevel);
            case STATE_PREPARING -> tickPreparing(serverLevel, stateTick);
            case STATE_POUNCING -> tickPouncing(serverLevel, stateTick);
            case STATE_REVEALED -> tickRevealed(serverLevel);
        }
        updateCrimsonColorLight(serverLevel);
    }

    private void updateCrimsonColorLight(ServerLevel level) {
        if (!this.isAlive() || this.isRemoved()) {
            releaseCrimsonColorLight();
            return;
        }
        int state = getMimicState();
        int targetLevel = switch (state) {
            case STATE_CAMOUFLAGED -> 13; // Matches large_red_crystal_bud ColorLight brightness
            case STATE_PREPARING, STATE_POUNCING -> 15;
            default -> 11;
        };
        BlockPos curPos = BlockPos.containing(this.getX(), this.getY() + 0.45D, this.getZ());
        if (targetLevel == this.lastLightLevel && curPos.equals(this.lastLightBlockPos)) {
            return;
        }
        this.lastLightBlockPos = curPos;
        this.lastLightLevel = targetLevel;
        CrimsonColossusLighting.update(
                this.getUUID(),
                level,
                List.of(new CrimsonColossusLighting.Glow(new Vec3(this.getX(), this.getY() + 0.45D, this.getZ()), targetLevel)),
                1
        );
    }

    private void releaseCrimsonColorLight() {
        if (this.lastLightLevel != -1 || this.lastLightBlockPos != null) {
            CrimsonColossusLighting.release(this.getUUID());
            this.lastLightBlockPos = null;
            this.lastLightLevel = -1;
        }
    }

    private void tickCamouflaged(ServerLevel level) {
        if (!this.attachInitialized) {
            this.attachInitialized = true;
            snapToBestCrystalSurface(level);
        }

        // Completely motionless like a real crystal formation (clinging to wall, floor, or ceiling!)
        this.getNavigation().stop();
        Direction face = getAttachFace();
        boolean clinging = face != Direction.UP;
        this.setNoGravity(clinging);
        this.setDeltaMovement(0.0D, clinging ? 0.0D : Math.min(0.0D, this.getDeltaMovement().y), 0.0D);
        this.yBodyRot = this.getYRot();
        this.yHeadRot = this.getYRot();

        // If the block it is clinging to was mined, detach & wake up immediately!
        BlockPos supportPos = this.blockPosition().relative(face.getOpposite());
        if (!level.getBlockState(supportPos).isSolidRender()) {
            setAttachFace(Direction.UP);
            this.setNoGravity(false);
            this.setMimicState(STATE_REVEALED);
            return;
        }

        if (this.tickCount % 4 != 0) return;
        Player victim = findNearestAmbushPlayer(level, AMBUSH_TRIGGER_RANGE);
        if (victim != null) {
            this.setTarget(victim);
            this.setMimicState(STATE_PREPARING);
            this.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 0.85F, 0.55F);
            this.playSound(SoundEvents.SPIDER_AMBIENT, 0.75F, 0.65F);
        }
    }

    /** Scans adjacent plain RED_CRYSTAL_BLOCK faces (walls, floor, or ceiling — never budding crystal). */
    private void snapToBestCrystalSurface(ServerLevel level) {
        releaseCrimsonColorLight();
        BlockPos origin = this.blockPosition();
        BlockPos bestAir = null;
        Direction bestFace = null;
        int bestPriority = -1;

        for (BlockPos candidate : BlockPos.betweenClosed(origin.offset(-2, -1, -2), origin.offset(2, 2, 2))) {
            if (!level.getBlockState(candidate).isAir()) continue;
            for (Direction wallDir : Direction.values()) {
                BlockState wallState = level.getBlockState(candidate.relative(wallDir));
                if (!isPlainRedCrystalBlock(wallState)) continue;
                Direction outward = wallDir.getOpposite();
                // Favor clinging to the sides of Red Crystal Blocks as well as tops
                int priority = outward.getAxis().isHorizontal() ? 10 : 8;
                if (priority > bestPriority) {
                    bestPriority = priority;
                    bestAir = candidate.immutable();
                    bestFace = outward;
                }
            }
        }

        if (bestAir != null && bestFace != null) {
            setAttachFace(bestFace);
            this.setNoGravity(bestFace != Direction.UP);
            this.setPos(bestAir.getX() + 0.5D, bestAir.getY(), bestAir.getZ() + 0.5D);
        } else {
            setAttachFace(Direction.UP);
            this.setNoGravity(false);
        }
    }

    private void tickPreparing(ServerLevel level, int stateTick) {
        this.getNavigation().stop();
        this.setDeltaMovement(0.0D, Math.min(0.0D, this.getDeltaMovement().y), 0.0D);

        LivingEntity target = this.getTarget();
        if (target == null || !target.isAlive() || this.distanceToSqr(target) > 16.0D * 16.0D) {
            this.setTarget(null);
            this.setMimicState(STATE_CAMOUFLAGED);
            return;
        }
        this.getLookControl().setLookAt(target, 40.0F, 30.0F);

        // Telegraph: glowing red fissures + crystalline dust shivering off the cluster
        if (stateTick % 3 == 0) {
            level.sendParticles(ParticleTypes.CRIMSON_SPORE,
                    this.getX(), this.getY() + 0.45D, this.getZ(),
                    4, 0.35D, 0.25D, 0.35D, 0.02D);
            level.sendParticles(
                    new BlockParticleOption(ParticleTypes.BLOCK, AbyssContent.RED_CRYSTAL_BLOCK.defaultBlockState()),
                    this.getX(), this.getY() + 0.35D, this.getZ(),
                    3, 0.30D, 0.20D, 0.30D, 0.04D);
        }

        if (stateTick >= PREPARE_DURATION) {
            launchPounce(level, target);
        }
    }

    private void launchPounce(ServerLevel level, LivingEntity target) {
        Vec3 diff = target.position().subtract(this.position());
        double horiz = Math.max(0.001D, Math.hypot(diff.x, diff.z));
        double speed = Mth.clamp(horiz * 0.16D, 0.72D, 1.15D);
        this.setDeltaMovement(diff.x / horiz * speed, 0.48D, diff.z / horiz * speed);
        this.needsSync = true;
        this.pounceHitLanded = false;
        this.pounceCooldownTicks = 90;
        this.setMimicState(STATE_POUNCING);

        this.playSound(SoundEvents.AMETHYST_CLUSTER_BREAK, 1.1F, 0.75F);
        this.playSound(SoundEvents.SPIDER_HURT, 1.0F, 0.65F);
        level.sendParticles(
                new BlockParticleOption(ParticleTypes.BLOCK, AbyssContent.RED_CRYSTAL_BLOCK.defaultBlockState()),
                this.getX(), this.getY() + 0.4D, this.getZ(),
                14, 0.45D, 0.30D, 0.45D, 0.12D);
    }

    private void tickPouncing(ServerLevel level, int stateTick) {
        LivingEntity target = this.getTarget();
        if (target != null && target.isAlive() && !this.pounceHitLanded) {
            if (this.distanceToSqr(target) <= 2.35D * 2.35D) {
                this.pounceHitLanded = true;
                float pounceDmg = (float) this.getAttributeValue(Attributes.ATTACK_DAMAGE) * 1.25F;
                if (target.hurtServer(level, this.damageSources().mobAttack(this), pounceDmg)) {
                    AbyssMobUtils.applyCrimsonBlight(target, this, 120, 0);
                    Vec3 push = target.position().subtract(this.position()).normalize();
                    target.push(push.x * 0.35D, 0.22D, push.z * 0.35D);
                }
            }
        }
        if ((stateTick >= 8 && this.onGround()) || stateTick >= 26) {
            this.setMimicState(STATE_REVEALED);
            this.idleRevealedTicks = 0;
        }
    }

    private void tickRevealed(ServerLevel level) {
        LivingEntity target = this.getTarget();
        if (target == null || !target.isAlive() || (target instanceof Player p && (p.isCreative() || p.isSpectator()))) {
            Player nearby = findNearestAmbushPlayer(level, 14.0D);
            if (nearby != null) {
                this.setTarget(nearby);
                this.idleRevealedTicks = 0;
            } else {
                this.setTarget(null);
                this.idleRevealedTicks++;
                if (this.idleRevealedTicks >= RECAMOUFLAGE_DELAY && this.onGround()) {
                    this.attachInitialized = false;
                    this.setMimicState(STATE_CAMOUFLAGED);
                    this.idleRevealedTicks = 0;
                }
            }
            return;
        }

        this.idleRevealedTicks = 0;
        double distSq = this.distanceToSqr(target);
        if (this.pounceCooldownTicks <= 0 && this.onGround() && distSq >= 12.0D && distSq <= 42.0D
                && this.hasLineOfSight(target)) {
            launchPounce(level, target);
        }
    }

    private Player findNearestAmbushPlayer(ServerLevel level, double radius) {
        Player closest = null;
        double bestDistSq = radius * radius;
        for (Player player : level.players()) {
            if (!player.isAlive() || player.isCreative() || player.isSpectator()) continue;
            double d = this.distanceToSqr(player);
            if (d < bestDistSq && this.hasLineOfSight(player)) {
                bestDistSq = d;
                closest = player;
            }
        }
        return closest;
    }

    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        boolean hit = super.doHurtTarget(level, target);
        if (hit && target instanceof LivingEntity living) {
            AbyssMobUtils.applyCrimsonBlight(living, this, 100, 0);
        }
        return hit;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        boolean hurt = super.hurtServer(level, source, amount);
        if (hurt && isCamouflaged()) {
            if (source.getEntity() instanceof LivingEntity attacker) {
                this.setTarget(attacker);
            }
            this.setMimicState(STATE_REVEALED);
            this.playSound(SoundEvents.AMETHYST_CLUSTER_BREAK, 1.0F, 0.7F);
        }
        return hurt;
    }

    @Override
    public boolean isPushable() {
        return !isCamouflaged();
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return isCamouflaged() ? null : SoundEvents.SPIDER_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.AMETHYST_BLOCK_HIT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.AMETHYST_CLUSTER_BREAK;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        if (!isCamouflaged()) {
            this.playSound(SoundEvents.AMETHYST_BLOCK_STEP, 0.25F, 1.35F);
        }
    }

    @Override
    public void die(DamageSource damageSource) {
        releaseCrimsonColorLight();
        super.die(damageSource);
    }

    @Override
    public void remove(Entity.RemovalReason reason) {
        releaseCrimsonColorLight();
        super.remove(reason);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("MimicState", getMimicState());
        output.putString("AttachFace", getAttachFace().getSerializedName());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        int saved = input.getIntOr("MimicState", STATE_CAMOUFLAGED);
        setMimicState(saved == STATE_REVEALED ? STATE_REVEALED : STATE_CAMOUFLAGED);
        Direction face = Direction.byName(input.getStringOr("AttachFace", "up"));
        setAttachFace(face != null ? face : Direction.UP);
        this.attachInitialized = true;
    }
}
