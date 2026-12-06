package com.github.ob_yekt.simpleskills.abyss;

import com.github.ob_yekt.simpleskills.Simpleskills;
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
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;

/**
 * A crescent of light cut loose from a katana: flies straight, ignores gravity, pierces every
 * valid target once and bursts on the first block it meets. Fired by the Abyssal Samurai at range
 * and by a player swinging the katana in Lakai mode. All visuals are procedural geometry in
 * KatanaBladeWaveRenderer; the server only moves it and resolves hits.
 */
public final class KatanaBladeWaveEntity extends Entity {
    public static final double SPEED = 1.4D;
    public static final int MAX_LIFE = 30;
    /** Half-width of the crescent: how far to each side it cuts. */
    public static final double HALF_WIDTH = 1.5D;
    private static final double HALF_HEIGHT = 0.7D;

    public static void register() { /* Forces registration before the registries freeze. */ }

    public static final EntityType<KatanaBladeWaveEntity> TYPE = Registry.register(BuiltInRegistries.ENTITY_TYPE,
            Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "katana_blade_wave"),
            EntityType.Builder.<KatanaBladeWaveEntity>of(KatanaBladeWaveEntity::new, MobCategory.MISC)
                    .sized(0.5F, 0.5F)
                    .clientTrackingRange(8)
                    .updateInterval(1)
                    .build(ResourceKey.create(Registries.ENTITY_TYPE,
                            Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "katana_blade_wave"))));

    private static final EntityDataAccessor<Float> DIR_X =
            SynchedEntityData.defineId(KatanaBladeWaveEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DIR_Y =
            SynchedEntityData.defineId(KatanaBladeWaveEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DIR_Z =
            SynchedEntityData.defineId(KatanaBladeWaveEntity.class, EntityDataSerializers.FLOAT);
    /** Tilt of the crescent around its flight axis (radians). */
    private static final EntityDataAccessor<Float> ROLL =
            SynchedEntityData.defineId(KatanaBladeWaveEntity.class, EntityDataSerializers.FLOAT);
    /** True when fired by a boss (crimson-violet edge), false for a player (gold-white edge). */
    private static final EntityDataAccessor<Boolean> HOSTILE =
            SynchedEntityData.defineId(KatanaBladeWaveEntity.class, EntityDataSerializers.BOOLEAN);

    private int life;
    private float damage;
    private LivingEntity owner;
    private final Set<Integer> alreadyHit = new HashSet<>();

    public KatanaBladeWaveEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    /** Fires one crescent from {@code origin} along {@code dir}. */
    public static KatanaBladeWaveEntity fire(ServerLevel level, LivingEntity owner, Vec3 origin, Vec3 dir,
                                             float damage, float roll, boolean ownerIsBoss) {
        Vec3 d = dir.lengthSqr() < 1.0E-6D ? owner.getLookAngle() : dir.normalize();
        KatanaBladeWaveEntity wave = new KatanaBladeWaveEntity(TYPE, level);
        wave.owner = owner;
        wave.damage = damage;
        wave.setPos(origin);
        wave.entityData.set(DIR_X, (float) d.x);
        wave.entityData.set(DIR_Y, (float) d.y);
        wave.entityData.set(DIR_Z, (float) d.z);
        wave.entityData.set(ROLL, roll);
        wave.entityData.set(HOSTILE, ownerIsBoss);
        wave.setYRot((float) Math.toDegrees(Math.atan2(-d.x, d.z)));
        wave.setXRot((float) Math.toDegrees(-Math.asin(Math.max(-1.0D, Math.min(1.0D, d.y)))));
        level.addFreshEntity(wave);

        level.playSound(null, origin.x, origin.y, origin.z, SoundEvents.PLAYER_ATTACK_SWEEP,
                ownerIsBoss ? SoundSource.HOSTILE : SoundSource.PLAYERS, 1.4F, 0.7F + level.getRandom().nextFloat() * 0.2F);
        level.playSound(null, origin.x, origin.y, origin.z, SoundEvents.AMETHYST_BLOCK_RESONATE,
                ownerIsBoss ? SoundSource.HOSTILE : SoundSource.PLAYERS, 1.2F, 1.6F);
        level.sendParticles(ParticleTypes.SWEEP_ATTACK, origin.x + d.x, origin.y + d.y, origin.z + d.z,
                1, 0.0D, 0.0D, 0.0D, 0.0D);
        return wave;
    }

    public Vec3 direction() {
        return new Vec3(this.entityData.get(DIR_X), this.entityData.get(DIR_Y), this.entityData.get(DIR_Z));
    }

    public float roll() { return this.entityData.get(ROLL); }
    public boolean isHostileWave() { return this.entityData.get(HOSTILE); }
    public int life() { return this.life; }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DIR_X, 0.0F).define(DIR_Y, 0.0F).define(DIR_Z, 1.0F)
                .define(ROLL, 0.0F).define(HOSTILE, true);
    }

    @Override
    public void tick() {
        super.tick();
        this.life++;
        if (!(this.level() instanceof ServerLevel level)) return;

        if (this.life > MAX_LIFE || (this.owner != null && this.owner.isRemoved() && this.life > 4)) {
            burst(level, this.position(), false);
            return;
        }

        Vec3 from = this.position();
        Vec3 to = from.add(direction().scale(SPEED));

        BlockHitResult blockHit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, this));
        Vec3 end = blockHit.getType() == HitResult.Type.MISS ? to : blockHit.getLocation();

        hitAlong(level, from, end);
        if (blockHit.getType() != HitResult.Type.MISS) {
            burst(level, end, true);
            return;
        }
        this.setPos(end);

        if (this.life % 2 == 0) {
            level.sendParticles(isHostileWave() ? ParticleTypes.ELECTRIC_SPARK : ParticleTypes.END_ROD,
                    end.x, end.y, end.z, 2, 0.6D, 0.25D, 0.6D, 0.02D);
        }
    }

    private void hitAlong(ServerLevel level, Vec3 from, Vec3 to) {
        AABB swept = new AABB(from, to).inflate(HALF_WIDTH, HALF_HEIGHT, HALF_WIDTH);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, swept, this::canHit)) {
            if (!this.alreadyHit.add(target.getId())) continue;
            DamageSource source = damageSource();
            if (target.hurtServer(level, source, this.damage)) {
                Vec3 push = direction().multiply(1.0D, 0.0D, 1.0D).normalize().scale(0.45D);
                target.push(push.x, 0.12D, push.z);
            }
            Vec3 c = target.position().add(0.0D, target.getBbHeight() * 0.55D, 0.0D);
            level.sendParticles(ParticleTypes.SWEEP_ATTACK, c.x, c.y, c.z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z, 14, 0.3D, 0.4D, 0.3D, 0.18D);
            level.sendParticles(ParticleTypes.END_ROD, c.x, c.y, c.z, 6, 0.2D, 0.3D, 0.2D, 0.08D);
            level.playSound(null, c.x, c.y, c.z, SoundEvents.PLAYER_ATTACK_CRIT,
                    isHostileWave() ? SoundSource.HOSTILE : SoundSource.PLAYERS, 1.2F, 1.3F);
        }
    }

    private boolean canHit(LivingEntity target) {
        if (!target.isAlive() || target == this.owner || !target.isAttackable()) return false;
        if (isHostileWave()) {
            return target instanceof Player player && !player.isCreative() && !player.isSpectator();
        }
        if (target instanceof Player) return false;
        return target instanceof Enemy || (target instanceof Mob mob && mob.getTarget() == this.owner);
    }

    private DamageSource damageSource() {
        if (this.owner instanceof Player player) return this.damageSources().playerAttack(player);
        if (this.owner != null) return this.damageSources().mobAttack(this.owner);
        return this.damageSources().magic();
    }

    private void burst(ServerLevel level, Vec3 at, boolean hitBlock) {
        level.sendParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, hitBlock ? 18 : 8, 0.5D, 0.3D, 0.5D, 0.12D);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, hitBlock ? 20 : 8, 0.6D, 0.3D, 0.6D, 0.2D);
        if (hitBlock) {
            level.playSound(null, at.x, at.y, at.z, SoundEvents.AMETHYST_BLOCK_BREAK,
                    isHostileWave() ? SoundSource.HOSTILE : SoundSource.PLAYERS, 1.0F, 1.4F);
        }
        discard();
    }

    @Override public boolean shouldBeSaved() { return false; }
    @Override public boolean isPickable() { return false; }
    @Override public boolean isAttackable() { return false; }
    @Override public boolean hurtServer(ServerLevel level, DamageSource source, float amount) { return false; }
    @Override protected void readAdditionalSaveData(ValueInput input) { }
    @Override protected void addAdditionalSaveData(ValueOutput output) { }
}
