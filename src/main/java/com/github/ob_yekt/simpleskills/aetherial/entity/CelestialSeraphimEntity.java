package com.github.ob_yekt.simpleskills.aetherial.entity;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.github.ob_yekt.simpleskills.aetherial.AetherialMobs;
import com.github.ob_yekt.simpleskills.aetherial.AetherialWorldgen;
import com.github.ob_yekt.simpleskills.aetherial.SeraphimArenaManager;
import com.github.ob_yekt.simpleskills.managers.DatabaseManager;
import com.github.ob_yekt.simpleskills.prayer.PrayerAbility;
import com.github.ob_yekt.simpleskills.prayer.PrayerLighting;
import com.github.ob_yekt.simpleskills.prayer.PrayerLightingBlocks;
import com.github.ob_yekt.simpleskills.prayer.PrayerManager;
import com.github.ob_yekt.simpleskills.prayer.PrayerVisualEffects;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.particles.ColorParticleOption;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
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
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Vector3f;

/**
 * Celestial Seraphim (Ophanim) — Colossal Sky Sanctuary Boss.
 *
 * Proportions (blocks):
 * - Total wingspan: 30-32 blocks (6 Seraphic wings)
 * - Total height: 24 blocks (core centered at y + 12.0)
 * - Outer Ring: 15b diameter (R=7.5), Middle Ring: 12b (R=6.0), Inner Ring: 9b (R=4.5)
 * - Ring Eyes: 8 active 1.2x1.2 weakpoint eyes on the rotating rings
 * - Radiant Core: 3x3x3 central vulnerable cube
 * - Solar Halo: 9b diameter floating 2b above the outer ring
 *
 * Fight structure (telegraph -> react -> punish, escalating every phase):
 * - Intro (5s, invulnerable): descends from the sky, rings assemble, wings burst open.
 * - Phase 1 (100%-66%): Omniscient Gaze — extinguish ring eyes to expose the Radiant Core; eye beams,
 *   elemental barrage, prismatic starfall and spin lasers.
 * - Phase shift (invulnerable): column of light, eyes reignite, ground nova to jump over.
 * - Phase 2 (66%-33%): Judgment of the Heavens — updrafts, sweeping pillars, Seraphic Dive (lane telegraph,
 *   dash, grounded punish window) and the Astrolabe signature (core interrupt -> stun).
 * - Phase 3 (33%-0%): Supernova — faster rings and shorter cooldowns, chained dives, rotating Judgment Cross.
 * - Final Light (12%, once): break 5 eyes to topple the boss, or shelter inside a sanctuary sigil.
 * HP is gated at each threshold so no phase transition can be skipped.
 * - Death Cinematic (6.0s / 120 ticks): 4 distinct stages culminating in harmless shockwave & heavenly ascension.
 */
public class CelestialSeraphimEntity extends Monster {
    public static final int STATE_IDLE = 0;
    public static final int STATE_EYE_BEAMS = 1;
    public static final int STATE_ELEMENTAL_BARRAGE = 2;
    public static final int STATE_ASTROLABE_CHARGE = 3; // 3.5s (70 ticks) — Core exposed underneath for Critical Interruption!
    public static final int STATE_ASTROLABE_FIRE = 4;   // 4.0s (80 ticks) — Spiral Pillars + Final Solar Climax + Ground Ring!
    public static final int STATE_STUNNED = 5;          // 4.0s (80 ticks) — Dropped near arena floor after critical interruption!
    public static final int STATE_DYING = 6;            // 6.0s (120 ticks) — 4-stage heavenly death cinematic!
    public static final int STATE_SPIN_EYE_LASERS = 7;  // Every 20s (400t): spins rapidly shooting lasers from all intact eyes!
    public static final int STATE_SWEEPING_PILLARS = 8; // Every 25s (500t): wall of light pillars sweeps across the arena!
    public static final int STATE_PRISMATIC_STARFALL = 9; // Rainbow arcs + falling celestial stars!
    public static final int STATE_INTRO = 10;           // Descends from the sky, rings assemble, wings burst (invulnerable)
    public static final int STATE_PHASE_SHIFT = 11;     // Invulnerable transition: column of light + ground nova
    public static final int STATE_SERAPHIC_DIVE = 12;   // Telegraphed lane -> dash across the arena -> grounded punish window
    public static final int STATE_JUDGMENT_CROSS = 13;  // Phase III: 4 rotating ground lasers (jump over them!)
    public static final int STATE_FINAL_LIGHT = 14;     // Desperation: break the eyes or hide in a sanctuary sigil

    // Fight structure: Phase I (100-66%) -> Phase II (66-33%) -> Phase III (33-0%) + one Final Light at 12%
    public static final float PHASE_TWO_RATIO = 0.66F;
    public static final float PHASE_THREE_RATIO = 0.33F;
    public static final float FINAL_LIGHT_RATIO = 0.12F;

    public static final int INTRO_TICKS = 100;
    public static final int INTRO_BURST_TICK = 62;
    public static final int PHASE_SHIFT_TICKS = 72;
    public static final int PHASE_SHIFT_NOVA_TICK = 44;
    public static final int DIVE_DASH_TICKS = 14;
    public static final int DIVE_RECOVER_TICKS = 44;
    public static final int JUDGMENT_TICKS = 150;
    public static final int JUDGMENT_WARN_TICKS = 26;
    public static final int JUDGMENT_ARMS = 4;
    public static final int FINAL_LIGHT_TICKS = 170;
    public static final int FINAL_LIGHT_SIGILS = 3;
    public static final double FINAL_LIGHT_SIGIL_R = 4.5D;

    public static final int ASTROLABE_CHARGE_TICKS = 70; // 3.5s
    public static final int ASTROLABE_FIRE_TICKS = 80;   // 4.0s
    public static final int SPIN_LASER_TICKS = 66;
    public static final int SWEEPING_PILLARS_TICKS = 128; // 4 alternating directional waves (32t each!)
    public static final int PRISMATIC_STARFALL_TICKS = 74;
    public static final int STUN_TICKS = 80;             // 4.0s
    public static final int DEATH_TICKS = 120;           // 6.0s
    public static final int EYE_COUNT = 8;
    public static final double CORE_LOCAL_Y = 12.0D;

    // Exact ring radii in world blocks (15b, 12b, 9b diameters)
    public static final double OUTER_RING_R = 7.5D;
    public static final double MIDDLE_RING_R = 6.0D;
    public static final double INNER_RING_R = 4.5D;

    public static final EntityType<CelestialSeraphimEntity> TYPE = registerType();

