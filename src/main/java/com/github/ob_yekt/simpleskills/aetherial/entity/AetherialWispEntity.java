package com.github.ob_yekt.simpleskills.aetherial.entity;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.github.ob_yekt.simpleskills.aetherial.AetherialWorldgen;
import com.github.ob_yekt.simpleskills.prayer.PrayerAbility;
import com.github.ob_yekt.simpleskills.prayer.PrayerVisualEffects;
import java.util.EnumSet;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleOptions;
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
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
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
 * Elemental Wisp — crystalline elemental spirit spawning near the Prismatic Lake of the Aetherial Sanctuary.
 * Stronger than Abyss mobs (170 HP, 22-24 elemental spell damage).
 *
 * Variants by color:
 * - 0: HOLY (Golden-White) -> casts HOLY_BOLT
 * - 1: FIRE (Orange)       -> casts FIREBALL
 * - 2: ICE (Cyan)          -> casts ICE_SHARD
 * - 3: STORM (Violet)      -> casts SPARK
 */
public class AetherialWispEntity extends Monster {
    public static final int VARIANT_HOLY = 0;
    public static final int VARIANT_FIRE = 1;
    public static final int VARIANT_ICE = 2;
    public static final int VARIANT_STORM = 3;
    public static final int VARIANT_COUNT = 4;

    public static final EntityType<AetherialWispEntity> TYPE = registerType();

    private static final EntityDataAccessor<Integer> DATA_VARIANT =
            SynchedEntityData.defineId(AetherialWispEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_CAST_TICKS =
            SynchedEntityData.defineId(AetherialWispEntity.class, EntityDataSerializers.INT);

    private int castCooldown = 25;
    private Vec3 homeAnchor;

    private static EntityType<AetherialWispEntity> registerType() {
        Identifier id = Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "aetherial_wisp");
        EntityType<AetherialWispEntity> type = Registry.register(
                BuiltInRegistries.ENTITY_TYPE,
                id,
                EntityType.Builder.<AetherialWispEntity>of(AetherialWispEntity::new, MobCategory.MONSTER)
                        .sized(0.85F, 0.95F)
                        .clientTrackingRange(64)
                        .updateInterval(2)
                        .build(ResourceKey.create(Registries.ENTITY_TYPE, id))
        );
        FabricDefaultAttributeRegistry.register(type, createAttributes());
        return type;
    }

