package com.github.ob_yekt.simpleskills.aetherial.entity;

import com.github.ob_yekt.simpleskills.Simpleskills;
import java.util.UUID;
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
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * Lightweight invisible hitbox entity for the Celestial Seraphim's multi-part weakpoints:
 * - partIndex == -1: 3x3x3 Radiant Core hitbox (central weakpoint, large enough for Elytra dives)
 * - partIndex 0..7: 1.2x1.2 Ring Eye hitboxes moving live along the three rotating rings
 *
 * Works natively with arrows, tridents, crossbows, swords, Elytra dives, and Prayer spells.
 */
public final class SeraphimPartEntity extends Entity {
    public static final EntityType<SeraphimPartEntity> CORE_TYPE = registerType("seraphim_core_part", 3.2F, 3.2F);
    public static final EntityType<SeraphimPartEntity> EYE_TYPE = registerType("seraphim_eye_part", 1.35F, 1.35F);

    private static final EntityDataAccessor<Integer> DATA_PART_INDEX =
            SynchedEntityData.defineId(SeraphimPartEntity.class, EntityDataSerializers.INT);

    private UUID parentUuid;
    private int partIndex = -1; // -1 = Core, 0..7 = Ring Eyes

    private static EntityType<SeraphimPartEntity> registerType(String path, float w, float h) {
        Identifier id = Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, path);
        return Registry.register(
                BuiltInRegistries.ENTITY_TYPE,
                id,
                EntityType.Builder.<SeraphimPartEntity>of(SeraphimPartEntity::new, MobCategory.MISC)
                        .sized(w, h)
                        .clientTrackingRange(96)
                        .updateInterval(1)
                        .build(ResourceKey.create(Registries.ENTITY_TYPE, id))
        );
    }

    public static void register() { /* Force registration before registries freeze. */ }

    public SeraphimPartEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public SeraphimPartEntity(EntityType<?> type, ServerLevel level, CelestialSeraphimEntity parent, int partIndex) {
        this(type, level);
        this.parentUuid = parent.getUUID();
        this.partIndex = partIndex;
        entityData.set(DATA_PART_INDEX, partIndex);
        setPos(parent.getX(), parent.getY() + 12.0, parent.getZ());
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_PART_INDEX, -1);
    }

    @Override protected void readAdditionalSaveData(ValueInput input) {}
    @Override protected void addAdditionalSaveData(ValueOutput output) {}

    public int partIndex() { return entityData.get(DATA_PART_INDEX); }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide() && level() instanceof ServerLevel server) {
            Entity parent = parentUuid != null ? server.getEntity(parentUuid) : null;
            if (!(parent instanceof CelestialSeraphimEntity boss) || boss.isRemoved() || boss.isDyingCinematic()) {
                discard();
            }
        }
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (parentUuid == null) return false;
        Entity parent = level.getEntity(parentUuid);
        if (!(parent instanceof CelestialSeraphimEntity boss) || boss.isRemoved() || boss.isDyingCinematic()) {
            return false;
        }
        return boss.onPartHit(level, this.partIndex, source, amount, position());
    }

    /** The boss this part belongs to (server side), or null if it is gone. */
    public CelestialSeraphimEntity parentBoss(ServerLevel level) {
        if (parentUuid == null) return null;
        Entity parent = level.getEntity(parentUuid);
        return parent instanceof CelestialSeraphimEntity boss && !boss.isRemoved() && !boss.isDyingCinematic()
                ? boss : null;
    }

    /** Server: whether a spell should stop here (the core, or an eye that is still lit). */
    public boolean isSpellSolid(ServerLevel level) {
        CelestialSeraphimEntity boss = parentBoss(level);
        return boss != null && boss.isPartSolid(this.partIndex);
    }

    @Override public boolean isPickable() { return true; }
    @Override public boolean canBeHitByProjectile() { return true; }
    @Override public boolean isPushable() { return false; }
    @Override public boolean shouldRender(double x, double y, double z) { return false; }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return super.getDimensions(pose);
    }
}
