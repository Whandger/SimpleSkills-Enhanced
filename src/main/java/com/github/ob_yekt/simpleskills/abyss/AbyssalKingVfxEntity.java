package com.github.ob_yekt.simpleskills.abyss;

import com.github.ob_yekt.simpleskills.Simpleskills;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * Server-tracked carrier for the Fallen King's procedural effects. The client renderer
 * (AbyssalKingVfxRenderer) draws everything from these few synced values:
 * <ul>
 *   <li>{@link #KIND_RIFTS}: placed at the throne-hall origin (castle center). Space rifts are
 *       seeded from that block position and laid on the hall's inner walls and floor, so every
 *       castle gets its own fixed pattern. Lives until the seal opens.</li>
 *   <li>{@link #KIND_FLIGHT}: follows the King (owner) while he flies: void wings, sigil, orbs.</li>
 *   <li>{@link #KIND_SHOCKWAVE}: the landing impact of his dive.</li>
 * </ul>
 * None of them is saved to disk.
 */
public final class AbyssalKingVfxEntity extends Entity {
    public static final int KIND_RIFTS = 0;
    public static final int KIND_FLIGHT = 1;
    public static final int KIND_SHOCKWAVE = 2;
    /** Awakening: void energy converging on the King (follows him). */
    public static final int KIND_CHARGE = 3;
    /** The awakening blast: rings, shock wall and dome sweeping the hall. */
    public static final int KIND_BURST = 4;
    /** Levitation aura while he rises, rebuilds the hall and walks down the air (follows him). */
    public static final int KIND_ASCENSION = 5;
    /** A rune ripple left under each step of his walk through the air. */
    public static final int KIND_STEP = 6;
    /** {@link #KIND_ASCENSION} param: + this when he is walking down toward the player. */
    public static final int PARAM_WALKING = 1000;

    public static void register() { /* Forces registration before the registries freeze. */ }

    public static final EntityType<AbyssalKingVfxEntity> TYPE = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "abyssal_king_vfx"),
            EntityType.Builder.<AbyssalKingVfxEntity>of(AbyssalKingVfxEntity::new, MobCategory.MISC)
                    .sized(0.05F, 0.05F)
                    .clientTrackingRange(10)
                    .updateInterval(1)
                    .build(ResourceKey.create(Registries.ENTITY_TYPE,
                            Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "abyssal_king_vfx"))));

    private static final EntityDataAccessor<Integer> KIND =
            SynchedEntityData.defineId(AbyssalKingVfxEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> LIFE =
            SynchedEntityData.defineId(AbyssalKingVfxEntity.class, EntityDataSerializers.INT);
    /** 0 = lives until discarded. */
    private static final EntityDataAccessor<Integer> DURATION =
            SynchedEntityData.defineId(AbyssalKingVfxEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> OWNER =
            SynchedEntityData.defineId(AbyssalKingVfxEntity.class, EntityDataSerializers.INT);
    /** Kind-specific value; for ASCENSION the intensity 0..100 (+ PARAM_WALKING). */
    private static final EntityDataAccessor<Integer> PARAM =
            SynchedEntityData.defineId(AbyssalKingVfxEntity.class, EntityDataSerializers.INT);

    private int life;

    public AbyssalKingVfxEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public static AbyssalKingVfxEntity spawn(ServerLevel level, int kind, Vec3 pos, int duration, int ownerId) {
        AbyssalKingVfxEntity entity = new AbyssalKingVfxEntity(TYPE, level);
        entity.setPos(pos);
        entity.entityData.set(KIND, kind);
        entity.entityData.set(DURATION, duration);
        entity.entityData.set(OWNER, ownerId);
        level.addFreshEntity(entity);
        return entity;
    }

    public int kind() { return this.entityData.get(KIND); }
    public int life() { return Math.max(this.life, this.entityData.get(LIFE)); }
    public int duration() { return this.entityData.get(DURATION); }
    public int ownerId() { return this.entityData.get(OWNER); }
    public int param() { return this.entityData.get(PARAM); }

    public void setParam(int value) {
        if (this.entityData.get(PARAM) != value) this.entityData.set(PARAM, value);
    }

    private boolean followsOwner() {
        int kind = kind();
        return kind == KIND_FLIGHT || kind == KIND_CHARGE || kind == KIND_ASCENSION;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(KIND, KIND_RIFTS).define(LIFE, 0).define(DURATION, 0).define(OWNER, -1).define(PARAM, 0);
    }

    @Override
    public void tick() {
        super.tick();
        this.life++;
        if (this.level().isClientSide()) return;

        if (this.life % 5 == 0 || this.life < 5) this.entityData.set(LIFE, this.life);
        if (followsOwner()) {
            Entity owner = this.level().getEntity(ownerId());
            if (owner == null || !owner.isAlive()) {
                discard();
                return;
            }
            this.setPos(owner.position());
        }
        int duration = duration();
        if (duration > 0 && this.life >= duration) discard();
    }

    @Override public boolean shouldBeSaved() { return false; }
    @Override public boolean isPickable() { return false; }
    @Override public boolean isAttackable() { return false; }
    @Override public boolean hurtServer(ServerLevel level, DamageSource source, float amount) { return false; }
    @Override protected void readAdditionalSaveData(ValueInput input) { }
    @Override protected void addAdditionalSaveData(ValueOutput output) { }
}