    public static void register() { /* Trigger static initialization before registries freeze. */ }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 170.0D)
                .add(Attributes.ATTACK_DAMAGE, 22.0D)
                .add(Attributes.ARMOR, 4.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.35D)
                .add(Attributes.MOVEMENT_SPEED, 0.32D)
                .add(Attributes.FLYING_SPEED, 0.38D)
                .add(Attributes.FOLLOW_RANGE, 40.0D);
    }

    public AetherialWispEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.moveControl = new FlyingMoveControl(this, 26, true);
        this.setNoGravity(true);
        this.xpReward = 28;
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        FlyingPathNavigation nav = new FlyingPathNavigation(this, level);
        nav.setCanOpenDoors(false);
        nav.setCanFloat(true);
        return nav;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_VARIANT, VARIANT_HOLY)
                .define(DATA_CAST_TICKS, 0);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(1, new WispElementalCastGoal(this));
        this.goalSelector.addGoal(2, new WispLakeHoverGoal(this));
        this.goalSelector.addGoal(3, new LookAtPlayerGoal(this, Player.class, 20.0F));
        this.goalSelector.addGoal(4, new RandomLookAroundGoal(this));

        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 10, true, false,
                (entity, level) -> !isPlayerProtectedInColosseum(entity)));
    }

    public int variant() {
        return Mth.clamp(entityData.get(DATA_VARIANT), 0, VARIANT_COUNT - 1);
    }

    public void setVariant(int variant) {
        entityData.set(DATA_VARIANT, Math.floorMod(variant, VARIANT_COUNT));
    }

    public int castTicks() {
        return entityData.get(DATA_CAST_TICKS);
    }

    /** Each Wisp color uses the corresponding starter elemental damage magic. */
    public PrayerAbility spellForVariant() {
        return switch (variant()) {
            case VARIANT_FIRE -> PrayerAbility.FIREBALL;
            case VARIANT_ICE -> PrayerAbility.ICE_SHARD;
            case VARIANT_STORM -> PrayerAbility.SPARK;
            default -> PrayerAbility.HOLY_BOLT;
        };
    }

    private float spellDamageForVariant() {
        return switch (variant()) {
            case VARIANT_FIRE -> 24.0F;
            case VARIANT_ICE -> 22.0F;
            case VARIANT_STORM -> 22.0F;
            default -> 23.0F;
        };
    }

    private ParticleOptions ambientParticle() {
        return switch (variant()) {
            case VARIANT_FIRE -> ParticleTypes.FLAME;
            case VARIANT_ICE -> ParticleTypes.SNOWFLAKE;
            case VARIANT_STORM -> ParticleTypes.ELECTRIC_SPARK;
            default -> ParticleTypes.END_ROD;
        };
    }

    @Override
    public @Nullable SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                                  EntitySpawnReason reason, @Nullable SpawnGroupData groupData) {
        setVariant(level.getRandom().nextInt(VARIANT_COUNT));
        return super.finalizeSpawn(level, difficulty, reason, groupData);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("WispVariant", variant());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        setVariant(input.getIntOr("WispVariant", VARIANT_HOLY));
    }

    @Override
    public boolean fireImmune() {
        return variant() == VARIANT_FIRE || super.fireImmune();
    }

    @Override
    public void tick() {
        super.tick();
        if (homeAnchor == null) homeAnchor = position();

        if (level().isClientSide()) {
            if ((tickCount % 3) == 0) {
                level().addParticle(ambientParticle(),
                        getX() + (random.nextDouble() - 0.5D) * 0.7D,
                        getY() + 0.35D + random.nextDouble() * 0.55D,
                        getZ() + (random.nextDouble() - 0.5D) * 0.7D,
                        (random.nextDouble() - 0.5D) * 0.02D,
                        0.02D,
                        (random.nextDouble() - 0.5D) * 0.02D);
            }
            return;
        }

        this.fallDistance = 0.0F;
        if (castCooldown > 0) castCooldown--;
        int ct = castTicks();
        if (ct > 0) entityData.set(DATA_CAST_TICKS, ct - 1);
        if (getTarget() != null && isPlayerProtectedInColosseum(getTarget())) {
            setTarget(null);
        }
    }

    private void castElementalSpell(ServerLevel server, LivingEntity target) {
        PrayerAbility spell = spellForVariant();
        Vec3 origin = position().add(0.0D, 0.55D, 0.0D);
        Vec3 impact = target.position().add(0.0D, target.getBbHeight() * 0.5D, 0.0D);
        float dmg = spellDamageForVariant();

        PrayerVisualEffects.play(server, origin, impact, spell, 35, this, visual ->
                visual.setMobSpellPayload(getUUID(), target.getUUID(), impact, spell, dmg));

        entityData.set(DATA_CAST_TICKS, 16);
        // Recarga da magia de cada wisp (antes ~2 s). Um pouco de variação para várias wisps não
        // dispararem todas no mesmo tick.
        castCooldown = switch (variant()) {
            case VARIANT_STORM -> 90;  // 4,5 s
            case VARIANT_ICE -> 100;   // 5 s
            case VARIANT_FIRE -> 110;  // 5,5 s
            default -> 100;            // 5 s
        } + random.nextInt(30);
    }

    @Override
    public boolean causeFallDamage(double fallDistance, float damageMultiplier, DamageSource source) {
        return false;
    }

    @Override
    protected void checkFallDamage(double y, boolean onGround, BlockState state, BlockPos pos) {
        // Flying entity
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.ALLAY_AMBIENT_WITHOUT_ITEM;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.AMETHYST_BLOCK_BREAK;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.AMETHYST_CLUSTER_BREAK;
    }

    private boolean isPlayerProtectedInColosseum(LivingEntity entity) {
        if (!(level() instanceof ServerLevel server)) return false;
        return AetherialWorldgen.isInsideColosseum(server.getSeed(), entity.getX(), entity.getY(), entity.getZ());
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean causedByPlayer) {
        super.dropCustomDeathLoot(level, source, causedByPlayer);
        // Drop the exact Elemental Orb matching this Wisp's color (used to craft the Celestial Catalyst!)
        net.minecraft.world.item.Item orb = switch (variant()) {
            case VARIANT_FIRE -> com.github.ob_yekt.simpleskills.aetherial.AetherialMobs.FIRE_ORB;
            case VARIANT_ICE -> com.github.ob_yekt.simpleskills.aetherial.AetherialMobs.ICE_ORB;
            case VARIANT_STORM -> com.github.ob_yekt.simpleskills.aetherial.AetherialMobs.THUNDER_ORB;
            default -> com.github.ob_yekt.simpleskills.aetherial.AetherialMobs.HOLY_ORB;
        };
        if (orb != null) {
            spawnAtLocation(level, orb);
        }
    }

    public static boolean checkWispSpawnRules(EntityType<AetherialWispEntity> type,
                                              ServerLevelAccessor level,
                                              EntitySpawnReason reason,
                                              BlockPos pos,
                                              RandomSource random) {
        return pos.getY() >= AetherialWorldgen.MIN_Y && level.getDifficulty() != net.minecraft.world.Difficulty.PEACEFUL;
    }

    private static final class WispElementalCastGoal extends Goal {
        private final AetherialWispEntity wisp;
        private double orbitAngle;

        WispElementalCastGoal(AetherialWispEntity wisp) {
            this.wisp = wisp;
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity t = wisp.getTarget();
            return t != null && t.isAlive();
        }

        @Override
        public void start() {
            orbitAngle = wisp.random.nextDouble() * Math.PI * 2.0D;
        }

        @Override
        public void tick() {
            LivingEntity target = wisp.getTarget();
            if (target == null || !target.isAlive()) return;
            wisp.getLookControl().setLookAt(target, 30.0F, 30.0F);

            orbitAngle += 0.055D;
            double desiredDist = 9.5D;
            double gx = target.getX() + Math.cos(orbitAngle) * desiredDist;
            double gz = target.getZ() + Math.sin(orbitAngle) * desiredDist;
            double gy = target.getY() + 2.4D + Math.sin(wisp.tickCount * 0.14D) * 0.85D;

            Vec3 delta = new Vec3(gx - wisp.getX(), gy - wisp.getY(), gz - wisp.getZ());
            double len = delta.length();
            if (len > 0.3D) {
                Vec3 vel = delta.scale(Math.min(0.32D, 0.10D + len * 0.04D) / len);
                wisp.setDeltaMovement(wisp.getDeltaMovement().lerp(vel, 0.2D));
            }

            if (wisp.castCooldown <= 0 && wisp.distanceToSqr(target) <= 28.0D * 28.0D
                    && wisp.hasLineOfSight(target) && wisp.level() instanceof ServerLevel server) {
                wisp.castElementalSpell(server, target);
            }
        }
    }

    private static final class WispLakeHoverGoal extends Goal {
        private final AetherialWispEntity wisp;
        private double angle;

        WispLakeHoverGoal(AetherialWispEntity wisp) {
            this.wisp = wisp;
            this.setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return wisp.getTarget() == null;
        }

        @Override
        public void start() {
            angle = wisp.random.nextDouble() * Math.PI * 2.0D;
        }

        @Override
        public void tick() {
            Vec3 anchor = wisp.homeAnchor != null ? wisp.homeAnchor : wisp.position();
            angle += 0.032D;
            double gx = anchor.x + Math.cos(angle) * 6.5D;
            double gz = anchor.z + Math.sin(angle) * 6.5D;
            double gy = Math.max(AetherialWorldgen.LAGOON_WATER_Y + 2.0D, anchor.y) + Math.sin(angle * 2.0D) * 1.1D;
            Vec3 delta = new Vec3(gx - wisp.getX(), gy - wisp.getY(), gz - wisp.getZ());
            double len = delta.length();
            if (len > 0.25D) {
                wisp.setDeltaMovement(wisp.getDeltaMovement().lerp(delta.scale(0.16D / len), 0.14D));
            }
        }
    }
}
