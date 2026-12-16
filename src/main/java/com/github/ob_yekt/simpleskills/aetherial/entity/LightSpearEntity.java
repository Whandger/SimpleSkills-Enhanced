package com.github.ob_yekt.simpleskills.aetherial.entity;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.github.ob_yekt.simpleskills.prayer.PrayerLighting;
import com.github.ob_yekt.simpleskills.prayer.PrayerLightingBlocks;
import com.github.ob_yekt.simpleskills.prayer.PrayerManager;
import com.github.ob_yekt.simpleskills.prayer.PrayerAbility;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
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
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * Radiant spear of light summoned in an angelic arc behind either an Aetherial Harpy
 * or a player casting SPEARS_OF_LIGHT. Hovers briefly while tracking the aim, then
 * launches at high speed along a dodgeable trajectory.
 */
public final class LightSpearEntity extends Entity {
    public static final int STATE_HOVERING = 0;
    public static final int STATE_LAUNCHED = 1;
    public static final int STATE_IMPACTED = 2;

    public static final EntityType<LightSpearEntity> TYPE = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "light_spear"),
            EntityType.Builder.<LightSpearEntity>of(LightSpearEntity::new, MobCategory.MISC)
                    .sized(0.45F, 0.45F)
                    .clientTrackingRange(64)
                    .updateInterval(1)
                    .build(ResourceKey.create(Registries.ENTITY_TYPE,
                            Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "light_spear")))
    );

    public static void register() { /* Trigger static initialization before registries freeze. */ }

    private static final EntityDataAccessor<Integer> DATA_OWNER =
            SynchedEntityData.defineId(LightSpearEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_STATE =
            SynchedEntityData.defineId(LightSpearEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Vector3fc> DATA_DIR =
            SynchedEntityData.defineId(LightSpearEntity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Integer> DATA_SLOT =
            SynchedEntityData.defineId(LightSpearEntity.class, EntityDataSerializers.INT);

    private UUID ownerUuid;
    private UUID targetUuid;
    private Vec3 hoverLocalOffset = new Vec3(0.0, 2.0, 0.0);
    private float damage = 14.0F;
    private boolean fromPlayer;
    private boolean friendlyFire;
    /** Player Prayer XP metadata; hostile Harpy spears leave these at their defaults. */
    private int prayerLevel;
    private int prayerXpCooldownTicks;
    private float prayerXpShare;
    private int age;
    private int stateAge;
    private int maxHoverTicks = 140;
    private Vec3 flightVelocity = Vec3.ZERO;

    public LightSpearEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public LightSpearEntity(ServerLevel level, LivingEntity owner, @Nullable LivingEntity target,
                            Vec3 spawnPos, Vec3 hoverLocalOffset, int slotIndex,
                            float damage, boolean fromPlayer, boolean friendlyFire) {
        this(level, owner, target, spawnPos, hoverLocalOffset, slotIndex, damage, fromPlayer, friendlyFire,
                0, 0, 0.0F);
    }

    /** Player-created spear constructor with per-projectile Prayer XP share. */
    public LightSpearEntity(ServerLevel level, LivingEntity owner, @Nullable LivingEntity target,
                            Vec3 spawnPos, Vec3 hoverLocalOffset, int slotIndex,
                            float damage, boolean fromPlayer, boolean friendlyFire,
                            int prayerLevel, int prayerXpCooldownTicks, float prayerXpShare) {
        this(TYPE, level);
        this.ownerUuid = owner.getUUID();
        this.targetUuid = target != null ? target.getUUID() : null;
        this.hoverLocalOffset = hoverLocalOffset;
        this.damage = damage;
        this.fromPlayer = fromPlayer;
        this.friendlyFire = friendlyFire;
        this.prayerLevel = prayerLevel;
        this.prayerXpCooldownTicks = prayerXpCooldownTicks;
        this.prayerXpShare = prayerXpShare;
        setPos(spawnPos);
        entityData.set(DATA_OWNER, owner.getId());
        entityData.set(DATA_STATE, STATE_HOVERING);
        entityData.set(DATA_SLOT, slotIndex);
        Vec3 initialDir = computeAimDirection(level, owner, target);
        entityData.set(DATA_DIR, new Vector3f((float) initialDir.x, (float) initialDir.y, (float) initialDir.z));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_OWNER, -1)
                .define(DATA_STATE, STATE_HOVERING)
                .define(DATA_DIR, new Vector3f(0.0F, 0.0F, 1.0F))
                .define(DATA_SLOT, 0);
    }

    @Override protected void readAdditionalSaveData(ValueInput input) {}
    @Override protected void addAdditionalSaveData(ValueOutput output) {}

    @Override
    public void remove(RemovalReason reason) {
        if (level() instanceof ServerLevel) {
            PrayerLighting.release(getUUID());
        }
        super.remove(reason);
    }

    public int spearState() { return entityData.get(DATA_STATE); }
    public int slotIndex() { return entityData.get(DATA_SLOT); }
    public int ownerId() { return entityData.get(DATA_OWNER); }
    public Vec3 aimDir() {
        Vector3fc v = entityData.get(DATA_DIR);
        Vec3 out = new Vec3(v.x(), v.y(), v.z());
        return out.lengthSqr() > 1.0E-5 ? out.normalize() : new Vec3(0.0, 0.0, 1.0);
    }

    public boolean isHovering() {
        return spearState() == STATE_HOVERING;
    }

    /** Launches this hovering spear toward the given world point with dodgeable speed. */
    public void launchToward(Vec3 aimPoint, double speed) {
        if (spearState() != STATE_HOVERING) return;
        Vec3 delta = aimPoint.subtract(position());
        Vec3 dir = delta.lengthSqr() > 1.0E-4 ? delta.normalize() : aimDir();
        this.flightVelocity = dir.scale(speed);
        entityData.set(DATA_DIR, new Vector3f((float) dir.x, (float) dir.y, (float) dir.z));
        entityData.set(DATA_STATE, STATE_LAUNCHED);
        this.stateAge = 0;

        if (level() instanceof ServerLevel server) {
            server.playSound(null, blockPosition(), SoundEvents.TRIDENT_THROW.value(),
                    SoundSource.HOSTILE, fromPlayer ? 0.55F : 0.72F, 1.55F + server.getRandom().nextFloat() * 0.25F);
            server.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME,
                    SoundSource.HOSTILE, 0.55F, 1.75F);
            server.sendParticles(ParticleTypes.END_ROD, getX(), getY(), getZ(), 3, 0.12, 0.12, 0.12, 0.04);
        }
    }

    @Override
    public void tick() {
        super.tick();
        age++;
        stateAge++;

        if (level().isClientSide()) {
            if (spearState() == STATE_LAUNCHED && (tickCount & 1) == 0) {
                Vec3 d = aimDir();
                level().addParticle(ParticleTypes.END_ROD,
                        getX() - d.x * 0.4, getY() - d.y * 0.4, getZ() - d.z * 0.4,
                        -d.x * 0.04, -d.y * 0.04, -d.z * 0.04);
            }
            return;
        }

        if (!(level() instanceof ServerLevel server)) return;

        int state = spearState();
        if (state == STATE_HOVERING) {
            tickHovering(server);
        } else if (state == STATE_LAUNCHED) {
            tickLaunched(server);
        } else {
            if (stateAge >= 5) discard();
        }
    }

    private void tickHovering(ServerLevel server) {
        Entity ownerEnt = ownerUuid != null ? server.getEntity(ownerUuid) : null;
        if (!(ownerEnt instanceof LivingEntity owner) || !owner.isAlive()) {
            discard();
            return;
        }
        if (age > maxHoverTicks) {
            discard();
            return;
        }

        // Rotate hoverLocalOffset around owner's facing yaw so the halo arc tracks naturally
        float yawRad = (float) Math.toRadians(owner.getYRot());
        double sin = Math.sin(yawRad);
        double cos = Math.cos(yawRad);
        double rx = hoverLocalOffset.x * cos - hoverLocalOffset.z * sin;
        double rz = hoverLocalOffset.x * sin + hoverLocalOffset.z * cos;
        double bob = Math.sin((age + slotIndex() * 3) * 0.22) * 0.14;
        Vec3 desired = new Vec3(
                owner.getX() + rx,
                owner.getY() + hoverLocalOffset.y + bob,
                owner.getZ() + rz
        );
        setPos(position().lerp(desired, 0.45));

        LivingEntity target = (targetUuid != null && server.getEntity(targetUuid) instanceof LivingEntity l && l.isAlive())
                ? l : null;
        Vec3 dir = computeAimDirection(server, owner, target);
        entityData.set(DATA_DIR, new Vector3f((float) dir.x, (float) dir.y, (float) dir.z));
    }

    private void tickLaunched(ServerLevel server) {
        if (stateAge > 55) {
            discard();
            return;
        }
        // Subtle early-flight homing curve (first 8 ticks only) — feels alive, still cleanly dodgeable!
        if (!fromPlayer && stateAge <= 8 && targetUuid != null && flightVelocity.lengthSqr() > 1.0E-4) {
            Entity targetEnt = server.getEntity(targetUuid);
            if (targetEnt instanceof LivingEntity living && living.isAlive()) {
                Vec3 aimPos = com.github.ob_yekt.simpleskills.prayer.PrayerTargeting.bodyPoint(living, 0.5);
                Vec3 toTarget = aimPos.subtract(position());
                double speed = flightVelocity.length();
                if (toTarget.lengthSqr() > 4.0D) {
                    Vec3 curDir = flightVelocity.scale(1.0D / speed);
                    Vec3 desiredDir = toTarget.normalize();
                    Vec3 nudged = curDir.lerp(desiredDir, 0.045D).normalize();
                    flightVelocity = nudged.scale(speed);
                    entityData.set(DATA_DIR, new Vector3f((float) nudged.x, (float) nudged.y, (float) nudged.z));
                }
            }
        }
        Vec3 start = position();
        Vec3 next = start.add(flightVelocity);

        // Block collision check
        HitResult blockHit = server.clip(new ClipContext(
                start, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        Vec3 segmentEnd = blockHit.getType() != HitResult.Type.MISS ? blockHit.getLocation() : next;

        // Entity hit check along flight segment
        Entity ownerEnt = ownerUuid != null ? server.getEntity(ownerUuid) : null;
        AABB sweepBox = new AABB(start, segmentEnd).inflate(0.65);
        List<LivingEntity> candidates = server.getEntitiesOfClass(LivingEntity.class, sweepBox,
                e -> isValidTarget(e, ownerEnt));

        LivingEntity hitEntity = null;
        Vec3 hitPos = null;
        double bestDistSq = Double.MAX_VALUE;
        for (LivingEntity candidate : candidates) {
            AABB box = candidate.getBoundingBox().inflate(0.45);
            var clip = box.clip(start, segmentEnd);
            if (clip.isPresent()) {
                double dSq = start.distanceToSqr(clip.get());
                if (dSq < bestDistSq) {
                    bestDistSq = dSq;
                    hitEntity = candidate;
                    hitPos = clip.get();
                }
            }
        }

        if (fromPlayer) {
            // Seraphim eyes sit outside its main hitbox: a spear that meets a lit eye breaks it.
            for (SeraphimPartEntity part : server.getEntitiesOfClass(SeraphimPartEntity.class, sweepBox,
                    pt -> pt.isSpellSolid(server))) {
                var clip = part.getBoundingBox().inflate(0.3).clip(start, segmentEnd);
                if (clip.isEmpty()) continue;
                CelestialSeraphimEntity boss = part.parentBoss(server);
                double dSq = start.distanceToSqr(clip.get());
                if (boss != null && dSq < bestDistSq && isValidTarget(boss, ownerEnt)) {
                    bestDistSq = dSq;
                    hitEntity = boss;
                    hitPos = clip.get();
                }
            }
        }

        if (hitEntity != null) {
            setPos(hitPos);
            applyHit(server, hitEntity, ownerEnt, hitPos);
            enterImpacted(server, hitPos);
            return;
        }

        if (blockHit.getType() != HitResult.Type.MISS) {
            setPos(segmentEnd);
            enterImpacted(server, segmentEnd);
            return;
        }

        setPos(next);
        if ((slotIndex() % 3) == 0 && (stateAge & 1) == 0) {
            PrayerLighting.updatePoint(getUUID(), server, PrayerLightingBlocks.LIGHT_SPEAR, 12, next, tickCount);
        }
    }

    private boolean isValidTarget(LivingEntity candidate, @Nullable Entity ownerEnt) {
        if (!candidate.isAlive() || candidate.isSpectator() || candidate == ownerEnt) return false;
        if (fromPlayer) {
            return friendlyFire || !(candidate instanceof Player);
        }
        // Harpy spears do not hurt other Aetherial sky guardians
        return !(candidate instanceof AetherialHarpyEntity) && !(candidate instanceof AetherialWispEntity);
    }

    private void applyHit(ServerLevel server, LivingEntity victim, @Nullable Entity ownerEnt, Vec3 hitPos) {
        if (fromPlayer && ownerEnt instanceof ServerPlayer sp) {
            DamageSource src = sp.damageSources().indirectMagic(sp, sp);
            if (PrayerManager.hurtPrayerAt(server, victim, src, damage, false, hitPos)) {
                PrayerManager.awardPrayerHitXp(sp, victim, PrayerAbility.SPEARS_OF_LIGHT,
                        prayerLevel, prayerXpCooldownTicks, prayerXpShare);
            }
        } else if (ownerEnt instanceof LivingEntity mobOwner) {
            victim.damageCooldownTime = 0;
            DamageSource src = mobOwner.damageSources().indirectMagic(this, mobOwner);
            victim.hurtServer(server, src, damage);
        } else {
            victim.hurtServer(server, damageSources().magic(), damage);
        }
    }

    private void enterImpacted(ServerLevel server, Vec3 pos) {
        entityData.set(DATA_STATE, STATE_IMPACTED);
        this.stateAge = 0;
        this.flightVelocity = Vec3.ZERO;
        server.playSound(null, BlockPos.containing(pos), SoundEvents.AMETHYST_CLUSTER_BREAK,
                SoundSource.HOSTILE, 0.55F, 1.65F);
        server.sendParticles(ParticleTypes.END_ROD, pos.x, pos.y, pos.z, 6, 0.22, 0.22, 0.22, 0.08);
        server.sendParticles(ParticleTypes.FIREWORK, pos.x, pos.y, pos.z, 3, 0.15, 0.15, 0.15, 0.06);
    }

    private Vec3 computeAimDirection(ServerLevel server, LivingEntity owner, @Nullable LivingEntity target) {
        if (target != null && target.isAlive()) {
            Vec3 aimPos = com.github.ob_yekt.simpleskills.prayer.PrayerTargeting.bodyPoint(target, 0.55);
            Vec3 delta = aimPos.subtract(position());
            if (delta.lengthSqr() > 1.0E-4) return delta.normalize();
        }
        Vec3 lookPoint = owner.getEyePosition().add(owner.getLookAngle().scale(22.0));
        Vec3 delta = lookPoint.subtract(position());
        return delta.lengthSqr() > 1.0E-4 ? delta.normalize() : owner.getLookAngle();
    }

    @Override public boolean shouldRender(double x, double y, double z) { return true; }
    @Override public boolean isPickable() { return false; }
    @Override public boolean isPushable() { return false; }
    @Override public boolean canBeHitByProjectile() { return false; }
    @Override public boolean hurtServer(ServerLevel level, DamageSource source, float amount) { return false; }
}