    private static final EntityDataAccessor<Integer> DATA_BOSS_STATE =
            SynchedEntityData.defineId(CelestialSeraphimEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_STATE_TICK =
            SynchedEntityData.defineId(CelestialSeraphimEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_PHASE =
            SynchedEntityData.defineId(CelestialSeraphimEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_ACTIVE_EYES =
            SynchedEntityData.defineId(CelestialSeraphimEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_CORE_EXPOSED =
            SynchedEntityData.defineId(CelestialSeraphimEntity.class, EntityDataSerializers.BOOLEAN);
    /** Synced so clients can also refuse building inside the sky arena (no ghost blocks). */
    private static final EntityDataAccessor<Boolean> DATA_SKY_ARENA =
            SynchedEntityData.defineId(CelestialSeraphimEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Float> DATA_ARENA_FLOOR_Y =
            SynchedEntityData.defineId(CelestialSeraphimEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_ATTACK_PARAM =
            SynchedEntityData.defineId(CelestialSeraphimEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<org.joml.Vector3fc> DATA_ARENA_CENTER =
            SynchedEntityData.defineId(CelestialSeraphimEntity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<org.joml.Vector3fc> DATA_STAR_CENTER =
            SynchedEntityData.defineId(CelestialSeraphimEntity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<org.joml.Vector3fc> DATA_DIVE_START =
            SynchedEntityData.defineId(CelestialSeraphimEntity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<org.joml.Vector3fc> DATA_DIVE_END =
            SynchedEntityData.defineId(CelestialSeraphimEntity.class, EntityDataSerializers.VECTOR3);

    private BlockPos arenaAnchor;
    private boolean introDone = false;
    private boolean finalLightUsed = false;
    private int stunDuration = STUN_TICKS;
    private int diveChainsLeft = 0;
    private int judgmentTimer = 0;
    private int repositionTimer = 60;
    private int burstTicks = 0;
    private double orbitOffset = 0.0D;
    private Vec3 dashFrom = Vec3.ZERO;
    private boolean hasSkyArena = false;
    private int ticksSinceLastAttack = 0;
    private SeraphimPartEntity corePart;
    private final SeraphimPartEntity[] eyeParts = new SeraphimPartEntity[EYE_COUNT];
    private int coreExposedTimer = 0;
    private int attackCooldown = 25;
    private int spinLaserTimer = 280;      // First spin eye-laser shortly after start, then every 20s (400 ticks)
    private int sweepingPillarTimer = 380; // Sweeping light pillars every 25s (500 ticks)
    private int sweepAxisFlip = 0;
    private int attackCycle = 0;
    private boolean rewardsGranted = false;

    // Sacred fire patches left by Astrolabe spiral pillars (no block griefing!)
    private final List<SacredFirePatch> firePatches = new ArrayList<>();

    private static EntityType<CelestialSeraphimEntity> registerType() {
        Identifier id = Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "celestial_seraphim");
        EntityType<CelestialSeraphimEntity> type = Registry.register(
                BuiltInRegistries.ENTITY_TYPE,
                id,
                EntityType.Builder.<CelestialSeraphimEntity>of(CelestialSeraphimEntity::new, MobCategory.MONSTER)
                        .sized(3.4F, 4.0F)
                        .clientTrackingRange(128)
                        .updateInterval(1)
                        .noLootTable()
                        .build(ResourceKey.create(Registries.ENTITY_TYPE, id))
        );
        FabricDefaultAttributeRegistry.register(type, createAttributes());
        return type;
    }

    public static void register() { /* Force static registration before registries freeze. */ }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 1400.0D)
                .add(Attributes.ATTACK_DAMAGE, 28.0D)
                .add(Attributes.ARMOR, 10.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.30D)
                .add(Attributes.FLYING_SPEED, 0.42D)
                .add(Attributes.FOLLOW_RANGE, 128.0D);
    }

    public CelestialSeraphimEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.setNoGravity(true);
        this.noPhysics = true;
        this.xpReward = 450;
        this.setPersistenceRequired();
    }

    public void setArenaAnchor(BlockPos anchor) {
        this.arenaAnchor = anchor;
        entityData.set(DATA_ARENA_FLOOR_Y, (float) anchor.getY());
        entityData.set(DATA_ARENA_CENTER, new Vector3f(anchor.getX() + 0.5F, (float) anchor.getY(), anchor.getZ() + 0.5F));
    }

    public void setSkyArena(BlockPos anchor) {
        this.hasSkyArena = true;
        entityData.set(DATA_SKY_ARENA, true);
        setArenaAnchor(anchor);
    }

    public BlockPos getArenaAnchor() { return arenaAnchor; }
    public boolean hasSkyArena() { return level().isClientSide() ? entityData.get(DATA_SKY_ARENA) : hasSkyArena; }
    public int getTicksSinceLastAttack() { return ticksSinceLastAttack; }

    private void markAttackedPlayer() {
        this.ticksSinceLastAttack = 0;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("HasSkyArena", hasSkyArena);
        output.putBoolean("IntroDone", introDone);
        output.putBoolean("FinalLightUsed", finalLightUsed);
        output.putInt("BossPhase", phase());
        if (arenaAnchor != null) {
            output.putInt("ArenaX", arenaAnchor.getX());
            output.putInt("ArenaY", arenaAnchor.getY());
            output.putInt("ArenaZ", arenaAnchor.getZ());
        }
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        this.hasSkyArena = input.getBooleanOr("HasSkyArena", false);
        entityData.set(DATA_SKY_ARENA, hasSkyArena);
        this.introDone = input.getBooleanOr("IntroDone", true);
        this.finalLightUsed = input.getBooleanOr("FinalLightUsed", false);
        entityData.set(DATA_PHASE, Mth.clamp(input.getIntOr("BossPhase", 1), 1, 3));
        int ax = input.getIntOr("ArenaX", Integer.MIN_VALUE);
        if (ax != Integer.MIN_VALUE) {
            int ay = input.getIntOr("ArenaY", AetherialWorldgen.BOSS_ARENA_FLOOR_Y);
            int az = input.getIntOr("ArenaZ", 0);
            setArenaAnchor(new BlockPos(ax, ay, az));
        }
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_BOSS_STATE, STATE_IDLE)
                .define(DATA_STATE_TICK, 0)
                .define(DATA_PHASE, 1)
                .define(DATA_ACTIVE_EYES, 0xFF) // All 8 eyes lit
                .define(DATA_CORE_EXPOSED, false)
                .define(DATA_SKY_ARENA, false)
                .define(DATA_ARENA_FLOOR_Y, (float) AetherialWorldgen.BOSS_ARENA_FLOOR_Y)
                .define(DATA_ATTACK_PARAM, 0)
                .define(DATA_ARENA_CENTER, new Vector3f(0.0F, (float) AetherialWorldgen.BOSS_ARENA_FLOOR_Y, 0.0F))
                .define(DATA_STAR_CENTER, new Vector3f(0.0F, (float) AetherialWorldgen.BOSS_ARENA_FLOOR_Y, 0.0F))
                .define(DATA_DIVE_START, new Vector3f(0.0F, (float) AetherialWorldgen.BOSS_ARENA_FLOOR_Y, 0.0F))
                .define(DATA_DIVE_END, new Vector3f(0.0F, (float) AetherialWorldgen.BOSS_ARENA_FLOOR_Y, 0.0F));
    }

    public int bossState() { return entityData.get(DATA_BOSS_STATE); }
    public int stateTick() { return entityData.get(DATA_STATE_TICK); }
    public int phase() { return entityData.get(DATA_PHASE); }
    public int activeEyesMask() { return entityData.get(DATA_ACTIVE_EYES); }
    public boolean isCoreExposed() { return entityData.get(DATA_CORE_EXPOSED); }
    public float arenaFloorY() { return entityData.get(DATA_ARENA_FLOOR_Y); }
    public int attackParam() { return entityData.get(DATA_ATTACK_PARAM); }
    public Vec3 arenaCenter() {
        var v = entityData.get(DATA_ARENA_CENTER);
        return new Vec3(v.x(), v.y(), v.z());
    }
    public Vec3 starCenter() {
        var v = entityData.get(DATA_STAR_CENTER);
        return new Vec3(v.x(), v.y(), v.z());
    }
    public Vec3 diveStart() {
        var v = entityData.get(DATA_DIVE_START);
        return new Vec3(v.x(), v.y(), v.z());
    }
    public Vec3 diveEnd() {
        var v = entityData.get(DATA_DIVE_END);
        return new Vec3(v.x(), v.y(), v.z());
    }
    public boolean isDyingCinematic() { return bossState() == STATE_DYING; }
    /** Intro and phase transitions are cinematic beats: the boss cannot be damaged during them. */
    public boolean isInvulnerableBeat() {
        int st = bossState();
        return st == STATE_INTRO || st == STATE_PHASE_SHIFT;
    }

    /** Telegraph length of the Seraphic Dive lane (shorter in Phase III). Shared by server and renderer. */
    public static int diveTelegraphTicks(int phase) {
        return phase >= 3 ? 18 : 26;
    }

    /** Rotation of the Judgment Cross arms: accelerates, then reverses direction halfway through. */
    public static double judgmentAngle(int param, float t) {
        double dir = (param & 1) == 0 ? 1.0D : -1.0D;
        double active = Math.max(0.0D, t - JUDGMENT_WARN_TICKS);
        double half = (JUDGMENT_TICKS - JUDGMENT_WARN_TICKS) * 0.5D;
        double speed = 0.030D;
        double a = active <= half
                ? active * active / half * speed * 0.5D + active * speed * 0.5D
                : half * speed - (active - half) * speed * 1.2D;
        return (Math.floorMod(param, 628) / 100.0D) + dir * a;
    }

    /** Ground position of Final Light sanctuary sigil i (players inside are spared by the Supernova). */
    public static Vec3 finalLightSigilPos(Vec3 arenaCenter, int seed, int i) {
        long h = AetherialWorldgen.mix64(seed * 0x9E3779B97F4A7C15L ^ (i * 0x632BE59BD9B4E019L));
        double ang = (Math.floorMod(seed, 360) * Math.PI / 180.0D) + i * (Math.PI * 2.0D / FINAL_LIGHT_SIGILS);
        double rad = 20.0D + (Long.remainderUnsigned(h, 10000L) / 10000.0D) * 16.0D;
        return new Vec3(arenaCenter.x + Math.cos(ang) * rad, arenaCenter.y, arenaCenter.z + Math.sin(ang) * rad);
    }

    /**
     * The visible body (core, rings) floats {@link #CORE_LOCAL_Y} blocks above the entity position, so the
     * hitbox is centered there too. Otherwise anything that looks for living entities (Prayer spells, area
     * damage, arrows that test the main box) only ever found an invisible box under the boss.
     */
    @Override
    protected AABB makeBoundingBox(Vec3 pos) {
        AABB base = super.makeBoundingBox(pos);
        return base.move(0.0D, CORE_LOCAL_Y - base.getYsize() * 0.5D, 0.0D);
    }

    public Vec3 coreWorldPos() {
        return new Vec3(getX(), getY() + CORE_LOCAL_Y, getZ());
    }

    /** Deterministic ring rotation angles shared by server hitboxes and client 3D renderer! */
    public static void computeRingEulerAngles(int bossState, int stateTick, int phase, float time,
                                              float[] outOuter, float[] outMid, float[] outInner) {
        float speed = phase >= 3 ? 2.0F : (phase >= 2 ? 1.55F : 1.0F);
        if (bossState == STATE_FINAL_LIGHT) speed = 0.55F; // Slows down so the eyes can be targeted
        if (bossState == STATE_SPIN_EYE_LASERS || bossState == STATE_PHASE_SHIFT) {
            // Spins rapidly while firing lasers from every intact eye!
            float spinBoost = bossState == STATE_PHASE_SHIFT
                    ? stateTick * 0.22F * Mth.sin(Mth.clamp(stateTick / (float) PHASE_SHIFT_TICKS, 0.0F, 1.0F) * Mth.PI)
                    : stateTick * 0.14F;
            outOuter[0] = 0.18F * Mth.sin(spinBoost * 0.6F);
            outOuter[1] = time * 0.031F + spinBoost * 1.35F;
            outOuter[2] = 0.22F * Mth.cos(spinBoost * 0.5F);

            outMid[0] = -0.25F * Mth.cos(spinBoost * 0.7F);
            outMid[1] = -time * 0.022F - spinBoost * 1.65F;
            outMid[2] = 0.18F * Mth.sin(spinBoost * 0.6F);

            outInner[0] = 0.28F * Mth.sin(spinBoost * 0.8F);
            outInner[1] = time * 0.048F + spinBoost * 2.05F;
            outInner[2] = -0.20F * Mth.cos(spinBoost * 0.7F);
            return;
        }
        // Target free-spinning independent axes
        float oX = time * 0.024F * speed;
        float oY = time * 0.031F * speed;
        float oZ = Mth.sin(time * 0.019F) * 0.45F;

        float mX = -time * 0.036F * speed + 0.85F;
        float mY = time * 0.022F * speed;
        float mZ = time * 0.028F * speed;

        float iX = time * 0.044F * speed - 0.65F;
        float iY = -time * 0.048F * speed;
        float iZ = Mth.cos(time * 0.025F) * 0.72F;

        if (bossState == STATE_ASTROLABE_CHARGE || bossState == STATE_ASTROLABE_FIRE) {
            float align = bossState == STATE_ASTROLABE_FIRE ? 1.0F
                    : Mth.clamp(stateTick / 42.0F, 0.0F, 1.0F);
            align = align * align * (3.0F - 2.0F * align);
            float spinProj = bossState == STATE_ASTROLABE_FIRE ? stateTick * 0.032F : stateTick * 0.010F;
            // All three rings lock flat into the horizontal XZ plane (xRot=0, zRot=0) like an Astrolabe!
            outOuter[0] = Mth.lerp(align, oX, 0.0F);
            outOuter[1] = Mth.lerp(align, oY, spinProj);
            outOuter[2] = Mth.lerp(align, oZ, 0.0F);

            outMid[0] = Mth.lerp(align, mX, 0.0F);
            outMid[1] = Mth.lerp(align, mY, -spinProj * 1.15F);
            outMid[2] = Mth.lerp(align, mZ, 0.0F);

            outInner[0] = Mth.lerp(align, iX, 0.0F);
            outInner[1] = Mth.lerp(align, iY, spinProj * 1.35F);
            outInner[2] = Mth.lerp(align, iZ, 0.0F);
            return;
        }

        if (bossState == STATE_STUNNED) {
            outOuter[0] = 0.25F; outOuter[1] = oY * 0.15F; outOuter[2] = 0.18F;
            outMid[0] = -0.35F;  outMid[1] = mY * 0.15F;   outMid[2] = -0.22F;
            outInner[0] = 0.15F; outInner[1] = iY * 0.15F; outInner[2] = -0.30F;
            return;
        }

        if (bossState == STATE_DYING) {
            if (stateTick <= 10) {
                // Stage 1 hitstop freeze
                float frozen = time - stateTick;
                outOuter[0] = frozen * 0.024F; outOuter[1] = frozen * 0.031F; outOuter[2] = 0.25F;
                outMid[0] = -frozen * 0.036F;  outMid[1] = frozen * 0.022F;   outMid[2] = -0.35F;
                outInner[0] = frozen * 0.044F; outInner[1] = -frozen * 0.048F; outInner[2] = 0.45F;
                return;
            }
            float drift = Mth.clamp((stateTick - 30.0F) / 40.0F, 0.0F, 1.0F);
            outOuter[0] = oX * 0.35F + drift * 0.95F;  outOuter[1] = oY * 0.4F;  outOuter[2] = drift * 0.65F;
            outMid[0] = mX * 0.35F - drift * 1.15F;    outMid[1] = mY * 0.4F;    outMid[2] = -drift * 0.85F;
            outInner[0] = iX * 0.35F + drift * 1.35F;  outInner[1] = iY * 0.4F;  outInner[2] = drift * 0.50F;
            return;
        }

        outOuter[0] = oX; outOuter[1] = oY; outOuter[2] = oZ;
        outMid[0] = mX;   outMid[1] = mY;   outMid[2] = mZ;
        outInner[0] = iX; outInner[1] = iY; outInner[2] = iZ;
    }

    /** World position of eye index 0..7 on the 3 rotating rings (3 outer, 3 middle, 2 inner). */
    public Vec3 computeEyeWorldPos(int eyeIdx, float time) {
        float[] o = new float[3], m = new float[3], inn = new float[3];
        computeRingEulerAngles(bossState(), stateTick(), phase(), time, o, m, inn);

        double radius;
        double localAngle;
        float[] euler;
        if (eyeIdx < 3) {
            radius = OUTER_RING_R;
            localAngle = eyeIdx * (Math.PI * 2.0D / 3.0D);
            euler = o;
        } else if (eyeIdx < 6) {
            radius = MIDDLE_RING_R;
            localAngle = (eyeIdx - 3) * (Math.PI * 2.0D / 3.0D) + Math.PI / 3.0D;
            euler = m;
        } else {
            radius = INNER_RING_R;
            localAngle = (eyeIdx - 6) * Math.PI + Math.PI * 0.5D;
            euler = inn;
        }

        Vector3f local = new Vector3f(
                (float) (Math.cos(localAngle) * radius),
                0.0F,
                (float) (Math.sin(localAngle) * radius)
        );
        Matrix3f rot = new Matrix3f().rotationYXZ(euler[1], euler[0], euler[2]);
        rot.transform(local);
        return coreWorldPos().add(local.x, local.y, local.z);
    }

    @Override
    public void tick() {
        super.tick();
        this.fallDistance = 0.0F;
        if (arenaAnchor == null) {
            // Find the REAL ground/floor below the boss (works for both Altar Sky Arena & Spawn Egg!)
            int groundY = findGroundYBelow(blockPosition());
            setArenaAnchor(new BlockPos(getBlockX(), groundY, getBlockZ()));
        }

        if (level().isClientSide()) {
            tickClientParticles();
            return;
        }
        if (!(level() instanceof ServerLevel server)) return;

        if (hasSkyArena && arenaAnchor != null) {
            SeraphimArenaManager.ensureTracked(server, this, arenaAnchor);
        }

        if (bossState() == STATE_DYING) {
            tickDeathCinematic(server);
            return;
        }

        if (!introDone) {
            introDone = true;
            setBossState(STATE_INTRO);
            markAttackedPlayer();
            server.playSound(null, blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 2.6F, 0.55F);
            server.playSound(null, blockPosition(), SoundEvents.END_PORTAL_SPAWN, SoundSource.HOSTILE, 1.6F, 1.4F);
        }

        ticksSinceLastAttack++;
        if (hasSkyArena && ticksSinceLastAttack >= SeraphimArenaManager.INACTIVITY_TIMEOUT_TICKS) {
            SeraphimArenaManager.despawnAndClear(server, this);
            return;
        }

        // Actively detect and face nearest valid targetable player
        List<ServerPlayer> detectedPlayers = arenaPlayers(server);
        ServerPlayer primaryTarget = findNearestPlayer(detectedPlayers);
        this.setTarget(primaryTarget);
        if (primaryTarget != null) {
            faceTarget(primaryTarget);
        }

        ensureSubParts(server);
        updateSubPartPositions();

        // Phase gates: HP is clamped at each threshold (see applyBossDamage) so no phase can be skipped
        if (!isInvulnerableBeat()) {
            float max = getMaxHealth();
            if (phase() == 1 && getHealth() <= max * PHASE_TWO_RATIO + 0.01F) {
                startPhaseShift(server, 2);
            } else if (phase() == 2 && getHealth() <= max * PHASE_THREE_RATIO + 0.01F) {
                startPhaseShift(server, 3);
            } else if (phase() >= 3 && !finalLightUsed && getHealth() <= max * FINAL_LIGHT_RATIO
                    && bossState() != STATE_STUNNED) {
                startFinalLight(server);
            }
        }
        if (judgmentTimer > 0) judgmentTimer--;
        if (burstTicks > 0) burstTicks--;
        if (repositionTimer > 0) repositionTimer--;

        // Core exposed timer
        if (coreExposedTimer > 0) {
            coreExposedTimer--;
            if (coreExposedTimer == 0) {
                entityData.set(DATA_CORE_EXPOSED, false);
                entityData.set(DATA_ACTIVE_EYES, 0xFF); // Regenerate all 8 ring eyes
                server.playSound(null, blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.HOSTILE, 1.6F, 1.35F);
            }
        }

        // Phase 2 continuous updraft wind currents across the 150x150 sky arena
        if (phase() >= 2) {
            tickPhaseTwoUpdrafts(server);
        }
        tickSacredFirePatches(server);

        if (attackCooldown > 0) attackCooldown--;
        if (spinLaserTimer > 0) spinLaserTimer--;
        if (sweepingPillarTimer > 0) sweepingPillarTimer--;
        int st = bossState();
        int t = stateTick() + 1;
        entityData.set(DATA_STATE_TICK, t);

        switch (st) {
            case STATE_IDLE -> tickIdle(server);
            case STATE_EYE_BEAMS -> tickEyeBeams(server, t);
            case STATE_ELEMENTAL_BARRAGE -> tickElementalBarrage(server, t);
            case STATE_ASTROLABE_CHARGE -> tickAstrolabeCharge(server, t);
            case STATE_ASTROLABE_FIRE -> tickAstrolabeFire(server, t);
            case STATE_STUNNED -> tickStunned(server, t);
            case STATE_SPIN_EYE_LASERS -> tickSpinEyeLasers(server, t);
            case STATE_SWEEPING_PILLARS -> tickSweepingPillars(server, t);
            case STATE_PRISMATIC_STARFALL -> tickPrismaticStarfall(server, t);
            case STATE_INTRO -> tickIntro(server, t);
            case STATE_PHASE_SHIFT -> tickPhaseShift(server, t);
            case STATE_SERAPHIC_DIVE -> tickSeraphicDive(server, t);
            case STATE_JUDGMENT_CROSS -> tickJudgmentCross(server, t);
            case STATE_FINAL_LIGHT -> tickFinalLight(server, t);
            default -> setBossState(STATE_IDLE);
        }

        PrayerLighting.updatePoint(getUUID(), server, PrayerLightingBlocks.ANGELIC_LASER, 15, coreWorldPos(), tickCount);
    }

    private void ensureSubParts(ServerLevel server) {
        if (corePart == null || corePart.isRemoved()) {
            corePart = new SeraphimPartEntity(SeraphimPartEntity.CORE_TYPE, server, this, -1);
            server.addFreshEntity(corePart);
        }
        for (int i = 0; i < EYE_COUNT; i++) {
            if (eyeParts[i] == null || eyeParts[i].isRemoved()) {
                eyeParts[i] = new SeraphimPartEntity(SeraphimPartEntity.EYE_TYPE, server, this, i);
                server.addFreshEntity(eyeParts[i]);
            }
        }
    }

    private void updateSubPartPositions() {
        Vec3 c = coreWorldPos();
        if (corePart != null && !corePart.isRemoved()) {
            corePart.setPos(c.x, c.y - 1.6D, c.z);
        }
        for (int i = 0; i < EYE_COUNT; i++) {
            SeraphimPartEntity part = eyeParts[i];
            if (part != null && !part.isRemoved()) {
                Vec3 ep = computeEyeWorldPos(i, tickCount);
                part.setPos(ep.x, ep.y - 0.65D, ep.z);
            }
        }
    }

    /** True if a spell or projectile should stop on this part: the core, or an eye that is still lit. */
    public boolean isPartSolid(int partIndex) {
        return partIndex < 0 || (partIndex < EYE_COUNT && (activeEyesMask() & (1 << partIndex)) != 0);
    }

    /**
     * Damage that knows where it landed (Prayer spells, their projectiles): a point on a lit eye breaks
     * that eye, anything else hits the core. Plain hurtServer always counts as a core hit.
     */
    public boolean hurtAtPoint(ServerLevel server, DamageSource source, float amount, Vec3 point) {
        if (point != null) {
            SeraphimPartEntity best = null;
            double bestDist = Double.MAX_VALUE;
            for (int i = 0; i < EYE_COUNT; i++) {
                SeraphimPartEntity part = eyeParts[i];
                if (part == null || part.isRemoved() || !isPartSolid(i)) continue;
                AABB box = part.getBoundingBox().inflate(0.45D);
                if (!box.contains(point)) continue;
                double d = box.getCenter().distanceToSqr(point);
                if (d < bestDist) { bestDist = d; best = part; }
            }
            if (best != null) return onPartHit(server, best.partIndex(), source, amount, best.position());
        }
        return onPartHit(server, -1, source, amount, point != null ? point : coreWorldPos());
    }

    /** Routes hits on either the 3x3x3 Radiant Core (-1) or an active 1.2x1.2 Ring Eye (0..7). */
    public boolean onPartHit(ServerLevel server, int partIndex, DamageSource source, float amount, Vec3 hitPos) {
        if (isDyingCinematic()) return false;
        if (source.getEntity() instanceof ServerPlayer attacker && !attacker.isCreative() && !attacker.isSpectator()) {
            markAttackedPlayer();
        }
        if (isInvulnerableBeat()) {
            // Cinematic beat: a radiant ward deflects everything
            server.playSound(null, BlockPos.containing(hitPos), SoundEvents.SHIELD_BLOCK.value(), SoundSource.HOSTILE, 1.2F, 1.7F);
            server.sendParticles(ParticleTypes.END_ROD, hitPos.x, hitPos.y + 0.6, hitPos.z, 6, 0.3, 0.3, 0.3, 0.06);
            return false;
        }

        // 1. Hitting one of the 8 Ring Eyes (1.2x1.2 hitbox)
        if (partIndex >= 0 && partIndex < EYE_COUNT) {
            int mask = activeEyesMask();
            int bit = 1 << partIndex;
            if ((mask & bit) != 0) {
                int newMask = mask & ~bit;
                entityData.set(DATA_ACTIVE_EYES, newMask);
                server.playSound(null, BlockPos.containing(hitPos), SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 1.3F, 1.45F);
                server.playSound(null, BlockPos.containing(hitPos), SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.HOSTILE, 1.2F, 1.65F);
                server.sendParticles(ParticleTypes.END_ROD, hitPos.x, hitPos.y + 0.6, hitPos.z, 14, 0.4, 0.4, 0.4, 0.14);
                server.sendParticles(ColorParticleOption.create(ParticleTypes.FLASH, 0xFF8FD3E8), hitPos.x, hitPos.y + 0.6, hitPos.z, 1, 0, 0, 0, 0);

                int remaining = Integer.bitCount(newMask);
                // Final Light counterplay: shattering 5 of the 8 eyes breaks the Supernova and topples the boss
                if (bossState() == STATE_FINAL_LIGHT) {
                    if (remaining <= 3) breakFinalLight(server);
                    return applyBossDamage(server, source, Math.max(amount, 26.0F));
                }
                // Count extinguished eyes: extinguishing 4+ eyes exposes the Radiant Core!
                if (remaining <= 4 && !isCoreExposed()) {
                    entityData.set(DATA_CORE_EXPOSED, true);
                    coreExposedTimer = 150; // 7.5 seconds of full Core exposure!
                    server.playSound(null, blockPosition(), SoundEvents.BELL_RESONATE, SoundSource.HOSTILE, 1.8F, 1.25F);
                    broadcastToArena(server, "message.simpleskills.seraphim.core_exposed", ChatFormatting.YELLOW);
                }
                return applyBossDamage(server, source, Math.max(amount, 26.0F));
            }
            return false;
        }

        // 2. Hitting the 3x3x3 Radiant Core!
        // COUNTERPLAY: Landing a hit on the exposed Core during Astrolabe Charge interrupts & stuns the boss!
        if (bossState() == STATE_ASTROLABE_CHARGE) {
            server.playSound(null, BlockPos.containing(hitPos), SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 2.0F, 0.75F);
            server.playSound(null, BlockPos.containing(hitPos), SoundEvents.BELL_RESONATE, SoundSource.HOSTILE, 2.0F, 0.85F);
            server.playSound(null, BlockPos.containing(hitPos), SoundEvents.TRIDENT_THUNDER.value(), SoundSource.HOSTILE, 1.6F, 1.2F);
            server.sendParticles(ColorParticleOption.create(ParticleTypes.FLASH, 0xFFFFF5C2), hitPos.x, hitPos.y + 1.5, hitPos.z, 1, 0, 0, 0, 0);
            server.sendParticles(ParticleTypes.END_ROD, hitPos.x, hitPos.y + 1.5, hitPos.z, 36, 1.4, 1.4, 1.4, 0.25);

            enterStun(STUN_TICKS);
            broadcastToArena(server, "message.simpleskills.seraphim.interrupted", ChatFormatting.AQUA);
            return applyBossDamage(server, source, amount * 2.0F + 110.0F);
        }

        // Normal Core hit: 100% damage if exposed or stunned; 25% glancing damage if shielded by eyes
        boolean vulnerable = isCoreExposed() || bossState() == STATE_STUNNED;
        if (!vulnerable) {
            server.playSound(null, BlockPos.containing(hitPos), SoundEvents.SHIELD_BLOCK.value(), SoundSource.HOSTILE, 1.1F, 1.45F);
            return applyBossDamage(server, source, amount * 0.25F);
        }
        return applyBossDamage(server, source, amount * 1.15F);
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (isDyingCinematic()) return false;
        return onPartHit(level, -1, source, amount, coreWorldPos());
    }

    private boolean applyBossDamage(ServerLevel server, DamageSource source, float amount) {
        if (isDyingCinematic()) return false;
        float nextHp = getHealth() - Math.max(1.0F, amount);
        if (nextHp <= 0.0F && phase() >= 3) {
            setHealth(1.0F);
            startDeathCinematic(server);
            return true;
        }
        this.damageCooldownTime = 0;
        // Damage gate: HP never drops past the current phase threshold before the transition plays
        float gate = phase() == 1 ? getMaxHealth() * PHASE_TWO_RATIO
                : (phase() == 2 ? getMaxHealth() * PHASE_THREE_RATIO : 0.0F);
        if (gate > 0.0F && nextHp <= gate) {
            setHealth(gate); // the phase shift starts on the next tick
            server.playSound(null, blockPosition(), getHurtSound(source), SoundSource.HOSTILE, 1.6F, 0.8F);
            return true;
        }
        boolean hurt = super.hurtServer(server, source, amount);
        if (gate > 0.0F && getHealth() < gate) {
            setHealth(gate);
        }
        return hurt;
    }

    private void enterStun(int ticks) {
        stunDuration = ticks;
        setBossState(STATE_STUNNED);
        entityData.set(DATA_CORE_EXPOSED, true);
        coreExposedTimer = ticks + 10;
    }

    private int scaledCooldown(int base) {
        return switch (phase()) {
            case 3 -> Math.round(base * 0.62F);
            case 2 -> Math.round(base * 0.82F);
            default -> base;
        };
    }

    private void tickIdle(ServerLevel server) {
        List<ServerPlayer> players = arenaPlayers(server);
        ServerPlayer nearest = findNearestPlayer(players);

        // Dynamic repositioning: every few seconds the Seraphim snaps to a new orbit angle with a wing burst
        if (nearest != null && repositionTimer <= 0) {
            repositionTimer = (phase() >= 3 ? 40 : 60) + random.nextInt(40);
            orbitOffset += (random.nextBoolean() ? 1.0D : -1.0D) * (0.9D + random.nextDouble() * 1.4D);
            burstTicks = 14;
            server.playSound(null, blockPosition(), SoundEvents.PHANTOM_FLAP, SoundSource.HOSTILE, 2.0F, 0.6F + random.nextFloat() * 0.2F);
            server.playSound(null, blockPosition(), SoundEvents.ENDER_DRAGON_FLAP, SoundSource.HOSTILE, 1.6F, 1.3F);
        }

        double targetX;
        double targetZ;
        double targetY;
        if (nearest != null) {
            // Actively track & reposition toward a dynamic combat orbit (~22 blocks away) around the detected player!
            double ang = tickCount * 0.024D + orbitOffset;
            double desiredX = nearest.getX() + Math.cos(ang) * 22.0D;
            double desiredZ = nearest.getZ() + Math.sin(ang) * 22.0D;
            double maxOffset = AetherialWorldgen.BOSS_ARENA_HALF - 18.0D;
            targetX = Mth.clamp(desiredX, arenaAnchor.getX() - maxOffset, arenaAnchor.getX() + maxOffset);
            targetZ = Mth.clamp(desiredZ, arenaAnchor.getZ() - maxOffset, arenaAnchor.getZ() + maxOffset);
            targetY = arenaAnchor.getY() + 10.5D + Math.sin(tickCount * 0.055D) * 2.0D;
        } else {
            targetX = arenaAnchor.getX() + 0.5D + Math.cos(tickCount * 0.018D) * 14.0D;
            targetZ = arenaAnchor.getZ() + 0.5D + Math.sin(tickCount * 0.018D) * 14.0D;
            targetY = arenaAnchor.getY() + 12.0D + Math.sin(tickCount * 0.05D) * 2.0D;
        }
        glideToward(targetX, targetY, targetZ, burstTicks > 0 ? 1.15D : 0.36D);

        if (players.isEmpty()) return;

        // Every 20s (400t): Rapid Spin Eye-Laser Barrage (fires from every intact eye!)
        if (spinLaserTimer <= 0 && activeEyesMask() != 0) {
            spinLaserTimer = phase() >= 3 ? 300 : 400;
            setBossState(STATE_SPIN_EYE_LASERS);
            attackCooldown = scaledCooldown(42);
            markAttackedPlayer();
            server.playSound(null, blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 2.2F, 1.65F);
            return;
        }
        // Every 25s (500t): Sweeping Wall of Light Pillars across the arena!
        if (sweepingPillarTimer <= 0 && phase() >= 2) {
            sweepingPillarTimer = phase() >= 3 ? 420 : 500;
            entityData.set(DATA_ATTACK_PARAM, (sweepAxisFlip++) & 1);
            setBossState(STATE_SWEEPING_PILLARS);
            attackCooldown = scaledCooldown(44);
            markAttackedPlayer();
            server.playSound(null, blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.HOSTILE, 2.2F, 0.9F);
            return;
        }

        if (attackCooldown <= 0) {
            int pick = attackCycle++;
            int ph = phase();
            if (ph >= 3 && judgmentTimer <= 0) {
                startJudgmentCross(server);
            } else if (ph >= 2 && pick % (ph >= 3 ? 5 : 4) == 0) {
                startAstrolabe(server);
            } else if (ph >= 2 && pick % 3 == 2) {
                startSeraphicDive(server, players.get(random.nextInt(players.size())), ph >= 3 ? 1 : 0);
            } else if (pick % 3 == 1) {
                startPrismaticStarfall(server, players.get(random.nextInt(players.size())));
            } else if ((pick & 1) == 0) {
                setBossState(STATE_EYE_BEAMS);
                attackCooldown = scaledCooldown(42);
                markAttackedPlayer();
            } else {
                setBossState(STATE_ELEMENTAL_BARRAGE);
                attackCooldown = scaledCooldown(46);
                markAttackedPlayer();
            }
        }
    }

    private void startPrismaticStarfall(ServerLevel server, ServerPlayer target) {
        entityData.set(DATA_ATTACK_PARAM, random.nextInt(100000));
        entityData.set(DATA_STAR_CENTER, new Vector3f(
                (float) target.getX(), (float) arenaAnchor.getY(), (float) target.getZ()));
        setBossState(STATE_PRISMATIC_STARFALL);
        attackCooldown = scaledCooldown(48);
        markAttackedPlayer();
        server.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE, 2.2F, 1.35F);
    }

    // =========================================================================
    // INTRO (invulnerable): descend from the heavens, rings assemble, wings burst open
    // =========================================================================
    private void tickIntro(ServerLevel server, int t) {
        markAttackedPlayer();
        double cx = arenaAnchor.getX() + 0.5D;
        double cz = arenaAnchor.getZ() + 0.5D;
        double targetY = arenaAnchor.getY() + 12.0D;
        if (t < INTRO_BURST_TICK) {
            glideToward(cx, targetY + 4.0D * (1.0D - t / (double) INTRO_BURST_TICK), cz - 6.0D, 0.55D);
            if (t % 12 == 0) {
                server.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.HOSTILE, 2.2F, 0.5F + t * 0.012F);
            }
            if (t % 4 == 0) {
                Vec3 c = coreWorldPos();
                server.sendParticles(ParticleTypes.END_ROD, c.x, c.y + 6.0, c.z, 6, 1.2, 8.0, 1.2, 0.02);
            }
        } else {
            glideToward(cx, targetY, cz - 6.0D, 0.25D);
        }
        if (t == INTRO_BURST_TICK) {
            Vec3 c = coreWorldPos();
            server.playSound(null, blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.HOSTILE, 2.6F, 1.55F);
            server.playSound(null, blockPosition(), SoundEvents.BELL_RESONATE, SoundSource.HOSTILE, 2.6F, 0.6F);
            server.playSound(null, blockPosition(), SoundEvents.PHANTOM_FLAP, SoundSource.HOSTILE, 2.6F, 0.5F);
            server.playSound(null, blockPosition(), SoundEvents.TRIDENT_THUNDER.value(), SoundSource.HOSTILE, 2.0F, 0.8F);
            server.sendParticles(ColorParticleOption.create(ParticleTypes.FLASH, 0xFFFFF5C2), c.x, c.y, c.z, 2, 0.5, 0.5, 0.5, 0);
            server.sendParticles(ParticleTypes.END_ROD, c.x, c.y, c.z, 80, 6.0, 4.0, 6.0, 0.35);
            // Harmless wingbeat gust: shoves players back and announces the fight
            for (ServerPlayer p : arenaPlayers(server)) {
                Vec3 away = new Vec3(p.getX() - c.x, 0.0D, p.getZ() - c.z);
                if (away.lengthSqr() > 1.0E-4) {
                    Vec3 push = away.normalize().scale(0.9D);
                    p.setDeltaMovement(p.getDeltaMovement().add(push.x, 0.45D, push.z));
                    p.needsSync = true;
                }
            }
        }
        if (t >= INTRO_TICKS) {
            setBossState(STATE_IDLE);
            attackCooldown = 30;
        }
    }

    // =========================================================================
    // PHASE SHIFT (invulnerable): column of light, eyes reignite, ground nova (jump it!)
    // =========================================================================
    private void startPhaseShift(ServerLevel server, int targetPhase) {
        entityData.set(DATA_PHASE, targetPhase);
        entityData.set(DATA_ATTACK_PARAM, targetPhase);
        entityData.set(DATA_CORE_EXPOSED, false);
        entityData.set(DATA_ACTIVE_EYES, 0xFF);
        coreExposedTimer = 0;
        diveChainsLeft = 0;
        firePatches.clear();
        setBossState(STATE_PHASE_SHIFT);
        markAttackedPlayer();
        server.playSound(null, blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 2.6F, targetPhase >= 3 ? 0.7F : 1.0F);
        server.playSound(null, blockPosition(), SoundEvents.WARDEN_SONIC_CHARGE, SoundSource.HOSTILE, 1.6F, 1.6F);
        broadcastToArena(server, targetPhase >= 3 ? "message.simpleskills.seraphim.phase3_warn"
                : "message.simpleskills.seraphim.phase2_warn", ChatFormatting.LIGHT_PURPLE);
    }

    private void tickPhaseShift(ServerLevel server, int t) {
        markAttackedPlayer();
        int target = attackParam();
        glideToward(arenaAnchor.getX() + 0.5D, arenaAnchor.getY() + 16.0D, arenaAnchor.getZ() + 0.5D, 0.45D);
        Vec3 c = coreWorldPos();
        double floorY = arenaAnchor.getY();
        if (t < PHASE_SHIFT_NOVA_TICK && t % 6 == 0) {
            server.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE, 2.2F, 0.6F + t * 0.025F);
            server.sendParticles(ParticleTypes.END_ROD, c.x, c.y, c.z, 24, 9.0, 6.0, 9.0, -0.25);
        }
        if (t == PHASE_SHIFT_NOVA_TICK) {
            server.playSound(null, arenaAnchor, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 2.6F, 0.6F);
            server.playSound(null, arenaAnchor, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.HOSTILE, 2.4F, 0.75F);
            server.playSound(null, blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.HOSTILE, 2.4F, target >= 3 ? 1.1F : 1.45F);
            server.sendParticles(ColorParticleOption.create(ParticleTypes.FLASH, 0xFFFFF5C2), c.x, c.y, c.z, 3, 1.0, 1.0, 1.0, 0);
            if (target == 2) {
                triggerPhaseTwoTransition(server);
            } else {
                broadcastToArena(server, "message.simpleskills.seraphim.phase3", ChatFormatting.RED);
                for (ServerPlayer p : arenaPlayers(server)) {
                    Vec3 vel = p.getDeltaMovement();
                    p.setDeltaMovement(vel.x, Math.max(vel.y + 0.6D, 0.6D), vel.z);
                    p.needsSync = true;
                }
            }
        }
        // Ground nova ring expanding from the center: jump or glide over it
        if (t >= PHASE_SHIFT_NOVA_TICK && t <= PHASE_SHIFT_NOVA_TICK + 20) {
            double ringR = (t - PHASE_SHIFT_NOVA_TICK) * 3.8D;
            for (ServerPlayer p : arenaPlayers(server)) {
                if (p.getY() > floorY + 2.35D) continue;
                double dist = Math.hypot(p.getX() - (arenaAnchor.getX() + 0.5D), p.getZ() - (arenaAnchor.getZ() + 0.5D));
                if (Math.abs(dist - ringR) <= 2.4D) {
                    p.hurtServer(server, damageSources().indirectMagic(this, this), 12.0F);
                    Vec3 push = new Vec3(p.getX() - arenaAnchor.getX(), 0.0, p.getZ() - arenaAnchor.getZ()).normalize().scale(0.8);
                    p.setDeltaMovement(p.getDeltaMovement().add(push.x, 0.4, push.z));
                    p.needsSync = true;
                }
            }
        }
        if (t >= PHASE_SHIFT_TICKS) {
            setBossState(STATE_IDLE);
            attackCooldown = 24;
            if (target >= 3) {
                judgmentTimer = 0;      // Phase III opens with the Judgment Cross
                spinLaserTimer = 260;
            } else {
                sweepingPillarTimer = 60; // Phase II opens with the sweeping pillars
            }
        }
    }

    // =========================================================================
    // SERAPHIC DIVE: glowing lane telegraph -> high-speed dash -> grounded punish window (core exposed)
    // =========================================================================
    private void startSeraphicDive(ServerLevel server, ServerPlayer target, int chains) {
        double floorY = arenaAnchor.getY();
        double limit = AetherialWorldgen.BOSS_ARENA_HALF - 8.0D;
        double ax = arenaAnchor.getX() + 0.5D;
        double az = arenaAnchor.getZ() + 0.5D;
        Vec3 start = new Vec3(Mth.clamp(getX(), ax - limit, ax + limit), floorY, Mth.clamp(getZ(), az - limit, az + limit));
        Vec3 toTarget = new Vec3(target.getX() - start.x, 0.0D, target.getZ() - start.z);
        if (toTarget.lengthSqr() < 4.0D) toTarget = new Vec3(ax - start.x, 0.0D, az - start.z);
        if (toTarget.lengthSqr() < 1.0E-3) toTarget = new Vec3(1.0D, 0.0D, 0.0D);
        Vec3 dir = toTarget.normalize();
        double len = Math.min(toTarget.length() + 22.0D, 70.0D);
        Vec3 end = start.add(dir.scale(len));
        end = new Vec3(Mth.clamp(end.x, ax - limit, ax + limit), floorY, Mth.clamp(end.z, az - limit, az + limit));
        entityData.set(DATA_DIVE_START, new Vector3f((float) start.x, (float) floorY, (float) start.z));
        entityData.set(DATA_DIVE_END, new Vector3f((float) end.x, (float) floorY, (float) end.z));
        diveChainsLeft = chains;
        setBossState(STATE_SERAPHIC_DIVE);
        attackCooldown = scaledCooldown(40);
        markAttackedPlayer();
        server.playSound(null, blockPosition(), SoundEvents.ELYTRA_FLYING, SoundSource.HOSTILE, 1.6F, 1.6F);
        server.playSound(null, blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.HOSTILE, 2.2F, 1.6F);
    }

    private void tickSeraphicDive(ServerLevel server, int t) {
        List<ServerPlayer> players = arenaPlayers(server);
        if (players.isEmpty()) {
            setBossState(STATE_IDLE);
            return;
        }
        markAttackedPlayer();
        int tele = diveTelegraphTicks(phase());
        Vec3 start = diveStart();
        Vec3 end = diveEnd();
        double floorY = arenaAnchor.getY();
        Vec3 dir = end.subtract(start);
        Vec3 back = dir.lengthSqr() > 1.0E-4 ? dir.normalize().scale(-6.0D) : Vec3.ZERO;

        if (t <= tele) {
            // Anticipation: rear back and rise, wings fold
            glideToward(start.x + back.x, floorY - 1.0D, start.z + back.z, 0.7D);
            if (t == tele - 6) {
                server.playSound(null, blockPosition(), SoundEvents.TRIDENT_RIPTIDE_3.value(), SoundSource.HOSTILE, 2.4F, 0.7F);
            }
            return;
        }
        int dt = t - tele;
        if (dt <= DIVE_DASH_TICKS) {
            if (dt == 1) dashFrom = position();
            Vec3 p0 = new Vec3(getX(), floorY, getZ());
            double f1 = dt / (double) DIVE_DASH_TICKS;
            Vec3 p1 = new Vec3(Mth.lerp(f1, dashFrom.x, end.x), floorY, Mth.lerp(f1, dashFrom.z, end.z));
            // Swoops down fast, then the core skims the floor at ~3.5 blocks height
            double y = Mth.lerp(Math.min(1.0D, f1 * 3.0D), dashFrom.y, floorY + 3.5D - CORE_LOCAL_Y);
            setPos(p1.x, y, p1.z);
            if (dt == 1) {
                server.playSound(null, blockPosition(), SoundEvents.ENDER_DRAGON_FLAP, SoundSource.HOSTILE, 2.6F, 0.6F);
                server.playSound(null, blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.HOSTILE, 1.4F, 1.6F);
            }
            if (dt % 2 == 0) {
                firePatches.add(new SacredFirePatch(new Vec3(p1.x, floorY + 0.15D, p1.z), 50));
            }
            server.sendParticles(ParticleTypes.END_ROD, p1.x, floorY + 2.5, p1.z, 10, 2.0, 1.2, 2.0, 0.12);
            server.sendParticles(ParticleTypes.CLOUD, p1.x, floorY + 0.5, p1.z, 4, 2.5, 0.2, 2.5, 0.06);
            double coreY = y + CORE_LOCAL_Y;
            for (ServerPlayer p : players) {
                if (p.getY() > coreY + 3.0D || p.getY() < coreY - 7.0D) continue;
                double d = distToSegment2D(p.getX(), p.getZ(), p0, p1);
                if (d <= 4.6D) {
                    p.hurtServer(server, damageSources().indirectMagic(this, this), phase() >= 3 ? 20.0F : 17.0F);
                    Vec3 side = new Vec3(-dir.z, 0.0D, dir.x).normalize();
                    double sgn = Math.signum((p.getX() - p1.x) * side.x + (p.getZ() - p1.z) * side.z);
                    if (sgn == 0) sgn = 1;
                    p.setDeltaMovement(p.getDeltaMovement().add(side.x * sgn * 1.1D, 0.55D, side.z * sgn * 1.1D));
                    p.needsSync = true;
                }
            }
            if (dt == DIVE_DASH_TICKS) {
                // Crash landing: boss slumps, core exposed for a punish window
                server.playSound(null, blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 2.2F, 0.85F);
                server.playSound(null, blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 1.4F, 0.6F);
                server.sendParticles(ParticleTypes.EXPLOSION_EMITTER, p1.x, floorY + 0.5, p1.z, 1, 0, 0, 0, 0);
                if (diveChainsLeft <= 0) {
                    entityData.set(DATA_CORE_EXPOSED, true);
                    coreExposedTimer = Math.max(coreExposedTimer, DIVE_RECOVER_TICKS + 4);
                }
            }
            return;
        }
        // Chained dive (Phase III): immediately telegraph a new lane from the landing point
        if (diveChainsLeft > 0) {
            ServerPlayer target = findNearestPlayer(players);
            if (target != null) {
                int left = diveChainsLeft - 1;
                startSeraphicDive(server, target, left);
                return;
            }
        }
        // Recovery / punish window: grounded, core at melee height
        int rt = dt - DIVE_DASH_TICKS;
        glideToward(end.x, floorY + 5.0D - CORE_LOCAL_Y, end.z, 0.2D);
        if (rt % 8 == 0) {
            Vec3 c = coreWorldPos();
            server.sendParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z, 6, 1.6, 1.6, 1.6, 0.1);
        }
        if (rt >= DIVE_RECOVER_TICKS) {
            server.playSound(null, blockPosition(), SoundEvents.PHANTOM_FLAP, SoundSource.HOSTILE, 2.2F, 0.7F);
            setBossState(STATE_IDLE);
            attackCooldown = scaledCooldown(26);
            burstTicks = 16;
        }
    }

    private static double distToSegment2D(double px, double pz, Vec3 a, Vec3 b) {
        double abx = b.x - a.x, abz = b.z - a.z;
        double len2 = abx * abx + abz * abz;
        double f = len2 < 1.0E-6 ? 0.0D : Mth.clamp(((px - a.x) * abx + (pz - a.z) * abz) / len2, 0.0D, 1.0D);
        double cx = a.x + abx * f - px, cz = a.z + abz * f - pz;
        return Math.sqrt(cx * cx + cz * cz);
    }

    // =========================================================================
    // JUDGMENT CROSS (Phase III): 4 rotating ground lasers sweep the whole arena; jump over them
    // =========================================================================
    private void startJudgmentCross(ServerLevel server) {
        entityData.set(DATA_ATTACK_PARAM, random.nextInt(100000));
        setBossState(STATE_JUDGMENT_CROSS);
        judgmentTimer = 640;
        attackCooldown = scaledCooldown(50);
        markAttackedPlayer();
        server.playSound(null, blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 2.4F, 0.5F);
        broadcastToArena(server, "message.simpleskills.seraphim.judgment", ChatFormatting.GOLD);
    }

    private void tickJudgmentCross(ServerLevel server, int t) {
        List<ServerPlayer> players = arenaPlayers(server);
        if (players.isEmpty()) {
            setBossState(STATE_IDLE);
            return;
        }
        markAttackedPlayer();
        glideToward(arenaAnchor.getX() + 0.5D, arenaAnchor.getY() + 14.0D, arenaAnchor.getZ() + 0.5D, 0.4D);
        double floorY = arenaAnchor.getY();
        double cx = arenaAnchor.getX() + 0.5D;
        double cz = arenaAnchor.getZ() + 0.5D;
        if (t == JUDGMENT_WARN_TICKS) {
            server.playSound(null, arenaAnchor, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.HOSTILE, 2.4F, 1.2F);
            server.playSound(null, arenaAnchor, SoundEvents.BEACON_POWER_SELECT, SoundSource.HOSTILE, 2.4F, 0.6F);
        }
        int half = JUDGMENT_WARN_TICKS + (JUDGMENT_TICKS - JUDGMENT_WARN_TICKS) / 2;
        if (t == half - 10) {
            server.playSound(null, arenaAnchor, SoundEvents.BELL_RESONATE, SoundSource.HOSTILE, 2.4F, 1.5F);
        }
        if (t > JUDGMENT_WARN_TICKS && t % 10 == 0) {
            server.playSound(null, arenaAnchor, SoundEvents.BEACON_AMBIENT, SoundSource.HOSTILE, 2.0F, 1.8F);
        }
        if (t > JUDGMENT_WARN_TICKS && t < JUDGMENT_TICKS - 4) {
            double base = judgmentAngle(attackParam(), t);
            for (ServerPlayer p : players) {
                if (p.getY() > floorY + 1.05D || p.getY() < floorY - 2.0D) continue; // Jumped over it!
                double px = p.getX() - cx, pz = p.getZ() - cz;
                double r = Math.hypot(px, pz);
                if (r < 3.0D || r > 74.0D) continue;
                double pa = Math.atan2(pz, px);
                for (int arm = 0; arm < JUDGMENT_ARMS; arm++) {
                    double a = base + arm * (Math.PI * 2.0D / JUDGMENT_ARMS);
                    double diff = Mth.wrapDegrees((pa - a) * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD;
                    if (Math.abs(diff) * r <= 1.1D) {
                        if (p.hurtServer(server, damageSources().indirectMagic(this, this), 12.0F)) {
                            p.setDeltaMovement(p.getDeltaMovement().add(px / r * 0.45D, 0.55D, pz / r * 0.45D));
                            p.needsSync = true;
                        }
                        break;
                    }
                }
            }
        }
        if (t >= JUDGMENT_TICKS) {
            setBossState(STATE_IDLE);
            attackCooldown = scaledCooldown(30);
        }
    }

    // =========================================================================
    // FINAL LIGHT (desperation, once): break 5 eyes to topple the boss, or shelter in a sanctuary sigil
    // =========================================================================
    private void startFinalLight(ServerLevel server) {
        finalLightUsed = true;
        firePatches.clear();
        diveChainsLeft = 0;
        coreExposedTimer = 0;
        entityData.set(DATA_CORE_EXPOSED, false);
        entityData.set(DATA_ACTIVE_EYES, 0xFF);
        entityData.set(DATA_ATTACK_PARAM, random.nextInt(100000));
        setBossState(STATE_FINAL_LIGHT);
        markAttackedPlayer();
        server.playSound(null, blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.HOSTILE, 2.6F, 0.9F);
        server.playSound(null, blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 2.6F, 0.45F);
        broadcastToArena(server, "message.simpleskills.seraphim.final_light", ChatFormatting.RED);
    }

    private void tickFinalLight(ServerLevel server, int t) {
        markAttackedPlayer();
        glideToward(arenaAnchor.getX() + 0.5D, arenaAnchor.getY() + 15.0D, arenaAnchor.getZ() + 0.5D, 0.4D);
        Vec3 c = coreWorldPos();
        if (t % 20 == 0) {
            float p = t / (float) FINAL_LIGHT_TICKS;
            server.playSound(null, blockPosition(), SoundEvents.BEACON_AMBIENT, SoundSource.HOSTILE, 2.6F, 0.5F + p * 1.4F);
            server.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.HOSTILE, 2.2F, 0.5F + p * 1.4F);
        }
        if (t % 3 == 0) {
            server.sendParticles(ParticleTypes.END_ROD, c.x, c.y, c.z, 10, 14.0, 8.0, 14.0, -0.4);
        }
        if (t >= FINAL_LIGHT_TICKS) {
            // SUPERNOVA: everyone outside a sanctuary sigil is scorched
            server.playSound(null, blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 3.0F, 0.5F);
            server.playSound(null, blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.HOSTILE, 2.6F, 0.6F);
            server.sendParticles(ColorParticleOption.create(ParticleTypes.FLASH, 0xFFFFFFFF), c.x, c.y, c.z, 4, 2.0, 2.0, 2.0, 0);
            Vec3 center = arenaCenter();
            for (ServerPlayer p : arenaPlayers(server)) {
                boolean safe = false;
                for (int i = 0; i < FINAL_LIGHT_SIGILS; i++) {
                    Vec3 s = finalLightSigilPos(center, attackParam(), i);
                    double dx = p.getX() - s.x, dz = p.getZ() - s.z;
                    if (dx * dx + dz * dz <= FINAL_LIGHT_SIGIL_R * FINAL_LIGHT_SIGIL_R) {
                        safe = true;
                        break;
                    }
                }
                if (!safe) {
                    p.damageCooldownTime = 0;
                    p.hurtServer(server, damageSources().indirectMagic(this, this), 30.0F);
                }
            }
            enterStun(60); // Exhausted after unleashing everything
        }
    }

    private void breakFinalLight(ServerLevel server) {
        Vec3 c = coreWorldPos();
        server.playSound(null, blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 2.6F, 0.5F);
        server.playSound(null, blockPosition(), SoundEvents.TRIDENT_THUNDER.value(), SoundSource.HOSTILE, 2.4F, 0.8F);
        server.playSound(null, blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.HOSTILE, 2.4F, 0.7F);
        server.sendParticles(ColorParticleOption.create(ParticleTypes.FLASH, 0xFF8FD3E8), c.x, c.y, c.z, 2, 1.0, 1.0, 1.0, 0);
        server.sendParticles(ParticleTypes.END_ROD, c.x, c.y, c.z, 60, 4.0, 4.0, 4.0, 0.4);
        broadcastToArena(server, "message.simpleskills.seraphim.final_light_broken", ChatFormatting.AQUA);
        enterStun(150);
    }

    private void tickEyeBeams(ServerLevel server, int t) {
        List<ServerPlayer> players = arenaPlayers(server);
        if (players.isEmpty() || t > 62) {
            setBossState(STATE_IDLE);
            return;
        }
        ServerPlayer focus = findNearestPlayer(players);
        if (focus != null) {
            double maxOff = AetherialWorldgen.BOSS_ARENA_HALF - 18.0D;
            double gx = Mth.clamp(focus.getX() + Math.cos(tickCount * 0.03) * 18.0, arenaAnchor.getX() - maxOff, arenaAnchor.getX() + maxOff);
            double gz = Mth.clamp(focus.getZ() + Math.sin(tickCount * 0.03) * 18.0, arenaAnchor.getZ() - maxOff, arenaAnchor.getZ() + maxOff);
            glideToward(gx, arenaAnchor.getY() + 11.0D, gz, 0.28D);
        }
        // Active eyes fire telegraphed dodgeable Holy Bolts with light movement lead
        if (t == 10 || t == 28 || t == 46) {
            markAttackedPlayer();
            int mask = activeEyesMask();
            int fired = 0;
            for (int i = 0; i < EYE_COUNT && fired < (phase() >= 3 ? 6 : 4); i++) {
                if ((mask & (1 << i)) == 0) continue;
                ServerPlayer target = players.get((i + t) % players.size());
                Vec3 eyePos = computeEyeWorldPos(i, tickCount);
                Vec3 vel = target.getDeltaMovement();
                Vec3 aim = target.position().add(vel.x * 4.5, target.getBbHeight() * 0.5, vel.z * 4.5);
                PrayerVisualEffects.play(server, eyePos, aim, PrayerAbility.HOLY_BOLT, 55, this, v ->
                        v.setMobSpellPayload(getUUID(), target.getUUID(), aim, PrayerAbility.HOLY_BOLT, 18.0F));
                fired++;
            }
        }
    }

    private void tickElementalBarrage(ServerLevel server, int t) {
        List<ServerPlayer> players = arenaPlayers(server);
        if (players.isEmpty() || t > 70) {
            setBossState(STATE_IDLE);
            return;
        }
        ServerPlayer focus = findNearestPlayer(players);
        if (focus != null) {
            double maxOff = AetherialWorldgen.BOSS_ARENA_HALF - 18.0D;
            double gx = Mth.clamp(focus.getX() - Math.cos(tickCount * 0.025) * 20.0, arenaAnchor.getX() - maxOff, arenaAnchor.getX() + maxOff);
            double gz = Mth.clamp(focus.getZ() - Math.sin(tickCount * 0.025) * 20.0, arenaAnchor.getZ() - maxOff, arenaAnchor.getZ() + maxOff);
            glideToward(gx, arenaAnchor.getY() + 12.0D, gz, 0.28D);
        }
        // Combined elemental orb volleys (Holy, Fire, Ice, Storm)
        if (t == 10 || t == 26 || t == 42 || t == 58) {
            markAttackedPlayer();
            PrayerAbility[] spells = { PrayerAbility.HOLY_BOLT, PrayerAbility.FIREBALL, PrayerAbility.ICE_SHARD, PrayerAbility.SPARK };
            PrayerAbility chosen = spells[(t / 16) % spells.length];
            for (ServerPlayer p : players) {
                Vec3 origin = computeEyeWorldPos((t / 8) % EYE_COUNT, tickCount);
                Vec3 vel = p.getDeltaMovement();
                Vec3 aim = p.position().add(vel.x * 4.0, p.getBbHeight() * 0.5, vel.z * 4.0);
                PrayerVisualEffects.play(server, origin, aim, chosen, 60, this, v ->
                        v.setMobSpellPayload(getUUID(), p.getUUID(), aim, chosen, 22.0F));
            }
        }
        // Phase 2 adds telegraphed sky light pillars
        if (phase() >= 2 && (t == 20 || t == 48)) {
            markAttackedPlayer();
            for (ServerPlayer p : players) {
                Vec3 strikePos = p.position();
                PrayerVisualEffects.play(server, strikePos.add(0, 14, 0), strikePos, PrayerAbility.DIVINE_SMITE, 60, this,
                        v -> v.setMobSpellPayload(getUUID(), p.getUUID(), strikePos, PrayerAbility.DIVINE_SMITE, 26.0F));
            }
        }
    }

    private void startAstrolabe(ServerLevel server) {
        setBossState(STATE_ASTROLABE_CHARGE);
        attackCooldown = 110;
        markAttackedPlayer();
        server.playSound(null, blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 2.4F, 0.62F);
        server.playSound(null, blockPosition(), SoundEvents.BELL_RESONATE, SoundSource.HOSTILE, 2.2F, 0.72F);
        broadcastToArena(server, "message.simpleskills.seraphim.astrolabe", ChatFormatting.GOLD);
    }

    /** 1. The Alignment (3.5s / 70 ticks): ascends high, locks 3 rings horizontally, opens wings w/ updraft, Core exposed below! */
    private void tickAstrolabeCharge(ServerLevel server, int t) {
        List<ServerPlayer> players = arenaPlayers(server);
        if (players.isEmpty()) {
            setBossState(STATE_IDLE);
            return;
        }
        markAttackedPlayer();
        double highY = arenaAnchor.getY() + 24.0D;
        glideToward(arenaAnchor.getX() + 0.5D, highY, arenaAnchor.getZ() + 0.5D, 0.34D);

        // Ring-lock crystal clicks & rising harp audio
        if (t == 15 || t == 30 || t == 45) {
            server.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE, 2.0F, 0.9F + t * 0.015F);
            server.playSound(null, blockPosition(), SoundEvents.ANVIL_PLACE, SoundSource.HOSTILE, 0.85F, 1.85F);
        }
        // At 1.75s (tick 35): 6 wings burst open from cocoon -> strong arena-wide upward wind current!
        if (t == 35) {
            server.playSound(null, blockPosition(), SoundEvents.PHANTOM_FLAP, SoundSource.HOSTILE, 2.2F, 0.72F);
            for (ServerPlayer p : arenaPlayers(server)) {
                Vec3 vel = p.getDeltaMovement();
                p.setDeltaMovement(vel.x, Math.max(vel.y + 0.65D, 0.72D), vel.z);
                p.needsSync = true;
            }
        }

        if (t >= ASTROLABE_CHARGE_TICKS) {
            setBossState(STATE_ASTROLABE_FIRE);
            server.playSound(null, blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.HOSTILE, 2.4F, 1.15F);
            server.playSound(null, blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.HOSTILE, 1.8F, 1.35F);
        }
    }

