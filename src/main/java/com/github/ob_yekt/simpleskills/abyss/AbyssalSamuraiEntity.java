package com.github.ob_yekt.simpleskills.abyss;

import com.github.ob_yekt.simpleskills.abyss.entity.BossGolemExecution;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.github.ob_yekt.simpleskills.DefenseCombat;
import com.github.ob_yekt.simpleskills.agility.AgilityManager;
import com.github.ob_yekt.simpleskills.abyss.weapon.KatanaStanceManager;
import com.github.ob_yekt.simpleskills.crafting.CraftingEquipmentManager;
import com.github.ob_yekt.simpleskills.crafting.CraftingRarity;
import com.github.ob_yekt.simpleskills.prayer.PrayerAbility;
import com.github.ob_yekt.simpleskills.prayer.PrayerVisualEffects;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AnimationState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;
import java.util.UUID;

public class AbyssalSamuraiEntity extends Monster {
    public static final EntityType<AbyssalSamuraiEntity> TYPE = registerType();

    private static EntityType<AbyssalSamuraiEntity> registerType() {
        Identifier id = Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "abyssal_samurai");
        EntityType<AbyssalSamuraiEntity> type = Registry.register(
                BuiltInRegistries.ENTITY_TYPE,
                id,
                EntityType.Builder.<AbyssalSamuraiEntity>of(AbyssalSamuraiEntity::new, MobCategory.MONSTER)
                        .sized(1.30F, 3.50F)
                        .clientTrackingRange(16)
                        .updateInterval(2)
                        .noLootTable()
                        .build(ResourceKey.create(Registries.ENTITY_TYPE, id))
        );
        FabricDefaultAttributeRegistry.register(type, createAttributes());
        return type;
    }

    public static void register() {
        // Forces entity type and attributes to register before registries freeze.
    }

    private static final EntityDataAccessor<Integer> DATA_SAMURAI_STATE =
            SynchedEntityData.defineId(AbyssalSamuraiEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_ATTACK_TICK =
            SynchedEntityData.defineId(AbyssalSamuraiEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_KATANA_ATTACK_TYPE =
            SynchedEntityData.defineId(AbyssalSamuraiEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_KATANA_ATTACK_FAST =
            SynchedEntityData.defineId(AbyssalSamuraiEntity.class, EntityDataSerializers.BOOLEAN);
    /** Authoritative player-katana stance currently being played by this Samurai. */
    private static final EntityDataAccessor<Integer> DATA_KATANA_STANCE =
            SynchedEntityData.defineId(AbyssalSamuraiEntity.class, EntityDataSerializers.INT);
    /** Elapsed ticks in the active stance, synchronized directly instead of comparing client/server clocks. */
    private static final EntityDataAccessor<Integer> DATA_KATANA_STANCE_AGE_TICKS =
            SynchedEntityData.defineId(AbyssalSamuraiEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_KATANA_BLEND_FROM_STANCE =
            SynchedEntityData.defineId(AbyssalSamuraiEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_KATANA_BLEND_FROM_SECONDS =
            SynchedEntityData.defineId(AbyssalSamuraiEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_KATANA_BLEND_AGE_TICKS =
            SynchedEntityData.defineId(AbyssalSamuraiEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_KATANA_BLEND_DURATION_TICKS =
            SynchedEntityData.defineId(AbyssalSamuraiEntity.class, EntityDataSerializers.INT);

    public static final int STATE_PETRIFIED = 0;
    public static final int STATE_AWAKENING = 1;
    public static final int STATE_ACTIVE = 2;
    /** The Samurai is returning to its spawn position after losing all nearby players. */
    public static final int STATE_RETURNING = 3;

    /**
     * Every Samurai animation plays this many times faster than the player's Katana clips. The
     * synchronized clip clock advances by this many ticks per server tick, so stance transitions
     * (draw, combo cuts, guard, sheathe) and the rendered poses speed up together.
     */
    public static final int ANIMATION_SPEED = 2;
    public static final int AWAKENING_DURATION_TICKS = 40 / ANIMATION_SPEED;
    private static final double AWAKEN_TRIGGER_RANGE = 8.0D;
    private static final double BASE_MOVEMENT_SPEED = 0.28D;
    private static final double BASE_ATTACK_DAMAGE = 17.0D;
    /** Players within the Samurai's follow range count as maintaining contact. */
    private static final double DEFAULT_PLAYER_CONTACT_RANGE = 28.0D;
    /** Return to the initial position after 20 seconds without a nearby valid player. */
    private static final int PLAYER_CONTACT_RESET_TICKS = 20 * 20;
    private static final int RETURN_HOME_NAV_REFRESH_TICKS = 20;
    /** A pathfinding fallback prevents the boss from remaining stuck away from its altar forever. */
    private static final int RETURN_HOME_MAX_TICKS = 20 * 30;

    // The Samurai uses the same six-cut Lankai sequence as the player's katana special.
    private static final int LANKAI_COOLDOWN_TICKS = 20 * 8;
    /** Ticks the SPECIAL_DASH pose is held after the instant Lankai teleport. */
    private static final int LANKAI_DASH_TICKS = 3;
    /** Below this health fraction every Lankai becomes a chain of three, anime style. */
    private static final float LANKAI_CHAIN_HEALTH = 0.30F;
    private static final int LANKAI_CHAIN_LENGTH = 3;
    private static final int LANKAI_CHAIN_LOCK_TICKS = 5;
    /** Each of the three chained cuts hits a little softer than a single Lankai. */
    private static final double LANKAI_CHAIN_DAMAGE_SCALE = 0.6D;
    /** Ticks between consecutive crossings through the player. */
    private static final int LANKAI_CROSS_INTERVAL_TICKS = 3;
    /** Lankai needs the player on (nearly) the same level, so the cut visibly passes through. */
    private static final double LANKAI_MAX_HEIGHT_DIFFERENCE = 1.25D;

    // Ranged blade waves (crescents of light) when the player keeps his distance.
    private static final double BLADE_WAVE_MIN_DISTANCE = 7.0D;
    private static final double BLADE_WAVE_MAX_DISTANCE = 30.0D;
    private static final int BLADE_WAVE_COOLDOWN_TICKS = 20 * 3;
    private static final int BLADE_WAVE_LOW_HEALTH_COOLDOWN_TICKS = 20 * 2;
    private static final double BLADE_WAVE_DAMAGE_SCALE = 0.55D;

    // Final technique at 10% health: launch the player 7 blocks up, lock them there and cut
    // through them with six consecutive Lankai before letting them fall.
    private static final float ULTIMATE_HEALTH = 0.10F;
    private static final double ULTIMATE_LAUNCH_VELOCITY = 1.15D;
    private static final double ULTIMATE_LAUNCH_HEIGHT = 7.0D;
    private static final int ULTIMATE_MAX_LAUNCH_TICKS = 16;
    private static final int ULTIMATE_CROSSINGS = 6;
    private static final int ULTIMATE_CROSS_INTERVAL_TICKS = 3;
    private static final int ULTIMATE_SLASH_DELAY_TICKS = 4;
    private static final int ULTIMATE_RELEASE_TICKS = 12;
    private static final double ULTIMATE_RING_RADIUS = 1.7D;
    /** Total damage of each aerial Lankai, as a fraction of attack damage (six of them follow). */
    private static final double ULTIMATE_LANKAI_DAMAGE_SCALE = 0.55D;
    private static final int ULTIMATE_PHASE_NONE = -1;
    private static final int ULTIMATE_PHASE_LAUNCH = 0;
    private static final int ULTIMATE_PHASE_LOCK = 1;
    private static final int ULTIMATE_PHASE_RELEASE = 2;
    private static final int LANKAI_LOCK_TICKS = 20;
    private static final int LANKAI_SLASH_COUNT = 6;
    private static final int LANKAI_SLASH_INTERVAL_TICKS = 2;
    private static final int LANKAI_SLASH_PHASE_TICKS = LANKAI_SLASH_COUNT * LANKAI_SLASH_INTERVAL_TICKS;
    private static final int LANKAI_RECOVERY_TICKS = 6 / ANIMATION_SPEED;
    private static final double LANKAI_MIN_TARGET_DISTANCE = 4.5D;
    private static final double LANKAI_MAX_TARGET_DISTANCE = 13.15D;
    private static final double LANKAI_MAX_DASH_DISTANCE = 15.5D;
    private static final double LANKAI_BEHIND_TARGET_OFFSET = 0.85D;

    // As the stone shell shatters the Samurai fights harder: Lankai and Dash come back faster.
    // Index = petrification stage (0 intact ... 3 fully golden).
    private static final double[] STAGE_LANKAI_COOLDOWN_SCALE = { 1.0D, 0.72D, 0.52D, 0.34D };
    private static final double[] STAGE_DASH_COOLDOWN_SCALE = { 1.0D, 0.80D, 0.62D, 0.45D };
    private static final int LANKAI_MIN_COOLDOWN_TICKS = 20 * 3;

    private static final int AGILITY_DASH_COOLDOWN_MIN_TICKS = 100;
    private static final double AGILITY_DASH_MIN_RANGE = 8.5D;
    private static final double AGILITY_DASH_MAX_RANGE = 25.0D;

    private static final int LANKAI_PREP_SHEATH_TICKS =
            (KatanaStanceManager.SHEATH_TICKS + ANIMATION_SPEED - 1) / ANIMATION_SPEED;
    /** Brief two-handed hold in the player's dedicated pre-Lankai stance. */
    private static final int LANKAI_PREP_HOLD_TICKS = 20 / ANIMATION_SPEED;

    private static final int LANKAI_PHASE_NONE = -1;
    private static final int LANKAI_PHASE_PREP_SHEATH = 0;
    private static final int LANKAI_PHASE_PREP_READY = 1;
    private static final int LANKAI_PHASE_DASH = 2;
    private static final int LANKAI_PHASE_LOCK = 3;
    private static final int LANKAI_PHASE_SLASHES = 4;
    private static final int LANKAI_PHASE_RECOVERY = 5;

    public final AnimationState petrifiedAnimationState = new AnimationState();
    public final AnimationState awakeningAnimationState = new AnimationState();
    public final AnimationState idleAnimationState = new AnimationState();
    public final AnimationState walkAnimationState = new AnimationState();
    public final AnimationState attackAnimationState = new AnimationState();
    public final AnimationState deathAnimationState = new AnimationState();

    /** Gold boss bar shown to players tracking the Samurai after it awakens. */
    private final ServerBossEvent bossEvent = new ServerBossEvent(
            UUID.randomUUID(),
            Component.translatable("entity.simpleskills.abyssal_samurai"),
            BossEvent.BossBarColor.YELLOW,
            BossEvent.BossBarOverlay.NOTCHED_10
    );

    private int awakeningTicks = 0;
    private int lastClientAttackTick = -1;
    private int lastObservedPetrificationStage = 0;
    private int lankaiCooldownTicks = 0;
    private int agilityDashCooldownTicks = 0;
    private int agilityDashTicksRemaining = 0;
    private int lankaiPhase = LANKAI_PHASE_NONE;
    private int lankaiPhaseStartedTick = 0;
    private int lankaiTargetEntityId = -1;
    private int lankaiSlashIndex = 0;
    private int lankaiLastSlashTick = 0;
    private float lankaiDamagePerSlash = 0.0F;
    private Vec3 lankaiStart = Vec3.ZERO;
    private Vec3 lankaiEnd = Vec3.ZERO;
    /** Lankai still to follow the current one in a low-health chain. */
    /** Crossings in the current Lankai (1, or 3 below 30% health) and how many are done. */
    private int lankaiCrossings = 1;
    private int lankaiCrossIndex = 0;
    private int bladeWaveCooldownTicks = 40;

    private boolean ultimateUsed = false;
    private int ultimatePhase = ULTIMATE_PHASE_NONE;
    private int ultimateTicks = 0;
    private int ultimateTargetId = -1;
    private Vec3 ultimateAnchor = Vec3.ZERO;
    private boolean relicsDropped = false;
    private boolean katanaDropped = false;

    /** Persistent spawn/altar position to which the Samurai returns after 20 seconds without players. */
    private double homeX;
    private double homeY;
    private double homeZ;
    private float homeYaw;
    private boolean homePositionInitialized;
    private int ticksWithoutPlayerContact;
    private int returningTicks;
    private int returnNavigationRefreshTicks;

    public AbyssalSamuraiEntity(EntityType<? extends Monster> entityType, Level level) {
        super(entityType, level);
        this.xpReward = 120;
        this.bossEvent.setVisible(false);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 260.0D)
                .add(Attributes.MOVEMENT_SPEED, BASE_MOVEMENT_SPEED)
                .add(Attributes.ATTACK_DAMAGE, BASE_ATTACK_DAMAGE)
                .add(Attributes.ATTACK_KNOCKBACK, 1.1D)
                .add(Attributes.ARMOR, 14.0D)
                .add(Attributes.ARMOR_TOUGHNESS, 5.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.85D)
                .add(Attributes.FOLLOW_RANGE, 28.0D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_SAMURAI_STATE, STATE_PETRIFIED);
        builder.define(DATA_ATTACK_TICK, 0);
        builder.define(DATA_KATANA_ATTACK_TYPE, 0);
        builder.define(DATA_KATANA_ATTACK_FAST, false);
        builder.define(DATA_KATANA_STANCE, KatanaStanceManager.SHEATHED);
        builder.define(DATA_KATANA_STANCE_AGE_TICKS, 0);
        builder.define(DATA_KATANA_BLEND_FROM_STANCE, -1);
        builder.define(DATA_KATANA_BLEND_FROM_SECONDS, 0.0F);
        builder.define(DATA_KATANA_BLEND_AGE_TICKS, 0);
        builder.define(DATA_KATANA_BLEND_DURATION_TICKS, 0);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new PetrifiedStasisGoal(this));
        this.goalSelector.addGoal(2, new SamuraiMeleeAttackGoal(this, 1.25D, true));
        this.goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 10.0F));
        this.goalSelector.addGoal(6, new RandomLookAroundGoal(this));

        // Always prioritize the nearest eligible player instead of whoever last damaged the boss.
        this.targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    public int getSamuraiState() {
        return this.entityData.get(DATA_SAMURAI_STATE);
    }

    public void setSamuraiState(int state) {
        this.entityData.set(DATA_SAMURAI_STATE, state);
        if (!this.level().isClientSide()) {
            this.bossEvent.setVisible(
                    (state == STATE_AWAKENING || state == STATE_ACTIVE) && !this.isDeadOrDying());
        }
    }

    /** Last katana combo animation selected by the server (1-3), synchronized for rendering. */
    public int getKatanaAttackType() {
        return this.entityData.get(DATA_KATANA_ATTACK_TYPE);
    }

    /** Synchronized world game tick at which the current katana attack animation started. */
    public int getKatanaAttackTick() {
        return this.entityData.get(DATA_ATTACK_TICK);
    }

    /** Lankai's six rapid cuts compress the player combo clips into each short slash interval. */
    public boolean isKatanaAttackFast() {
        return this.entityData.get(DATA_KATANA_ATTACK_FAST);
    }

    /** Current shared player-katana stance (draw, guard, attacks, sheathe, or Lankai preparation). */
    public int getKatanaStance() {
        return this.entityData.get(DATA_KATANA_STANCE);
    }

    /** Elapsed ticks in the current player-katana clip; the value is server-synchronized every tick. */
    public int getKatanaStanceAgeTicks() {
        return this.entityData.get(DATA_KATANA_STANCE_AGE_TICKS);
    }

    public int getKatanaBlendFromStance() {
        return this.entityData.get(DATA_KATANA_BLEND_FROM_STANCE);
    }

    public float getKatanaBlendFromSeconds() {
        return this.entityData.get(DATA_KATANA_BLEND_FROM_SECONDS);
    }

    public int getKatanaBlendAgeTicks() {
        return this.entityData.get(DATA_KATANA_BLEND_AGE_TICKS);
    }

    public int getKatanaBlendDurationTicks() {
        return this.entityData.get(DATA_KATANA_BLEND_DURATION_TICKS);
    }

    /**
     * Starts an authoritative stance transition and captures the old clip/time for a smooth cross-fade.
     * The animation clock itself is synchronized as elapsed ticks, so client and server never need
     * to compare their potentially offset world game-time clocks.
     */
    private void setKatanaStance(int stance) {
        int previousStance = getKatanaStance();
        if (previousStance != stance) {
            float previousSeconds = getKatanaStanceAgeTicks() / 20.0F;
            this.entityData.set(DATA_KATANA_BLEND_FROM_STANCE, previousStance);
            this.entityData.set(DATA_KATANA_BLEND_FROM_SECONDS, previousSeconds);
            this.entityData.set(DATA_KATANA_BLEND_AGE_TICKS, 0);
            this.entityData.set(DATA_KATANA_BLEND_DURATION_TICKS,
                    katanaBlendDurationTicks(previousStance, stance));
            this.entityData.set(DATA_KATANA_STANCE, stance);
            this.entityData.set(DATA_KATANA_STANCE_AGE_TICKS, 0);
        }
    }

    /** Advance the synchronized clip clocks once per authoritative server tick. */
    private void advanceKatanaAnimationClocks() {
        this.entityData.set(DATA_KATANA_STANCE_AGE_TICKS,
                Math.min(Integer.MAX_VALUE - ANIMATION_SPEED, getKatanaStanceAgeTicks() + ANIMATION_SPEED));
        int blendDuration = getKatanaBlendDurationTicks();
        if (blendDuration > 0 && getKatanaBlendAgeTicks() < blendDuration) {
            this.entityData.set(DATA_KATANA_BLEND_AGE_TICKS,
                    Math.min(blendDuration, getKatanaBlendAgeTicks() + ANIMATION_SPEED));
        }
    }

    private static int katanaBlendDurationTicks(int from, int to) {
        if (to == KatanaStanceManager.SPECIAL_DASH
                || to == KatanaStanceManager.SPECIAL_RECOVERY
                || from == KatanaStanceManager.SPECIAL_RECOVERY) {
            return 2; // 80-100 ms special transition.
        }
        if (KatanaStanceManager.isAttackStance(to)) return 2;
        if (KatanaStanceManager.isAttackStance(from)) return 3; // 150 ms recovery blend.
        if (to == KatanaStanceManager.DRAWING
                || to == KatanaStanceManager.SHEATHING
                || to == KatanaStanceManager.LAKAI_SHEATHING
                || to == KatanaStanceManager.LAKAI_READY) {
            return 3;
        }
        return 2;
    }

    /**
     * Progressive petrification stages derived automatically from synchronized health:
     * 0: 100% - 75% HP -> Intact stone statue
     * 1:  75% - 50% HP -> Hairline fractures revealing gold beneath
     * 2:  50% - 25% HP -> Shattering stone plates, ~60% gold exposed
     * 3:  25% -  0% HP -> Stone completely shattered, pure golden samurai armor
     */
    public int getPetrificationStage() {
        float ratio = this.getHealth() / Math.max(1.0F, this.getMaxHealth());
        if (ratio > 0.75F) return 0;
        if (ratio > 0.50F) return 1;
        if (ratio > 0.25F) return 2;
        return 3;
    }

    public void triggerAwakening() {
        if (!this.isDeadOrDying() && getSamuraiState() == STATE_PETRIFIED) {
            this.awakeningTicks = 0;
            setSamuraiState(STATE_AWAKENING);
            this.playSound(SoundEvents.STONE_BREAK, 1.2F, 0.65F);
        }
    }

    @Nullable
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                        EntitySpawnReason reason, @Nullable SpawnGroupData spawnData) {
        SpawnGroupData data = super.finalizeSpawn(level, difficulty, reason, spawnData);
        captureHomePosition();
        setSamuraiState(STATE_PETRIFIED);
        ensureKatanaEquipped();
        return data;
    }

    /** Keeps the mod's own katana equipped, including on Samurai entities loaded from older saves. */
    private void ensureKatanaEquipped() {
        Item katana = AbyssalKatanaItems.KATANA_ULTIMO_JURAMENTO;
        if (katana == null || this.katanaDropped || this.isDeadOrDying()) return;
        if (!AbyssalKatanaItems.isKatana(this.getMainHandItem().getItem())) {
            this.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(katana));
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) {
            updateClientAnimations();
        } else if (!this.isDeadOrDying()) {
            updateServerState();
        }
    }

    private void updateServerState() {
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        if (!this.homePositionInitialized) {
            // Compatibility for command-spawned entities and older saves without stored home data.
            captureHomePosition();
        }
        BossGolemExecution.tick(this, serverLevel);
        ensureKatanaEquipped();
        advanceKatanaAnimationClocks();

        int currentStage = getPetrificationStage();
        if (currentStage > this.lastObservedPetrificationStage) {
            onStoneShellFractured(serverLevel, currentStage);
            this.lastObservedPetrificationStage = currentStage;
        }

        int state = getSamuraiState();
        if (state == STATE_PETRIFIED) {
            this.ticksWithoutPlayerContact = 0;
            this.setDeltaMovement(0.0D, this.getDeltaMovement().y, 0.0D);
            Player nearest = findNearestValidPlayer(serverLevel, AWAKEN_TRIGGER_RANGE);
            if (nearest != null && this.hasLineOfSight(nearest)) {
                this.setTarget(nearest);
                triggerAwakening();
            }
        } else if (state == STATE_AWAKENING || state == STATE_ACTIVE) {
            Player nearest = findNearestValidPlayer(serverLevel, getPlayerContactRange());
            if (nearest != null) {
                this.ticksWithoutPlayerContact = 0;
                if (this.getTarget() != nearest) {
                    this.setTarget(nearest);
                }
            } else {
                this.setTarget(null);
                this.ticksWithoutPlayerContact++;
                if (this.ticksWithoutPlayerContact >= PLAYER_CONTACT_RESET_TICKS) {
                    beginReturnHome();
                    state = STATE_RETURNING;
                }
            }

            if (state == STATE_AWAKENING && getSamuraiState() == STATE_AWAKENING) {
                this.awakeningTicks++;
                this.getNavigation().stop();
                if (this.awakeningTicks % 5 == 0) {
                    serverLevel.sendParticles(
                            new BlockParticleOption(ParticleTypes.BLOCK, Blocks.DEEPSLATE.defaultBlockState()),
                            this.getX(), this.getY() + 1.2D, this.getZ(),
                            8, 0.45D, 0.65D, 0.45D, 0.04D);
                }
                if (this.awakeningTicks >= AWAKENING_DURATION_TICKS) {
                    setSamuraiState(STATE_ACTIVE);
                    // The Samurai visibly draws the same katana used by the player when it awakens.
                    setKatanaStance(KatanaStanceManager.DRAWING);
                }
            } else if (state == STATE_ACTIVE && getSamuraiState() == STATE_ACTIVE) {
                updateActiveCombat(serverLevel);
            }
        } else if (state == STATE_RETURNING) {
            Player nearest = findNearestValidPlayer(serverLevel, getPlayerContactRange());
            if (nearest != null) {
                // A player who approaches during the retreat interrupts it; the Samurai resumes combat.
                this.ticksWithoutPlayerContact = 0;
                this.setTarget(nearest);
                this.getNavigation().stop();
                setSamuraiState(STATE_ACTIVE);
                updateActiveCombat(serverLevel);
            } else {
                updateReturningHome(serverLevel);
            }
        }

        this.bossEvent.setProgress(Math.max(0.0F,
                Math.min(1.0F, this.getHealth() / this.getMaxHealth())));
    }

    private void captureHomePosition() {
        this.homeX = this.getX();
        this.homeY = this.getY();
        this.homeZ = this.getZ();
        this.homeYaw = this.getYRot();
        this.homePositionInitialized = true;
    }

    private double getPlayerContactRange() {
        var followRange = this.getAttribute(Attributes.FOLLOW_RANGE);
        return followRange == null
                ? DEFAULT_PLAYER_CONTACT_RANGE
                : Math.max(DEFAULT_PLAYER_CONTACT_RANGE, followRange.getValue());
    }

    /** Finds the closest living, non-spectator, non-creative player within the requested radius. */
    @Nullable
    private Player findNearestValidPlayer(ServerLevel serverLevel, double range) {
        AABB searchArea = this.getBoundingBox().inflate(range);
        double maxDistanceSqr = range * range;
        double nearestDistanceSqr = maxDistanceSqr;
        Player nearest = null;

        for (Player candidate : serverLevel.getEntitiesOfClass(Player.class, searchArea,
                player -> player.isAlive() && !player.isCreative() && !player.isSpectator())) {
            double distanceSqr = this.distanceToSqr(candidate);
            if (distanceSqr <= nearestDistanceSqr) {
                nearestDistanceSqr = distanceSqr;
                nearest = candidate;
            }
        }
        return nearest;
    }

    /** Starts the retreat after the 20-second no-contact window has expired. */
    private void beginReturnHome() {
        if (getSamuraiState() == STATE_RETURNING || getSamuraiState() == STATE_PETRIFIED) {
            return;
        }

        this.setTarget(null);
        this.getNavigation().stop();
        this.lankaiPhase = LANKAI_PHASE_NONE;
        this.lankaiTargetEntityId = -1;
        this.lankaiSlashIndex = 0;
        this.lankaiDamagePerSlash = 0.0F;
        this.agilityDashTicksRemaining = 0;
        this.entityData.set(DATA_KATANA_ATTACK_FAST, false);
        setKatanaStance(KatanaStanceManager.SHEATHING);
        this.stopHorizontalMovementPreservingFall();
        this.returningTicks = 0;
        this.returnNavigationRefreshTicks = 0;
        this.ticksWithoutPlayerContact = 0;
        setSamuraiState(STATE_RETURNING);
    }

    /** Pathfinds back to the original spawn point while the boss bar remains hidden. */
    private void updateReturningHome(ServerLevel serverLevel) {
        this.returningTicks++;
        this.setTarget(null);
        tickKatanaStance();

        double distanceSqr = this.distanceToSqr(this.homeX, this.homeY, this.homeZ);
        if (distanceSqr <= 2.25D) {
            finishReturnHome();
            return;
        }

        if (this.returnNavigationRefreshTicks <= 0 || this.getNavigation().isDone()) {
            this.getNavigation().moveTo(this.homeX, this.homeY, this.homeZ, 1.15D);
            this.returnNavigationRefreshTicks = RETURN_HOME_NAV_REFRESH_TICKS;
        } else {
            this.returnNavigationRefreshTicks--;
        }

        // If pathfinding cannot reach the original altar, use a collision-safe fallback after 30s.
        if (this.returningTicks >= RETURN_HOME_MAX_TICKS) {
            Vec3 home = new Vec3(this.homeX, this.homeY, this.homeZ);
            AABB destinationBox = this.getBoundingBox().move(home.subtract(this.position()));
            if (serverLevel.noCollision(this, destinationBox)) {
                this.setPos(this.homeX, this.homeY, this.homeZ);
                finishReturnHome();
            }
        }
    }

    /** Restores the boss to its original statue state, position, full health, and base attributes. */
    private void finishReturnHome() {
        this.getNavigation().stop();
        this.setPos(this.homeX, this.homeY, this.homeZ);
        this.setYRot(this.homeYaw);
        this.setYHeadRot(this.homeYaw);
        this.setDeltaMovement(Vec3.ZERO);
        this.setTarget(null);

        this.setHealth(this.getMaxHealth());
        this.awakeningTicks = 0;
        this.ticksWithoutPlayerContact = 0;
        this.returningTicks = 0;
        this.returnNavigationRefreshTicks = 0;
        this.lankaiCooldownTicks = 0;
        this.agilityDashCooldownTicks = 0;
        this.agilityDashTicksRemaining = 0;
        this.lankaiPhase = LANKAI_PHASE_NONE;
        this.lankaiTargetEntityId = -1;
        this.lankaiSlashIndex = 0;
        this.lankaiDamagePerSlash = 0.0F;
        this.entityData.set(DATA_ATTACK_TICK, 0);
        this.entityData.set(DATA_KATANA_ATTACK_TYPE, 0);
        this.entityData.set(DATA_KATANA_ATTACK_FAST, false);
        setKatanaStance(KatanaStanceManager.SHEATHED);

        var speedAttribute = this.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speedAttribute != null) speedAttribute.setBaseValue(BASE_MOVEMENT_SPEED);
        var damageAttribute = this.getAttribute(Attributes.ATTACK_DAMAGE);
        if (damageAttribute != null) damageAttribute.setBaseValue(BASE_ATTACK_DAMAGE);

        this.ultimateUsed = false;
        this.ultimatePhase = ULTIMATE_PHASE_NONE;
        this.lankaiCrossings = 1;
        this.setNoGravity(false);
        this.lastObservedPetrificationStage = 0;
        this.lastClientAttackTick = -1;
        setSamuraiState(STATE_PETRIFIED);
    }

    /** Runs the Samurai's signature katana special and the existing Agility dash while in combat. */
    private void updateActiveCombat(ServerLevel serverLevel) {
        if (this.lankaiCooldownTicks > 0) this.lankaiCooldownTicks--;
        if (this.agilityDashCooldownTicks > 0) this.agilityDashCooldownTicks--;
        if (this.bladeWaveCooldownTicks > 0) this.bladeWaveCooldownTicks--;
        if (this.agilityDashTicksRemaining > 0) {
            this.agilityDashTicksRemaining--;
            this.getNavigation().stop();
            return;
        }

        if (this.ultimatePhase != ULTIMATE_PHASE_NONE) {
            tickUltimate(serverLevel);
            return;
        }

        Player target = this.getTarget() instanceof Player player && player.isAlive()
                && !player.isCreative() && !player.isSpectator()
                ? player : null;

        if (target != null && !this.ultimateUsed
                && this.getHealth() <= this.getMaxHealth() * ULTIMATE_HEALTH
                && this.distanceTo(target) <= LANKAI_MAX_DASH_DISTANCE) {
            if (this.lankaiPhase != LANKAI_PHASE_NONE) {
                finishLankai();
            }
            startUltimate(serverLevel, target);
            return;
        }

        if (this.lankaiPhase != LANKAI_PHASE_NONE) {
            tickLankai(serverLevel);
            return;
        }

        // Lankai has priority over ordinary drawing/sheathing transitions. It deliberately
        // returns the blade to the saya, holds the dedicated pre-Lankai pose, then dashes.
        if (target != null) {
            double distance = this.distanceTo(target);
            if (this.lankaiCooldownTicks <= 0
                    && distance >= LANKAI_MIN_TARGET_DISTANCE
                    && distance <= LANKAI_MAX_TARGET_DISTANCE
                    && this.hasLineOfSight(target)
                    && startLankai(serverLevel, target)) {
                return;
            }
            // Out of Lankai reach (or it cannot cross, e.g. the player is up on a ledge):
            // he answers with crescents of light from his blade.
            if (this.bladeWaveCooldownTicks <= 0
                    && distance >= BLADE_WAVE_MIN_DISTANCE && distance <= BLADE_WAVE_MAX_DISTANCE
                    && this.hasLineOfSight(target)) {
                fireBladeWaves(serverLevel, target);
            }
        }

        tickKatanaStance();
        if (target != null) {
            updateAgilityDash(serverLevel, target);
        }
    }

    /**
     * Advances the same inactivity-driven draw -> guard -> lower guard -> sheathe sequence as the player.
     * Unlike a proximity toggle, this lets the Samurai sheathe even while an opponent remains nearby;
     * the next committed melee swing calls doHurtTarget(), which draws the blade again first.
     */
    private void tickKatanaStance() {
        int stance = getKatanaStance();
        int elapsed = getKatanaStanceAgeTicks();

        switch (stance) {
            case KatanaStanceManager.DRAWING -> {
                if (elapsed >= KatanaStanceManager.DRAW_TICKS) {
                    setKatanaStance(KatanaStanceManager.UNSHEATHED);
                }
            }
            case KatanaStanceManager.ATTACK_1 -> {
                if (elapsed >= KatanaStanceManager.ATTACK_1_TICKS) {
                    setKatanaStance(KatanaStanceManager.UNSHEATHED);
                }
            }
            case KatanaStanceManager.ATTACK_2 -> {
                if (elapsed >= KatanaStanceManager.ATTACK_2_TICKS) {
                    setKatanaStance(KatanaStanceManager.UNSHEATHED);
                }
            }
            case KatanaStanceManager.ATTACK_3 -> {
                if (elapsed >= KatanaStanceManager.ATTACK_3_TICKS) {
                    setKatanaStance(KatanaStanceManager.UNSHEATHED);
                }
            }
            case KatanaStanceManager.UNSHEATHED -> {
                if (elapsed >= KatanaStanceManager.IDLE_BEFORE_LOWER_GUARD_TICKS) {
                    setKatanaStance(KatanaStanceManager.LOWER_GUARD);
                }
            }
            case KatanaStanceManager.LOWER_GUARD -> {
                if (elapsed >= KatanaStanceManager.LOWER_GUARD_TOTAL_TICKS) {
                    setKatanaStance(KatanaStanceManager.SHEATHING);
                }
            }
            case KatanaStanceManager.SHEATHING -> {
                if (elapsed >= KatanaStanceManager.SHEATH_TICKS) {
                    setKatanaStance(KatanaStanceManager.SHEATHED);
                }
            }
            case KatanaStanceManager.SHEATHED -> {
                // Remains sheathed until a melee swing or Lankai actually needs the weapon.
            }
            default -> {
                // Lankai-specific stances are advanced only by tickLankai().
            }
        }
    }

    /**
     * Starts the Samurai's Lankai. The blade is sheathed, he holds the ready pose, then cuts
     * through the target: once normally, three times below 30% health. Every crossing is an
     * instant teleport to the far side of the player; the cuts (damage) only land after the last
     * crossing, so the whole sequence reads as one anime-style flash.
     */
    private boolean startLankai(ServerLevel serverLevel, Player target) {
        if (!canLankaiCross(serverLevel, target, true)) return false;

        this.lankaiStart = this.position();
        this.lankaiTargetEntityId = target.getId();
        this.lankaiSlashIndex = 0;
        this.lankaiLastSlashTick = this.tickCount;
        this.lankaiDamagePerSlash = 0.0F;
        this.lankaiCooldownTicks = scaledLankaiCooldownTicks();
        this.lankaiCrossings = this.getHealth() <= this.getMaxHealth() * LANKAI_CHAIN_HEALTH
                ? LANKAI_CHAIN_LENGTH : 1;
        this.lankaiCrossIndex = 0;

        // Play the player's actual sheath animation first. Once the blade is away, hold
        // idle_lakai_sheathed for a short anticipation window before the special dash begins.
        if (getKatanaStance() == KatanaStanceManager.SHEATHED) {
            this.lankaiPhase = LANKAI_PHASE_PREP_READY;
            setKatanaStance(KatanaStanceManager.LAKAI_READY);
        } else {
            this.lankaiPhase = LANKAI_PHASE_PREP_SHEATH;
            setKatanaStance(KatanaStanceManager.LAKAI_SHEATHING);
        }
        this.lankaiPhaseStartedTick = this.tickCount;

        this.getNavigation().stop();
        this.stopHorizontalMovementPreservingFall();
        this.getLookControl().setLookAt(target, 45.0F, 45.0F);
        serverLevel.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                this.getX(), this.getY() + this.getBbHeight() * 0.55D, this.getZ(),
                18, 0.28D, 0.42D, 0.28D, 0.12D);
        return true;
    }

    /**
     * Lankai is only allowed when the Samurai can visibly cut through the player: same ground
     * level, clear line of sight, not already in his face, and a free spot on the far side.
     * A player standing on a ledge above him is never hit by a Lankai that could not pass through.
     */
    private boolean canLankaiCross(ServerLevel serverLevel, Player target, boolean checkRange) {
        double dy = target.getY() - this.getY();
        if (Math.abs(dy) > LANKAI_MAX_HEIGHT_DIFFERENCE) return false;
        if (!target.onGround() && dy > 0.6D) return false;
        Vec3 toward = new Vec3(target.getX() - this.getX(), 0.0D, target.getZ() - this.getZ());
        double distance = toward.length();
        if (distance < 1.0E-3D) return false;
        if (checkRange && (distance < LANKAI_MIN_TARGET_DISTANCE || distance > LANKAI_MAX_TARGET_DISTANCE)) {
            return false;
        }
        if (!this.hasLineOfSight(target)) return false;
        return findSafeLankaiPosition(serverLevel, target, toward.scale(1.0D / distance), this.position()) != null;
    }

    /**
     * One Lankai crossing: in one tick the Samurai appears on the far side of the target, with
     * the lightning trail drawn straight through the player. Returns false if there is no free
     * spot behind the player, in which case nothing happens (he never cuts without crossing).
     */
    private boolean performLankaiTeleport(ServerLevel serverLevel, Player target) {
        Vec3 from = this.position();
        Vec3 direction = new Vec3(target.getX() - from.x, 0.0D, target.getZ() - from.z);
        if (direction.lengthSqr() < 1.0E-4D) {
            direction = Vec3.directionFromRotation(0.0F, this.getYRot());
            direction = new Vec3(direction.x, 0.0D, direction.z);
        }
        direction = direction.normalize();
        Vec3 behind = findSafeLankaiPosition(serverLevel, target, direction, from);
        if (behind == null) return false;

        this.lankaiStart = from;
        this.lankaiEnd = behind;
        this.teleportTo(behind.x, behind.y, behind.z);
        faceTowards(target);
        setKatanaStance(KatanaStanceManager.SPECIAL_DASH);

        Vec3 trailStart = from.add(0.0D, this.getBbHeight() * 0.62D, 0.0D);
        Vec3 trailEnd = behind.add(0.0D, this.getBbHeight() * 0.62D, 0.0D);
        PrayerVisualEffects.playConnection(serverLevel, trailStart, trailEnd, PrayerAbility.SPARK);
        serverLevel.sendParticles(ParticleTypes.ELECTRIC_SPARK, from.x, from.y + 1.0D, from.z,
                16, 0.3D, 0.5D, 0.3D, 0.12D);
        serverLevel.sendParticles(ParticleTypes.ELECTRIC_SPARK, behind.x, behind.y + 1.0D, behind.z,
                16, 0.3D, 0.5D, 0.3D, 0.12D);
        serverLevel.sendParticles(ParticleTypes.ENCHANTED_HIT,
                target.getX(), target.getY() + target.getBbHeight() * 0.55D, target.getZ(),
                8, 0.3D, 0.4D, 0.3D, 0.08D);
        serverLevel.playSound(null, from.x, from.y, from.z,
                SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 1.0F, 1.65F);
        serverLevel.playSound(null, behind.x, behind.y, behind.z,
                SoundEvents.TRIDENT_THUNDER.value(), SoundSource.HOSTILE, 0.35F, 1.9F);
        return true;
    }

    private void faceTowards(Entity target) {
        double dx = target.getX() - this.getX();
        double dz = target.getZ() - this.getZ();
        float yaw = (float) (Math.atan2(dz, dx) * (180.0D / Math.PI)) - 90.0F;
        this.setYRot(yaw);
        this.yBodyRot = yaw;
        this.yHeadRot = yaw;
        this.getLookControl().setLookAt(target, 90.0F, 90.0F);
    }

    private void tickLankai(ServerLevel serverLevel) {
        Player nearestPlayer = findNearestValidPlayer(serverLevel, getPlayerContactRange());
        if (nearestPlayer != null && nearestPlayer.getId() != this.lankaiTargetEntityId
                && this.lankaiPhase <= LANKAI_PHASE_PREP_READY) {
            // Do not finish a special sequence on a farther player if another player has become closer.
            this.setTarget(nearestPlayer);
            finishLankai();
            return;
        }

        Entity found = serverLevel.getEntity(this.lankaiTargetEntityId);
        if (!(found instanceof Player target) || !target.isAlive() || target.isSpectator()
                || target.isCreative() || target.level() != this.level()) {
            finishLankai();
            return;
        }

        this.getNavigation().stop();
        int elapsed = this.tickCount - this.lankaiPhaseStartedTick;

        if (this.lankaiPhase == LANKAI_PHASE_PREP_SHEATH) {
            if (elapsed >= LANKAI_PREP_SHEATH_TICKS) {
                this.lankaiPhase = LANKAI_PHASE_PREP_READY;
                this.lankaiPhaseStartedTick = this.tickCount;
                setKatanaStance(KatanaStanceManager.LAKAI_READY);
            }
            return;
        }

        if (this.lankaiPhase == LANKAI_PHASE_PREP_READY) {
            this.getLookControl().setLookAt(target, 45.0F, 45.0F);
            if (elapsed >= LANKAI_PREP_HOLD_TICKS) {
                // The player may have jumped onto a ledge during the wind-up: no crossing, no Lankai.
                if (!canLankaiCross(serverLevel, target, false) || !performLankaiTeleport(serverLevel, target)) {
                    abortLankai();
                    return;
                }
                this.lankaiCrossIndex = 1;
                this.lankaiPhase = LANKAI_PHASE_DASH;
                this.lankaiPhaseStartedTick = this.tickCount;
                this.stopHorizontalMovementPreservingFall();
                DefenseCombat.applyStun(target, LANKAI_CROSS_INTERVAL_TICKS * this.lankaiCrossings + 4);
            }
            return;
        }

        if (this.lankaiPhase == LANKAI_PHASE_DASH) {
            this.stopHorizontalMovementPreservingFall();
            faceTowards(target);
            DefenseCombat.applyStun(target, 3);
            if (elapsed > 0 && elapsed % LANKAI_CROSS_INTERVAL_TICKS == 0) {
                if (this.lankaiCrossIndex < this.lankaiCrossings) {
                    // Next crossing back through the player, from the side he just reached.
                    if (performLankaiTeleport(serverLevel, target)) {
                        this.lankaiCrossIndex++;
                    } else {
                        this.lankaiCrossings = this.lankaiCrossIndex;
                    }
                }
                if (this.lankaiCrossIndex >= this.lankaiCrossings) {
                    this.lankaiPhase = LANKAI_PHASE_LOCK;
                    this.lankaiPhaseStartedTick = this.tickCount;
                    DefenseCombat.applyStun(target, LANKAI_LOCK_TICKS);
                    serverLevel.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                            target.getX(), target.getY() + target.getBbHeight() * 0.55D, target.getZ(),
                            20, 0.4D, 0.5D, 0.4D, 0.12D);
                    serverLevel.sendParticles(ParticleTypes.ENCHANTED_HIT,
                            target.getX(), target.getY() + target.getBbHeight() * 0.55D, target.getZ(),
                            14, 0.35D, 0.45D, 0.35D, 0.08D);
                }
            }
            return;
        }

        if (this.lankaiPhase == LANKAI_PHASE_LOCK) {
            DefenseCombat.applyStun(target, 2);
            int lock = this.lankaiCrossings > 1 ? LANKAI_CHAIN_LOCK_TICKS : LANKAI_LOCK_TICKS;
            if (elapsed >= lock) {
                // Only now do the cuts land: every crossing's six slashes arrive together.
                var attackDamageAttribute = this.getAttribute(Attributes.ATTACK_DAMAGE);
                double attackDamage = attackDamageAttribute == null
                        ? BASE_ATTACK_DAMAGE : attackDamageAttribute.getValue();
                double scale = this.lankaiCrossings > 1 ? LANKAI_CHAIN_DAMAGE_SCALE : 1.0D;
                this.lankaiDamagePerSlash = (float) (attackDamage * 2.0D * scale / LANKAI_SLASH_COUNT);
                this.lankaiPhase = LANKAI_PHASE_SLASHES;
                this.lankaiPhaseStartedTick = this.tickCount;
                this.lankaiSlashIndex = 0;
                this.lankaiLastSlashTick = this.tickCount;
                applyLankaiSlash(serverLevel, target, this.lankaiSlashIndex++);
            }
            return;
        }

        if (this.lankaiPhase == LANKAI_PHASE_SLASHES) {
            int totalSlashes = LANKAI_SLASH_COUNT * this.lankaiCrossings;
            int interval = this.lankaiCrossings > 1 ? 1 : LANKAI_SLASH_INTERVAL_TICKS;
            DefenseCombat.applyStun(target, 2);
            if (this.lankaiSlashIndex < totalSlashes
                    && this.tickCount - this.lankaiLastSlashTick >= interval) {
                applyLankaiSlash(serverLevel, target, this.lankaiSlashIndex++);
                this.lankaiLastSlashTick = this.tickCount;
            }
            if (this.lankaiSlashIndex >= totalSlashes) {
                this.lankaiPhase = LANKAI_PHASE_RECOVERY;
                this.lankaiPhaseStartedTick = this.tickCount;
                setKatanaStance(KatanaStanceManager.SPECIAL_RECOVERY);
            }
            return;
        }

        if (this.lankaiPhase == LANKAI_PHASE_RECOVERY && elapsed >= LANKAI_RECOVERY_TICKS) {
            finishLankai();
        }
    }

    /** The wind-up ended without a valid crossing: no damage, try again shortly. */
    private void abortLankai() {
        finishLankai();
        this.lankaiCooldownTicks = Math.min(this.lankaiCooldownTicks, 30);
    }

    /**
     * A free spot on the far side of the target, on the target's ground level and within the
     * dash range from {@code from}; null when there is none.
     */
    @Nullable
    private Vec3 findSafeLankaiPosition(ServerLevel serverLevel, Player target, Vec3 direction, Vec3 from) {
        double requiredOffset = Math.max(LANKAI_BEHIND_TARGET_OFFSET,
                target.getBbWidth() * 0.5D + this.getBbWidth() * 0.5D + 0.20D);
        for (int step = 0; step <= 6; step++) {
            double offset = requiredOffset + step * 0.20D;
            Vec3 candidate = new Vec3(target.getX() + direction.x * offset,
                    target.getY(), target.getZ() + direction.z * offset);
            if (candidate.distanceTo(from) > LANKAI_MAX_DASH_DISTANCE) break;
            AABB candidateBox = this.getBoundingBox().move(candidate.subtract(this.position()));
            if (serverLevel.noCollision(this, candidateBox)) return candidate;
        }
        return null;
    }

    private void applyLankaiSlash(ServerLevel serverLevel, Player target, int slashIndex) {
        if (this.lankaiDamagePerSlash <= 0.0F) {
            var attackDamageAttribute = this.getAttribute(Attributes.ATTACK_DAMAGE);
            double attackDamage = attackDamageAttribute == null
                    ? BASE_ATTACK_DAMAGE : attackDamageAttribute.getValue();
            this.lankaiDamagePerSlash = (float) (attackDamage * 2.0D / LANKAI_SLASH_COUNT);
        }

        target.damageCooldownTime = 0;
        boolean hit = target.hurtServer(serverLevel,
                this.damageSources().mobAttack(this), this.lankaiDamagePerSlash);
        this.entityData.set(DATA_ATTACK_TICK, (int) serverLevel.getGameTime());
        this.entityData.set(DATA_KATANA_ATTACK_TYPE, (slashIndex % 3) + 1);
        this.entityData.set(DATA_KATANA_ATTACK_FAST, true);

        double height = target.getY() + target.getBbHeight() * (0.32D + (slashIndex % 3) * 0.18D);
        serverLevel.sendParticles(ParticleTypes.SWEEP_ATTACK,
                target.getX(), height, target.getZ(), 1, 0.28D, 0.20D, 0.28D, 0.0D);
        serverLevel.sendParticles(ParticleTypes.CRIT,
                target.getX(), target.getY() + target.getBbHeight() * 0.55D, target.getZ(),
                hit ? 10 : 4, 0.35D, 0.45D, 0.35D, 0.12D);
        serverLevel.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                target.getX(), target.getY() + target.getBbHeight() * 0.55D, target.getZ(),
                8, 0.30D, 0.42D, 0.30D, 0.09D);

        Vec3 arcOrigin = target.position().add(0.0D, target.getBbHeight() * 0.56D, 0.0D);
        double arcAngle = slashIndex * 2.399963229728653D;
        double arcLength = 0.72D + (slashIndex % 2) * 0.16D;
        Vec3 arcEnd = arcOrigin.add(Math.cos(arcAngle) * arcLength,
                0.18D + Math.sin(slashIndex * 1.17D) * 0.42D,
                Math.sin(arcAngle) * arcLength);
        PrayerVisualEffects.playConnection(serverLevel, arcOrigin, arcEnd, PrayerAbility.SPARK);
        serverLevel.playSound(null, target.getX(), target.getY(), target.getZ(),
                SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 0.65F,
                0.82F + slashIndex * 0.055F);
    }

    // ------------------------------------------------------------------------------------------
    // Final technique (10% health): aerial lock and six consecutive Lankai
    // ------------------------------------------------------------------------------------------

    private void startUltimate(ServerLevel serverLevel, Player target) {
        this.ultimateUsed = true;
        this.ultimatePhase = ULTIMATE_PHASE_LAUNCH;
        this.ultimateTicks = 0;
        this.ultimateTargetId = target.getId();
        this.getNavigation().stop();

        // Appear right in front of the player and cut upward.
        performLankaiTeleport(serverLevel, target);
        setKatanaStance(KatanaStanceManager.SPECIAL_DASH);
        this.setNoGravity(true);

        target.setDeltaMovement(0.0D, ULTIMATE_LAUNCH_VELOCITY, 0.0D);
        target.fallDistance = 0.0F;
        target.needsSync = true;
        if (target instanceof ServerPlayer serverPlayer) serverPlayer.syncVelocity = true;
        this.setDeltaMovement(0.0D, ULTIMATE_LAUNCH_VELOCITY, 0.0D);
        DefenseCombat.applyStun(target, ULTIMATE_MAX_LAUNCH_TICKS + 4);

        if (target instanceof ServerPlayer serverPlayer) {
            serverPlayer.sendOverlayMessage(Component.translatable("message.simpleskills.samurai_final_lankai")
                    .withStyle(net.minecraft.ChatFormatting.GOLD, net.minecraft.ChatFormatting.BOLD));
        }
        serverLevel.playSound(null, this.getX(), this.getY(), this.getZ(),
                SoundEvents.TRIDENT_THUNDER.value(), SoundSource.HOSTILE, 1.4F, 0.7F);
        serverLevel.sendParticles(ParticleTypes.SWEEP_ATTACK, target.getX(), target.getY() + 1.0D, target.getZ(),
                3, 0.3D, 0.6D, 0.3D, 0.0D);
        serverLevel.sendParticles(ParticleTypes.EXPLOSION, target.getX(), target.getY() + 0.2D, target.getZ(),
                2, 0.3D, 0.1D, 0.3D, 0.0D);
    }

    private void tickUltimate(ServerLevel serverLevel) {
        this.ultimateTicks++;
        this.getNavigation().stop();
        Entity found = serverLevel.getEntity(this.ultimateTargetId);
        if (!(found instanceof Player target) || !target.isAlive() || target.isSpectator()
                || target.isCreative() || target.level() != this.level() || this.isDeadOrDying()) {
            endUltimate(serverLevel, null);
            return;
        }

        if (this.ultimatePhase == ULTIMATE_PHASE_LAUNCH) {
            DefenseCombat.applyStun(target, 3);
            // Follow the player up, a little below them.
            this.setDeltaMovement(0.0D, Math.max(0.0D, target.getDeltaMovement().y), 0.0D);
            serverLevel.sendParticles(ParticleTypes.ELECTRIC_SPARK, target.getX(), target.getY(), target.getZ(),
                    3, 0.2D, 0.2D, 0.2D, 0.05D);
            boolean apex = target.getDeltaMovement().y <= 0.05D
                    || target.getY() >= this.ultimateAnchorStartY() + ULTIMATE_LAUNCH_HEIGHT;
            if (this.ultimateTicks >= ULTIMATE_MAX_LAUNCH_TICKS || (this.ultimateTicks > 3 && apex)) {
                this.ultimatePhase = ULTIMATE_PHASE_LOCK;
                this.ultimateTicks = 0;
                this.ultimateAnchor = target.position();
                serverLevel.playSound(null, target.getX(), target.getY(), target.getZ(),
                        SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.HOSTILE, 2.0F, 1.6F);
            }
            return;
        }

        if (this.ultimatePhase == ULTIMATE_PHASE_LOCK) {
            lockInAir(target);
            this.setDeltaMovement(Vec3.ZERO);
            int crossingTicks = ULTIMATE_CROSSINGS * ULTIMATE_CROSS_INTERVAL_TICKS;
            int totalSlashes = LANKAI_SLASH_COUNT * 3;

            if (this.ultimateTicks < crossingTicks) {
                // Phase 1: six crossings straight through the player, each from the side he
                // just reached, slightly rotated so the trails form a star around the player.
                if (this.ultimateTicks % ULTIMATE_CROSS_INTERVAL_TICKS == 0) {
                    int index = this.ultimateTicks / ULTIMATE_CROSS_INTERVAL_TICKS;
                    Vec3 center = this.ultimateAnchor.add(0.0D, 0.0D, 0.0D);
                    Vec3 fromOffset = new Vec3(this.getX() - center.x, 0.0D, this.getZ() - center.z);
                    double fromAngle = fromOffset.lengthSqr() < 1.0E-3D
                            ? 0.0D : Math.atan2(fromOffset.z, fromOffset.x);
                    double angle = fromAngle + Math.PI + 0.42D;
                    Vec3 spot = center.add(Math.cos(angle) * ULTIMATE_RING_RADIUS,
                            (index % 2 == 0 ? -0.3D : 0.2D), Math.sin(angle) * ULTIMATE_RING_RADIUS);
                    Vec3 from = this.position();
                    this.teleportTo(spot.x, spot.y, spot.z);
                    faceTowards(target);
                    setKatanaStance(KatanaStanceManager.SPECIAL_DASH);
                    Vec3 h = new Vec3(0.0D, this.getBbHeight() * 0.62D, 0.0D);
                    PrayerVisualEffects.playConnection(serverLevel, from.add(h), spot.add(h), PrayerAbility.SPARK);
                    serverLevel.sendParticles(ParticleTypes.ELECTRIC_SPARK, spot.x, spot.y + 1.0D, spot.z,
                            18, 0.3D, 0.5D, 0.3D, 0.14D);
                    serverLevel.sendParticles(ParticleTypes.END_ROD, center.x, center.y + 1.0D, center.z,
                            10, 0.4D, 0.5D, 0.4D, 0.1D);
                    serverLevel.playSound(null, spot.x, spot.y, spot.z, SoundEvents.TRIDENT_THUNDER.value(),
                            SoundSource.HOSTILE, 0.5F, 1.5F + index * 0.08F);
                }
                return;
            }

            int slashTick = this.ultimateTicks - crossingTicks - ULTIMATE_SLASH_DELAY_TICKS;
            if (slashTick == 0) {
                // Phase 2: only now every crossing's cut lands, in one rapid burst.
                var attackDamageAttribute = this.getAttribute(Attributes.ATTACK_DAMAGE);
                double attackDamage = attackDamageAttribute == null
                        ? BASE_ATTACK_DAMAGE : attackDamageAttribute.getValue();
                this.lankaiDamagePerSlash = (float) (attackDamage * ULTIMATE_LANKAI_DAMAGE_SCALE
                        * ULTIMATE_CROSSINGS / totalSlashes);
                serverLevel.sendParticles(ParticleTypes.END_ROD, this.ultimateAnchor.x,
                        this.ultimateAnchor.y + 1.0D, this.ultimateAnchor.z, 40, 0.6D, 0.8D, 0.6D, 0.25D);
                serverLevel.playSound(null, this.ultimateAnchor.x, this.ultimateAnchor.y, this.ultimateAnchor.z,
                        SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.HOSTILE, 2.0F, 0.5F);
            }
            if (slashTick >= 0 && slashTick < totalSlashes) {
                applyLankaiSlash(serverLevel, target, slashTick);
            }
            if (slashTick >= totalSlashes) {
                this.ultimatePhase = ULTIMATE_PHASE_RELEASE;
                this.ultimateTicks = 0;
                setKatanaStance(KatanaStanceManager.SPECIAL_RECOVERY);
            }
            return;
        }

        // Release: one last downward cut, the player drops and the fight goes on.
        lockInAir(target);
        if (this.ultimateTicks >= ULTIMATE_RELEASE_TICKS) {
            serverLevel.playSound(null, target.getX(), target.getY(), target.getZ(),
                    SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.HOSTILE, 1.6F, 0.6F);
            serverLevel.sendParticles(ParticleTypes.SWEEP_ATTACK, target.getX(), target.getY() + 1.0D,
                    target.getZ(), 4, 0.4D, 0.6D, 0.4D, 0.0D);
            endUltimate(serverLevel, target);
        }
    }

    /** Ground height the launch started from, kept in the anchor until the lock begins. */
    private double ultimateAnchorStartY() {
        return this.lankaiStart.y;
    }

    private void lockInAir(Player target) {
        target.teleportTo(this.ultimateAnchor.x, this.ultimateAnchor.y, this.ultimateAnchor.z);
        target.setDeltaMovement(Vec3.ZERO);
        target.fallDistance = 0.0F;
        target.needsSync = true;
        if (target instanceof ServerPlayer serverPlayer) serverPlayer.syncVelocity = true;
        DefenseCombat.applyStun(target, 3);
    }

    private void endUltimate(ServerLevel serverLevel, @Nullable Player target) {
        this.ultimatePhase = ULTIMATE_PHASE_NONE;
        this.ultimateTicks = 0;
        this.ultimateTargetId = -1;
        this.setNoGravity(false);
        this.setDeltaMovement(0.0D, -0.4D, 0.0D);
        if (target != null) {
            target.setDeltaMovement(0.0D, -0.5D, 0.0D);
            target.fallDistance = 0.0F;
            target.needsSync = true;
            if (target instanceof ServerPlayer serverPlayer) serverPlayer.syncVelocity = true;
        }
        this.lankaiDamagePerSlash = 0.0F;
        this.lankaiCooldownTicks = Math.max(this.lankaiCooldownTicks, LANKAI_MIN_COOLDOWN_TICKS);
        finishLankai();
    }

    /** Draws and swings: one crescent of light, a fan of three below 30% health. */
    private void fireBladeWaves(ServerLevel serverLevel, Player target) {
        boolean lowHealth = this.getHealth() <= this.getMaxHealth() * LANKAI_CHAIN_HEALTH;
        this.bladeWaveCooldownTicks = lowHealth ? BLADE_WAVE_LOW_HEALTH_COOLDOWN_TICKS : BLADE_WAVE_COOLDOWN_TICKS;
        this.getNavigation().stop();
        faceTowards(target);

        int attackType = (this.entityData.get(DATA_KATANA_ATTACK_TYPE) % 3) + 1;
        this.entityData.set(DATA_KATANA_ATTACK_TYPE, attackType);
        this.entityData.set(DATA_ATTACK_TICK, (int) serverLevel.getGameTime());
        this.entityData.set(DATA_KATANA_ATTACK_FAST, false);
        setKatanaStance(KatanaStanceManager.attackStanceForStep(attackType));

        var attackDamageAttribute = this.getAttribute(Attributes.ATTACK_DAMAGE);
        double attackDamage = attackDamageAttribute == null ? BASE_ATTACK_DAMAGE : attackDamageAttribute.getValue();
        float damage = (float) (attackDamage * BLADE_WAVE_DAMAGE_SCALE);

        Vec3 origin = this.position().add(0.0D, this.getBbHeight() * 0.6D, 0.0D);
        Vec3 aim = target.position().add(0.0D, target.getBbHeight() * 0.5D, 0.0D).subtract(origin).normalize();
        float roll = (attackType == 2 ? -1.0F : 1.0F) * (0.35F + this.random.nextFloat() * 0.3F);
        if (lowHealth) {
            for (int k = -1; k <= 1; k++) {
                Vec3 dir = aim.yRot((float) (k * 0.22D));
                KatanaBladeWaveEntity.fire(serverLevel, this, origin, dir, damage, roll + k * 0.25F, true);
            }
        } else {
            KatanaBladeWaveEntity.fire(serverLevel, this, origin, aim, damage, roll, true);
        }
    }

    private void finishLankai() {
        this.lankaiPhase = LANKAI_PHASE_NONE;
        this.lankaiCrossings = 1;
        this.lankaiCrossIndex = 0;
        this.lankaiTargetEntityId = -1;
        this.lankaiSlashIndex = 0;
        this.lankaiDamagePerSlash = 0.0F;
        this.entityData.set(DATA_KATANA_ATTACK_FAST, false);
        this.stopHorizontalMovementPreservingFall();
        if (!this.isDeadOrDying() && getSamuraiState() == STATE_ACTIVE) {
            setKatanaStance(KatanaStanceManager.DRAWING);
        }
    }

    /**
     * Stops horizontal drift without cancelling gravity. Positive vertical velocity is removed so
     * the Samurai's special moves cannot keep him hovering after an Agility dash or knock-up.
     */
    /** Lankai cooldown for the current petrification stage: lower health means more Lankai. */
    private int scaledLankaiCooldownTicks() {
        int stage = Math.max(0, Math.min(STAGE_LANKAI_COOLDOWN_SCALE.length - 1, getPetrificationStage()));
        return Math.max(LANKAI_MIN_COOLDOWN_TICKS,
                (int) Math.round(LANKAI_COOLDOWN_TICKS * STAGE_LANKAI_COOLDOWN_SCALE[stage]));
    }

    /** Dash cooldown for the current petrification stage, from the same level-99 Agility value. */
    private int scaledAgilityDashCooldownTicks() {
        int stage = Math.max(0, Math.min(STAGE_DASH_COOLDOWN_SCALE.length - 1, getPetrificationStage()));
        int base = Math.max(AGILITY_DASH_COOLDOWN_MIN_TICKS, AgilityManager.dashCooldownAtLevel99() * 2);
        return Math.max(20, (int) Math.round(base * STAGE_DASH_COOLDOWN_SCALE[stage]));
    }

    /**
     * The Samurai never takes fall damage: his Lankai displacement and his dash can drop him
     * from ledges inside the ruined kingdom, and a self-inflicted fall must not end the fight.
     */
    @Override
    public boolean causeFallDamage(double fallDistance, float damageMultiplier, DamageSource source) {
        return false;
    }

    private void stopHorizontalMovementPreservingFall() {
        Vec3 velocity = this.getDeltaMovement();
        this.setDeltaMovement(0.0D, Math.min(velocity.y, 0.0D), 0.0D);
    }

    /** Reuses the exact level-99 horizontal impulse and cooldown calculation used by Agility Dash. */
    private void updateAgilityDash(ServerLevel serverLevel, Player target) {
        if (this.agilityDashCooldownTicks > 0 || target == null || !target.isAlive()) return;

        double distanceSqr = this.distanceToSqr(target);
        if (distanceSqr < AGILITY_DASH_MIN_RANGE * AGILITY_DASH_MIN_RANGE
                || distanceSqr > AGILITY_DASH_MAX_RANGE * AGILITY_DASH_MAX_RANGE
                || !this.hasLineOfSight(target)) {
            return;
        }

        Vec3 direction = target.position().subtract(this.position());
        direction = new Vec3(direction.x, 0.0D, direction.z);
        if (direction.lengthSqr() < 1.0E-5D) return;
        direction = direction.normalize();

        double impulse = AgilityManager.dashImpulseAtLevel99();
        Vec3 velocity = this.getDeltaMovement();
        this.getNavigation().stop();
        // Agility's dash is a horizontal burst, not a jump. Keep downward motion if airborne,
        // but never add upward velocity; this keeps the boss grounded on flat terrain.
        this.setDeltaMovement(direction.x * impulse,
                Math.min(velocity.y, 0.0D),
                direction.z * impulse);
        this.agilityDashTicksRemaining = 8;
        this.agilityDashCooldownTicks = scaledAgilityDashCooldownTicks();
        this.getLookControl().setLookAt(target, 45.0F, 45.0F);

        this.playSound(SoundEvents.ENDER_DRAGON_FLAP, 0.95F, 1.35F);
        Vec3 trail = this.position().subtract(direction.scale(0.55D)).add(0.0D, 0.35D, 0.0D);
        serverLevel.sendParticles(ParticleTypes.CLOUD,
                trail.x, trail.y, trail.z, 16, 0.32D, 0.22D, 0.32D, 0.06D);
        serverLevel.sendParticles(ParticleTypes.REVERSE_PORTAL,
                trail.x, trail.y, trail.z, 18, 0.28D, 0.30D, 0.28D, 0.04D);
        serverLevel.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                this.getX(), this.getY() + 0.8D, this.getZ(),
                12, 0.45D, 0.55D, 0.45D, 0.08D);
    }

    /** Bursts stone debris & golden/arcane sparks whenever a combat milestone shatters more stone off the armor. */
    private void onStoneShellFractured(ServerLevel serverLevel, int newStage) {
        this.playSound(SoundEvents.STONE_BREAK, 1.35F, 0.72F + newStage * 0.08F);
        this.playSound(SoundEvents.AMETHYST_BLOCK_CHIME, 1.15F, 0.90F + newStage * 0.12F);

        int blockCount = newStage == 3 ? 45 : 24;
        serverLevel.sendParticles(
                new BlockParticleOption(ParticleTypes.BLOCK, Blocks.DEEPSLATE.defaultBlockState()),
                this.getX(), this.getY() + 1.15D, this.getZ(),
                blockCount, 0.55D, 0.75D, 0.55D, 0.08D);
        serverLevel.sendParticles(ParticleTypes.ASH,
                this.getX(), this.getY() + 1.15D, this.getZ(),
                18, 0.50D, 0.65D, 0.50D, 0.02D);
        serverLevel.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                this.getX(), this.getY() + 1.25D, this.getZ(),
                16, 0.45D, 0.55D, 0.45D, 0.09D);

        // Shedding heavy stone makes the Samurai noticeably faster & deadlier!
        var speedAttr = this.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speedAttr != null) {
            speedAttr.setBaseValue(BASE_MOVEMENT_SPEED * (1.0D + newStage * 0.12D));
        }

        // Shedding stone also unlocks the faster Lankai/Dash pace immediately instead of only on
        // the next cast: any cooldown still running is clamped to the new stage's shorter value.
        this.lankaiCooldownTicks = Math.min(this.lankaiCooldownTicks, scaledLankaiCooldownTicks());
        this.agilityDashCooldownTicks = Math.min(this.agilityDashCooldownTicks,
                scaledAgilityDashCooldownTicks());
        var dmgAttr = this.getAttribute(Attributes.ATTACK_DAMAGE);
        if (dmgAttr != null) {
            dmgAttr.setBaseValue(BASE_ATTACK_DAMAGE * (1.0D + newStage * 0.10D));
        }
    }

    /**
     * The signature katana is spawned from die() rather than the loot-table callback.
     * This keeps the 100% reward independent of the entity's noLootTable setting and mob-loot table.
     */
    @Override
    public void die(DamageSource damageSource) {
        ItemStack katanaDrop = ItemStack.EMPTY;
        ServerLevel serverLevel = this.level() instanceof ServerLevel level ? level : null;

        if (serverLevel != null) {
            this.bossEvent.setProgress(0.0F);
            this.bossEvent.setVisible(false);
        }
        if (this.ultimatePhase != ULTIMATE_PHASE_NONE) {
            // Dying mid-technique releases the player and lets the body fall.
            this.ultimatePhase = ULTIMATE_PHASE_NONE;
            this.setNoGravity(false);
        }

        if (serverLevel != null && !this.katanaDropped) {
            Item katanaItem = AbyssalKatanaItems.KATANA_ULTIMO_JURAMENTO;
            if (katanaItem != null) {
                this.katanaDropped = true;
                katanaDrop = AbyssalKatanaItems.isKatana(this.getMainHandItem().getItem())
                        ? this.getMainHandItem().copy()
                        : new ItemStack(katanaItem);

                // Clear the equipment before vanilla death handling so it cannot also drop randomly.
                if (AbyssalKatanaItems.isKatana(this.getMainHandItem().getItem())) {
                    this.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
                }
            }
        }

        super.die(damageSource);

        if (serverLevel != null && !katanaDrop.isEmpty()) {
            CraftingRarity rarity = this.getRandom().nextFloat() < 0.30F
                    ? CraftingRarity.TRANSCENDENT : CraftingRarity.MYTHIC;
            CraftingEquipmentManager.markAbyssalLootRarity(katanaDrop, rarity);
            ItemEntity drop = new ItemEntity(
                    serverLevel, this.getX() + 0.20D, this.getY() + 0.35D, this.getZ(), katanaDrop);
            drop.setDefaultPickUpDelay();
            serverLevel.addFreshEntity(drop);
        }
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel serverLevel, DamageSource source, boolean causedByPlayer) {
        super.dropCustomDeathLoot(serverLevel, source, causedByPlayer);
        if (this.relicsDropped) {
            return;
        }
        this.relicsDropped = true;

        // The Samurai always drops one armor reward, selected from the three wearable pieces.
        // The katana is handled separately in die() and remains a guaranteed drop.
        Item[] armorRewards = {
                AbyssalKingItems.ABYSSAL_SAMURAI_CHESTPLATE,
                AbyssalKingItems.ABYSSAL_SAMURAI_LEGGINGS,
                AbyssalKingItems.ABYSSAL_SAMURAI_BOOTS
        };
        Item armorReward = armorRewards[this.getRandom().nextInt(armorRewards.length)];
        if (armorReward != null) {
            CraftingRarity rarity = this.getRandom().nextFloat() < 0.30F
                    ? CraftingRarity.TRANSCENDENT : CraftingRarity.MYTHIC;
            ItemStack stack = new ItemStack(armorReward);
            CraftingEquipmentManager.markAbyssalLootRarity(stack, rarity);
            ItemEntity drop = new ItemEntity(serverLevel, this.getX(), this.getY() + 0.35D, this.getZ(), stack);
            drop.setDefaultPickUpDelay();
            serverLevel.addFreshEntity(drop);
        }
    }

    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        if (this.isDeadOrDying() || this.lankaiPhase != LANKAI_PHASE_NONE) {
            return false;
        }
        int stance = getKatanaStance();
        if (stance != KatanaStanceManager.UNSHEATHED) {
            // A normal melee strike cannot begin while the blade is still in its saya,
            // being drawn, or moving through a recovery pose.
            if (stance == KatanaStanceManager.SHEATHED || stance == KatanaStanceManager.SHEATHING
                    || stance == KatanaStanceManager.LOWER_GUARD) {
                setKatanaStance(KatanaStanceManager.DRAWING);
            }
            return false;
        }

        // doHurtTarget is called when the melee goal commits to a swing. Start the
        // exact player combo clip even if the target blocks or otherwise rejects damage.
        int nextAttackType = (this.entityData.get(DATA_KATANA_ATTACK_TYPE) % 3) + 1;
        this.entityData.set(DATA_KATANA_ATTACK_TYPE, nextAttackType);
        this.entityData.set(DATA_ATTACK_TICK, (int) level.getGameTime());
        this.entityData.set(DATA_KATANA_ATTACK_FAST, false);
        setKatanaStance(KatanaStanceManager.attackStanceForStep(nextAttackType));

        boolean hurt = super.doHurtTarget(level, target);
        if (hurt) {
            this.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.0F, 0.95F);
        }
        return hurt;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (this.isDeadOrDying() || BossGolemExecution.isGolemDamage(source)) {
            return false;
        }
        if (getSamuraiState() == STATE_PETRIFIED) {
            triggerAwakening();
            return super.hurtServer(level, source, amount * 0.50F);
        }
        if (getSamuraiState() == STATE_RETURNING) {
            this.getNavigation().stop();
            this.ticksWithoutPlayerContact = 0;
            setSamuraiState(STATE_ACTIVE);
        }
        return super.hurtServer(level, source, amount);
    }

    private void updateClientAnimations() {
        if (this.isDeadOrDying()) {
            this.petrifiedAnimationState.stop();
            this.awakeningAnimationState.stop();
            this.idleAnimationState.stop();
            this.walkAnimationState.stop();
            this.attackAnimationState.stop();
            this.deathAnimationState.startIfStopped(this.tickCount);
            return;
        }

        int state = getSamuraiState();
        if (state == STATE_PETRIFIED) {
            this.awakeningAnimationState.stop();
            this.idleAnimationState.stop();
            this.walkAnimationState.stop();
            this.petrifiedAnimationState.startIfStopped(this.tickCount);
            return;
        }

        if (state == STATE_AWAKENING) {
            this.petrifiedAnimationState.stop();
            this.idleAnimationState.stop();
            this.walkAnimationState.stop();
            this.awakeningAnimationState.startIfStopped(this.tickCount);
            return;
        }

        this.petrifiedAnimationState.stop();
        this.awakeningAnimationState.stop();

        boolean moving = this.getDeltaMovement().horizontalDistanceSqr() > 1.0E-4D;
        if (moving) {
            this.idleAnimationState.stop();
            this.walkAnimationState.startIfStopped(this.tickCount);
        } else {
            this.walkAnimationState.stop();
            this.idleAnimationState.startIfStopped(this.tickCount);
        }

        int attackTick = this.entityData.get(DATA_ATTACK_TICK);
        if (attackTick > 0 && attackTick != this.lastClientAttackTick) {
            this.lastClientAttackTick = attackTick;
            this.attackAnimationState.start(this.tickCount);
        }
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        // Add trackers even while petrified: the event is hidden then, but these players
        // must receive the visibility packet when the Samurai awakens without re-tracking.
        if (!this.isDeadOrDying()) {
            this.bossEvent.addPlayer(player);
        }
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        this.bossEvent.removePlayer(player);
    }

    @Override
    public void setCustomName(@Nullable Component name) {
        super.setCustomName(name);
        this.bossEvent.setName(this.getDisplayName());
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("SamuraiState", getSamuraiState());
        output.putInt("AwakeningTicks", this.awakeningTicks);
        output.putInt("LankaiCooldownTicks", this.lankaiCooldownTicks);
        output.putInt("AgilityDashCooldownTicks", this.agilityDashCooldownTicks);
        output.putInt("TicksWithoutPlayerContact", this.ticksWithoutPlayerContact);
        output.putInt("ReturningTicks", this.returningTicks);
        output.putBoolean("HasHomePosition", this.homePositionInitialized);
        if (this.homePositionInitialized) {
            output.putDouble("HomeX", this.homeX);
            output.putDouble("HomeY", this.homeY);
            output.putDouble("HomeZ", this.homeZ);
            output.putFloat("HomeYaw", this.homeYaw);
        }
        output.putBoolean("RelicsDropped", this.relicsDropped);
        output.putBoolean("KatanaDropped", this.katanaDropped);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        int savedState = input.getIntOr("SamuraiState", STATE_PETRIFIED);
        setSamuraiState(Math.max(STATE_PETRIFIED, Math.min(STATE_RETURNING, savedState)));
        this.awakeningTicks = Math.max(0, Math.min(AWAKENING_DURATION_TICKS,
                input.getIntOr("AwakeningTicks", 0)));
        this.lankaiCooldownTicks = Math.max(0, input.getIntOr("LankaiCooldownTicks", 0));
        this.agilityDashCooldownTicks = Math.max(0, input.getIntOr("AgilityDashCooldownTicks", 0));
        this.ticksWithoutPlayerContact = Math.max(0, Math.min(PLAYER_CONTACT_RESET_TICKS,
                input.getIntOr("TicksWithoutPlayerContact", 0)));
        this.returningTicks = Math.max(0, input.getIntOr("ReturningTicks", 0));
        this.returnNavigationRefreshTicks = 0;
        this.homePositionInitialized = input.getBooleanOr("HasHomePosition", false);
        if (this.homePositionInitialized) {
            this.homeX = input.getDoubleOr("HomeX", this.getX());
            this.homeY = input.getDoubleOr("HomeY", this.getY());
            this.homeZ = input.getDoubleOr("HomeZ", this.getZ());
            this.homeYaw = input.getFloatOr("HomeYaw", this.getYRot());
        } else {
            captureHomePosition();
        }
        this.agilityDashTicksRemaining = 0;
        this.lankaiPhase = LANKAI_PHASE_NONE;
        this.lankaiTargetEntityId = -1;
        this.lankaiDamagePerSlash = 0.0F;
        this.relicsDropped = input.getBooleanOr("RelicsDropped", false);
        this.katanaDropped = input.getBooleanOr("KatanaDropped", false);
        this.entityData.set(DATA_KATANA_STANCE_AGE_TICKS, 0);
        this.entityData.set(DATA_KATANA_BLEND_AGE_TICKS, 0);
        setKatanaStance(KatanaStanceManager.SHEATHED);
        ensureKatanaEquipped();
        this.lastObservedPetrificationStage = getPetrificationStage();
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.WITHER_SKELETON_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return getPetrificationStage() < 2 ? SoundEvents.STONE_HIT : SoundEvents.ANVIL_PLACE;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.WITHER_SKELETON_DEATH;
    }

    private static class PetrifiedStasisGoal extends net.minecraft.world.entity.ai.goal.Goal {
        private final AbyssalSamuraiEntity samurai;

        PetrifiedStasisGoal(AbyssalSamuraiEntity samurai) {
            this.samurai = samurai;
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.JUMP, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            int state = this.samurai.getSamuraiState();
            return !this.samurai.isDeadOrDying()
                    && (state == STATE_PETRIFIED || state == STATE_AWAKENING);
        }

        @Override
        public void tick() {
            this.samurai.getNavigation().stop();
        }
    }

    /** Stops ordinary pathfinding attacks from overwriting the Samurai's Lankai and Agility dashes. */
    private static class SamuraiMeleeAttackGoal extends MeleeAttackGoal {
        private final AbyssalSamuraiEntity samurai;

        SamuraiMeleeAttackGoal(AbyssalSamuraiEntity samurai, double speed, boolean followingTargetEvenIfNotSeen) {
            super(samurai, speed, followingTargetEvenIfNotSeen);
            this.samurai = samurai;
        }

        private boolean canUseMelee() {
            return this.samurai.getSamuraiState() == STATE_ACTIVE
                    && this.samurai.lankaiPhase == LANKAI_PHASE_NONE
                    && this.samurai.agilityDashTicksRemaining <= 0;
        }

        /** Combo clips play {@link #ANIMATION_SPEED}x faster, so the swings come that much faster too. */
        @Override
        protected int getAttackInterval() {
            return this.adjustedTickDelay(20 / ANIMATION_SPEED);
        }

        @Override
        public boolean canUse() {
            return canUseMelee() && super.canUse();
        }

        @Override
        public boolean canContinueToUse() {
            return canUseMelee() && super.canContinueToUse();
        }
    }
}
