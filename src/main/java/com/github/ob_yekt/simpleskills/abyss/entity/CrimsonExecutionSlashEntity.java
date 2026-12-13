package com.github.ob_yekt.simpleskills.abyss.entity;

import com.github.ob_yekt.simpleskills.Simpleskills;
import java.util.UUID;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.DustParticleOptions;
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
 * The crimson execution cut an Abyss boss deals to a golem fighting near it.
 * <ul>
 *   <li>Ticks 0..{@link #HIT_TICK}-1: a thin red warning line grows across the golem (it follows it).</li>
 *   <li>{@link #HIT_TICK}: a huge crimson crescent cuts through it and kills it outright.</li>
 *   <li>Then the crescent lingers and fades until {@link #MAX_LIFE}.</li>
 * </ul>
 * Not saved to disk; see {@link BossGolemExecution}.
 */
public final class CrimsonExecutionSlashEntity extends Entity {
    public static final int MAX_LIFE = 22;
    public static final int HIT_TICK = 8;
    private static final int CRIMSON = 0xD0101C;

    public static final EntityType<CrimsonExecutionSlashEntity> TYPE = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "crimson_execution_slash"),
            EntityType.Builder.<CrimsonExecutionSlashEntity>of(CrimsonExecutionSlashEntity::new, MobCategory.MISC)
                    .sized(0.2F, 0.2F)
                    .clientTrackingRange(64)
                    .updateInterval(1)
                    .build(ResourceKey.create(Registries.ENTITY_TYPE,
                            Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "crimson_execution_slash")))
    );

    public static void register() { /* Trigger static init before registries freeze. */ }

    private static final EntityDataAccessor<Float> DATA_YAW =
            SynchedEntityData.defineId(CrimsonExecutionSlashEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_ROLL =
            SynchedEntityData.defineId(CrimsonExecutionSlashEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_LIFE =
            SynchedEntityData.defineId(CrimsonExecutionSlashEntity.class, EntityDataSerializers.INT);

    private UUID bossUuid;
    private UUID targetUuid;
    private int life;

    public CrimsonExecutionSlashEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public CrimsonExecutionSlashEntity(ServerLevel level, Entity boss, LivingEntity target, float yawDeg, float rollRad) {
        this(TYPE, level);
        this.bossUuid = boss.getUUID();
        this.targetUuid = target.getUUID();
        setPos(target.getX(), target.getY() + target.getBbHeight() * 0.5D, target.getZ());
        entityData.set(DATA_YAW, yawDeg);
        entityData.set(DATA_ROLL, rollRad);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_YAW, 0.0F)
                .define(DATA_ROLL, 0.7F)
                .define(DATA_LIFE, 0);
    }

    @Override protected void readAdditionalSaveData(ValueInput input) {}
    @Override protected void addAdditionalSaveData(ValueOutput output) {}

    public float slashYaw() { return entityData.get(DATA_YAW); }
    public float slashRoll() { return entityData.get(DATA_ROLL); }
    public int life() { return level().isClientSide() ? Math.max(life, entityData.get(DATA_LIFE)) : life; }

    /** True while this cut is still on its way to {@code target}, so it is not marked twice. */
    public boolean isPendingOn(UUID target) {
        return life < HIT_TICK && target.equals(this.targetUuid);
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

        Entity targetEnt = targetUuid != null ? server.getEntity(targetUuid) : null;
        LivingEntity victim = targetEnt instanceof LivingEntity living && living.isAlive() ? living : null;
        if (life <= HIT_TICK && victim != null) {
            setPos(victim.getX(), victim.getY() + victim.getBbHeight() * 0.5D, victim.getZ());
            if (life < HIT_TICK) {
                // Pin it in place for the warning: the mark is inescapable.
                victim.setDeltaMovement(0.0D, Math.min(0.0D, victim.getDeltaMovement().y), 0.0D);
                if (victim instanceof net.minecraft.world.entity.Mob mob) mob.getNavigation().stop();
                server.sendParticles(new DustParticleOptions(CRIMSON, 1.4F), getX(), getY(), getZ(),
                        3, 0.45D, 0.8D, 0.45D, 0.0D);
            }
        }

        if (life == HIT_TICK) {
            if (victim != null) {
                Entity boss = bossUuid != null ? server.getEntity(bossUuid) : null;
                DamageSource src = boss instanceof LivingEntity lb
                        ? lb.damageSources().mobAttack(lb)
                        : damageSources().magic();
                victim.damageCooldownTime = 0;
                victim.hurtServer(server, src, Float.MAX_VALUE);
                if (victim.isAlive()) victim.kill(server);
            }
            Vec3 p = position();
            server.playSound(null, blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 1.6F, 0.55F);
            server.playSound(null, blockPosition(), SoundEvents.ITEM_BREAK.value(), SoundSource.HOSTILE, 1.2F, 0.6F);
            server.sendParticles(ParticleTypes.SWEEP_ATTACK, p.x, p.y, p.z, 3, 0.4D, 0.4D, 0.4D, 0.0D);
            server.sendParticles(ParticleTypes.DAMAGE_INDICATOR, p.x, p.y, p.z, 14, 0.5D, 0.7D, 0.5D, 0.25D);
            server.sendParticles(new DustParticleOptions(CRIMSON, 2.2F), p.x, p.y, p.z, 40, 0.9D, 1.1D, 0.9D, 0.05D);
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
