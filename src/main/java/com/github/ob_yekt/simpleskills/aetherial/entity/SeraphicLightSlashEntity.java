package com.github.ob_yekt.simpleskills.aetherial.entity;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.github.ob_yekt.simpleskills.prayer.PrayerLighting;
import com.github.ob_yekt.simpleskills.prayer.PrayerLightingBlocks;
import java.util.UUID;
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
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * Radiant light-slash spawned by the Seraphic Blade on hit:
 * - Ticks 1..3: bright golden-white slash line flashes across the mob + yellow ColorLight illuminates the area.
 * - Tick 4: executes the SECOND light-slash attack cutting clean through the target for bonus Holy damage!
 * - Ticks 5..14: luminous golden crescent lingers & fades while decaying the warm yellow light.
 */
public final class SeraphicLightSlashEntity extends Entity {
    public static final int MAX_LIFE = 14;
    public static final int SLASH_HIT_TICK = 4;

    public static final EntityType<SeraphicLightSlashEntity> TYPE = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "seraphic_light_slash"),
            EntityType.Builder.<SeraphicLightSlashEntity>of(SeraphicLightSlashEntity::new, MobCategory.MISC)
                    .sized(0.2F, 0.2F)
                    .clientTrackingRange(64)
                    .updateInterval(1)
                    .build(ResourceKey.create(Registries.ENTITY_TYPE,
                            Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "seraphic_light_slash")))
    );

    public static void register() { /* Trigger static init before registries freeze. */ }

    private static final EntityDataAccessor<Float> DATA_YAW =
            SynchedEntityData.defineId(SeraphicLightSlashEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_PITCH =
            SynchedEntityData.defineId(SeraphicLightSlashEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_ROLL =
            SynchedEntityData.defineId(SeraphicLightSlashEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_LIFE =
            SynchedEntityData.defineId(SeraphicLightSlashEntity.class, EntityDataSerializers.INT);

    private UUID attackerUuid;
    private UUID targetUuid;
    private Vec3 targetLocalOffset = Vec3.ZERO;
    private float bonusDamage = 8.5F;
    private int life;

    public SeraphicLightSlashEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public SeraphicLightSlashEntity(ServerLevel level, LivingEntity attacker, LivingEntity target,
                                    float yawDeg, float pitchRad, float rollRad, Vec3 localOffset, float bonusDamage) {
        this(TYPE, level);
        this.attackerUuid = attacker.getUUID();
        this.targetUuid = target.getUUID();
        this.targetLocalOffset = localOffset;
        this.bonusDamage = bonusDamage;
        setPos(target.getX() + localOffset.x, target.getY() + localOffset.y, target.getZ() + localOffset.z);
        entityData.set(DATA_YAW, yawDeg);
        entityData.set(DATA_PITCH, pitchRad);
        entityData.set(DATA_ROLL, rollRad);
        entityData.set(DATA_LIFE, 0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_YAW, 0.0F)
                .define(DATA_PITCH, 0.0F)
                .define(DATA_ROLL, 0.65F)
                .define(DATA_LIFE, 0);
    }

    @Override protected void readAdditionalSaveData(ValueInput input) {}
    @Override protected void addAdditionalSaveData(ValueOutput output) {}

    public float slashYaw() { return entityData.get(DATA_YAW); }
    public float slashPitch() { return entityData.get(DATA_PITCH); }
    public float slashRoll() { return entityData.get(DATA_ROLL); }
    public int life() { return level().isClientSide() ? Math.max(life, entityData.get(DATA_LIFE)) : life; }

    @Override
    public void remove(RemovalReason reason) {
        if (level() instanceof ServerLevel) {
            PrayerLighting.release(getUUID());
        }
        super.remove(reason);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) {
            life = Math.max(life + 1, entityData.get(DATA_LIFE));
            return;
        }
        if (!(level() instanceof ServerLevel server)) return;

        life++;
        entityData.set(DATA_LIFE, life);

        // Track target center + random slash offset until the 2nd slash strikes
        Entity targetEnt = targetUuid != null ? server.getEntity(targetUuid) : null;
        if (life <= SLASH_HIT_TICK && targetEnt instanceof LivingEntity living && living.isAlive()) {
            setPos(living.getX() + targetLocalOffset.x,
                    living.getY() + targetLocalOffset.y,
                    living.getZ() + targetLocalOffset.z);
        }

        // Warm yellow ColorLight illuminating the environment around the light slash!
        int lightLvl = life <= SLASH_HIT_TICK ? 15 : Math.max(2, 15 - (life - SLASH_HIT_TICK) * 2);
        PrayerLighting.updatePoint(getUUID(), server, PrayerLightingBlocks.ANGELIC_LASER, lightLvl, position(), tickCount);

        // Execute the SECOND attack: radiant light slash cutting clean through the mob!
        if (life == SLASH_HIT_TICK) {
            if (targetEnt instanceof LivingEntity victim && victim.isAlive()) {
                Entity atkEnt = attackerUuid != null ? server.getEntity(attackerUuid) : null;
                DamageSource src = (atkEnt instanceof LivingEntity attacker)
                        ? attacker.damageSources().indirectMagic(attacker, attacker)
                        : damageSources().magic();
                victim.damageCooldownTime = 0; // Guaranteed 2nd hit right after melee strike!
                victim.hurtServer(server, src, bonusDamage);
            }
            Vec3 p = position();
            server.playSound(null, blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.9F, 1.55F);
            server.playSound(null, blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 0.85F, 1.65F);
            server.sendParticles(ParticleTypes.END_ROD, p.x, p.y, p.z, 12, 0.65, 0.5, 0.65, 0.14);
            server.sendParticles(ParticleTypes.FIREWORK, p.x, p.y, p.z, 6, 0.45, 0.4, 0.45, 0.10);
        }

        if (life >= MAX_LIFE) {
            discard();
        }
    }

    @Override public boolean shouldRender(double x, double y, double z) { return true; }
    @Override public boolean isPickable() { return false; }
    @Override public boolean isPushable() { return false; }
    @Override public boolean canBeHitByProjectile() { return false; }
    @Override public boolean hurtServer(ServerLevel level, DamageSource source, float amount) { return false; }
}
