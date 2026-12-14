package com.github.ob_yekt.simpleskills.summoning;

import com.github.ob_yekt.simpleskills.Simpleskills;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.DustParticleOptions;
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
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * A creature's Shadow Aura left where it died. Not an item: it floats over a summoning circle until the
 * owner performs the Shadow Extraction ritual, it expires, or every attempt fails.
 * All rolls and state transitions happen on the server; the client only animates the synced phase.
 */
public final class ShadowAuraEntity extends Entity {
    public static final EntityType<ShadowAuraEntity> TYPE = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "shadow_aura"),
            EntityType.Builder.<ShadowAuraEntity>of(ShadowAuraEntity::new, MobCategory.MISC)
                    .sized(0.9F, 1.2F)
                    .clientTrackingRange(10)
                    .updateInterval(4)
                    .fireImmune()
                    .build(ResourceKey.create(Registries.ENTITY_TYPE,
                            Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "shadow_aura"))));

    public static void register() { /* Trigger class initialization before registries freeze. */ }

    public static final int PHASE_RISING = 0;
    public static final int PHASE_IDLE = 1;
    public static final int PHASE_FAILED = 2;
    public static final int PHASE_SUCCESS = 3;
    public static final int PHASE_DISSIPATE = 4;

    public static final int RISING_TICKS = 24;
    public static final int FAILED_TICKS = 24;
    public static final int SUCCESS_TICKS = 100;
    public static final int DISSIPATE_TICKS = 44;

    private static final EntityDataAccessor<String> DATA_MOB =
            SynchedEntityData.defineId(ShadowAuraEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Integer> DATA_PHASE =
            SynchedEntityData.defineId(ShadowAuraEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Long> DATA_PHASE_TIME =
            SynchedEntityData.defineId(ShadowAuraEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Integer> DATA_TIER =
            SynchedEntityData.defineId(ShadowAuraEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_ATTEMPTS =
            SynchedEntityData.defineId(ShadowAuraEntity.class, EntityDataSerializers.INT);
    /** Entity id of the player who will receive the energy at the end of a successful extraction. */
    private static final EntityDataAccessor<Integer> DATA_ABSORBER =
            SynchedEntityData.defineId(ShadowAuraEntity.class, EntityDataSerializers.INT);
    /** Displayed creature level (label "Elite Shadow Wolf (Level 24)"). */
    private static final EntityDataAccessor<Integer> DATA_LEVEL =
            SynchedEntityData.defineId(ShadowAuraEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_MOB_LEVEL =
            SynchedEntityData.defineId(ShadowAuraEntity.class, EntityDataSerializers.INT);
    /** Creature max health and attack, synced for the label; the server keeps the exact values below. */
    private static final EntityDataAccessor<Float> DATA_MAX_HEALTH =
            SynchedEntityData.defineId(ShadowAuraEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_ATTACK =
            SynchedEntityData.defineId(ShadowAuraEntity.class, EntityDataSerializers.FLOAT);

    // ----- server state -----
    private UUID ownerUuid;
    private double maxHealth = 1.0;
    private double attack = 0.0;
    private int mobLevel = 1;
    private boolean wildVariant;
    /** WildMobPower mask and Magic spell of the slain creature; the extracted shadow inherits them. */
    private int wildPowers;
    private int wildSpell = -1;
    private int lifeTicks;
    private int maxLifeTicks = 6000;
    private boolean resolved;
    private long busyUntil;
    /** Set when the success roll happened: the reward was already granted and only the cinematic remains. */
    private UUID rewardedPlayer;
    private ShadowExtractionService.Reward pendingReward;

    public ShadowAuraEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    public static ShadowAuraEntity create(ServerLevel level, Vec3 pos, EntityType<?> mobType, MobProfile profile,
                                          UUID owner, int lifetimeTicks) {
        ShadowAuraEntity aura = new ShadowAuraEntity(TYPE, level);
        aura.setPos(pos.x, pos.y + 0.05, pos.z);
        aura.entityData.set(DATA_MOB, EntityType.getKey(mobType).toString());
        aura.entityData.set(DATA_TIER, profile.tier().ordinal());
        aura.entityData.set(DATA_LEVEL, SummoningBalance.shadowLevel(profile.mobLevel(), 0));
        aura.entityData.set(DATA_MOB_LEVEL, profile.mobLevel());
        aura.setCreatureStats(profile.maxHealth(), profile.attack());
        aura.mobLevel = profile.mobLevel();
        aura.wildVariant = profile.wildVariant();
        aura.ownerUuid = owner;
        aura.maxLifeTicks = lifetimeTicks;
        aura.setPhase(PHASE_RISING);
        return aura;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_MOB, "minecraft:pig")
                .define(DATA_PHASE, PHASE_IDLE)
                .define(DATA_PHASE_TIME, 0L)
                .define(DATA_TIER, 0)
                .define(DATA_ATTEMPTS, 0)
                .define(DATA_ABSORBER, -1)
                .define(DATA_LEVEL, 1)
                .define(DATA_MOB_LEVEL, 1)
                .define(DATA_MAX_HEALTH, 1.0F)
                .define(DATA_ATTACK, 0.0F);
    }

    // =====================================================================================
    // Accessors
    // =====================================================================================

    public String mobId() {
        return entityData.get(DATA_MOB);
    }

    public Optional<EntityType<?>> mobType() {
        Identifier id = Identifier.tryParse(mobId());
        return id == null ? Optional.empty() : BuiltInRegistries.ENTITY_TYPE.getOptional(id);
    }

    public ShadowTier tier() {
        ShadowTier[] all = ShadowTier.values();
        return all[Mth.clamp(entityData.get(DATA_TIER), 0, all.length - 1)];
    }

    public int shadowLevel() {
        return entityData.get(DATA_LEVEL);
    }

    public int mobLevel() {
        return entityData.get(DATA_MOB_LEVEL);
    }

    public boolean wildVariant() {
        return wildVariant;
    }

    public int wildPowers() {
        return wildPowers;
    }

    public int wildSpell() {
        return wildSpell;
    }

    public void setWildPowers(int powers, int spell) {
        this.wildPowers = powers;
        this.wildSpell = WildMobPower.MAGIC.in(powers) ? spell : -1;
    }

    public int phase() {
        return entityData.get(DATA_PHASE);
    }

    /** Ticks since the current phase started, using synced game time (identical on client and server). */
    public float phaseAge(float partialTick) {
        return Math.max(0.0F, (float) (level().getGameTime() - entityData.get(DATA_PHASE_TIME)) + partialTick);
    }

    public int attemptsUsed() {
        return entityData.get(DATA_ATTEMPTS);
    }

    public int absorberId() {
        return entityData.get(DATA_ABSORBER);
    }

    public UUID ownerUuid() {
        return ownerUuid;
    }

    public double maxHealth() {
        return level().isClientSide() ? entityData.get(DATA_MAX_HEALTH) : maxHealth;
    }

    public double attack() {
        return level().isClientSide() ? entityData.get(DATA_ATTACK) : attack;
    }

    private void setCreatureStats(double health, double damage) {
        maxHealth = health;
        attack = damage;
        entityData.set(DATA_MAX_HEALTH, (float) health);
        entityData.set(DATA_ATTACK, (float) damage);
    }

    public boolean isResolved() {
        return resolved;
    }

    public int remainingLifeTicks() {
        return Math.max(0, maxLifeTicks - lifeTicks);
    }

    private void setPhase(int phase) {
        entityData.set(DATA_PHASE, phase);
        entityData.set(DATA_PHASE_TIME, level().getGameTime());
    }

    // =====================================================================================
    // Server transitions (called by ShadowExtractionService)
    // =====================================================================================

    boolean isBusy() {
        return level().getGameTime() < busyUntil || phase() == PHASE_RISING;
    }

    void markFailed(boolean exhausted) {
        entityData.set(DATA_ATTEMPTS, attemptsUsed() + 1);
        if (exhausted) {
            resolved = true;
            setPhase(PHASE_DISSIPATE);
            busyUntil = Long.MAX_VALUE;
        } else {
            setPhase(PHASE_FAILED);
            busyUntil = level().getGameTime() + FAILED_TICKS;
        }
    }

    void markSucceeded(ServerPlayer player, ShadowExtractionService.Reward reward) {
        entityData.set(DATA_ATTEMPTS, attemptsUsed() + 1);
        entityData.set(DATA_ABSORBER, player.getId());
        resolved = true;
        rewardedPlayer = player.getUUID();
        pendingReward = reward;
        busyUntil = Long.MAX_VALUE;
        setPhase(PHASE_SUCCESS);
    }

    // =====================================================================================
    // Tick
    // =====================================================================================

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) {
            ShadowAuraParticles.tick(this);
            return;
        }
        ServerLevel server = (ServerLevel) level();
        float age = phaseAge(0.0F);
        switch (phase()) {
            case PHASE_RISING -> {
                if (age >= RISING_TICKS) setPhase(PHASE_IDLE);
            }
            case PHASE_FAILED -> {
                if (age >= FAILED_TICKS) setPhase(PHASE_IDLE);
            }
            case PHASE_SUCCESS -> tickSuccess(server, age);
            case PHASE_DISSIPATE -> {
                if (age >= DISSIPATE_TICKS) discard();
            }
            default -> {
                lifeTicks++;
                if (tickCount % 60 == 0) {
                    server.playSound(null, getX(), getY(), getZ(), SoundEvents.SOUL_ESCAPE.value(), SoundSource.NEUTRAL,
                            0.35F, 0.55F + random.nextFloat() * 0.2F);
                }
                if (lifeTicks >= maxLifeTicks) {
                    resolved = true;
                    busyUntil = Long.MAX_VALUE;
                    setPhase(PHASE_DISSIPATE);
                    server.playSound(null, getX(), getY(), getZ(), SoundEvents.SOUL_ESCAPE.value(), SoundSource.NEUTRAL, 1.0F, 0.4F);
                }
            }
        }
    }

    private void tickSuccess(ServerLevel server, float age) {
        int a = (int) age;
        if (a == 1) {
            server.playSound(null, getX(), getY(), getZ(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.2F, 0.6F);
        } else if (a == 30) {
            server.playSound(null, getX(), getY(), getZ(), SoundEvents.WARDEN_EMERGE, SoundSource.PLAYERS, 0.9F, 1.4F);
        } else if (a == 66) {
            server.playSound(null, getX(), getY(), getZ(), SoundEvents.ENDER_EYE_DEATH, SoundSource.PLAYERS, 1.0F, 0.6F);
        }
        if (a >= SUCCESS_TICKS) {
            ServerPlayer player = rewardedPlayer == null ? null : server.getServer().getPlayerList().getPlayer(rewardedPlayer);
            if (player != null && pendingReward != null) {
                server.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_LEVELUP,
                        SoundSource.PLAYERS, 0.8F, 0.7F);
                ShadowExtractionService.announce(player, pendingReward);
            }
            discard();
        }
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand, Vec3 location) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (level().isClientSide()) return InteractionResult.SUCCESS;
        if (player instanceof ServerPlayer serverPlayer) {
            ShadowExtractionService.open(serverPlayer, this);
        }
        return InteractionResult.CONSUME;
    }

    boolean canBeUsedBy(ServerPlayer player) {
        return !SummoningConfig.auraOwnerOnly || ownerUuid == null || ownerUuid.equals(player.getUUID());
    }

    void denyNotOwner(ServerPlayer player) {
        player.sendSystemMessage(Component.translatable("summoning.simpleskills.aura.not_owner"), true);
    }

    // =====================================================================================
    // Entity plumbing
    // =====================================================================================

    @Override
    public boolean isPickable() {
        return !resolved || level().isClientSide();
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        return false;
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    public boolean shouldBeSaved() {
        // A resolved aura (reward already granted, or dissipating) must never come back after a reload.
        return !resolved && super.shouldBeSaved();
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        output.putString("Mob", mobId());
        output.putInt("Tier", entityData.get(DATA_TIER));
        output.putInt("Attempts", attemptsUsed());
        output.putInt("Level", shadowLevel());
        output.putInt("MobLevel", mobLevel());
        output.putBoolean("WildVariant", wildVariant);
        output.putInt("WildPowers", wildPowers);
        output.putInt("WildSpell", wildSpell);
        output.putDouble("MaxHealth", maxHealth);
        output.putDouble("Attack", attack);
        output.putInt("Life", lifeTicks);
        output.putInt("MaxLife", maxLifeTicks);
        if (ownerUuid != null) output.putString("Owner", ownerUuid.toString());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        entityData.set(DATA_MOB, input.getStringOr("Mob", "minecraft:pig"));
        entityData.set(DATA_TIER, input.getIntOr("Tier", 0));
        entityData.set(DATA_ATTEMPTS, input.getIntOr("Attempts", 0));
        setCreatureStats(input.getDoubleOr("MaxHealth", 1.0), input.getDoubleOr("Attack", 0.0));
        mobLevel = Math.max(1, Math.min(99, input.getIntOr("MobLevel", 1)));
        wildVariant = input.getBooleanOr("WildVariant", false);
        setWildPowers(input.getIntOr("WildPowers", 0), input.getIntOr("WildSpell", -1));
        entityData.set(DATA_MOB_LEVEL, mobLevel);
        int savedLevel = input.getIntOr("Level", 0);
        if (savedLevel <= 0) {
            savedLevel = mobLevel;
        }
        entityData.set(DATA_LEVEL, savedLevel);
        lifeTicks = input.getIntOr("Life", 0);
        maxLifeTicks = input.getIntOr("MaxLife", 6000);
        String owner = input.getStringOr("Owner", "");
        try {
            ownerUuid = owner.isEmpty() ? null : UUID.fromString(owner);
        } catch (IllegalArgumentException e) {
            ownerUuid = null;
        }
        // After a reload the ritual always resumes from the idle state.
        entityData.set(DATA_PHASE, PHASE_IDLE);
    }

    /** Dust particle in a given ARGB colour (shared by server bursts and client ambience). */
    public static DustParticleOptions dust(int argb, float scale) {
        return new DustParticleOptions(argb & 0xFFFFFF, scale);
    }

    public static void burst(ServerLevel level, Vec3 at, int count, double spread) {
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, at.x, at.y, at.z, count, spread, spread, spread, 0.05);
        level.sendParticles(ParticleTypes.SMOKE, at.x, at.y, at.z, count / 2, spread, spread * 0.5, spread, 0.02);
    }
}
