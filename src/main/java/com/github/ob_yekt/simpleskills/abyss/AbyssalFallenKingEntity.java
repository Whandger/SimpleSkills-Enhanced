package com.github.ob_yekt.simpleskills.abyss;

import com.github.ob_yekt.simpleskills.abyss.entity.BossGolemExecution;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.github.ob_yekt.simpleskills.prayer.PrayerAbility;
import com.github.ob_yekt.simpleskills.prayer.PrayerScaling;
import com.github.ob_yekt.simpleskills.prayer.PrayerVisualEffects;
import com.github.ob_yekt.simpleskills.prayer.PrayerVfxEntity;
import com.github.ob_yekt.simpleskills.agility.AgilityManager;
import com.github.ob_yekt.simpleskills.crafting.CraftingEquipmentManager;
import com.github.ob_yekt.simpleskills.crafting.CraftingRarity;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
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
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.AnimationState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;
import java.util.UUID;

public class AbyssalFallenKingEntity extends Monster {
    public static final EntityType<AbyssalFallenKingEntity> TYPE = registerType();

    private static EntityType<AbyssalFallenKingEntity> registerType() {
        Identifier id = Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "abyssal_fallen_king");
        EntityType<AbyssalFallenKingEntity> type = Registry.register(
                BuiltInRegistries.ENTITY_TYPE,
                id,
                EntityType.Builder.<AbyssalFallenKingEntity>of(AbyssalFallenKingEntity::new, MobCategory.MONSTER)
                        .sized(1.15F, 3.8F)
                        .clientTrackingRange(16)
                        .updateInterval(2)
                        .noLootTable()
                        .build(ResourceKey.create(Registries.ENTITY_TYPE, id))
        );
        FabricDefaultAttributeRegistry.register(type, createAttributes());
        return type;
    }

    public static void register() {
        // Forces entity type and attributes to register before the registries freeze.
        AbyssalKingVfxEntity.register();
        KatanaBladeWaveEntity.register();
        AbyssalThroneHallSeal.registerHooks();
    }

    // 0 = SITTING_IDLE, 1 = AWAKENING, 2 = ACTIVE
    private static final EntityDataAccessor<Integer> DATA_KING_STATE =
            SynchedEntityData.defineId(AbyssalFallenKingEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_ATTACK_TICK =
            SynchedEntityData.defineId(AbyssalFallenKingEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_DEATH_TICKS =
            SynchedEntityData.defineId(AbyssalFallenKingEntity.class, EntityDataSerializers.INT);

    public static final int STATE_SITTING = 0;
    public static final int STATE_AWAKENING = 1;
    public static final int STATE_ACTIVE = 2;
    /**
     * The awakening cinematic: blast, levitation, rebuilding of the hall and the walk down the
     * air. He is untouchable and harmless until it is over, then becomes {@link #STATE_ACTIVE}.
     */
    public static final int STATE_ASCENDANT = 3;

    public static final int AWAKENING_DURATION_TICKS = 48; // 2.4s @ 20 TPS
    public static final int ATTACK_DURATION_TICKS = 20;    // 1.0s @ 20 TPS

    // Cinematic 5-phase death timeline (4.5s @ 20 TPS)
    public static final int DEATH_DURATION_TICKS = 90;
    public static final int DEATH_SWORD_IMPACT_TICK = 45;  // 2.25s: sword driven into floor
    public static final int DEATH_CROWN_IMPACT_TICK = 61;  // 3.05s: crown hits ground beside sword
    public static final int DEATH_CRUMBLE_START_TICK = 63; // 3.15s: body begins crumbling

    // World-space anchor offsets (in blocks, matching 1.18x model scale) for future item integration
    public static final double PLANTED_SWORD_FORWARD_OFFSET = 0.85D;
    public static final double FALLEN_CROWN_FORWARD_OFFSET = 0.72D;
    public static final double FALLEN_CROWN_RIGHT_OFFSET = 0.46D;

    private static final double AWAKEN_TRIGGER_RANGE = 20.0D;
    /** How far past the hall's walls a player must step to start the fight. */
    private static final int HALL_TRIGGER_DEPTH = 5;
    /** Height of the trigger box above the hall floor. */
    private static final int HALL_TRIGGER_HEIGHT = 8;
    /** His sword reaches twice as far as a regular mob's swing. */
    private static final double SWORD_REACH_MULTIPLIER = 2.0D;

    private static final int CINE_BURST = 0;
    private static final int CINE_LEVITATE = 1;
    private static final int CINE_REBUILD = 2;
    private static final double LEVITATE_HEIGHT = 5.5D;
    private static final int LEVITATE_TICKS = 26;
    /** Safety caps: each phase still ends on its real completion, these only guard against a stall. */
    private static final int BURST_MAX_TICKS = 20 * 20;
    private static final int REBUILD_MAX_TICKS = 20 * 150;
    /** Fall immunity while he drops from his levitation into the fight. */
    private static final int DESCENT_FALL_IMMUNITY_TICKS = 80;

    private static final double RANGED_SPELL_MIN_RANGE = 8.0D;
    private static final double RANGED_SPELL_MAX_RANGE = 36.0D;
    // Return to the throne only after 20 full seconds without a valid player in combat range.
    private static final int NO_PLAYERS_RESET_DELAY_TICKS = 20 * 20;
    // Prayer 40 unlocks every spell used by the boss, including Meteor.
    private static final int BOSS_PRAYER_LEVEL = 40;
    private static final double BASE_MOVEMENT_SPEED = 0.27D;
    private static final double BASE_ATTACK_DAMAGE = 14.0D;
    private static final double ABYSSAL_MOVEMENT_MULTIPLIER = 1.48D;
    private static final double ABYSSAL_DAMAGE_MULTIPLIER = 1.30D;

    private static final PrayerAbility[] RANGED_SPELL_ROTATION = {
            PrayerAbility.FIREBALL,
            PrayerAbility.SPARK,
            PrayerAbility.SHADOW_BOLT,
            PrayerAbility.ICE_SHARD
    };
    private static final PrayerAbility[] CORRUPTED_SPELL_ROTATION = {
            PrayerAbility.THUNDERSTORM,
            PrayerAbility.BLIZZARD,
            PrayerAbility.METEOR
    };

    // Heavy AoE spells have independent cooldowns so basic spells can still be used between them.
    private static final int THUNDERSTORM_BOSS_COOLDOWN_TICKS = 20 * 28;
    private static final int BLIZZARD_BOSS_COOLDOWN_TICKS = 20 * 24;
    private static final int METEOR_BOSS_COOLDOWN_TICKS = 20 * 32;
    private static final double PHASE_THREE_DASH_MIN_RANGE = 8.5D;
    private static final double PHASE_THREE_DASH_MAX_RANGE = 25.0D;

    // A player standing at least this far above the top of the King's head cannot be reached
    // in melee, so the King stops swinging and concentrates on casting spells.
    private static final double ELEVATED_TARGET_MIN_HEIGHT_ABOVE_HEAD = 1.0D;
    // An elevated player is chased while the King keeps casting: double jump or dash behind them.
    private static final int ELEVATED_REACTION_TICKS = 12;
    private static final int ELEVATED_DASH_COOLDOWN_TICKS = 20 * 3;
    private static final double ELEVATED_BEHIND_DISTANCE = 1.8D;
    private static final int KING_JUMP_COOLDOWN_TICKS = 20 * 7 / 2;

    // Void flight: every 20 seconds he rises, sweeps left and right above the player hurling
    // spells, then dives into the floor with a void shockwave.
    private static final int FLIGHT_INTERVAL_TICKS = 20 * 20;
    private static final int FLIGHT_RETRY_TICKS = 20 * 3;
    private static final int FLIGHT_ASCEND_TICKS = 20;
    private static final int FLIGHT_STRAFE_TICKS = 120;
    private static final int FLIGHT_STRAFE_PERIOD_TICKS = 60;
    private static final int FLIGHT_CAST_INTERVAL_TICKS = 14;
    private static final int FLIGHT_DIVE_WINDUP_TICKS = 8;
    private static final int FLIGHT_DIVE_MAX_TICKS = 40;
    private static final double FLIGHT_HEIGHT = 8.0D;
    private static final double FLIGHT_MAX_SWEEP = 10.0D;
    private static final double SHOCKWAVE_RADIUS = 10.0D;
    private static final float SHOCKWAVE_MAX_DAMAGE = 22.0F;
    private static final float SHOCKWAVE_MIN_DAMAGE = 7.0F;
    private static final int FLIGHT_NONE = 0;
    private static final int FLIGHT_ASCEND = 1;
    private static final int FLIGHT_STRAFE = 2;
    private static final int FLIGHT_DIVE = 3;
    private static final int KING_JUMP_SECOND_DELAY_TICKS = 9;
    private static final int KING_JUMP_FALL_IMMUNITY_TICKS = 20 * 6;
    private static final double KING_JUMP_MAX_HORIZONTAL_RANGE = 14.0D;

    public final AnimationState sittingIdleAnimationState = new AnimationState();
    public final AnimationState awakeningAnimationState = new AnimationState();
    public final AnimationState idleAnimationState = new AnimationState();
    public final AnimationState walkAnimationState = new AnimationState();
    public final AnimationState attackAnimationState = new AnimationState();
    public final AnimationState deathAnimationState = new AnimationState();

    private final ServerBossEvent bossEvent = new ServerBossEvent(
            UUID.randomUUID(),
            Component.translatable("entity.simpleskills.abyssal_fallen_king"),
            BossEvent.BossBarColor.PURPLE,
            BossEvent.BossBarOverlay.NOTCHED_10
    );

    private int awakeningTicks = 0;
    private int lastClientAttackTick = -1;
    private int rangedSpellCooldownTicks = 0;
    private int nextRangedSpellIndex = 0;
    private int nextCorruptedSpellIndex = 0;
    private int thunderstormCooldownTicks = 0;
    private int blizzardCooldownTicks = 0;
    private int meteorCooldownTicks = 0;
    private int abyssalDashCooldownTicks = 0;
    private int abyssalDashTicksRemaining = 0;
    private int lastAppliedCombatPhase = 0;
    private int noPlayersNearbyTicks = 0;
    private boolean deathSequenceStarted = false;
    private boolean kingRelicsDropped = false;

    // Elevated-target behaviour: chase timer, reposition dash and double-jump state.
    private int elevatedChaseTicks = 0;
    private int flightPhase = FLIGHT_NONE;
    private int flightTicks = 0;
    private int flightCooldownTicks = FLIGHT_INTERVAL_TICKS;
    private int flightSpellIndex = 0;
    private Vec3 flightAnchor = Vec3.ZERO;
    private Vec3 flightAxis = new Vec3(1.0D, 0.0D, 0.0D);
    private double flightSweepPositive = 0.0D;
    private double flightSweepNegative = 0.0D;
    private Vec3 flightDiveTarget = Vec3.ZERO;
    @Nullable
    private AbyssalKingVfxEntity flightAura;

    // Awakening cinematic.
    private int cinePhase = CINE_BURST;
    private int cineTicks = 0;
    private boolean cineStarted = false;
    private double levitateBaseY;
    private double levitateTargetY;
    @Nullable
    private AbyssalThroneHallRestoration restoration;
    @Nullable
    private AbyssalKingVfxEntity ascensionAura;
    @Nullable
    private AbyssalKingVfxEntity chargeAura;
    // The castle that generated this King: its blueprint drives the hall's restoration.
    private boolean hasCastleOrigin = false;
    private boolean castleOriginSearched = false;
    private BlockPos castleCenter = BlockPos.ZERO;
    private long castleSeed;
    private boolean passagesRepaired = false;
    /** Set when the cinematic ends in the air: the landing pulse plays when he touches the floor. */
    private boolean landingPulsePending = false;
    @Nullable
    private BlockPos resolvedHall;
    private int hallSearchCooldown = 0;
    /** Seals the Royal Throne Hall (rock over every exit, no block breaking) while he fights. */
    private final AbyssalThroneHallSeal throneHallSeal = new AbyssalThroneHallSeal(this);
    private int elevatedDashCooldownTicks = 0;
    private int kingJumpSecondTick = -1;
    private int kingJumpCooldownTicks = 0;
    private int kingJumpFallImmuneUntilTick = -1;

    // Immutable return point captured at the throne before the first awakening.
    private boolean throneAnchorCaptured = false;
    private double throneX;
    private double throneY;
    private double throneZ;
    private float throneYaw;
    private float thronePitch;

    public AbyssalFallenKingEntity(EntityType<? extends Monster> entityType, Level level) {
        super(entityType, level);
        this.xpReward = 250;
        this.bossEvent.setVisible(false);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 320.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.27D)
                .add(Attributes.ATTACK_DAMAGE, 14.0D)
                .add(Attributes.ATTACK_KNOCKBACK, 1.4D)
                .add(Attributes.ARMOR, 12.0D)
                .add(Attributes.ARMOR_TOUGHNESS, 6.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.85D)
                .add(Attributes.FOLLOW_RANGE, 36.0D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_KING_STATE, STATE_SITTING);
        builder.define(DATA_ATTACK_TICK, 0);
        builder.define(DATA_DEATH_TICKS, 0);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(1, new ThroneSlumberGoal(this));
        this.goalSelector.addGoal(2, new KingMeleeAttackGoal(this, 1.15D, true));
        // While the target is beyond melee range, keep pursuing it with pathfinding
        // instead of standing still to cast ranged spells.
        this.goalSelector.addGoal(3, new KingRangedSpellPursuitGoal(this, 1.05D));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 12.0F));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));

        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, false));
    }

    public int getKingState() {
        return this.entityData.get(DATA_KING_STATE);
    }

    public void setKingState(int state) {
        this.entityData.set(DATA_KING_STATE, state);
        if (!this.level().isClientSide()) {
            this.bossEvent.setVisible(state != STATE_SITTING && !this.isDeadOrDying());
        }
    }

    public boolean isSittingOnThrone() {
        return getKingState() == STATE_SITTING;
    }

    public boolean isAwakening() {
        return getKingState() == STATE_AWAKENING;
    }

    public boolean isActiveKing() {
        return getKingState() == STATE_ACTIVE && !this.isDeadOrDying();
    }

    /**
     * Combat phases are derived from synchronized health, so every tracking client sees
     * the same phase without introducing another server/client state channel.
     * Phase I: 100-70%, Phase II: below 70-35%, Phase III: 35-0%.
     */
    public int getCombatPhase() {
        float healthRatio = this.getHealth() / Math.max(1.0F, this.getMaxHealth());
        if (healthRatio <= 0.35F) return 3;
        if (healthRatio <= 0.70F) return 2;
        return 1;
    }

    public boolean isAbyssalDashing() {
        return this.abyssalDashTicksRemaining > 0;
    }

    private float getSpellDamageMultiplier() {
        return getCombatPhase() >= 3 ? 1.25F : 1.0F;
    }

    public int getDeathTicks() {
        return this.entityData.get(DATA_DEATH_TICKS);
    }

    public float getDeathProgress(float partialTick) {
        int ticks = getDeathTicks();
        if (ticks <= 0 && !this.isDeadOrDying()) {
            return 0.0F;
        }
        float effective = Math.max(0.0F, (ticks > 0 ? ticks - 1.0F : 0.0F) + partialTick);
        return Mth.clamp(effective / (float) DEATH_DURATION_TICKS, 0.0F, 1.0F);
    }

    /** World position where the King's sword is planted vertically into the ground. */
    public Vec3 getPlantedSwordAnchor() {
        float yawRad = this.yBodyRot * Mth.DEG_TO_RAD;
        double forwardX = -Mth.sin(yawRad);
        double forwardZ = Mth.cos(yawRad);
        return new Vec3(
                this.getX() + forwardX * PLANTED_SWORD_FORWARD_OFFSET,
                this.getY(),
                this.getZ() + forwardZ * PLANTED_SWORD_FORWARD_OFFSET
        );
    }

    /** World position where the King's crown comes to rest on the ground beside the sword. */
    public Vec3 getFallenCrownAnchor() {
        float yawRad = this.yBodyRot * Mth.DEG_TO_RAD;
        double forwardX = -Mth.sin(yawRad);
        double forwardZ = Mth.cos(yawRad);
        double rightX = -forwardZ;
        double rightZ = forwardX;
        return new Vec3(
                this.getX() + forwardX * FALLEN_CROWN_FORWARD_OFFSET + rightX * FALLEN_CROWN_RIGHT_OFFSET,
                this.getY() + 0.05D,
                this.getZ() + forwardZ * FALLEN_CROWN_FORWARD_OFFSET + rightZ * FALLEN_CROWN_RIGHT_OFFSET
        );
    }

    /** Called by the castle generator: the hall's blueprint is rebuilt from this center and seed. */
    public void setCastleOrigin(BlockPos center, long seed) {
        this.castleCenter = center.immutable();
        this.castleSeed = seed;
        this.hasCastleOrigin = true;
        this.castleOriginSearched = true;
        // Generated by the current castle code: its passages are already open.
        this.passagesRepaired = true;
    }

    /** Kings from older saves: finds their castle start to recover the blueprint's seed. */
    private void resolveCastleOrigin(ServerLevel serverLevel) {
        if (this.hasCastleOrigin || this.castleOriginSearched) return;
        this.castleOriginSearched = true;
        BlockPos probe = this.throneAnchorCaptured
                ? BlockPos.containing(this.throneX, this.throneY, this.throneZ) : this.blockPosition();
        try {
            var start = serverLevel.structureManager().getStructureWithPieceAt(probe,
                    holder -> holder.value().type() == AbyssalCastleStructure.TYPE);
            if (start != null && start.isValid()) {
                for (var piece : start.getPieces()) {
                    if (piece instanceof AbyssalCastlePiece castle) {
                        this.castleCenter = castle.castleCenter();
                        this.castleSeed = castle.castleSeed();
                        this.hasCastleOrigin = true;
                        return;
                    }
                }
            }
        } catch (RuntimeException ignored) {
            // No structure data: the hall is then cleared but not rebuilt.
        }
    }

    /**
     * A player at least {@link #HALL_TRIGGER_DEPTH} blocks inside the hall, past any wall or door,
     * standing in the box from the hall floor to {@link #HALL_TRIGGER_HEIGHT} blocks above it.
     * Walls do not hide anyone; someone on or above the roof is not inside.
     */
    @Nullable
    private Player findHallIntruder(ServerLevel serverLevel) {
        BlockPos c = hallCenter();
        int d = HALL_TRIGGER_DEPTH;
        // Interior cells span dx -15..15 and dz -25..35 (walls at dx +-16, dz -26 and 36).
        // The floor's top face is at dy = 1.
        AABB zone = new AABB(c.getX() - 15 + d, c.getY() + 0.5D, c.getZ() - 25 + d,
                c.getX() + 16 - d, c.getY() + 1.0D + HALL_TRIGGER_HEIGHT, c.getZ() + 36 - d);
        Player nearest = null;
        double best = Double.MAX_VALUE;
        for (Player candidate : serverLevel.getEntitiesOfClass(Player.class, zone,
                player -> player.isAlive() && !player.isCreative() && !player.isSpectator())) {
            double distance = this.distanceToSqr(candidate);
            if (distance < best) {
                best = distance;
                nearest = candidate;
            }
        }
        return nearest;
    }

    /**
     * If Abyss growth (rock, crystal, ores) encloses him, he shatters it: castle blocks and
     * uncertain masonry are never touched.
     */
    private void breakFreeOfGrowth(ServerLevel serverLevel) {
        AABB box = this.getBoundingBox().inflate(0.45D, 0.1D, 0.45D);
        if (serverLevel.noCollision(this, box)) return;
        AbyssalCastlePiece.ThroneHallPlan plan = this.hasCastleOrigin
                ? AbyssalThroneHallRestoration.planFor(this.castleCenter, this.castleSeed) : null;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int broken = 0;
        for (int x = Mth.floor(box.minX); x <= Mth.floor(box.maxX); x++) {
            for (int y = Mth.floor(box.minY); y <= Mth.floor(box.maxY); y++) {
                for (int z = Mth.floor(box.minZ); z <= Mth.floor(box.maxZ); z++) {
                    pos.set(x, y, z);
                    if (y < this.getBlockY()) continue; // never the floor he stands on
                    var state = serverLevel.getBlockState(pos);
                    BlockPos cell = pos.immutable();
                    if (this.throneHallSeal.placedCells().contains(cell)) continue;
                    if (!AbyssalThroneHallRestoration.isForeign(serverLevel, plan, cell, state)) continue;
                    serverLevel.destroyBlock(cell, false, this);
                    broken++;
                }
            }
        }
        if (broken > 0) {
            serverLevel.sendParticles(ParticleTypes.REVERSE_PORTAL, this.getX(), this.getY() + 1.5D, this.getZ(),
                    24, 0.8D, 1.0D, 0.8D, 0.2D);
        }
    }

    /**
     * The castle center of his hall, found once and cached: from the castle that generated him
     * (worldgen or the structure start), else by finding the gold aisle near his throne. The
     * structure is authoritative, so mined aisle blocks or a throne anchor a block off never
     * disable the hall.
     */
    @Nullable
    private BlockPos resolveHall(ServerLevel serverLevel) {
        if (this.resolvedHall != null) return this.resolvedHall;
        if (this.hallSearchCooldown > 0) {
            this.hallSearchCooldown--;
            return null;
        }
        this.hallSearchCooldown = 100;
        resolveCastleOrigin(serverLevel);
        if (this.hasCastleOrigin) {
            this.resolvedHall = this.castleCenter;
            return this.resolvedHall;
        }
        if (!this.throneAnchorCaptured) return null;
        BlockPos estimate = hallCenter();
        for (int dy : new int[]{0, -1, 1, -2, 2, -3, 3}) {
            BlockPos candidate = estimate.offset(0, dy, 0);
            if (AbyssalThroneHallSeal.isThroneHall(serverLevel, candidate)) {
                this.resolvedHall = candidate;
                return candidate;
            }
        }
        return null;
    }

    private BlockPos hallCenter() {
        if (this.resolvedHall != null) return this.resolvedHall;
        if (this.hasCastleOrigin) return this.castleCenter;
        BlockPos throneFeet = BlockPos.containing(this.throneX, this.throneY, this.throneZ);
        return throneFeet.offset(0, -AbyssalThroneHallSeal.THRONE_OFFSET_Y, -AbyssalThroneHallSeal.THRONE_OFFSET_Z);
    }

    /** One restoration per awakening, prepared before the seal so the two never overlap. */
    private void prepareRestoration(ServerLevel serverLevel) {
        if (this.restoration != null || !this.throneAnchorCaptured) return;
        resolveCastleOrigin(serverLevel);
        BlockPos center = resolveHall(serverLevel);
        if (center == null) return;
        this.restoration = new AbyssalThroneHallRestoration(this, center,
                this.hasCastleOrigin ? Long.valueOf(this.castleSeed) : null);
        if (this.restoration.hasBlueprint()) {
            AbyssalThroneHallRestoration rebuild = this.restoration;
            this.throneHallSeal.deferTo(rebuild::isRebuildCell);
        }
    }

    public void triggerAwakening() {
        if (!this.isDeadOrDying() && getKingState() == STATE_SITTING) {
            this.awakeningTicks = 0;
            this.noPlayersNearbyTicks = 0;
            setKingState(STATE_AWAKENING);
            this.playSound(SoundEvents.WITHER_SPAWN, 1.3F, 0.72F);
            if (this.level() instanceof ServerLevel serverLevel) {
                if (!this.throneAnchorCaptured) captureThroneAnchor();
                prepareRestoration(serverLevel);
                if (this.chargeAura != null) this.chargeAura.discard();
                this.chargeAura = AbyssalKingVfxEntity.spawn(serverLevel, AbyssalKingVfxEntity.KIND_CHARGE,
                        this.position(), AWAKENING_DURATION_TICKS + 6, this.getId());
            }
        }
    }

    public boolean isAscendant() {
        return getKingState() == STATE_ASCENDANT;
    }

    // ------------------------------------------------------------------------------------------
    // Awakening cinematic
    // ------------------------------------------------------------------------------------------

    private void startAscension(ServerLevel serverLevel) {
        setKingState(STATE_ASCENDANT);
        this.cineStarted = true;
        this.cinePhase = CINE_BURST;
        this.cineTicks = 0;
        this.getNavigation().stop();
        this.setDeltaMovement(Vec3.ZERO);
        prepareRestoration(serverLevel);
        if (this.chargeAura != null) {
            this.chargeAura.discard();
            this.chargeAura = null;
        }

        Vec3 core = this.position().add(0.0D, this.getBbHeight() * 0.55D, 0.0D);
        AbyssalKingVfxEntity.spawn(serverLevel, AbyssalKingVfxEntity.KIND_BURST, core, 46, this.getId());
        serverLevel.playSound(null, core.x, core.y, core.z, SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 4.0F, 0.55F);
        serverLevel.playSound(null, core.x, core.y, core.z, SoundEvents.WARDEN_SONIC_BOOM, SoundSource.HOSTILE, 3.0F, 0.6F);
        serverLevel.playSound(null, core.x, core.y, core.z, SoundEvents.WITHER_SHOOT, SoundSource.HOSTILE, 2.5F, 0.45F);
        serverLevel.sendParticles(ParticleTypes.EXPLOSION_EMITTER, core.x, core.y, core.z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        serverLevel.sendParticles(ParticleTypes.REVERSE_PORTAL, core.x, core.y, core.z, 160, 1.2D, 1.2D, 1.2D, 0.9D);
        serverLevel.sendParticles(ParticleTypes.WITCH, core.x, core.y, core.z, 80, 1.5D, 1.0D, 1.5D, 0.4D);
        if (this.restoration != null) {
            this.restoration.beginPurge(serverLevel, core, this.throneHallSeal.placedCells());
        }
    }

    private void ensureAscensionAura(ServerLevel serverLevel) {
        if (this.ascensionAura == null || this.ascensionAura.isRemoved()) {
            this.ascensionAura = AbyssalKingVfxEntity.spawn(serverLevel, AbyssalKingVfxEntity.KIND_ASCENSION,
                    this.position(), 0, this.getId());
        }
    }

    private void tickAscension(ServerLevel serverLevel) {
        this.getNavigation().stop();
        this.setDeltaMovement(Vec3.ZERO);
        this.cineTicks++;
        if (this.cineStarted) {
            if (findNearestValidPlayer(serverLevel, RANGED_SPELL_MAX_RANGE) == null) {
                if (++this.noPlayersNearbyTicks >= NO_PLAYERS_RESET_DELAY_TICKS) {
                    returnToThroneStasis();
                    return;
                }
            } else {
                this.noPlayersNearbyTicks = 0;
            }
        }
        if (!this.cineStarted) {
            // Reloaded mid-sequence: the cinematic starts over from its real state.
            startAscension(serverLevel);
            return;
        }
        switch (this.cinePhase) {
            case CINE_BURST -> {
                boolean done = this.restoration == null || this.restoration.tickPurge(serverLevel);
                if ((done && this.cineTicks >= 16) || this.cineTicks >= BURST_MAX_TICKS) {
                    beginLevitation(serverLevel);
                }
            }
            case CINE_LEVITATE -> tickLevitation(serverLevel);
            case CINE_REBUILD -> {
                hover(serverLevel);
                boolean done = this.restoration == null || this.restoration.tickRebuild(serverLevel)
                        // The last fragments are on their way: he does not wait for them to land.
                        || this.restoration.allLaunched();
                if (this.ascensionAura != null) {
                    float progress = this.restoration == null ? 1.0F : this.restoration.rebuildProgress();
                    this.ascensionAura.setParam(60 + Math.round(40.0F * progress));
                }
                if (this.cineTicks >= REBUILD_MAX_TICKS && this.restoration != null) {
                    this.restoration.finishInstantly(serverLevel);
                    done = true;
                }
                if (done && this.cineTicks >= 10) {
                    finishAscension(serverLevel, findNearestValidPlayer(serverLevel, RANGED_SPELL_MAX_RANGE));
                }
            }
            default -> finishAscension(serverLevel);
        }
    }

    private void beginLevitation(ServerLevel serverLevel) {
        this.cinePhase = CINE_LEVITATE;
        this.cineTicks = 0;
        this.setNoGravity(true);
        this.levitateBaseY = this.getY();
        // As high as the hall allows: no block above him, no design block he would sit inside.
        double rise = 0.0D;
        AABB box = this.getBoundingBox();
        while (rise + 0.25D <= LEVITATE_HEIGHT) {
            AABB next = box.move(0.0D, rise + 0.25D, 0.0D);
            if (!serverLevel.noCollision(this, next)) break;
            if (this.restoration != null && this.restoration.overlapsDesign(next)) break;
            rise += 0.25D;
        }
        this.levitateTargetY = this.levitateBaseY + rise;
        ensureAscensionAura(serverLevel);
        serverLevel.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.BEACON_ACTIVATE,
                SoundSource.HOSTILE, 3.0F, 0.5F);
        serverLevel.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.RESPAWN_ANCHOR_CHARGE,
                SoundSource.HOSTILE, 2.5F, 0.55F);
    }

    private void tickLevitation(ServerLevel serverLevel) {
        double t = Math.min(1.0D, this.cineTicks / (double) LEVITATE_TICKS);
        // Heavy start, slow settle: smootherstep.
        double eased = t * t * t * (t * (t * 6.0D - 15.0D) + 10.0D);
        double y = this.levitateBaseY + (this.levitateTargetY - this.levitateBaseY) * eased;
        moveVertically(serverLevel, y);
        if (this.ascensionAura != null) this.ascensionAura.setParam((int) Math.round(eased * 60.0D));
        if (this.cineTicks % 14 == 0) {
            serverLevel.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.AMETHYST_BLOCK_RESONATE,
                    SoundSource.HOSTILE, 1.6F, 0.5F + (float) t * 0.3F);
        }
        if (t >= 1.0D) {
            this.cinePhase = CINE_REBUILD;
            this.cineTicks = 0;
            if (this.restoration != null) this.restoration.beginRebuild(serverLevel);
            serverLevel.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.ILLUSIONER_CAST_SPELL,
                    SoundSource.HOSTILE, 3.0F, 0.5F);
        }
    }

    /** Suspended in the air with a slow, small sway. */
    private void hover(ServerLevel serverLevel) {
        double y = this.levitateTargetY + Math.sin(this.tickCount * 0.07D) * 0.16D;
        moveVertically(serverLevel, y);
    }

    private void moveVertically(ServerLevel serverLevel, double targetY) {
        double dy = targetY - this.getY();
        if (Math.abs(dy) < 1.0E-4D) return;
        if (serverLevel.noCollision(this, this.getBoundingBox().move(0.0D, dy, 0.0D))) {
            this.setPos(this.getX(), targetY, this.getZ());
        }
    }

    private void finishAscension(ServerLevel serverLevel) {
        finishAscension(serverLevel, null);
    }

    /**
     * Ends the cinematic: he becomes vulnerable and hostile at once, drops from the air and goes
     * for the challenger while the last fragments are still landing in the background.
     */
    private void finishAscension(ServerLevel serverLevel, @Nullable Player challenger) {
        this.setNoGravity(false);
        this.kingJumpFallImmuneUntilTick = this.tickCount + DESCENT_FALL_IMMUNITY_TICKS;
        this.landingPulsePending = !this.onGround();
        this.cineStarted = false;
        this.cinePhase = CINE_BURST;
        this.cineTicks = 0;
        if (this.ascensionAura != null) {
            this.ascensionAura.discard();
            this.ascensionAura = null;
        }
        // Fragments still in flight keep their slots: the seal closes everything else now.
        if (this.restoration != null) {
            AbyssalThroneHallRestoration rebuild = this.restoration;
            this.throneHallSeal.sealRemaining(serverLevel, rebuild::isPendingCell);
        } else {
            this.throneHallSeal.sealRemaining(serverLevel, null);
        }
        this.noPlayersNearbyTicks = 0;
        setKingState(STATE_ACTIVE);
        this.rangedSpellCooldownTicks = 0;
        if (!this.landingPulsePending) {
            AbyssalKingVfxEntity.spawn(serverLevel, AbyssalKingVfxEntity.KIND_SHOCKWAVE, this.position(), 30, this.getId());
        }
        if (challenger != null) {
            this.setTarget(challenger);
            this.getLookControl().setLookAt(challenger, 60.0F, 60.0F);
            this.getNavigation().moveTo(challenger, 1.15D);
        }
        serverLevel.sendParticles(ParticleTypes.REVERSE_PORTAL, this.getX(), this.getY() + 0.2D, this.getZ(),
                60, 1.2D, 0.2D, 1.2D, 0.25D);
        serverLevel.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.WARDEN_SONIC_BOOM,
                SoundSource.HOSTILE, 1.6F, 0.8F);
    }

    /** Interrupted (arena emptied, death, unload): nothing is left half built or floating. */
    private void abortAscension() {
        if (this.level() instanceof ServerLevel serverLevel && this.restoration != null) {
            this.restoration.finishInstantly(serverLevel);
        } else if (this.restoration != null) {
            this.restoration.discardDisplays();
        }
        this.restoration = null;
        this.cineStarted = false;
        this.cinePhase = CINE_BURST;
        this.cineTicks = 0;
        if (this.ascensionAura != null) {
            this.ascensionAura.discard();
            this.ascensionAura = null;
        }
        if (this.chargeAura != null) {
            this.chargeAura.discard();
            this.chargeAura = null;
        }
        this.throneHallSeal.deferTo(null);
        if (getKingState() == STATE_ASCENDANT) this.setNoGravity(false);
    }

    @Nullable
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                        EntitySpawnReason reason, @Nullable SpawnGroupData spawnData) {
        SpawnGroupData data = super.finalizeSpawn(level, difficulty, reason, spawnData);
        if (reason == EntitySpawnReason.SPAWN_ITEM_USE || reason == EntitySpawnReason.COMMAND) {
            setKingState(STATE_ACTIVE);
        } else {
            setKingState(STATE_SITTING);
        }
        return data;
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

    @Override
    public void die(DamageSource damageSource) {
        if (this.deathSequenceStarted) {
            return;
        }
        this.deathSequenceStarted = true;
        super.die(damageSource);
        abortAscension();
        endFlight();
        if (this.level() instanceof ServerLevel serverLevel) {
            this.throneHallSeal.breakOpen(serverLevel);
        }

        this.getNavigation().stop();
        this.setTarget(null);
        this.setDeltaMovement(0.0D, Math.min(0.0D, this.getDeltaMovement().y), 0.0D);
        if (!this.level().isClientSide()) {
            this.bossEvent.setProgress(0.0F);
            this.bossEvent.setVisible(false);
            this.entityData.set(DATA_DEATH_TICKS, 1);
        }
    }

    @Override
    protected void tickDeath() {
        this.deathTime++;
        this.getNavigation().stop();
        this.setTarget(null);
        this.setDeltaMovement(0.0D, Math.min(0.0D, this.getDeltaMovement().y), 0.0D);

        if (this.level() instanceof ServerLevel serverLevel) {
            this.entityData.set(DATA_DEATH_TICKS, this.deathTime);
            emitServerDeathEffects(serverLevel, this.deathTime);

            if (this.deathTime >= DEATH_DURATION_TICKS && !this.isRemoved()) {
                if (!this.kingRelicsDropped) {
                    // Set the guard before spawning either entity: reloads cannot duplicate the rewards.
                    this.kingRelicsDropped = true;
                    spawnKingRelics(serverLevel);
                }
                serverLevel.sendParticles(ParticleTypes.ASH,
                        this.getX(), this.getY() + 0.15D, this.getZ(),
                        24, 0.48D, 0.08D, 0.48D, 0.01D);
                serverLevel.sendParticles(ParticleTypes.SMOKE,
                        this.getX(), this.getY() + 0.12D, this.getZ(),
                        12, 0.42D, 0.06D, 0.42D, 0.01D);
                this.remove(Entity.RemovalReason.KILLED);
            }
        }
    }

    private void spawnKingRelics(ServerLevel serverLevel) {
        // Each reward rolls independently: 30% Transcendent, otherwise Mythic.
        CraftingRarity swordRarity = this.getRandom().nextFloat() < 0.30F
                ? CraftingRarity.TRANSCENDENT : CraftingRarity.MYTHIC;
        CraftingRarity crownRarity = this.getRandom().nextFloat() < 0.30F
                ? CraftingRarity.TRANSCENDENT : CraftingRarity.MYTHIC;

        spawnKingRelic(serverLevel, AbyssalKingItems.ABYSSAL_KING_SWORD,
                getPlantedSwordAnchor(), swordRarity);
        spawnKingRelic(serverLevel, AbyssalKingItems.ABYSSAL_KING_CROWN,
                getFallenCrownAnchor(), crownRarity);
    }

    private void spawnKingRelic(ServerLevel serverLevel, Item item, Vec3 anchor, CraftingRarity rarity) {
        if (item == null) return;
        ItemStack stack = new ItemStack(item);
        CraftingEquipmentManager.markAbyssalLootRarity(stack, rarity);

        // Standard vanilla item drop: gravity, normal proximity pickup and no despawn.
        // The rarity marker is materialized by the active ItemEntityMixin before pickup.
        ItemEntity relic = new ItemEntity(serverLevel, anchor.x, anchor.y, anchor.z, stack);
        relic.setUnlimitedLifetime();
        relic.setYRot(this.getYRot());
        serverLevel.addFreshEntity(relic);
    }

    private void emitServerDeathEffects(ServerLevel serverLevel, int tick) {
        // Phase 1 (ticks 1..18): Final resistance — purple aura starts dissipating
        if (tick <= 18 && tick % 3 == 0) {
            serverLevel.sendParticles(ParticleTypes.REVERSE_PORTAL,
                    this.getX(), this.getY() + 1.55D, this.getZ(),
                    5, 0.45D, 0.55D, 0.45D, 0.02D);
            serverLevel.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                    this.getX(), this.getY() + 1.65D, this.getZ(),
                    3, 0.40D, 0.45D, 0.40D, 0.015D);
        }

        // Phase 2 (ticks 19..37): Heavy armored kneel onto the floor
        if (tick == 35) {
            this.playSound(SoundEvents.WITHER_SKELETON_HURT, 0.85F, 0.52F);
            serverLevel.sendParticles(ParticleTypes.ASH,
                    this.getX(), this.getY() + 0.12D, this.getZ(),
                    14, 0.40D, 0.06D, 0.40D, 0.02D);
            serverLevel.sendParticles(ParticleTypes.SMOKE,
                    this.getX(), this.getY() + 0.12D, this.getZ(),
                    8, 0.35D, 0.05D, 0.35D, 0.015D);
        }

        // Phase 3 (tick 45): Sword driven vertically into the ground
        if (tick == DEATH_SWORD_IMPACT_TICK) {
            Vec3 swordPos = getPlantedSwordAnchor();
            this.playSound(SoundEvents.ANVIL_LAND, 0.65F, 0.62F);
            this.playSound(SoundEvents.STONE_BREAK, 0.90F, 0.74F);

            serverLevel.sendParticles(ParticleTypes.ASH,
                    swordPos.x, swordPos.y + 0.12D, swordPos.z,
                    22, 0.32D, 0.14D, 0.32D, 0.045D);
            serverLevel.sendParticles(ParticleTypes.SMOKE,
                    swordPos.x, swordPos.y + 0.10D, swordPos.z,
                    14, 0.28D, 0.08D, 0.28D, 0.03D);
            serverLevel.sendParticles(ParticleTypes.REVERSE_PORTAL,
                    swordPos.x, swordPos.y + 0.20D, swordPos.z,
                    20, 0.35D, 0.18D, 0.35D, 0.05D);
            serverLevel.sendParticles(ParticleTypes.WITCH,
                    swordPos.x, swordPos.y + 0.16D, swordPos.z,
                    14, 0.34D, 0.12D, 0.34D, 0.04D);
            serverLevel.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                    swordPos.x, swordPos.y + 0.24D, swordPos.z,
                    10, 0.24D, 0.22D, 0.24D, 0.03D);
        } else if (tick > DEATH_SWORD_IMPACT_TICK && tick % 4 == 0) {
            Vec3 swordPos = getPlantedSwordAnchor();
            serverLevel.sendParticles(ParticleTypes.REVERSE_PORTAL,
                    swordPos.x, swordPos.y + 0.45D, swordPos.z,
                    2, 0.12D, 0.30D, 0.12D, 0.01D);
        }

        // Phase 4 (tick 61): Crown hits the floor beside the planted sword
        if (tick == DEATH_CROWN_IMPACT_TICK) {
            Vec3 crownPos = getFallenCrownAnchor();
            this.playSound(SoundEvents.ANVIL_LAND, 0.25F, 1.55F);
            serverLevel.sendParticles(ParticleTypes.ASH,
                    crownPos.x, crownPos.y + 0.05D, crownPos.z,
                    8, 0.16D, 0.03D, 0.16D, 0.015D);
        }

        // Phase 5 (ticks 63..90): Progressive armor & body crumbling down to the floor
        if (tick >= DEATH_CRUMBLE_START_TICK) {
            float crumbleT = Mth.clamp(
                    (tick - DEATH_CRUMBLE_START_TICK) / (float) (DEATH_DURATION_TICKS - DEATH_CRUMBLE_START_TICK),
                    0.0F, 1.0F
            );
            double bodyTopY = Mth.lerp(crumbleT, 1.85D, 0.20D);
            int ashCount = crumbleT < 0.85F ? 10 : 5;

            serverLevel.sendParticles(ParticleTypes.ASH,
                    this.getX(), this.getY() + bodyTopY * 0.55D, this.getZ(),
                    ashCount, 0.42D, Math.max(0.08D, bodyTopY * 0.45D), 0.42D, 0.012D);
            serverLevel.sendParticles(ParticleTypes.SMOKE,
                    this.getX(), this.getY() + bodyTopY * 0.45D, this.getZ(),
                    5, 0.36D, Math.max(0.06D, bodyTopY * 0.35D), 0.36D, 0.01D);

            if (tick % 2 == 0) {
                serverLevel.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                        this.getX(), this.getY() + bodyTopY * 0.50D, this.getZ(),
                        3, 0.34D, Math.max(0.06D, bodyTopY * 0.35D), 0.34D, 0.008D);
                serverLevel.sendParticles(ParticleTypes.WITCH,
                        this.getX(), this.getY() + 0.18D, this.getZ(),
                        3, 0.38D, 0.10D, 0.38D, 0.01D);
            }
        }
    }

    @Override
    protected AABB getAttackBoundingBox(double reach) {
        return super.getAttackBoundingBox(reach * SWORD_REACH_MULTIPLIER);
    }

    /** A slightly larger target for players' swings and aim than his body. */
    @Override
    public float getPickRadius() {
        return 0.45F;
    }

    @Override
    public boolean isPushable() {
        return !this.isDeadOrDying() && getKingState() != STATE_ASCENDANT && super.isPushable();
    }

    private void updateServerState() {
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }

        BossGolemExecution.tick(this, serverLevel);
        int state = getKingState();

        if (!this.throneAnchorCaptured) {
            captureThroneAnchor();
        }

        if (!this.passagesRepaired && state == STATE_SITTING && this.tickCount % 40 == 0) {
            resolveCastleOrigin(serverLevel);
            if (!this.hasCastleOrigin) {
                this.passagesRepaired = true;
            } else if (AbyssalThroneHallSeal.isThroneHall(serverLevel, this.castleCenter)
                    && AbyssalCastlePiece.repairLegacyPassages(serverLevel, this.castleCenter, this.castleSeed)) {
                this.passagesRepaired = true;
            }
        }

        if (state == STATE_SITTING) {
            this.noPlayersNearbyTicks = 0;
            this.setDeltaMovement(0.0D, this.getDeltaMovement().y, 0.0D);
            if (resolveHall(serverLevel) != null) {
                // His range is his hall: a few steps past the threshold and the fight begins.
                Player intruder = findHallIntruder(serverLevel);
                if (intruder != null) {
                    this.setTarget(intruder);
                    triggerAwakening();
                }
            } else {
                Player nearest = findNearestValidPlayer(serverLevel, AWAKEN_TRIGGER_RANGE);
                if (nearest != null && this.hasLineOfSight(nearest)) {
                    this.setTarget(nearest);
                    triggerAwakening();
                }
            }
        } else if (state == STATE_AWAKENING) {
            this.noPlayersNearbyTicks = 0;
            this.awakeningTicks++;
            this.getNavigation().stop();
            if (this.awakeningTicks % 3 == 0) {
                serverLevel.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                        this.getX(), this.getY() + 1.2D, this.getZ(),
                        6, 0.6D, 0.8D, 0.6D, 0.03D);
            }
            if (this.awakeningTicks >= AWAKENING_DURATION_TICKS) {
                this.noPlayersNearbyTicks = 0;
                startAscension(serverLevel);
            }
        } else if (state == STATE_ASCENDANT) {
            if (this.tickCount % 5 == 0) breakFreeOfGrowth(serverLevel);
            tickAscension(serverLevel);
        } else if (state == STATE_ACTIVE) {
            if (this.tickCount % 10 == 0) breakFreeOfGrowth(serverLevel);
            if (this.restoration != null && this.restoration.tickCleanup(serverLevel)) {
                this.restoration = null;
                this.throneHallSeal.deferTo(null);
            }
            if (this.landingPulsePending && this.onGround()) {
                this.landingPulsePending = false;
                AbyssalKingVfxEntity.spawn(serverLevel, AbyssalKingVfxEntity.KIND_SHOCKWAVE, this.position(), 30, this.getId());
                serverLevel.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.ANVIL_LAND,
                        SoundSource.HOSTILE, 1.4F, 0.5F);
            }
            updateCombatPhase(serverLevel);
            tickAdvancedSpellCooldowns();
            if (this.abyssalDashCooldownTicks > 0) this.abyssalDashCooldownTicks--;
            if (this.abyssalDashTicksRemaining > 0) this.abyssalDashTicksRemaining--;

            // Always retarget the nearest valid player, rather than remaining focused on
            // a player who has died, disconnected, entered spectator mode, or moved away.
            boolean hasNearbyPlayer = updateNearestPlayerTarget(serverLevel);
            if (this.flightPhase != FLIGHT_NONE) {
                if (this.getKingState() == STATE_ACTIVE) tickFlight(serverLevel);
            } else if (this.getKingState() == STATE_ACTIVE && hasNearbyPlayer
                    && this.getTarget() instanceof Player target) {
                if (this.flightCooldownTicks > 0) this.flightCooldownTicks--;
                if (this.flightCooldownTicks <= 0 && this.kingJumpSecondTick < 0 && !this.isAbyssalDashing()
                        && this.onGround()) {
                    if (!tryStartFlight(serverLevel, target)) this.flightCooldownTicks = FLIGHT_RETRY_TICKS;
                } else {
                    updateRangedSpellAttack(serverLevel);
                    updateElevatedTargetReach(serverLevel, target);
                    if (this.getKingState() == STATE_ACTIVE && getCombatPhase() >= 3
                            && !isTargetAboveHead(target) && this.kingJumpSecondTick < 0) {
                        updateAbyssalDash(serverLevel, target);
                    }
                }
            }
        }

        if (this.throneAnchorCaptured) {
            int kingState = this.getKingState();
            BlockPos hall = resolveHall(serverLevel);
            BlockPos throneFeet = hall != null
                    ? hall.offset(0, AbyssalThroneHallSeal.THRONE_OFFSET_Y, AbyssalThroneHallSeal.THRONE_OFFSET_Z)
                    : BlockPos.containing(this.throneX, this.throneY, this.throneZ);
            this.throneHallSeal.tick(serverLevel, throneFeet,
                    kingState == STATE_ACTIVE || kingState == STATE_AWAKENING || kingState == STATE_ASCENDANT,
                    hall != null);
        }

        this.bossEvent.setProgress(this.getHealth() / this.getMaxHealth());
    }

    private void updateCombatPhase(ServerLevel serverLevel) {
        int phase = getCombatPhase();
        int previousPhase = this.lastAppliedCombatPhase;
        if (phase == previousPhase) return;

        this.lastAppliedCombatPhase = phase;
        double movementMultiplier = phase >= 3 ? ABYSSAL_MOVEMENT_MULTIPLIER : 1.0D;
        double damageMultiplier = phase >= 3 ? ABYSSAL_DAMAGE_MULTIPLIER : 1.0D;

        var movementAttribute = this.getAttribute(Attributes.MOVEMENT_SPEED);
        if (movementAttribute != null) {
            movementAttribute.setBaseValue(BASE_MOVEMENT_SPEED * movementMultiplier);
        }
        var damageAttribute = this.getAttribute(Attributes.ATTACK_DAMAGE);
        if (damageAttribute != null) {
            damageAttribute.setBaseValue(BASE_ATTACK_DAMAGE * damageMultiplier);
        }

        // On loading a save already in phase II/III, stagger the first special attacks.
        if (previousPhase == 0 && phase >= 2) {
            if (this.thunderstormCooldownTicks <= 0) this.thunderstormCooldownTicks = 20 * 10;
            if (this.blizzardCooldownTicks <= 0) this.blizzardCooldownTicks = 20 * 18;
            if (this.meteorCooldownTicks <= 0) this.meteorCooldownTicks = 20 * 26;
        }

        if (phase > previousPhase && phase == 2) {
            // Stagger the first three corrupted spells so the phase opens with a readable rhythm.
            this.thunderstormCooldownTicks = Math.max(this.thunderstormCooldownTicks, 20 * 8);
            this.blizzardCooldownTicks = Math.max(this.blizzardCooldownTicks, 20 * 15);
            this.meteorCooldownTicks = Math.max(this.meteorCooldownTicks, 20 * 22);
            this.playSound(SoundEvents.LIGHTNING_BOLT_THUNDER, 1.0F, 0.72F);
            serverLevel.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                    this.getX(), this.getY() + 0.25D, this.getZ(),
                    34, 2.2D, 0.12D, 2.2D, 0.12D);
            serverLevel.sendParticles(ParticleTypes.REVERSE_PORTAL,
                    this.getX(), this.getY() + 0.15D, this.getZ(),
                    28, 2.0D, 0.08D, 2.0D, 0.035D);
        } else if (phase > previousPhase && phase == 3) {
            this.abyssalDashCooldownTicks = Math.max(100,
                    AgilityManager.dashCooldownAtLevel99() * 2);
            this.playSound(SoundEvents.ENDER_DRAGON_FLAP, 1.2F, 0.55F);
            serverLevel.sendParticles(ParticleTypes.REVERSE_PORTAL,
                    this.getX(), this.getY() + 1.0D, this.getZ(),
                    42, 1.3D, 1.2D, 1.3D, 0.08D);
            serverLevel.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                    this.getX(), this.getY() + 0.8D, this.getZ(),
                    22, 1.0D, 0.8D, 1.0D, 0.035D);
        } else if (previousPhase == 0 && phase >= 3) {
            this.abyssalDashCooldownTicks = Math.max(100,
                    AgilityManager.dashCooldownAtLevel99() * 2);
        }
    }

    private void tickAdvancedSpellCooldowns() {
        if (this.thunderstormCooldownTicks > 0) this.thunderstormCooldownTicks--;
        if (this.blizzardCooldownTicks > 0) this.blizzardCooldownTicks--;
        if (this.meteorCooldownTicks > 0) this.meteorCooldownTicks--;
    }

    private void updateAbyssalDash(ServerLevel serverLevel, Player target) {
        if (this.abyssalDashTicksRemaining > 0 || this.abyssalDashCooldownTicks > 0
                || target == null || !target.isAlive()) {
            return;
        }

        double distanceSqr = this.distanceToSqr(target);
        if (distanceSqr < PHASE_THREE_DASH_MIN_RANGE * PHASE_THREE_DASH_MIN_RANGE
                || distanceSqr > PHASE_THREE_DASH_MAX_RANGE * PHASE_THREE_DASH_MAX_RANGE
                || !this.hasLineOfSight(target)) {
            return;
        }

        Vec3 direction = target.position().subtract(this.position());
        direction = new Vec3(direction.x, 0.0D, direction.z);
        if (direction.lengthSqr() < 1.0E-5D) return;
        direction = direction.normalize();

        // The horizontal impulse and cooldown come from the real Agility level-99 Dash config.
        double impulse = AgilityManager.dashImpulseAtLevel99();
        Vec3 velocity = this.getDeltaMovement();
        this.getNavigation().stop();
        this.setDeltaMovement(
                direction.x * impulse,
                Math.max(velocity.y, 0.08D),
                direction.z * impulse
        );
        // Living mob velocity is synchronized by the entity tracker in Minecraft 26.3.
        this.abyssalDashTicksRemaining = 8;
        // Boss cooldown is deliberately twice the level-99 player Dash cooldown.
        this.abyssalDashCooldownTicks = Math.max(100,
                AgilityManager.dashCooldownAtLevel99() * 2);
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

    /** Finds the nearest living, non-creative, non-spectator player within the requested radius. */
    @Nullable
    private Player findNearestValidPlayer(ServerLevel serverLevel, double range) {
        double rangeSqr = range * range;
        Player nearest = null;
        double nearestDistanceSqr = rangeSqr;
        AABB searchBox = this.getBoundingBox().inflate(range);

        for (Player candidate : serverLevel.getEntitiesOfClass(Player.class, searchBox,
                player -> player.isAlive() && !player.isCreative() && !player.isSpectator())) {
            double distanceSqr = this.distanceToSqr(candidate);
            if (distanceSqr <= rangeSqr && distanceSqr < nearestDistanceSqr) {
                nearest = candidate;
                nearestDistanceSqr = distanceSqr;
            }
        }
        return nearest;
    }

    /**
     * Keeps the King focused on the closest valid player within his 36-block combat range.
     * If nobody remains nearby, he waits in place for 20 seconds before returning to throne stasis.
     */
    private boolean updateNearestPlayerTarget(ServerLevel serverLevel) {
        Player nearest = findNearestValidPlayer(serverLevel, RANGED_SPELL_MAX_RANGE);
        if (nearest != null) {
            this.noPlayersNearbyTicks = 0;
            if (this.getTarget() != nearest) {
                this.setTarget(nearest);
            }
            return true;
        }

        this.setTarget(null);
        this.getNavigation().stop();
        this.setDeltaMovement(0.0D, this.getDeltaMovement().y, 0.0D);
        this.noPlayersNearbyTicks = Math.min(
                NO_PLAYERS_RESET_DELAY_TICKS,
                this.noPlayersNearbyTicks + 1
        );

        if (this.noPlayersNearbyTicks >= NO_PLAYERS_RESET_DELAY_TICKS) {
            returnToThroneStasis();
        }
        return false;
    }

    private void captureThroneAnchor() {
        this.throneX = this.getX();
        this.throneY = this.getY();
        this.throneZ = this.getZ();
        this.throneYaw = this.getYRot();
        this.thronePitch = this.getXRot();
        this.throneAnchorCaptured = true;
    }

    private void updateRangedSpellAttack(ServerLevel serverLevel) {
        if (this.rangedSpellCooldownTicks > 0) {
            this.rangedSpellCooldownTicks--;
        }

        LivingEntity currentTarget = this.getTarget();
        if (!(currentTarget instanceof Player target) || !target.isAlive()
                || target.isCreative() || target.isSpectator()) {
            return;
        }

        // A player above the King's head cannot be hit in melee: he casts even at close range.
        boolean elevated = isTargetAboveHead(target);
        double distanceSqr = this.distanceToSqr(target);
        boolean insideMeleeZone = distanceSqr <= RANGED_SPELL_MIN_RANGE * RANGED_SPELL_MIN_RANGE;
        if ((insideMeleeZone && !elevated)
                || distanceSqr > RANGED_SPELL_MAX_RANGE * RANGED_SPELL_MAX_RANGE
                || !this.hasLineOfSight(target)) {
            return;
        }

        // Movement is handled by KingRangedSpellPursuitGoal. Do not stop navigation here:
        // the King should keep closing the distance while his spell cooldown runs.
        this.getLookControl().setLookAt(target, 30.0F, 30.0F);

        if (this.rangedSpellCooldownTicks > 0) return;

        // Phase II adds three high-impact Prayer area spells. Each has its own generous
        // cooldown; the shared 4-second cast gap prevents back-to-back burst chains.
        if (getCombatPhase() >= 2) {
            PrayerAbility corruptedSpell = nextReadyCorruptedSpell();
            if (corruptedSpell != null) {
                castRangedSpell(serverLevel, target, corruptedSpell);
                startCorruptedSpellCooldown(corruptedSpell);
                this.rangedSpellCooldownTicks = 80;
                return;
            }
        }

        int spellIndex = Math.floorMod(this.nextRangedSpellIndex, RANGED_SPELL_ROTATION.length);
        PrayerAbility ability = RANGED_SPELL_ROTATION[spellIndex];
        this.nextRangedSpellIndex = (spellIndex + 1) % RANGED_SPELL_ROTATION.length;
        castRangedSpell(serverLevel, target, ability);

        int cooldown = PrayerScaling.cooldownTicks(ability, BOSS_PRAYER_LEVEL);
        if (getCombatPhase() >= 3) {
            cooldown = Math.max(24, Math.round(cooldown * 0.72F));
        }
        this.rangedSpellCooldownTicks = cooldown;
    }

    @Nullable
    private PrayerAbility nextReadyCorruptedSpell() {
        for (int offset = 0; offset < CORRUPTED_SPELL_ROTATION.length; offset++) {
            int index = Math.floorMod(this.nextCorruptedSpellIndex + offset, CORRUPTED_SPELL_ROTATION.length);
            PrayerAbility ability = CORRUPTED_SPELL_ROTATION[index];
            int cooldown = switch (ability) {
                case THUNDERSTORM -> this.thunderstormCooldownTicks;
                case BLIZZARD -> this.blizzardCooldownTicks;
                case METEOR -> this.meteorCooldownTicks;
                default -> Integer.MAX_VALUE;
            };
            if (cooldown <= 0) {
                this.nextCorruptedSpellIndex = (index + 1) % CORRUPTED_SPELL_ROTATION.length;
                return ability;
            }
        }
        return null;
    }

    private void startCorruptedSpellCooldown(PrayerAbility ability) {
        switch (ability) {
            case THUNDERSTORM -> this.thunderstormCooldownTicks = THUNDERSTORM_BOSS_COOLDOWN_TICKS;
            case BLIZZARD -> this.blizzardCooldownTicks = BLIZZARD_BOSS_COOLDOWN_TICKS;
            case METEOR -> this.meteorCooldownTicks = METEOR_BOSS_COOLDOWN_TICKS;
            default -> { }
        }
    }

    private void castRangedSpell(ServerLevel serverLevel, Player target, PrayerAbility ability) {
        boolean areaSpell = ability == PrayerAbility.THUNDERSTORM
                || ability == PrayerAbility.BLIZZARD
                || ability == PrayerAbility.METEOR;
        // Area spells lock to the player's current ground position. The player can dodge
        // the visible warning instead of the storm/blizzard/meteor homing onto them.
        Vec3 targetPoint = areaSpell
                ? new Vec3(target.getX(), target.getY() + 0.05D, target.getZ())
                : target.position().add(0.0D, target.getBbHeight() * 0.55D, 0.0D);
        Vec3 look = targetPoint.subtract(this.getEyePosition()).normalize();
        Vec3 side = new Vec3(-look.z, 0.0D, look.x);
        if (side.lengthSqr() < 1.0E-5D) {
            side = new Vec3(1.0D, 0.0D, 0.0D);
        } else {
            side = side.normalize();
        }

        Vec3 hand = this.position()
                .add(0.0D, this.getBbHeight() * 0.68D, 0.0D)
                .add(side.scale(0.34D))
                .add(look.scale(0.28D));

        UUID kingTarget = areaSpell ? null : target.getUUID();
        PrayerVisualEffects.play(serverLevel, hand, targetPoint, ability, BOSS_PRAYER_LEVEL, this,
                visual -> visual.setKingSpellPayload(this.getUUID(), kingTarget, targetPoint, ability,
                        BOSS_PRAYER_LEVEL));

    }

    /** True when the player's feet are at least 1 block above the top of the King's head. */
    private boolean isTargetAboveHead(LivingEntity target) {
        double headY = this.getY() + this.getBbHeight();
        return target.getY() >= headY + ELEVATED_TARGET_MIN_HEIGHT_ABOVE_HEAD;
    }

    /**
     * Elevated player handling. The King never stands still to cast at a player above him: spells
     * keep coming from updateRangedSpellAttack() while he double jumps (the Agility level-99 jump)
     * or dashes to land behind the player, and otherwise walks underneath them.
     */
    private void updateElevatedTargetReach(ServerLevel serverLevel, Player target) {
        if (this.kingJumpCooldownTicks > 0) this.kingJumpCooldownTicks--;
        if (this.elevatedDashCooldownTicks > 0) this.elevatedDashCooldownTicks--;

        if (this.kingJumpSecondTick >= 0) {
            // Second jump of the double jump, fired near the apex of the first one.
            if (this.tickCount >= this.kingJumpSecondTick) {
                this.kingJumpSecondTick = -1;
                performKingJump(serverLevel, target);
            }
            return;
        }

        if (!isTargetAboveHead(target) || this.isAbyssalDashing()) {
            this.elevatedChaseTicks = 0;
            return;
        }
        this.elevatedChaseTicks++;

        Vec3 behind = pointBehind(target);
        double dx = behind.x - this.getX();
        double dz = behind.z - this.getZ();
        double horizontalSqr = dx * dx + dz * dz;

        if (this.elevatedChaseTicks >= ELEVATED_REACTION_TICKS && this.onGround()) {
            if (this.kingJumpCooldownTicks <= 0
                    && horizontalSqr <= KING_JUMP_MAX_HORIZONTAL_RANGE * KING_JUMP_MAX_HORIZONTAL_RANGE) {
                this.kingJumpCooldownTicks = KING_JUMP_COOLDOWN_TICKS;
                this.kingJumpFallImmuneUntilTick = this.tickCount + KING_JUMP_FALL_IMMUNITY_TICKS;
                performKingJump(serverLevel, target);
                this.kingJumpSecondTick = this.tickCount + KING_JUMP_SECOND_DELAY_TICKS;
                return;
            }
            if (this.elevatedDashCooldownTicks <= 0 && horizontalSqr >= 2.5D * 2.5D) {
                this.elevatedDashCooldownTicks = ELEVATED_DASH_COOLDOWN_TICKS;
                performRepositionDash(serverLevel, target, behind);
                return;
            }
        }

        // Between jumps and dashes he keeps moving under/behind the player instead of waiting.
        if (this.tickCount % 10 == 0 || this.getNavigation().isDone()) {
            this.getNavigation().moveTo(behind.x, this.getY(), behind.z, 1.15D);
        }
    }

    /** A point just behind the player, opposite to where they are looking. */
    private static Vec3 pointBehind(Player target) {
        float yawRad = target.getYRot() * ((float) Math.PI / 180.0F);
        Vec3 facing = new Vec3(-Math.sin(yawRad), 0.0D, Math.cos(yawRad));
        return target.position().subtract(facing.scale(ELEVATED_BEHIND_DISTANCE));
    }

    /** One jump of the double jump, using the same level-99 numbers as the player's Double Jump. */
    private void performKingJump(ServerLevel serverLevel, Player target) {
        Vec3 behind = pointBehind(target);
        Vec3 toTarget = new Vec3(behind.x - this.getX(), 0.0D, behind.z - this.getZ());
        Vec3 direction = toTarget.lengthSqr() < 1.0E-5D ? Vec3.ZERO : toTarget.normalize();
        double forward = AgilityManager.doubleJumpForwardImpulseAtLevel99();
        double vertical = AgilityManager.doubleJumpVerticalVelocityAtLevel99();
        // Do not overshoot a target that is almost straight above.
        double reach = Math.min(1.0D, Math.sqrt(toTarget.lengthSqr()) / 4.0D);

        Vec3 velocity = this.getDeltaMovement();
        this.getNavigation().stop();
        this.setDeltaMovement(velocity.x * 0.5D + direction.x * forward * Math.max(0.35D, reach),
                Math.max(velocity.y, vertical),
                velocity.z * 0.5D + direction.z * forward * Math.max(0.35D, reach));
        this.fallDistance = 0.0F;
        this.getLookControl().setLookAt(target, 45.0F, 45.0F);

        this.playSound(SoundEvents.ENDER_DRAGON_FLAP, 0.95F, 0.85F);
        serverLevel.sendParticles(ParticleTypes.CLOUD,
                this.getX(), this.getY() + 0.1D, this.getZ(), 14, 0.45D, 0.08D, 0.45D, 0.04D);
        serverLevel.sendParticles(ParticleTypes.REVERSE_PORTAL,
                this.getX(), this.getY() + 0.4D, this.getZ(), 10, 0.40D, 0.30D, 0.40D, 0.05D);
    }

    /** The level-99 Agility dash, aimed at the spot behind the player (any combat phase). */
    private void performRepositionDash(ServerLevel serverLevel, Player target, Vec3 point) {
        Vec3 direction = new Vec3(point.x - this.getX(), 0.0D, point.z - this.getZ());
        if (direction.lengthSqr() < 1.0E-5D) return;
        direction = direction.normalize();
        double impulse = AgilityManager.dashImpulseAtLevel99();
        Vec3 velocity = this.getDeltaMovement();
        this.getNavigation().stop();
        this.setDeltaMovement(direction.x * impulse, Math.max(velocity.y, 0.08D), direction.z * impulse);
        this.abyssalDashTicksRemaining = 8;
        this.getLookControl().setLookAt(target, 45.0F, 45.0F);

        this.playSound(SoundEvents.ENDER_DRAGON_FLAP, 0.95F, 1.35F);
        Vec3 trail = this.position().subtract(direction.scale(0.55D)).add(0.0D, 0.35D, 0.0D);
        serverLevel.sendParticles(ParticleTypes.CLOUD, trail.x, trail.y, trail.z, 16, 0.32D, 0.22D, 0.32D, 0.06D);
        serverLevel.sendParticles(ParticleTypes.REVERSE_PORTAL, trail.x, trail.y, trail.z, 18, 0.28D, 0.30D, 0.28D, 0.04D);
    }

    // ------------------------------------------------------------------------------------------
    // Void flight
    // ------------------------------------------------------------------------------------------

    public boolean isFlying() {
        return this.flightPhase != FLIGHT_NONE;
    }

    private boolean tryStartFlight(ServerLevel serverLevel, Player target) {
        // Needs open air above him (the hall is 30 blocks tall; a cramped spot just retries later).
        for (double up = 2.0D; up <= FLIGHT_HEIGHT; up += 2.0D) {
            if (!serverLevel.noCollision(this, this.getBoundingBox().move(0.0D, up, 0.0D))) return false;
        }
        Vec3 toTarget = new Vec3(target.getX() - this.getX(), 0.0D, target.getZ() - this.getZ());
        this.flightAxis = toTarget.lengthSqr() < 1.0E-4D
                ? new Vec3(1.0D, 0.0D, 0.0D)
                : new Vec3(-toTarget.z, 0.0D, toTarget.x).normalize();
        this.flightAnchor = this.position().add(0.0D, FLIGHT_HEIGHT, 0.0D);
        this.flightSweepPositive = freeSweep(serverLevel, 1.0D);
        this.flightSweepNegative = freeSweep(serverLevel, -1.0D);

        this.flightPhase = FLIGHT_ASCEND;
        this.flightTicks = 0;
        this.flightSpellIndex = 0;
        this.getNavigation().stop();
        this.setNoGravity(true);
        this.kingJumpFallImmuneUntilTick = this.tickCount + FLIGHT_ASCEND_TICKS + FLIGHT_STRAFE_TICKS
                + FLIGHT_DIVE_MAX_TICKS + 40;
        int auraLife = FLIGHT_ASCEND_TICKS + FLIGHT_STRAFE_TICKS + FLIGHT_DIVE_MAX_TICKS + 10;
        this.flightAura = AbyssalKingVfxEntity.spawn(serverLevel, AbyssalKingVfxEntity.KIND_FLIGHT,
                this.position(), auraLife, this.getId());

        this.playSound(SoundEvents.WARDEN_ROAR, 2.0F, 0.6F);
        this.playSound(SoundEvents.ENDER_DRAGON_FLAP, 2.0F, 0.5F);
        serverLevel.sendParticles(ParticleTypes.REVERSE_PORTAL, this.getX(), this.getY() + 0.3D, this.getZ(),
                80, 1.6D, 0.3D, 1.6D, 0.08D);
        serverLevel.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, this.getX(), this.getY() + 0.2D, this.getZ(),
                40, 1.4D, 0.1D, 1.4D, 0.06D);
        return true;
    }

    /** How far he can sweep along the flight axis at flight height before hitting a wall. */
    private double freeSweep(ServerLevel serverLevel, double sign) {
        Vec3 lift = this.flightAnchor.subtract(this.position());
        double free = 0.0D;
        for (double d = 1.0D; d <= FLIGHT_MAX_SWEEP; d += 1.0D) {
            AABB box = this.getBoundingBox().move(lift.add(this.flightAxis.scale(d * sign)));
            if (!serverLevel.noCollision(this, box)) break;
            free = d - 0.5D;
        }
        return free;
    }

    private void tickFlight(ServerLevel serverLevel) {
        this.flightTicks++;
        this.getNavigation().stop();
        Player target = this.getTarget() instanceof Player player && player.isAlive()
                && !player.isCreative() && !player.isSpectator() ? player : null;
        if (target != null) this.getLookControl().setLookAt(target, 60.0F, 60.0F);

        switch (this.flightPhase) {
            case FLIGHT_ASCEND -> {
                flyToward(this.flightAnchor, 0.55D);
                if (this.flightTicks % 2 == 0) {
                    serverLevel.sendParticles(ParticleTypes.REVERSE_PORTAL, this.getX(), this.getY(), this.getZ(),
                            10, 0.5D, 0.2D, 0.5D, 0.05D);
                }
                if (this.flightTicks >= FLIGHT_ASCEND_TICKS) {
                    this.flightPhase = FLIGHT_STRAFE;
                    this.flightTicks = 0;
                }
            }
            case FLIGHT_STRAFE -> {
                double wave = Math.sin(this.flightTicks * (Math.PI * 2.0D) / FLIGHT_STRAFE_PERIOD_TICKS);
                double offset = wave >= 0.0D ? wave * this.flightSweepPositive : wave * this.flightSweepNegative;
                double bob = Math.sin(this.flightTicks * 0.21D) * 0.6D;
                flyToward(this.flightAnchor.add(this.flightAxis.scale(offset)).add(0.0D, bob, 0.0D), 0.85D);

                serverLevel.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, this.getX(), this.getY() + 0.8D, this.getZ(),
                        3, 0.4D, 0.5D, 0.4D, 0.01D);
                serverLevel.sendParticles(ParticleTypes.REVERSE_PORTAL, this.getX(), this.getY() + 1.0D, this.getZ(),
                        4, 0.5D, 0.6D, 0.5D, 0.03D);

                if (target != null && this.flightTicks % FLIGHT_CAST_INTERVAL_TICKS == 0 && this.hasLineOfSight(target)) {
                    PrayerAbility spell = RANGED_SPELL_ROTATION[this.flightSpellIndex % RANGED_SPELL_ROTATION.length];
                    this.flightSpellIndex++;
                    castRangedSpell(serverLevel, target, spell);
                }
                if (this.flightTicks >= FLIGHT_STRAFE_TICKS) {
                    this.flightPhase = FLIGHT_DIVE;
                    this.flightTicks = 0;
                    this.flightDiveTarget = target != null
                            ? target.position()
                            : this.position().subtract(0.0D, FLIGHT_HEIGHT, 0.0D);
                    this.playSound(SoundEvents.WITHER_SHOOT, 2.0F, 0.5F);
                    serverLevel.sendParticles(ParticleTypes.SONIC_BOOM, this.getX(), this.getY() + 1.0D, this.getZ(),
                            1, 0.0D, 0.0D, 0.0D, 0.0D);
                }
            }
            case FLIGHT_DIVE -> {
                if (this.flightTicks <= FLIGHT_DIVE_WINDUP_TICKS) {
                    // Hang for a heartbeat and gather the void, then plunge.
                    flyToward(this.position().add(0.0D, 0.15D, 0.0D), 0.2D);
                    serverLevel.sendParticles(ParticleTypes.REVERSE_PORTAL, this.getX(), this.getY() + 1.0D, this.getZ(),
                            14, 1.2D, 1.2D, 1.2D, 0.05D);
                    if (this.flightTicks == FLIGHT_DIVE_WINDUP_TICKS) this.setNoGravity(false);
                    return;
                }
                Vec3 toDive = this.flightDiveTarget.subtract(this.position());
                Vec3 horizontal = new Vec3(toDive.x, 0.0D, toDive.z);
                if (horizontal.length() > 1.0D) {
                    horizontal = horizontal.normalize().scale(Math.min(1.3D, horizontal.length() * 0.35D));
                } else {
                    horizontal = horizontal.scale(0.35D);
                }
                this.setDeltaMovement(horizontal.x, -2.2D, horizontal.z);
                this.fallDistance = 0.0F;
                serverLevel.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, this.getX(), this.getY() + 1.5D, this.getZ(),
                        8, 0.3D, 0.9D, 0.3D, 0.02D);
                if ((this.onGround() && this.flightTicks > FLIGHT_DIVE_WINDUP_TICKS + 1)
                        || this.flightTicks >= FLIGHT_DIVE_MAX_TICKS) {
                    landFlightShockwave(serverLevel);
                }
            }
            default -> endFlight();
        }
    }

    private void flyToward(Vec3 desired, double maxSpeed) {
        Vec3 velocity = desired.subtract(this.position()).scale(0.3D);
        if (velocity.length() > maxSpeed) velocity = velocity.normalize().scale(maxSpeed);
        this.setDeltaMovement(velocity);
        this.fallDistance = 0.0F;
    }

    /** The dive lands: void shockwave that hurts and hurls every nearby player outward. */
    private void landFlightShockwave(ServerLevel serverLevel) {
        Vec3 c = this.position();
        AbyssalKingVfxEntity.spawn(serverLevel, AbyssalKingVfxEntity.KIND_SHOCKWAVE, c, 50, this.getId());

        serverLevel.playSound(null, c.x, c.y, c.z, SoundEvents.GENERIC_EXPLODE.value(),
                net.minecraft.sounds.SoundSource.HOSTILE, 3.0F, 0.55F);
        serverLevel.playSound(null, c.x, c.y, c.z, SoundEvents.WARDEN_SONIC_BOOM,
                net.minecraft.sounds.SoundSource.HOSTILE, 2.5F, 0.6F);
        serverLevel.playSound(null, c.x, c.y, c.z, SoundEvents.LIGHTNING_BOLT_THUNDER,
                net.minecraft.sounds.SoundSource.HOSTILE, 2.0F, 0.7F);
        serverLevel.sendParticles(ParticleTypes.EXPLOSION_EMITTER, c.x, c.y + 0.5D, c.z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        serverLevel.sendParticles(ParticleTypes.REVERSE_PORTAL, c.x, c.y + 0.4D, c.z, 160, 4.0D, 0.4D, 4.0D, 0.25D);
        serverLevel.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, c.x, c.y + 0.2D, c.z, 90, 5.0D, 0.1D, 5.0D, 0.12D);
        net.minecraft.world.level.block.state.BlockState floor =
                serverLevel.getBlockState(BlockPos.containing(c.x, c.y - 0.5D, c.z));
        if (!floor.isAir()) {
            serverLevel.sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, floor),
                    c.x, c.y + 0.3D, c.z, 120, 3.5D, 0.3D, 3.5D, 0.25D);
        }

        AABB area = this.getBoundingBox().inflate(SHOCKWAVE_RADIUS, 4.0D, SHOCKWAVE_RADIUS);
        for (Player player : serverLevel.getEntitiesOfClass(Player.class, area,
                p -> p.isAlive() && !p.isCreative() && !p.isSpectator())) {
            double dx = player.getX() - c.x;
            double dz = player.getZ() - c.z;
            double distance = Math.sqrt(dx * dx + dz * dz);
            if (distance > SHOCKWAVE_RADIUS) continue;
            double closeness = 1.0D - distance / SHOCKWAVE_RADIUS;
            float damage = (float) (SHOCKWAVE_MIN_DAMAGE + (SHOCKWAVE_MAX_DAMAGE - SHOCKWAVE_MIN_DAMAGE) * closeness);
            player.hurtServer(serverLevel, this.damageSources().mobAttack(this), damage);
            Vec3 outward = distance < 0.2D ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(dx / distance, 0.0D, dz / distance);
            double push = 0.6D + 1.4D * closeness;
            player.setDeltaMovement(outward.x * push, 0.55D + 0.35D * closeness, outward.z * push);
            player.needsSync = true;
            if (player instanceof ServerPlayer serverPlayer) serverPlayer.syncVelocity = true;
        }
        endFlight();
    }

    private void endFlight() {
        boolean wasFlying = this.flightPhase != FLIGHT_NONE;
        this.flightPhase = FLIGHT_NONE;
        this.flightTicks = 0;
        this.flightCooldownTicks = FLIGHT_INTERVAL_TICKS;
        if (wasFlying || this.isNoGravity()) this.setNoGravity(false);
        if (this.flightAura != null) {
            this.flightAura.discard();
            this.flightAura = null;
        }
    }

    @Override
    public boolean causeFallDamage(double fallDistance, float damageMultiplier, DamageSource source) {
        if (this.tickCount < this.kingJumpFallImmuneUntilTick) {
            return false;
        }
        return super.causeFallDamage(fallDistance, damageMultiplier, source);
    }

    /** Returns the King to his original throne after the arena has been empty for 20 seconds. */
    public void returnToThroneStasis() {
        if (this.level().isClientSide() || !this.isAlive()) {
            return;
        }

        this.getNavigation().stop();
        this.setTarget(null);
        this.setDeltaMovement(Vec3.ZERO);
        this.elevatedChaseTicks = 0;
        this.elevatedDashCooldownTicks = 0;
        this.kingJumpSecondTick = -1;
        abortAscension();
        endFlight();
        this.kingJumpCooldownTicks = 0;
        this.rangedSpellCooldownTicks = 0;
        this.nextRangedSpellIndex = 0;
        this.nextCorruptedSpellIndex = 0;
        this.thunderstormCooldownTicks = 0;
        this.blizzardCooldownTicks = 0;
        this.meteorCooldownTicks = 0;
        this.abyssalDashCooldownTicks = 0;
        this.abyssalDashTicksRemaining = 0;
        this.lastAppliedCombatPhase = 0;
        var movementAttribute = this.getAttribute(Attributes.MOVEMENT_SPEED);
        if (movementAttribute != null) movementAttribute.setBaseValue(BASE_MOVEMENT_SPEED);
        var damageAttribute = this.getAttribute(Attributes.ATTACK_DAMAGE);
        if (damageAttribute != null) damageAttribute.setBaseValue(BASE_ATTACK_DAMAGE);
        this.awakeningTicks = 0;
        if (this.throneAnchorCaptured) {
            this.snapTo(this.throneX, this.throneY, this.throneZ, this.throneYaw, this.thronePitch);
        }

        this.setHealth(this.getMaxHealth());
        this.setKingState(STATE_SITTING);
        if (this.level() instanceof ServerLevel serverLevel) {
            this.throneHallSeal.breakOpen(serverLevel);
        }
    }

    @Override
    public void remove(Entity.RemovalReason reason) {
        if (this.flightAura != null) this.flightAura.discard();
        abortAscension();
        this.throneHallSeal.detach();
        super.remove(reason);
    }

    /** Applies existing Prayer abilities to player targets when cast by this boss. */
    public static void executeBossSpellImpact(ServerLevel serverLevel, UUID casterUuid, UUID targetUuid,
                                               Vec3 impactPos, PrayerAbility ability, int prayerLevel,
                                               float hitShare) {
        if (casterUuid == null || impactPos == null || ability == null) return;

        Entity casterEntity = serverLevel.getEntity(casterUuid);
        if (!(casterEntity instanceof AbyssalFallenKingEntity king)
                || !king.isAlive() || king.getKingState() != STATE_ACTIVE) {
            return;
        }

        if (isBossAreaSpell(ability)) {
            double radius = PrayerScaling.areaRadius(ability);
            AABB area = new AABB(
                    impactPos.x - radius, impactPos.y - 5.0D, impactPos.z - radius,
                    impactPos.x + radius, impactPos.y + 5.0D, impactPos.z + radius
            );
            double radiusSqr = radius * radius;
            for (Player victim : serverLevel.getEntitiesOfClass(Player.class, area,
                    player -> player.isAlive() && !player.isCreative() && !player.isSpectator())) {
                double dx = victim.getX() - impactPos.x;
                double dz = victim.getZ() - impactPos.z;
                if (dx * dx + dz * dz <= radiusSqr) {
                    applyBossSpellDamage(serverLevel, king, victim, ability, prayerLevel, hitShare);
                }
            }
            PrayerVisualEffects.spawnImpactParticles(serverLevel, impactPos, ability);
            return;
        }

        if (targetUuid == null) return;

        if (ability == PrayerAbility.SHADOW_BOLT) {
            AABB blastBox = AABB.ofSize(impactPos, 4.2D, 3.5D, 4.2D);
            for (Player victim : serverLevel.getEntitiesOfClass(Player.class, blastBox,
                    player -> player.isAlive() && !player.isCreative() && !player.isSpectator())) {
                applyBossSpellDamage(serverLevel, king, victim, ability, prayerLevel, hitShare);
            }
            return;
        }

        Entity targetEntity = serverLevel.getEntity(targetUuid);
        if (targetEntity instanceof Player target && target.isAlive()
                && !target.isCreative() && !target.isSpectator()
                && target.position().distanceToSqr(impactPos) <= 25.0D) {
            applyBossSpellDamage(serverLevel, king, target, ability, prayerLevel, hitShare);
        }
    }

    private static boolean isBossAreaSpell(PrayerAbility ability) {
        return ability == PrayerAbility.THUNDERSTORM
                || ability == PrayerAbility.BLIZZARD
                || ability == PrayerAbility.METEOR;
    }

    private static void applyBossSpellDamage(ServerLevel serverLevel, AbyssalFallenKingEntity king,
                                             Player victim, PrayerAbility ability, int prayerLevel,
                                             float hitShare) {
        float scaling = PrayerScaling.damageScale(prayerLevel);
        float damage = switch (ability) {
            // PrayerManager's existing AoE formula, divided over the spell's scheduled impact frames.
            case THUNDERSTORM, BLIZZARD, METEOR -> (3.0F + prayerLevel * 0.15F) * scaling * hitShare;
            case FIREBALL, SPARK, ICE_SHARD -> (4.0F + prayerLevel * 0.12F) * scaling * hitShare;
            case SHADOW_BOLT -> (4.0F + prayerLevel * 0.13F) * scaling * hitShare;
            default -> 0.0F;
        };
        damage *= king.getSpellDamageMultiplier();
        if (damage <= 0.0F) return;

        // Thunderstorm and Blizzard are multi-hit AoE spells. Reset the player's short
        // post-hit immunity only for these scheduled strikes, matching PrayerManager's
        // per-impact handling so all telegraphed impacts can connect.
        if (ability == PrayerAbility.THUNDERSTORM || ability == PrayerAbility.BLIZZARD) {
            victim.damageCooldownTime = 0;
        }

        boolean hit = victim.hurtServer(serverLevel,
                victim.damageSources().indirectMagic(king, king), damage);
        if (!hit) return;

        switch (ability) {
            case FIREBALL -> {
                victim.igniteForSeconds(3.0F);
                serverLevel.sendParticles(ParticleTypes.FLAME,
                        victim.getX(), victim.getY() + victim.getBbHeight() * 0.5D, victim.getZ(),
                        12, 0.35D, 0.35D, 0.35D, 0.04D);
            }
            case SPARK -> serverLevel.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                    victim.getX(), victim.getY() + victim.getBbHeight() * 0.5D, victim.getZ(),
                    16, 0.35D, 0.45D, 0.35D, 0.08D);
            case ICE_SHARD -> {
                // Same debuff as the player's Prayer Ice Shard: 50 ticks of Slowness I.
                BuiltInRegistries.MOB_EFFECT.get(Identifier.parse("minecraft:slowness"))
                        .ifPresent(effect -> victim.addEffect(new MobEffectInstance(effect, 50, 1, false, true)));
                serverLevel.sendParticles(ParticleTypes.SNOWFLAKE,
                        victim.getX(), victim.getY() + victim.getBbHeight() * 0.5D, victim.getZ(),
                        18, 0.35D, 0.45D, 0.35D, 0.035D);
            }
            case SHADOW_BOLT -> {
                BuiltInRegistries.MOB_EFFECT.get(Identifier.parse("minecraft:slowness"))
                        .ifPresent(effect -> victim.addEffect(new MobEffectInstance(effect, 40, 1, false, true)));
                serverLevel.sendParticles(ParticleTypes.REVERSE_PORTAL,
                        victim.getX(), victim.getY() + victim.getBbHeight() * 0.5D, victim.getZ(),
                        18, 0.45D, 0.5D, 0.45D, 0.06D);
            }
            case THUNDERSTORM -> serverLevel.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                    victim.getX(), victim.getY() + victim.getBbHeight() * 0.5D, victim.getZ(),
                    20, 0.55D, 0.60D, 0.55D, 0.11D);
            case BLIZZARD -> {
                BuiltInRegistries.MOB_EFFECT.get(Identifier.parse("minecraft:slowness"))
                        .ifPresent(effect -> victim.addEffect(new MobEffectInstance(effect, 60, 1, false, true)));
                serverLevel.sendParticles(ParticleTypes.SNOWFLAKE,
                        victim.getX(), victim.getY() + victim.getBbHeight() * 0.5D, victim.getZ(),
                        24, 0.65D, 0.65D, 0.65D, 0.055D);
            }
            case METEOR -> {
                victim.igniteForSeconds(3.0F);
                serverLevel.sendParticles(ParticleTypes.FLAME,
                        victim.getX(), victim.getY() + 0.35D, victim.getZ(),
                        26, 0.70D, 0.45D, 0.70D, 0.08D);
                serverLevel.sendParticles(ParticleTypes.LAVA,
                        victim.getX(), victim.getY() + 0.25D, victim.getZ(),
                        5, 0.45D, 0.18D, 0.45D, 0.02D);
            }
            default -> { }
        }
    }

    private void updateClientAnimations() {
        if (this.isDeadOrDying()) {
            this.sittingIdleAnimationState.stop();
            this.awakeningAnimationState.stop();
            this.idleAnimationState.stop();
            this.walkAnimationState.stop();
            this.attackAnimationState.stop();

            if (!this.deathAnimationState.isStarted()) {
                int serverDeathTicks = this.entityData.get(DATA_DEATH_TICKS);
                int startTick = serverDeathTicks > 1
                        ? Math.max(0, this.tickCount - serverDeathTicks)
                        : this.tickCount;
                this.deathAnimationState.start(startTick);
            }
            return;
        }

        int state = getKingState();
        if (state == STATE_SITTING) {
            this.awakeningAnimationState.stop();
            this.idleAnimationState.stop();
            this.walkAnimationState.stop();
            this.sittingIdleAnimationState.startIfStopped(this.tickCount);
            return;
        }

        if (state == STATE_AWAKENING) {
            this.sittingIdleAnimationState.stop();
            this.idleAnimationState.stop();
            this.walkAnimationState.stop();
            this.awakeningAnimationState.startIfStopped(this.tickCount);
            return;
        }

        // ACTIVE state
        this.sittingIdleAnimationState.stop();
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
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        if (this.isDeadOrDying()) {
            return false;
        }
        this.entityData.set(DATA_ATTACK_TICK, this.tickCount);
        boolean hurt = super.doHurtTarget(level, target);
        if (hurt) {
            this.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.1F, 0.75F);
            level.sendParticles(ParticleTypes.WITCH,
                    target.getX(), target.getY() + target.getBbHeight() * 0.5D, target.getZ(),
                    10, 0.35D, 0.35D, 0.35D, 0.05D);
        }
        return hurt;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (this.isDeadOrDying() || BossGolemExecution.isGolemDamage(source)) {
            return false;
        }
        int kingState = getKingState();
        if (kingState == STATE_SITTING || kingState == STATE_AWAKENING || kingState == STATE_ASCENDANT) {
            if (kingState == STATE_SITTING) triggerAwakening();
            // Untouchable from the awakening until he has landed in front of the challenger.
            if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurtServer(level, source, amount);
            return false;
        }
        return super.hurtServer(level, source, amount);
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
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
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("KingState", getKingState());
        output.putInt("AwakeningTicks", this.awakeningTicks);
        output.putBoolean("ThroneAnchorCaptured", this.throneAnchorCaptured);
        if (this.throneAnchorCaptured) {
            output.putDouble("ThroneX", this.throneX);
            output.putDouble("ThroneY", this.throneY);
            output.putDouble("ThroneZ", this.throneZ);
            output.putFloat("ThroneYaw", this.throneYaw);
            output.putFloat("ThronePitch", this.thronePitch);
        }
        output.putInt("NextRangedSpell", this.nextRangedSpellIndex);
        output.putInt("NextCorruptedSpell", this.nextCorruptedSpellIndex);
        output.putInt("RangedSpellCooldown", this.rangedSpellCooldownTicks);
        output.putInt("ThunderstormCooldown", this.thunderstormCooldownTicks);
        output.putInt("BlizzardCooldown", this.blizzardCooldownTicks);
        output.putInt("MeteorCooldown", this.meteorCooldownTicks);
        output.putInt("AbyssalDashCooldown", this.abyssalDashCooldownTicks);
        output.putInt("NoPlayersNearbyTicks", this.noPlayersNearbyTicks);
        output.putInt("DeathTicks", this.deathTime);
        output.putBoolean("KingRelicsDropped", this.kingRelicsDropped);
        output.putBoolean("PassagesRepaired", this.passagesRepaired);
        if (this.hasCastleOrigin) {
            output.putLong("CastleSeed", this.castleSeed);
            output.putIntArray("CastleCenter",
                    new int[]{this.castleCenter.getX(), this.castleCenter.getY(), this.castleCenter.getZ()});
        }
        this.throneHallSeal.save(output);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        this.throneHallSeal.load(input);
        int savedState = input.getIntOr("KingState", STATE_SITTING);
        setKingState(Math.max(STATE_SITTING, Math.min(STATE_ASCENDANT, savedState)));
        this.cineStarted = false;
        this.passagesRepaired = input.getBooleanOr("PassagesRepaired", false);
        int[] castle = input.getIntArray("CastleCenter").orElse(new int[0]);
        if (castle.length == 3) {
            this.castleCenter = new BlockPos(castle[0], castle[1], castle[2]);
            this.castleSeed = input.getLongOr("CastleSeed", 0L);
            this.hasCastleOrigin = true;
            this.castleOriginSearched = true;
        }
        this.awakeningTicks = Math.max(0, Math.min(AWAKENING_DURATION_TICKS,
                input.getIntOr("AwakeningTicks", 0)));
        this.throneAnchorCaptured = input.getBooleanOr("ThroneAnchorCaptured", false);
        if (this.throneAnchorCaptured) {
            this.throneX = input.getDoubleOr("ThroneX", this.getX());
            this.throneY = input.getDoubleOr("ThroneY", this.getY());
            this.throneZ = input.getDoubleOr("ThroneZ", this.getZ());
            this.throneYaw = input.getFloatOr("ThroneYaw", this.getYRot());
            this.thronePitch = input.getFloatOr("ThronePitch", this.getXRot());
        }
        this.nextRangedSpellIndex = Math.floorMod(
                input.getIntOr("NextRangedSpell", 0), RANGED_SPELL_ROTATION.length);
        this.nextCorruptedSpellIndex = Math.floorMod(
                input.getIntOr("NextCorruptedSpell", 0), CORRUPTED_SPELL_ROTATION.length);
        this.rangedSpellCooldownTicks = Math.max(0, input.getIntOr("RangedSpellCooldown", 0));
        this.thunderstormCooldownTicks = Math.max(0, input.getIntOr("ThunderstormCooldown", 0));
        this.blizzardCooldownTicks = Math.max(0, input.getIntOr("BlizzardCooldown", 0));
        this.meteorCooldownTicks = Math.max(0, input.getIntOr("MeteorCooldown", 0));
        this.abyssalDashCooldownTicks = Math.max(0, input.getIntOr("AbyssalDashCooldown", 0));
        this.lastAppliedCombatPhase = 0;
        this.noPlayersNearbyTicks = Math.max(0, Math.min(
                NO_PLAYERS_RESET_DELAY_TICKS, input.getIntOr("NoPlayersNearbyTicks", 0)));

        this.kingRelicsDropped = input.getBooleanOr("KingRelicsDropped", false);
        int savedDeathTicks = Math.max(0, Math.min(DEATH_DURATION_TICKS, input.getIntOr("DeathTicks", 0)));
        if (savedDeathTicks > 0 || this.isDeadOrDying()) {
            this.deathTime = Math.max(1, savedDeathTicks);
            this.deathSequenceStarted = true;
            this.entityData.set(DATA_DEATH_TICKS, this.deathTime);
            this.bossEvent.setVisible(false);
        }

        // Older builds forced NoAI and NoGravity on the throne entity during spawn.
        // Clear those persisted flags: the slumber goal already immobilizes the seated king,
        // while normal gravity lets him settle onto the throne cushion.
        this.setNoAi(false);
        this.setNoGravity(false);

        if (this.hasCustomName()) {
            this.bossEvent.setName(this.getDisplayName());
        }
    }

    @Override
    public void setCustomName(@Nullable Component name) {
        super.setCustomName(name);
        this.bossEvent.setName(this.getDisplayName());
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.WITHER_SKELETON_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.WITHER_SKELETON_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.WITHER_SKELETON_DEATH;
    }

    private static class ThroneSlumberGoal extends net.minecraft.world.entity.ai.goal.Goal {
        private final AbyssalFallenKingEntity king;

        ThroneSlumberGoal(AbyssalFallenKingEntity king) {
            this.king = king;
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.JUMP, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            return !this.king.isDeadOrDying() && !this.king.isActiveKing();
        }

        @Override
        public void tick() {
            this.king.getNavigation().stop();
        }
    }

    /**
     * Reuses MeleeAttackGoal's native path-following and target tracking while the King
     * remains outside melee reach. Spell casting itself is handled independently by
     * updateRangedSpellAttack(), allowing movement and ranged attacks to happen together.
     */
    private static class KingRangedSpellPursuitGoal extends MeleeAttackGoal {
        private final AbyssalFallenKingEntity king;

        KingRangedSpellPursuitGoal(AbyssalFallenKingEntity king, double speedModifier) {
            super(king, speedModifier, true);
            this.king = king;
        }

        private boolean hasRangedTarget() {
            if (this.king.isDeadOrDying()) {
                return false;
            }
            LivingEntity target = this.king.getTarget();
            if (!(target instanceof Player player) || !player.isAlive()
                    || player.isCreative() || player.isSpectator()) {
                return false;
            }

            double distanceSqr = this.king.distanceToSqr(player);
            return this.king.isActiveKing() && !this.king.isFlying()
                    && distanceSqr > RANGED_SPELL_MIN_RANGE * RANGED_SPELL_MIN_RANGE
                    && distanceSqr <= RANGED_SPELL_MAX_RANGE * RANGED_SPELL_MAX_RANGE;
        }

        @Override
        public boolean canUse() {
            return this.hasRangedTarget() && super.canUse();
        }

        @Override
        public boolean canContinueToUse() {
            return this.hasRangedTarget() && super.canContinueToUse();
        }

        @Override
        public void tick() {
            if (this.king.isAbyssalDashing()) {
                this.king.getNavigation().stop();
                LivingEntity target = this.king.getTarget();
                if (target != null) this.king.getLookControl().setLookAt(target, 45.0F, 45.0F);
                return;
            }
            super.tick();
        }

        @Override
        protected void checkAndPerformAttack(LivingEntity target) {
            // No melee strike from this goal; the separate melee goal takes over at 8 blocks.
        }
    }

    private static class KingMeleeAttackGoal extends MeleeAttackGoal {
        private final AbyssalFallenKingEntity king;

        KingMeleeAttackGoal(AbyssalFallenKingEntity king, double speedModifier, boolean followingTargetEvenIfNotSeen) {
            super(king, speedModifier, followingTargetEvenIfNotSeen);
            this.king = king;
        }

        @Override
        public boolean canUse() {
            LivingEntity target = this.king.getTarget();
            return this.king.isActiveKing() && target != null && !this.king.isFlying()
                    && !this.king.isTargetAboveHead(target)
                    && this.king.distanceToSqr(target) <= RANGED_SPELL_MIN_RANGE * RANGED_SPELL_MIN_RANGE
                    && super.canUse();
        }

        @Override
        public boolean canContinueToUse() {
            LivingEntity target = this.king.getTarget();
            return this.king.isActiveKing() && target != null && !this.king.isFlying()
                    && !this.king.isTargetAboveHead(target)
                    && this.king.distanceToSqr(target) <= RANGED_SPELL_MIN_RANGE * RANGED_SPELL_MIN_RANGE
                    && super.canContinueToUse();
        }

        @Override
        public void stop() {
            super.stop();
            this.king.getNavigation().stop();
        }

        @Override
        public void tick() {
            if (this.king.isAbyssalDashing()) {
                this.king.getNavigation().stop();
                LivingEntity target = this.king.getTarget();
                if (target != null) this.king.getLookControl().setLookAt(target, 45.0F, 45.0F);
                return;
            }
            super.tick();
        }

        @Override
        protected void checkAndPerformAttack(LivingEntity target) {
            if (this.canPerformAttack(target)) {
                this.resetAttackCooldown();
                this.king.doHurtTarget(getServerLevel(this.king), target);
            }
        }
    }
}