    /** 2. The Execution (4.0s / 80 ticks): 8 spiraling vertical Pillars of Creation + Sacred Fire + Final Solar Beam & Shockwave! */
    private void tickAstrolabeFire(ServerLevel server, int t) {
        List<ServerPlayer> players = arenaPlayers(server);
        if (players.isEmpty()) {
            setBossState(STATE_IDLE);
            return;
        }
        markAttackedPlayer();
        glideToward(arenaAnchor.getX() + 0.5D, arenaAnchor.getY() + 24.0D, arenaAnchor.getZ() + 0.5D, 0.20D);
        double floorY = arenaAnchor.getY();

        // Spiral Pillars of Creation descending from each of the 8 eyes on the aligned rings
        if (t % 4 == 0 && t < 64) {
            for (int i = 0; i < EYE_COUNT; i++) {
                Vec3 eye = computeEyeWorldPos(i, tickCount);
                // Scale radius outward across the arena floor so pillars sweep a grand spiral
                Vec3 radial = new Vec3(eye.x - getX(), 0.0, eye.z - getZ());
                Vec3 groundPt = new Vec3(getX() + radial.x * 3.4, floorY + 0.15, getZ() + radial.z * 3.4);
                firePatches.add(new SacredFirePatch(groundPt, 55));
                server.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, groundPt.x, groundPt.y + 0.2, groundPt.z, 3, 0.45, 0.15, 0.45, 0.02);
                server.sendParticles(ParticleTypes.END_ROD, groundPt.x, groundPt.y + 0.4, groundPt.z, 2, 0.3, 1.8, 0.3, 0.03);

                // Pillar hit check
                for (ServerPlayer p : arenaPlayers(server)) {
                    double dx = p.getX() - groundPt.x;
                    double dz = p.getZ() - groundPt.z;
                    if (dx * dx + dz * dz <= 2.3D * 2.3D) {
                        p.damageCooldownTime = 0;
                        p.hurtServer(server, damageSources().indirectMagic(this, this), 12.0F);
                    }
                }
            }
        }

