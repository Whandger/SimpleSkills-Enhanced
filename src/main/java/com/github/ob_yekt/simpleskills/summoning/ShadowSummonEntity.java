package com.github.ob_yekt.simpleskills.summoning;

import com.github.ob_yekt.simpleskills.Simpleskills;
import java.util.EnumSet;
import java.util.Optional;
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
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.ai.navigation.AmphibiousPathNavigation;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * A summoned shadow. It is its own safe mob type (no loot, no XP, no aura, never saved to disk) whose
 * appearance is the captured creature's model, rendered client-side with the selected shadow style.
 * Original special states (boss phases, invulnerability, explosions, projectiles) are never copied.
 */
public final class ShadowSummonEntity extends PathfinderMob implements OwnableEntity, ShadowSummonAccess {
    public static final EntityType<ShadowSummonEntity> TYPE = registerType();

    private static final EntityDataAccessor<String> DATA_MOB =
            SynchedEntityData.defineId(ShadowSummonEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> DATA_APPEARANCE =
            SynchedEntityData.defineId(ShadowSummonEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_SCALE =
            SynchedEntityData.defineId(ShadowSummonEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_OWNER =
            SynchedEntityData.defineId(ShadowSummonEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_MOVEMENT =
            SynchedEntityData.defineId(ShadowSummonEntity.class, EntityDataSerializers.INT);
    /** 1 = wet; falls while an aquatic shadow is out of water (HUD warning). */
    private static final EntityDataAccessor<Float> DATA_MOISTURE =
            SynchedEntityData.defineId(ShadowSummonEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_LEVEL =
            SynchedEntityData.defineId(ShadowSummonEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<String> DATA_OWNER_NAME =
            SynchedEntityData.defineId(ShadowSummonEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Long> DATA_SUMMON_TIME =
            SynchedEntityData.defineId(ShadowSummonEntity.class, EntityDataSerializers.LONG);

    public static final int SUMMON_ANIMATION_TICKS = 20;

    private static EntityType<ShadowSummonEntity> registerType() {
        Identifier id = Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "shadow_summon");
        EntityType<ShadowSummonEntity> type = Registry.register(BuiltInRegistries.ENTITY_TYPE, id,
                EntityType.Builder.<ShadowSummonEntity>of(ShadowSummonEntity::new, MobCategory.MISC)
                        .sized(0.6F, 0.9F)
                        .clientTrackingRange(10)
                        .updateInterval(2)
                        .fireImmune()
                        .noLootTable()
                        .build(ResourceKey.create(Registries.ENTITY_TYPE, id)));
        FabricDefaultAttributeRegistry.register(type, createAttributes());
        return type;
    }

    public static void register() { /* Trigger class initialization before registries freeze. */ }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20.0)
                .add(Attributes.ATTACK_DAMAGE, 3.0)
                .add(Attributes.ATTACK_KNOCKBACK, 0.3)
                .add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.FLYING_SPEED, 0.4)
                .add(Attributes.FOLLOW_RANGE, 32.0)
                .add(Attributes.ARMOR, 0.0)
                .add(Attributes.STEP_HEIGHT, 1.0);
    }

    // ----- server state -----
    private UUID ownerUuid;
    private EntityType<?> mimicType;
    private boolean ranged;
    private boolean shadowBolt;
    private boolean regeneration;
    private boolean lifesteal;
    private int boltCooldown;
    private int stuckTicks;
    private Vec3 lastProgressPos = Vec3.ZERO;
    private SummoningTags.Movement movement = SummoningTags.Movement.WALK;
    private boolean movementApplied;
    private int moisture;
    private int dryDamageTimer;
    private final MoveControl groundMoveControl;
    private final PathNavigation groundNavigation;

    public ShadowSummonEntity(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        this.groundMoveControl = this.moveControl;
        this.groundNavigation = this.navigation;
        this.xpReward = 0;
        this.setPersistenceRequired();
    }

    // =====================================================================================
    // Setup
    // =====================================================================================

    /** Configures a freshly created shadow before it is added to the world. */
    void setup(ServerPlayer owner, EntityType<?> mob, ShadowRecord record, int summoningLevel, double originalSpeed) {
        this.ownerUuid = owner.getUUID();
        this.entityData.set(DATA_OWNER, owner.getId());
        this.entityData.set(DATA_MOB, EntityType.getKey(mob).toString());
        this.entityData.set(DATA_APPEARANCE, ShadowAppearance.byId(record.appearance()).ordinal());
        this.entityData.set(DATA_SUMMON_TIME, level().getGameTime());
        this.entityData.set(DATA_LEVEL, SummoningBalance.shadowLevel(record.mobLevel(), record.rank()));
        this.entityData.set(DATA_OWNER_NAME, owner.getName().getString());
        this.mimicType = mob;
        this.ranged = SummoningTags.ranged(mob);
        SummoningTags.Movement kind = SummoningTags.movement(mob);
        this.entityData.set(DATA_MOVEMENT, kind.ordinal());
        this.entityData.set(DATA_SCALE, computeScale(mob, ShadowTier.byId(record.tier())));
        applyMovement(kind);
        this.moisture = maxMoisture();
        refreshDimensions();

        SummoningBalance.SummonStats stats = SummoningBalance.summonStats(summoningLevel, record, originalSpeed);
        setBase(Attributes.MAX_HEALTH, stats.maxHealth());
        setBase(Attributes.ATTACK_DAMAGE, stats.attackDamage());
        setBase(Attributes.MOVEMENT_SPEED, stats.movementSpeed());
        setBase(Attributes.FLYING_SPEED, stats.movementSpeed() * 1.4);
        setBase(Attributes.ARMOR, stats.armor());
        setHealth(getMaxHealth());
        this.shadowBolt = stats.shadowBolt() && ranged;
        this.regeneration = stats.regeneration();
        this.lifesteal = stats.lifesteal();
        setCustomName(net.minecraft.network.chat.Component.translatable("summoning.simpleskills.shadow_name",
                mob.getDescription()));
    }

    private void setBase(net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute, double value) {
        AttributeInstance instance = getAttribute(attribute);
        if (instance != null) instance.setBaseValue(value);
    }

    /** Huge creatures (bosses) are shrunk so their shadow fits beside the player. */
    private static float computeScale(EntityType<?> mob, ShadowTier tier) {
        EntityDimensions dims = mob.getDimensions();
        double maxScale = Math.min(
                SummoningConfig.summonMaxWidth / Math.max(0.1, dims.width()),
                SummoningConfig.summonMaxHeight / Math.max(0.1, dims.height()));
        return (float) Math.max(0.15, Math.min(WorldMobScaling.sizeMultiplier(tier), maxScale));
    }

    private void applyMovement(SummoningTags.Movement kind) {
        if (movementApplied && kind == movement) return;
        movementApplied = true;
        movement = kind;
        setNoGravity(kind == SummoningTags.Movement.FLY);
        switch (kind) {
            case FLY -> {
                this.moveControl = new FlyingMoveControl(this, 20, true);
                FlyingPathNavigation nav = new FlyingPathNavigation(this, level());
                nav.setCanOpenDoors(false);
                nav.setCanFloat(true);
                this.navigation = nav;
            }
            case SWIM, AMPHIBIOUS -> {
                this.moveControl = new AquaticMoveControl(this);
                this.navigation = new AmphibiousPathNavigation(this, level());
            }
            case WALK -> {
                this.moveControl = groundMoveControl;
                this.navigation = groundNavigation;
            }
        }
    }

    public SummoningTags.Movement movement() {
        return level().isClientSide() ? SummoningTags.Movement.byOrdinal(entityData.get(DATA_MOVEMENT)) : movement;
    }

    /** Wetness for the HUD: 1 in water, falling to 0 while an aquatic shadow is on land. */
    public float moisture() {
        return entityData.get(DATA_MOISTURE);
    }

    private int maxMoisture() {
        return 20 * Math.max(1, movement == SummoningTags.Movement.AMPHIBIOUS
                ? SummoningConfig.amphibiousMoistureSeconds : SummoningConfig.aquaticMoistureSeconds);
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        GroundPathNavigation nav = new GroundPathNavigation(this, level);
        nav.setCanFloat(true);
        return nav;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_MOB, "minecraft:pig")
                .define(DATA_APPEARANCE, 0)
                .define(DATA_SCALE, 1.0F)
                .define(DATA_OWNER, -1)
                .define(DATA_MOVEMENT, 0)
                .define(DATA_MOISTURE, 1.0F)
                .define(DATA_SUMMON_TIME, 0L)
                .define(DATA_LEVEL, 1)
                .define(DATA_OWNER_NAME, "");
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
        super.onSyncedDataUpdated(accessor);
        if (DATA_MOB.equals(accessor)) {
            Identifier id = Identifier.tryParse(entityData.get(DATA_MOB));
            mimicType = id == null ? null : BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(null);
            refreshDimensions();
        } else if (DATA_SCALE.equals(accessor)) {
            refreshDimensions();
        } else if (DATA_MOVEMENT.equals(accessor) && level().isClientSide()) {
            setNoGravity(movement() == SummoningTags.Movement.FLY);
        }
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this) {
            @Override
            public boolean canUse() {
                return !movement.aquatic() && super.canUse();
            }
        });
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.25, true));
        this.goalSelector.addGoal(4, new FollowOwnerGoal(this));
        this.goalSelector.addGoal(6, new RandomLookAroundGoal(this));

        this.targetSelector.addGoal(1, new DefendOwnerGoal(this));
        this.targetSelector.addGoal(2, new AssistOwnerGoal(this));
        this.targetSelector.addGoal(3, new HurtByTargetGoal(this, ShadowSummonEntity.class, Player.class));
        this.targetSelector.addGoal(4, new NearestAttackableTargetGoal<>(this, Mob.class, 10, true, false,
                (target, level) -> target instanceof Enemy && isNearOwner(target)));
    }

    // =====================================================================================
    // Accessors
    // =====================================================================================

    public String mobId() {
        return entityData.get(DATA_MOB);
    }

    public Optional<EntityType<?>> mimicType() {
        return Optional.ofNullable(mimicType);
    }

    public ShadowAppearance appearance() {
        return ShadowAppearance.byOrdinal(entityData.get(DATA_APPEARANCE));
    }

    public void setAppearance(ShadowAppearance appearance) {
        entityData.set(DATA_APPEARANCE, appearance.ordinal());
    }

    public float renderScale() {
        return entityData.get(DATA_SCALE);
    }

    public int shadowLevel() {
        return entityData.get(DATA_LEVEL);
    }

    public String ownerName() {
        return entityData.get(DATA_OWNER_NAME);
    }

    public int ownerEntityId() {
        return entityData.get(DATA_OWNER);
    }

    /** Ticks since the shadow was summoned (synced game time; drives the rise animation). */
    public float summonAge(float partialTick) {
        return Math.max(0.0F, (float) (level().getGameTime() - entityData.get(DATA_SUMMON_TIME)) + partialTick);
    }

    public UUID ownerUuid() {
        return ownerUuid;
    }

    @Override public boolean simpleskills$isShadowSummon() { return true; }
    @Override public String simpleskills$mobId() { return mobId(); }
    @Override public ShadowAppearance simpleskills$appearance() { return appearance(); }
    @Override public void simpleskills$setAppearance(ShadowAppearance appearance) { setAppearance(appearance); }
    @Override public int simpleskills$shadowLevel() { return shadowLevel(); }
    @Override public UUID simpleskills$ownerUuid() { return ownerUuid(); }
    @Override public String simpleskills$ownerName() { return ownerName(); }
    @Override public ServerPlayer simpleskills$ownerPlayer() { return ownerPlayer(); }
    @Override public SummoningTags.Movement simpleskills$movement() { return movement(); }
    @Override public float simpleskills$moisture() { return moisture(); }
    @Override public void simpleskills$setMoisture(float value) {
        moisture = Mth.clamp(Math.round(value * maxMoisture()), 0, maxMoisture());
        entityData.set(DATA_MOISTURE, value);
    }
    @Override public boolean simpleskills$regeneration() { return regeneration; }
    @Override public boolean simpleskills$lifesteal() { return lifesteal; }
    @Override public boolean simpleskills$shadowBolt() { return shadowBolt; }
    @Override public void simpleskills$configure(ServerPlayer owner, EntityType<?> mob, ShadowRecord record,
                                                int summoningLevel, double originalSpeed) {
        setup(owner, mob, record, summoningLevel, originalSpeed);
    }

    public @Nullable ServerPlayer ownerPlayer() {
        if (ownerUuid == null || !(level() instanceof ServerLevel server)) return null;
        return server.getServer().getPlayerList().getPlayer(ownerUuid);
    }

    @Override
    public @Nullable EntityReference<LivingEntity> getOwnerReference() {
        return ownerUuid == null ? null : EntityReference.of(ownerUuid);
    }

    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        if (mimicType == null) return super.getDefaultDimensions(pose);
        return mimicType.getDimensions().scale(renderScale());
    }

    // =====================================================================================
    // Targeting rules: never players, never other shadows, never the owner's pets
    // =====================================================================================

    public boolean isValidTarget(@Nullable LivingEntity target) {
        if (target == null || !target.isAlive() || target == this) return false;
        if (!(target instanceof Mob)) return false;                       // players, armor stands
        if (target instanceof ShadowSummonEntity) return false;
        if (target instanceof OwnableEntity ownable) {
            EntityReference<LivingEntity> ref = ownable.getOwnerReference();
            if (ref != null && ownerUuid != null && ownerUuid.equals(ref.getUUID())) return false;
        }
        if (target instanceof Enemy) return true;
        // Neutral creatures only when they are fighting the owner or the shadow, or the owner attacked them.
        Mob mob = (Mob) target;
        ServerPlayer owner = ownerPlayer();
        if (mob.getTarget() == this || (owner != null && mob.getTarget() == owner)) return true;
        return owner != null && owner.getLastHurtMob() == target;
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        return isValidTarget(target) && super.canAttack(target);
    }

    @Override
    protected @Nullable LivingEntity asValidTarget(@Nullable LivingEntity target) {
        LivingEntity valid = super.asValidTarget(target);
        return valid != null && isValidTarget(valid) ? valid : null;
    }

    @Override
    protected boolean considersEntityAsAlly(Entity other) {
        if (ownerUuid != null) {
            if (ownerUuid.equals(other.getUUID())) return true;
            if (other instanceof ShadowSummonEntity shadow && ownerUuid.equals(shadow.ownerUuid)) return true;
        }
        return super.considersEntityAsAlly(other);
    }

    private boolean isNearOwner(LivingEntity target) {
        ServerPlayer owner = ownerPlayer();
        double radius = SummoningConfig.summonGuardRadius;
        return owner != null && owner.distanceToSqr(target) <= radius * radius;
    }

    // =====================================================================================
    // Combat
    // =====================================================================================

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        Entity attacker = source.getEntity();
        if (attacker != null && ownerUuid != null) {
            if (ownerUuid.equals(attacker.getUUID())) return false;                // no friendly fire
            if (attacker instanceof ShadowSummonEntity shadow && ownerUuid.equals(shadow.ownerUuid)) return false;
        }
        return super.hurtServer(level, source, damage);
    }

    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        float before = target instanceof LivingEntity living ? living.getHealth() : 0.0F;
        boolean hit = super.doHurtTarget(level, target);
        if (hit && target instanceof LivingEntity living) afterHit(living, before);
        return hit;
    }

    /** Lifesteal and the owner's per-hit Summoning XP, from the health the hit actually removed. */
    private void afterHit(LivingEntity victim, float healthBefore) {
        float dealt = Math.max(0.0F, healthBefore - Math.max(0.0F, victim.getHealth()));
        if (dealt <= 0.0F) return;
        if (lifesteal) heal((float) (dealt * SummoningConfig.lifestealFraction));
        SummoningManager.onShadowHit(this, victim, dealt);
    }

    private void tickShadowBolt(ServerLevel level) {
        if (!shadowBolt) return;
        if (boltCooldown > 0) {
            boltCooldown--;
            return;
        }
        LivingEntity target = getTarget();
        if (target == null || !isValidTarget(target)) return;
        double range = SummoningConfig.shadowBoltRange;
        if (distanceToSqr(target) > range * range || distanceToSqr(target) < 9.0 || !hasLineOfSight(target)) return;

        Vec3 from = position().add(0, getBbHeight() * 0.7, 0);
        Vec3 to = target.position().add(0, target.getBbHeight() * 0.5, 0);
        Vec3 step = to.subtract(from);
        int points = Math.max(4, (int) (step.length() * 3));
        for (int i = 0; i <= points; i++) {
            Vec3 p = from.add(step.scale(i / (double) points));
            level.sendParticles(ShadowAuraEntity.dust(appearance().primaryColor(), 1.1F), p.x, p.y, p.z, 1, 0.02, 0.02, 0.02, 0.0);
        }
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, to.x, to.y, to.z, 12, 0.2, 0.2, 0.2, 0.05);
        level.playSound(null, getX(), getY(), getZ(), SoundEvents.ILLUSIONER_CAST_SPELL, SoundSource.NEUTRAL, 0.7F, 1.4F);
        swingForAttack(net.minecraft.world.InteractionHand.MAIN_HAND);
        float damage = (float) (getAttributeValue(Attributes.ATTACK_DAMAGE) * SummoningConfig.shadowBoltDamageFraction);
        float before = target.getHealth();
        if (target.hurtServer(level, damageSources().mobAttack(this), damage)) afterHit(target, before);
        boltCooldown = SummoningConfig.shadowBoltCooldownTicks;
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide()) {
            ShadowSummonParticles.tick(this);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel server)) return;

        ServerPlayer owner = ownerPlayer();
        if (owner == null || owner.level() != level() || !owner.isAlive() || owner.isSpectator()) {
            ShadowSummonManager.onOwnerLost(this);
            return;
        }
        this.fallDistance = 0.0F;
        tickShadowBolt(server);

        if (regeneration && tickCount % 20 == 0 && getTarget() == null && hurtTime == 0 && getHealth() < getMaxHealth()) {
            heal((float) (getMaxHealth() * SummoningConfig.regenPerSecondFraction));
        }

        double distSq = distanceToSqr(owner);
        double teleport = SummoningConfig.summonTeleportDistance;
        if (distSq > teleport * teleport) {
            teleportToOwner(owner);
        } else if (distSq > 64.0) {
            if (position().distanceToSqr(lastProgressPos) < 0.01) {
                if (++stuckTicks > 60) teleportToOwner(owner);
            } else {
                stuckTicks = 0;
                lastProgressPos = position();
            }
        } else {
            stuckTicks = 0;
        }
    }

    void teleportToOwner(ServerPlayer owner) {
        ServerLevel level = (ServerLevel) level();
        Vec3 from = position();
        if (movement.aquatic() && teleportIntoWater(level, owner, from)) return;
        boolean flying = movement == SummoningTags.Movement.FLY;
        for (int i = 0; i < 12; i++) {
            double dx = owner.getX() + (random.nextDouble() - 0.5) * 4.0;
            double dz = owner.getZ() + (random.nextDouble() - 0.5) * 4.0;
            double dy = flying ? owner.getY() + 1.0 + random.nextDouble() : owner.getY();
            BlockPos pos = BlockPos.containing(dx, dy, dz);
            if (!flying && !level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), net.minecraft.core.Direction.UP)) {
                continue;
            }
            if (level.noCollision(this, getBoundingBox().move(dx - getX(), dy - getY(), dz - getZ()))) {
                snapTo(dx, dy, dz, getYRot(), getXRot());
                navigation.stop();
                stuckTicks = 0;
                lastProgressPos = position();
                ShadowAuraEntity.burst(level, from.add(0, 0.5, 0), 16, 0.3);
                ShadowAuraEntity.burst(level, position().add(0, 0.5, 0), 16, 0.3);
                return;
            }
        }
        // No safe spot: snap onto the owner rather than staying lost.
        snapTo(owner.getX(), owner.getY(), owner.getZ(), getYRot(), getXRot());
        navigation.stop();
    }

    /** Swimmers prefer water next to the owner, so following a swimming player never strands them. */
    private boolean teleportIntoWater(ServerLevel level, ServerPlayer owner, Vec3 from) {
        for (int i = 0; i < 20; i++) {
            double dx = owner.getX() + (random.nextDouble() - 0.5) * 6.0;
            double dy = owner.getY() + random.nextInt(3) - 1;
            double dz = owner.getZ() + (random.nextDouble() - 0.5) * 6.0;
            BlockPos pos = BlockPos.containing(dx, dy, dz);
            if (!level.getFluidState(pos).is(FluidTags.WATER)) continue;
            if (!level.noCollision(this, getBoundingBox().move(dx - getX(), dy - getY(), dz - getZ()))) continue;
            snapTo(dx, dy, dz, getYRot(), getXRot());
            navigation.stop();
            stuckTicks = 0;
            lastProgressPos = position();
            ShadowAuraEntity.burst(level, from.add(0, 0.5, 0), 16, 0.3);
            ShadowAuraEntity.burst(level, position().add(0, 0.5, 0), 16, 0.3);
            return true;
        }
        return false;
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level() instanceof ServerLevel server) {
            ShadowAuraEntity.burst(server, position().add(0, getBbHeight() * 0.5, 0), 40, 0.5);
            server.playSound(null, getX(), getY(), getZ(), SoundEvents.SOUL_ESCAPE.value(), SoundSource.NEUTRAL, 1.2F, 0.6F);
            ShadowSummonManager.onShadowDestroyed(this);
        }
    }

    // ----- water: swimmers swim, everything else breathes like its creature -----

    @Override
    public boolean canBreatheUnderwater() {
        if (movement().aquatic()) return true;
        return mimicType != null && mimicType.builtInRegistryHolder().is(EntityTypeTags.CAN_BREATHE_UNDER_WATER);
    }

    @Override
    public boolean isPushedByFluid() {
        return !movement().aquatic() && super.isPushedByFluid();
    }

    @Override
    protected void travelInWater(Vec3 input, double baseGravity, boolean isFalling, double oldY) {
        if (!movement.aquatic()) {
            super.travelInWater(input, baseGravity, isFalling, oldY);
            return;
        }
        moveRelative(getSpeed(), input);
        move(MoverType.SELF, getDeltaMovement());
        setDeltaMovement(getDeltaMovement().scale(0.9));
    }

    @Override
    public void baseTick() {
        super.baseTick();
        if (level() instanceof ServerLevel server && isAlive()) tickMoisture(server);
    }

    /**
     * Aquatic shadows dry out on land like their creatures: after {@code aquaticMoistureSeconds} out of water
     * (rain counts as water) they take dry-out damage every second until they are back in water or gone.
     */
    private void tickMoisture(ServerLevel level) {
        if (!movement.aquatic()) return;
        int max = maxMoisture();
        if (isInWaterOrRain()) {
            moisture = max;
            dryDamageTimer = 0;
        } else if (moisture > 0) {
            moisture--;
        } else if (++dryDamageTimer >= 20) {
            dryDamageTimer = 0;
            float damage = (float) Math.max(1.0, getMaxHealth() * SummoningConfig.aquaticDryOutDamageFraction);
            hurtServer(level, damageSources().dryOut(), damage);
        }
        if (tickCount % 5 == 0 || moisture == max || moisture == 0) {
            entityData.set(DATA_MOISTURE, moisture / (float) max);
        }
    }

    // ----- no loot, no XP, no despawn, never saved -----

    @Override
    protected void dropAllDeathLoot(ServerLevel level, DamageSource source) {
    }

    @Override
    protected int getBaseExperienceReward(ServerLevel level) {
        return 0;
    }

    @Override
    public boolean removeWhenFarAway(double distSqr) {
        return false;
    }

    @Override
    public void checkDespawn() {
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean canBeLeashed() {
        return false;
    }

    @Override
    public boolean causeFallDamage(double fallDistance, float damageModifier, DamageSource source) {
        return false;
    }

    @Override
    protected void checkFallDamage(double y, boolean onGround, BlockState state, BlockPos pos) {
    }

    // =====================================================================================
    // Goals
    // =====================================================================================

    /**
     * Movement of aquatic shadows: smooth 3D swimming in water; on land, amphibians walk and the rest flop
     * towards their goal in small hops, like a fish out of water.
     */
    private static final class AquaticMoveControl extends MoveControl<ShadowSummonEntity> {
        /** Swim acceleration per unit of movement speed (linear, so fast creatures stay controllable). */
        private static final float SWIM_FACTOR = 0.025F;
        /** Amphibians never walk faster than this on land, whatever their creature's speed. */
        private static final double MAX_LAND_SPEED = 0.3;

        private final MoveControl<ShadowSummonEntity> walk;
        private int flopCooldown;

        AquaticMoveControl(ShadowSummonEntity shadow) {
            super(shadow);
            this.walk = new MoveControl<>(shadow);
        }

        @Override
        public void tick() {
            if (mob.isInWater()) {
                swim();
            } else if (mob.movement == SummoningTags.Movement.AMPHIBIOUS) {
                if (operation == Operation.MOVE_TO) {
                    double base = Math.max(0.01, mob.getAttributeValue(Attributes.MOVEMENT_SPEED));
                    double landFactor = Math.min(1.0, MAX_LAND_SPEED / base);
                    walk.setWantedPosition(wantedX, wantedY, wantedZ, speedModifier * landFactor);
                    operation = Operation.WAIT;
                }
                walk.tick();
            } else {
                flop();
            }
        }

        private void swim() {
            if (operation != Operation.MOVE_TO || mob.getNavigation().isDone()) {
                mob.setSpeed(0.0F);
                mob.setXxa(0.0F);
                mob.setYya(0.0F);
                mob.setZza(0.0F);
                return;
            }
            double xd = wantedX - mob.getX();
            double yd = wantedY - mob.getY();
            double zd = wantedZ - mob.getZ();
            if (xd * xd + yd * yd + zd * zd < MIN_SPEED_SQR) {
                mob.setZza(0.0F);
                return;
            }
            float yRotD = (float) (Mth.atan2(zd, xd) * Mth.RAD_TO_DEG) - 90.0F;
            mob.setYRot(rotlerp(mob.getYRot(), yRotD, 25.0F));
            mob.yBodyRot = mob.getYRot();
            mob.yHeadRot = mob.getYRot();
            double horizontal = Math.sqrt(xd * xd + zd * zd);
            float xRotD = Mth.clamp(Mth.wrapDegrees(-(float) (Mth.atan2(yd, horizontal) * Mth.RAD_TO_DEG)), -85.0F, 85.0F);
            mob.setXRot(rotateTowards(mob.getXRot(), xRotD, 8.0F));
            float speed = (float) (speedModifier * mob.getAttributeValue(Attributes.MOVEMENT_SPEED));
            mob.setSpeed(speed * SWIM_FACTOR);
            float pitch = mob.getXRot() * Mth.DEG_TO_RAD;
            mob.zza = Mth.cos(pitch);
            mob.yya = -Mth.sin(pitch);
        }

        /** Out of water a swimmer can only hop: towards its goal when it has one, in place otherwise. */
        private void flop() {
            mob.setSpeed(0.0F);
            mob.setXxa(0.0F);
            mob.setYya(0.0F);
            mob.setZza(0.0F);
            if (!mob.onGround() || --flopCooldown > 0) return;
            flopCooldown = 8 + mob.getRandom().nextInt(8);
            double hx = (mob.getRandom().nextFloat() * 2.0F - 1.0F) * 0.05;
            double hz = (mob.getRandom().nextFloat() * 2.0F - 1.0F) * 0.05;
            if (operation == Operation.MOVE_TO) {
                double xd = wantedX - mob.getX();
                double zd = wantedZ - mob.getZ();
                double len = Math.sqrt(xd * xd + zd * zd);
                if (len > 0.3) {
                    hx = xd / len * 0.22;
                    hz = zd / len * 0.22;
                    mob.setYRot((float) (Mth.atan2(zd, xd) * Mth.RAD_TO_DEG) - 90.0F);
                    mob.yBodyRot = mob.getYRot();
                }
            }
            mob.setDeltaMovement(mob.getDeltaMovement().add(hx, 0.36, hz));
            mob.needsSync = true;
            mob.playSound(SoundEvents.COD_FLOP, 0.35F, 0.6F + mob.getRandom().nextFloat() * 0.2F);
        }
    }

    /** Follows the owner when idle; walking shadows path on the ground, floating ones fly. */
    private static final class FollowOwnerGoal extends Goal {
        private final ShadowSummonEntity shadow;
        private int recalc;

        FollowOwnerGoal(ShadowSummonEntity shadow) {
            this.shadow = shadow;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            ServerPlayer owner = shadow.ownerPlayer();
            return owner != null && shadow.getTarget() == null && shadow.distanceToSqr(owner) > 36.0;
        }

        @Override
        public boolean canContinueToUse() {
            ServerPlayer owner = shadow.ownerPlayer();
            return owner != null && shadow.getTarget() == null && shadow.distanceToSqr(owner) > 6.25
                    && !shadow.getNavigation().isDone();
        }

        @Override
        public void start() {
            recalc = 0;
        }

        @Override
        public void stop() {
            shadow.getNavigation().stop();
        }

        @Override
        public void tick() {
            ServerPlayer owner = shadow.ownerPlayer();
            if (owner == null) return;
            shadow.getLookControl().setLookAt(owner, 10.0F, shadow.getMaxHeadXRot());
            if (--recalc <= 0) {
                recalc = adjustedTickDelay(10);
                double y = shadow.movement == SummoningTags.Movement.FLY ? owner.getY() + 1.5 : owner.getY();
                shadow.getNavigation().moveTo(owner.getX(), y, owner.getZ(), 1.2);
            }
        }
    }

    /** Targets whatever last hurt the owner. */
    private static final class DefendOwnerGoal extends TargetGoal {
        private final ShadowSummonEntity shadow;
        private LivingEntity attacker;
        private int timestamp;

        DefendOwnerGoal(ShadowSummonEntity shadow) {
            super(shadow, false);
            this.shadow = shadow;
            setFlags(EnumSet.of(Flag.TARGET));
        }

        @Override
        public boolean canUse() {
            ServerPlayer owner = shadow.ownerPlayer();
            if (owner == null) return false;
            attacker = owner.getLastHurtByMob();
            return owner.getLastHurtByMobTimestamp() != timestamp && shadow.isValidTarget(attacker)
                    && canAttack(attacker, TargetingConditions.DEFAULT);
        }

        @Override
        public void start() {
            mob.setTarget(attacker);
            ServerPlayer owner = shadow.ownerPlayer();
            if (owner != null) timestamp = owner.getLastHurtByMobTimestamp();
            super.start();
        }
    }

    /** Targets whatever the owner last attacked. */
    private static final class AssistOwnerGoal extends TargetGoal {
        private final ShadowSummonEntity shadow;
        private LivingEntity victim;
        private int timestamp;

        AssistOwnerGoal(ShadowSummonEntity shadow) {
            super(shadow, false);
            this.shadow = shadow;
            setFlags(EnumSet.of(Flag.TARGET));
        }

        @Override
        public boolean canUse() {
            ServerPlayer owner = shadow.ownerPlayer();
            if (owner == null) return false;
            victim = owner.getLastHurtMob();
            return owner.getLastHurtMobTimestamp() != timestamp && shadow.isValidTarget(victim)
                    && canAttack(victim, TargetingConditions.DEFAULT);
        }

        @Override
        public void start() {
            mob.setTarget(victim);
            ServerPlayer owner = shadow.ownerPlayer();
            if (owner != null) timestamp = owner.getLastHurtMobTimestamp();
            super.start();
        }
    }

}