        // Climax of the Core (final second: ticks 60..80): colossal central Solar Beam + expanding ground shockwave!
        if (t == 60) {
            server.playSound(null, arenaAnchor, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 2.4F, 0.72F);
            server.playSound(null, arenaAnchor, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.HOSTILE, 2.2F, 0.85F);
            // Central solar impact damage
            for (ServerPlayer p : arenaPlayers(server)) {
                double dx = p.getX() - (arenaAnchor.getX() + 0.5D);
                double dz = p.getZ() - (arenaAnchor.getZ() + 0.5D);
                if (dx * dx + dz * dz <= 6.5D * 6.5D) {
                    p.hurtServer(server, damageSources().indirectMagic(this, this), 24.0F);
                }
            }
        }
        if (t >= 60 && t <= 80) {
            // Ground-hugging expanding energy ring sweeping from r=0 to r=78 (jump / updraft / Elytra over it!)
            double ringR = (t - 60) * 3.9D;
            for (ServerPlayer p : arenaPlayers(server)) {
                if (p.getY() > floorY + 2.35D) continue; // Safely jumped or gliding above the shockwave!
                double dist = Math.hypot(p.getX() - (arenaAnchor.getX() + 0.5D), p.getZ() - (arenaAnchor.getZ() + 0.5D));
                if (Math.abs(dist - ringR) <= 2.4D) {
                    p.hurtServer(server, damageSources().indirectMagic(this, this), 18.0F);
                    Vec3 push = new Vec3(p.getX() - arenaAnchor.getX(), 0.35, p.getZ() - arenaAnchor.getZ()).normalize().scale(0.85);
                    p.setDeltaMovement(p.getDeltaMovement().add(push));
                    p.needsSync = true;
                }
            }
        }

        if (t >= ASTROLABE_FIRE_TICKS) {
            setBossState(STATE_IDLE);
        }
    }

    /** Boss dropped near the arena floor for 4 seconds (80 ticks) after a Critical Interruption! */
    private void tickStunned(ServerLevel server, int t) {
        glideToward(arenaAnchor.getX() + 0.5D, arenaAnchor.getY() - 6.0D, arenaAnchor.getZ() + 0.5D, 0.28D);
        if ((t % 6) == 0) {
            Vec3 c = coreWorldPos();
            server.sendParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z, 8, 2.0, 2.0, 2.0, 0.12);
        }
        if (t >= stunDuration) {
            setBossState(STATE_IDLE);
            attackCooldown = scaledCooldown(30);
        }
    }

    /** Shared spin-laser direction so every intact eye's beam sweeps directly through player height on the floor! */
    public static Vec3 computeSpinLaserDir(Vec3 eyePos, Vec3 corePos, double floorY) {
        Vec3 horiz = new Vec3(eyePos.x - corePos.x, 0.0D, eyePos.z - corePos.z);
        Vec3 hDir = horiz.lengthSqr() > 1.0E-4 ? horiz.normalize() : new Vec3(1.0D, 0.0D, 0.0D);
        // Aim through a player-height ring ~22 blocks outward on the arena floor so lasers cut straight across players!
        Vec3 floorRingTarget = new Vec3(corePos.x + hDir.x * 26.0D, floorY + 0.9D, corePos.z + hDir.z * 26.0D);
        Vec3 delta = floorRingTarget.subtract(eyePos);
        return delta.lengthSqr() > 1.0E-4 ? delta.normalize() : hDir;
    }

    /** Every 20s: Rapidly spins all 3 rings while every intact eye shoots a sweeping laser down across player level! */
    private void tickSpinEyeLasers(ServerLevel server, int t) {
        List<ServerPlayer> players = arenaPlayers(server);
        if (players.isEmpty()) {
            setBossState(STATE_IDLE);
            return;
        }
        // Drop slightly lower during spin-lasers so beams sweep fiercely across the entire arena floor!
        ServerPlayer focus = findNearestPlayer(players);
        double tx = focus != null ? Mth.lerp(0.35D, arenaAnchor.getX() + 0.5D, focus.getX()) : arenaAnchor.getX() + 0.5D;
        double tz = focus != null ? Mth.lerp(0.35D, arenaAnchor.getZ() + 0.5D, focus.getZ()) : arenaAnchor.getZ() + 0.5D;
        glideToward(tx, arenaAnchor.getY() + 7.5D, tz, 0.30D);
        if (t == 10) {
            markAttackedPlayer();
            server.playSound(null, blockPosition(), SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, SoundSource.HOSTILE, 2.0F, 1.25F);
        }
        // Active firing window (ticks 10..60): check each intact eye's sweeping downward beam
        if (t >= 10 && t <= 60 && (t % 3 == 0)) {
            markAttackedPlayer();
            int mask = activeEyesMask();
            Vec3 core = coreWorldPos();
            double floorY = arenaAnchor.getY();
            for (int i = 0; i < EYE_COUNT; i++) {
                if ((mask & (1 << i)) == 0) continue;
                Vec3 eyePos = computeEyeWorldPos(i, tickCount);
                Vec3 dir = computeSpinLaserDir(eyePos, core, floorY);
                double len = 68.0D;
                for (ServerPlayer p : players) {
                    Vec3 pc = p.position().add(0.0, p.getBbHeight() * 0.5, 0.0);
                    double proj = pc.subtract(eyePos).dot(dir);
                    if (proj < 0.0 || proj > len) continue;
                    Vec3 closest = eyePos.add(dir.scale(proj));
                    if (pc.distanceToSqr(closest) <= 2.25D * 2.25D) {
                        p.damageCooldownTime = 0;
                        p.hurtServer(server, damageSources().indirectMagic(this, this), 11.5F);
                        server.sendParticles(ParticleTypes.END_ROD, pc.x, pc.y, pc.z, 6, 0.25, 0.25, 0.25, 0.08);
                    }
                }
            }
        }
        if (t >= SPIN_LASER_TICKS) {
            setBossState(STATE_IDLE);
        }
    }

    /** Computes exact world (x, z) of pillar i in wave w (0..3) so server damage & client visuals match 100%! */
    public static Vec3 computeSweepingPillarWorldPos(Vec3 arenaCenter, int param, int wave, double waveFrac, int pillarIdx) {
        // 4 consecutive waves from alternating sides: +X (L->R), -X (R->L), +Z (N->S), -Z (S->N)
        int dirMode = (wave + param) & 3;
        boolean sweepX = (dirMode == 0 || dirMode == 1);
        boolean reverse = (dirMode == 1 || dirMode == 3);
        double sweepCoord = reverse ? Mth.lerp(waveFrac, 64.0D, -64.0D) : Mth.lerp(waveFrac, -64.0D, 64.0D);
        // Shifted lane offset per wave so the dodgeable gaps are ALWAYS in different positions!
        double laneShift = (((param * 13 + wave * 7) % 13) - 6) * 1.35D;
        double lane = -60.0D + pillarIdx * 15.0D + laneShift;
        double wx = arenaCenter.x + (sweepX ? sweepCoord : lane);
        double wz = arenaCenter.z + (sweepX ? lane : sweepCoord);
        return new Vec3(wx, arenaCenter.y, wz);
    }

    /** Every 25s: 4 sequential directional waves of grounded Light Pillars sweeping across the arena with shifting gaps! */
    private void tickSweepingPillars(ServerLevel server, int t) {
        List<ServerPlayer> players = arenaPlayers(server);
        if (players.isEmpty()) {
            setBossState(STATE_IDLE);
            return;
        }
        glideToward(arenaAnchor.getX() + 0.5D, arenaAnchor.getY() + 14.0D, arenaAnchor.getZ() + 0.5D, 0.22D);
        int waveLen = 32;
        int wave = Math.min(3, (t - 1) / waveLen);
        int waveTick = (t - 1) % waveLen;
        if (waveTick == 0) {
            markAttackedPlayer();
            server.playSound(null, blockPosition(), SoundEvents.BEACON_POWER_SELECT,
                    SoundSource.HOSTILE, 1.9F, 1.05F + wave * 0.14F);
        }
        // Active sweep during ticks 4..30 of each wave
        if (waveTick >= 4 && waveTick <= 30 && (t % 2 == 0)) {
            double frac = Mth.clamp((waveTick - 4.0D) / 26.0D, 0.0D, 1.0D);
            Vec3 center = arenaCenter();
            int dirMode = (wave + attackParam()) & 3;
            boolean sweepX = (dirMode == 0 || dirMode == 1);
            double sign = (dirMode == 1 || dirMode == 3) ? -1.0D : 1.0D;

            for (int i = 0; i < 9; i++) {
                Vec3 pos = computeSweepingPillarWorldPos(center, attackParam(), wave, frac, i);
                if (t % 4 == 0) {
                    server.sendParticles(ParticleTypes.END_ROD, pos.x, pos.y + 0.8, pos.z, 2, 0.4, 1.6, 0.4, 0.04);
                }
                for (ServerPlayer p : arenaPlayers(server)) {
                    if (p.getY() < center.y - 2.0D || p.getY() > center.y + 34.0D) continue;
                    double dx = p.getX() - pos.x;
                    double dz = p.getZ() - pos.z;
                    if (dx * dx + dz * dz <= 2.65D * 2.65D) {
                        p.damageCooldownTime = 0;
                        p.hurtServer(server, damageSources().indirectMagic(this, this), 14.0F);
                        Vec3 push = sweepX ? new Vec3(0.55 * sign, 0.28, 0.0) : new Vec3(0.0, 0.28, 0.55 * sign);
                        p.setDeltaMovement(p.getDeltaMovement().add(push));
                        p.needsSync = true;
                    }
                }
            }
        }
        if (t >= SWEEPING_PILLARS_TICKS) {
            setBossState(STATE_IDLE);
        }
    }

    /** Deterministic starfall offsets tight around the player's position (3..15 blocks) so stars threaten the player! */
    public static Vec3 prismaticStarOffset(int seed, int index) {
        long h = AetherialWorldgen.mix64(seed * 0x9E3779B97F4A7C15L ^ (index * 0x517CC1B727220A95L));
        double ang = (Long.remainderUnsigned(h, 10000L) / 10000.0D) * Math.PI * 2.0D;
        double rad = index == 0 ? 1.5D : (3.0D + (Long.remainderUnsigned(h >>> 16, 10000L) / 10000.0D) * 13.0D);
        return new Vec3(Math.cos(ang) * rad, 0.0D, Math.sin(ang) * rad);
    }

    /** 12 telegraphed falling prismatic celestial stars landing right on the ground near the player! */
    private void tickPrismaticStarfall(ServerLevel server, int t) {
        List<ServerPlayer> players = arenaPlayers(server);
        if (players.isEmpty()) {
            setBossState(STATE_IDLE);
            return;
        }
        glideToward(arenaAnchor.getX() + 0.5D, arenaAnchor.getY() + 14.0D, arenaAnchor.getZ() + 0.5D, 0.20D);
        int seed = attackParam();
        Vec3 sCenter = starCenter();
        double floorY = sCenter.y;

        // 12 stars fall staggered between tick 20 and tick 64 (each telegraphed on the ground for 18 ticks!)
        for (int i = 0; i < 12; i++) {
            int impactTick = 20 + i * 4;
            if (t == impactTick) {
                markAttackedPlayer();
                Vec3 off = prismaticStarOffset(seed, i);
                double sx = sCenter.x + off.x;
                double sz = sCenter.z + off.z;
                server.playSound(null, BlockPos.containing(sx, floorY + 1, sz),
                        SoundEvents.FIREWORK_ROCKET_TWINKLE, SoundSource.HOSTILE, 1.3F, 1.25F + (i % 4) * 0.12F);
                server.sendParticles(ParticleTypes.FIREWORK, sx, floorY + 0.5, sz, 18, 0.8, 0.4, 0.8, 0.18);
                server.sendParticles(ParticleTypes.END_ROD, sx, floorY + 0.7, sz, 10, 0.6, 0.5, 0.6, 0.12);
                for (ServerPlayer p : arenaPlayers(server)) {
                    double dx = p.getX() - sx;
                    double dz = p.getZ() - sz;
                    if (dx * dx + dz * dz <= 3.6D * 3.6D && p.getY() >= floorY - 2.0D && p.getY() <= floorY + 5.0D) {
                        p.damageCooldownTime = 0;
                        p.hurtServer(server, damageSources().indirectMagic(this, this), 14.5F);
                    }
                }
            }
        }
        if (t >= PRISMATIC_STARFALL_TICKS) {
            setBossState(STATE_IDLE);
        }
    }

    private int findGroundYBelow(BlockPos start) {
        BlockPos.MutableBlockPos p = start.mutable();
        int minY = Math.max(level().getMinY(), start.getY() - 60);
        for (int y = start.getY(); y >= minY; y--) {
            p.setY(y);
            if (!level().getBlockState(p).isAir()) {
                return y + 1;
            }
        }
        return start.getY();
    }

    private void triggerPhaseTwoTransition(ServerLevel server) {
        server.playSound(null, blockPosition(), SoundEvents.ENDER_DRAGON_GROWL, SoundSource.HOSTILE, 2.2F, 1.45F);
        server.playSound(null, blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 2.2F, 1.1F);
        broadcastToArena(server, "message.simpleskills.seraphim.phase2", ChatFormatting.GOLD);
        for (ServerPlayer p : arenaPlayers(server)) {
            Vec3 vel = p.getDeltaMovement();
            p.setDeltaMovement(vel.x, Math.max(vel.y + 0.85D, 0.85D), vel.z);
            p.needsSync = true;
        }
    }

    /** Phase 2 rising wind updraft columns across the 150x150 sky arena (great for Elytra!). */
    private void tickPhaseTwoUpdrafts(ServerLevel server) {
        if ((tickCount % 3) != 0) return;
        double floorY = arenaAnchor.getY();
        for (ServerPlayer p : arenaPlayers(server)) {
            double dist = Math.hypot(p.getX() - arenaAnchor.getX(), p.getZ() - arenaAnchor.getZ());
            if (dist <= AetherialWorldgen.BOSS_ARENA_HALF - 4 && p.getY() >= floorY && p.getY() <= floorY + 46) {
                if (p.isFallFlying() || !p.onGround()) {
                    Vec3 v = p.getDeltaMovement();
                    if (v.y < 0.55D) {
                        p.setDeltaMovement(v.x, v.y + 0.085D, v.z);
                        p.fallDistance = 0.0F;
                        p.needsSync = true;
                    }
                }
            }
        }
        if ((tickCount % 6) == 0) {
            for (int i = 0; i < 6; i++) {
                double ang = (tickCount * 0.05) + i * (Math.PI / 3.0);
                double r = 18.0 + (i % 3) * 18.0;
                double wx = arenaAnchor.getX() + Math.cos(ang) * r;
                double wz = arenaAnchor.getZ() + Math.sin(ang) * r;
                server.sendParticles(ParticleTypes.CLOUD, wx, floorY + 1.0, wz, 2, 0.5, 2.0, 0.5, 0.14);
                server.sendParticles(ParticleTypes.END_ROD, wx, floorY + 2.0, wz, 2, 0.4, 3.0, 0.4, 0.16);
            }
        }
    }

    private void tickSacredFirePatches(ServerLevel server) {
        if (firePatches.isEmpty()) return;
        var it = firePatches.iterator();
        while (it.hasNext()) {
            SacredFirePatch patch = it.next();
            patch.ticksLeft--;
            if (patch.ticksLeft <= 0) {
                it.remove();
                continue;
            }
            if ((patch.ticksLeft % 5) == 0) {
                server.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, patch.pos.x, patch.pos.y + 0.1, patch.pos.z,
                        2, 0.6, 0.1, 0.6, 0.01);
                server.sendParticles(ParticleTypes.FLAME, patch.pos.x, patch.pos.y + 0.1, patch.pos.z,
                        1, 0.5, 0.1, 0.5, 0.01);
                for (ServerPlayer p : arenaPlayers(server)) {
                    if (p.position().distanceToSqr(patch.pos) <= 1.85D * 1.85D) {
                        p.hurtServer(server, damageSources().inFire(), 3.0F);
                    }
                }
            }
        }
    }

    // =========================================================================
    // 4-STAGE 6-SECOND DEATH CINEMATIC (120 ticks)
    // =========================================================================
    private void startDeathCinematic(ServerLevel server) {
        setBossState(STATE_DYING);
        this.firePatches.clear();
        // Remove hitboxes immediately during death cinematic
        if (corePart != null) corePart.discard();
        for (int i = 0; i < EYE_COUNT; i++) {
            if (eyeParts[i] != null) eyeParts[i].discard();
        }
        // Stage 1 hitstop deep distorted bell toll
        server.playSound(null, blockPosition(), SoundEvents.BELL_RESONATE, SoundSource.HOSTILE, 2.6F, 0.52F);
        server.playSound(null, blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.HOSTILE, 1.8F, 0.55F);
    }

    private void tickDeathCinematic(ServerLevel server) {
        int t = stateTick() + 1;
        entityData.set(DATA_STATE_TICK, t);
        Vec3 c = coreWorldPos();

        // Stage 1 (0s-1.5s / ticks 1..30): Hitstop freeze -> sequential eye shatter -> vibrating fissured core
        if (t >= 11 && t <= 27 && ((t - 11) % 2 == 0)) {
            int idx = (t - 11) / 2;
            if (idx < EYE_COUNT) {
                entityData.set(DATA_ACTIVE_EYES, activeEyesMask() & ~(1 << idx));
                Vec3 ep = computeEyeWorldPos(idx, tickCount);
                server.playSound(null, BlockPos.containing(ep), SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 1.6F, 1.2F + idx * 0.08F);
                server.playSound(null, BlockPos.containing(ep), SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.HOSTILE, 1.5F, 1.4F + idx * 0.06F);
                server.sendParticles(ParticleTypes.END_ROD, ep.x, ep.y, ep.z, 10, 0.4, 0.4, 0.4, 0.12);
            }
        }

        // Stage 2 (1.5s-3.5s / ticks 30..70): Rings lose axis & drift down, wings droop shedding white-gold feather storm!
        if (t >= 30 && t <= 70) {
            setPos(getX(), getY() - 0.04D, getZ());
            if ((t % 2) == 0) {
                server.sendParticles(ParticleTypes.END_ROD, c.x, c.y, c.z, 12, 11.0, 5.0, 11.0, 0.03);
                server.sendParticles(ParticleTypes.SNOWFLAKE, c.x, c.y + 1.0, c.z, 14, 12.0, 4.0, 12.0, 0.02);
            }
        }

        // Stage 3 (3.5s-5.0s / ticks 70..100): Volumetric golden/sky-blue death beams + ascending ethereal choir riser
        if (t >= 70 && t < 100 && (t % 5 == 0)) {
            float pitch = 0.75F + ((t - 70) / 30.0F) * 1.15F;
            server.playSound(null, BlockPos.containing(c), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE, 2.0F, pitch);
            server.playSound(null, BlockPos.containing(c), SoundEvents.BEACON_AMBIENT, SoundSource.HOSTILE, 1.8F, pitch);
        }

        // Stage 4 (5.0s-6.0s / ticks 100..120): Harmless golden shockwave flash -> spiraling upward dissolution!
        if (t == 100) {
            server.playSound(null, BlockPos.containing(c), SoundEvents.BEACON_DEACTIVATE, SoundSource.HOSTILE, 2.4F, 1.45F);
            server.playSound(null, BlockPos.containing(c), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.HOSTILE, 1.6F, 1.05F);
            server.sendParticles(ColorParticleOption.create(ParticleTypes.FLASH, 0xFFFFF5C2), c.x, c.y, c.z, 2, 0.5, 0.5, 0.5, 0);
            // Gentle harmless pushback (zero block damage, zero player damage!)
            for (ServerPlayer p : arenaPlayers(server)) {
                Vec3 away = p.position().subtract(c);
                Vec3 horiz = new Vec3(away.x, 0.0, away.z);
                if (horiz.lengthSqr() > 1.0E-4) {
                    Vec3 push = horiz.normalize().scale(0.65D);
                    p.setDeltaMovement(p.getDeltaMovement().add(push.x, 0.25D, push.z));
                    p.needsSync = true;
                }
            }
        }
        if (t >= 100 && t <= DEATH_TICKS) {
            for (int k = 0; k < 14; k++) {
                double ang = t * 0.35 + k * (Math.PI * 2.0 / 14.0);
                double r = 3.0 + (t - 100) * 0.45;
                server.sendParticles(ParticleTypes.END_ROD,
                        c.x + Math.cos(ang) * r, c.y - 4.0 + (t - 100) * 0.85, c.z + Math.sin(ang) * r,
                        1, 0.1, 0.2, 0.1, 0.08);
            }
        }

        if (t >= DEATH_TICKS) {
            grantVictoryRewards(server);
            PrayerLighting.release(getUUID());
            this.discard();
        }
    }

    private void grantVictoryRewards(ServerLevel server) {
        if (rewardsGranted) return;
        rewardsGranted = true;

        List<ServerPlayer> challengers = new ArrayList<>();
        for (ServerPlayer p : server.players()) {
            if (!p.isAlive() || p.isSpectator()) continue;
            if (p.distanceToSqr(this) <= 130.0D * 130.0D) {
                challengers.add(p);
            }
        }
        // Runic Imbuement: the Seraphim never fires a normal death event, so its exclusive rune drops here.
        com.github.ob_yekt.simpleskills.imbuement.RunicDrops.grantExclusive(server, this);
        int featherCount = 2 + random.nextInt(3); // 2-4 Seraphic Feathers
        for (ServerPlayer player : challengers) {
            DatabaseManager db = DatabaseManager.getInstance();
            db.unlockSeraphimDefeated(player.getStringUUID());
            PrayerManager.refreshMenu(player);
            com.github.ob_yekt.simpleskills.advancements.RuneLegacyAdvancements.onSeraphimDefeated(player);

            // Grant Seraphic Feathers safely into inventory (or drop at feet on arena floor)
            ItemStack feathers = new ItemStack(AetherialMobs.SERAPHIC_FEATHER, featherCount);
            if (!player.getInventory().add(feathers)) {
                server.addFreshEntity(new ItemEntity(server, player.getX(), player.getY() + 0.5, player.getZ(), feathers));
            }
            player.sendSystemMessage(Component.translatable("message.simpleskills.seraphim.victory")
                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        }
    }

    private void tickClientParticles() {
        Vec3 c = coreWorldPos();
        if (bossState() == STATE_DYING && stateTick() >= 30 && stateTick() <= 100) {
            level().addParticle(ParticleTypes.END_ROD,
                    c.x + (random.nextDouble() - 0.5) * 20.0,
                    c.y + (random.nextDouble() - 0.5) * 10.0,
                    c.z + (random.nextDouble() - 0.5) * 20.0,
                    0.0, -0.06, 0.0);
        } else if ((tickCount & 1) == 0) {
            level().addParticle(ParticleTypes.END_ROD,
                    c.x + (random.nextDouble() - 0.5) * 16.0,
                    c.y + (random.nextDouble() - 0.5) * 12.0,
                    c.z + (random.nextDouble() - 0.5) * 16.0,
                    0.0, 0.02, 0.0);
        }
    }

    private void glideToward(double tx, double ty, double tz, double maxSpeed) {
        Vec3 delta = new Vec3(tx - getX(), ty - getY(), tz - getZ());
        double len = delta.length();
        if (len > 0.25D) {
            Vec3 vel = delta.scale(Math.min(maxSpeed, len * 0.14D) / len);
            setPos(getX() + vel.x, getY() + vel.y, getZ() + vel.z);
        }
    }

    private List<ServerPlayer> arenaPlayers(ServerLevel server) {
        List<ServerPlayer> out = new ArrayList<>();
        for (ServerPlayer p : server.players()) {
            if (!p.isAlive() || p.isSpectator() || p.isCreative()) continue;
            if (hasSkyArena) {
                if (Math.abs(p.getX() - arenaAnchor.getX()) <= AetherialWorldgen.BOSS_ARENA_HALF + 10
                        && Math.abs(p.getZ() - arenaAnchor.getZ()) <= AetherialWorldgen.BOSS_ARENA_HALF + 10
                        && p.getY() >= arenaAnchor.getY() - 12
                        && p.getY() <= arenaAnchor.getY() + AetherialWorldgen.BOSS_ARENA_WALL_HEIGHT + 12) {
                    out.add(p);
                }
            } else {
                if (p.distanceToSqr(this) <= 112.0D * 112.0D) {
                    out.add(p);
                }
            }
        }
        return out;
    }

    private ServerPlayer findNearestPlayer(List<ServerPlayer> players) {
        ServerPlayer best = null;
        double bestDistSq = Double.MAX_VALUE;
        for (ServerPlayer p : players) {
            double d = p.distanceToSqr(this);
            if (d < bestDistSq) {
                bestDistSq = d;
                best = p;
            }
        }
        return best;
    }

    private void faceTarget(ServerPlayer target) {
        double dx = target.getX() - getX();
        double dz = target.getZ() - getZ();
        float desiredYaw = (float) (Mth.atan2(dz, dx) * (180.0D / Math.PI)) - 90.0F;
        float nextYaw = Mth.approachDegrees(this.getYRot(), desiredYaw, 8.0F);
        this.setYRot(nextYaw);
        this.yBodyRot = nextYaw;
        this.yHeadRot = nextYaw;
    }

    private void broadcastToArena(ServerLevel server, String key, ChatFormatting fmt) {
        Component msg = Component.translatable(key).withStyle(fmt);
        for (ServerPlayer p : arenaPlayers(server)) {
            p.sendSystemMessage(msg, true);
        }
    }

    private void setBossState(int state) {
        entityData.set(DATA_BOSS_STATE, state);
        entityData.set(DATA_STATE_TICK, 0);
    }

    @Override
    public void remove(RemovalReason reason) {
        if (level() instanceof ServerLevel) {
            PrayerLighting.release(getUUID());
            if (corePart != null) corePart.discard();
            for (int i = 0; i < EYE_COUNT; i++) {
                if (eyeParts[i] != null) eyeParts[i].discard();
            }
        }
        super.remove(reason);
    }

    @Override public boolean causeFallDamage(double fallDistance, float damageMultiplier, DamageSource source) { return false; }
    @Override protected void checkFallDamage(double y, boolean onGround, BlockState state, BlockPos pos) {}
    @Override public boolean removeWhenFarAway(double distanceToClosestPlayer) { return false; }
    @Override public boolean fireImmune() { return true; }
    @Override protected SoundEvent getAmbientSound() { return SoundEvents.BEACON_AMBIENT; }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.AMETHYST_BLOCK_CHIME; }
    @Override protected SoundEvent getDeathSound() { return SoundEvents.BEACON_DEACTIVATE; }

    private static final class SacredFirePatch {
        final Vec3 pos;
        int ticksLeft;

        SacredFirePatch(Vec3 pos, int ticksLeft) {
            this.pos = pos;
            this.ticksLeft = ticksLeft;
        }
    }
}
