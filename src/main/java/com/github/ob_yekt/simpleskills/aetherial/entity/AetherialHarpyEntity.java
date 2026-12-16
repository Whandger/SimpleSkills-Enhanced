package com.github.ob_yekt.simpleskills.aetherial.entity;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.github.ob_yekt.simpleskills.aetherial.AetherialWorldgen;
import com.github.ob_yekt.simpleskills.prayer.PrayerAbility;
import com.github.ob_yekt.simpleskills.prayer.PrayerLighting;
import com.github.ob_yekt.simpleskills.prayer.PrayerLightingBlocks;
import com.github.ob_yekt.simpleskills.prayer.PrayerVisualEffects;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.EnumSet;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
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
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * Aetherial Harpy — angelic winged sky guardian patrolling around the Aetherial Sanctuary.
 * Stronger than Abyssal mobs (300 HP, 25+ Holy spell damage).
 *
 * Attacks:
 * 1. Holy Bolt (existing PrayerAbility.HOLY_BOLT with dual VFX)
 * 2. Holy Convergence Laser (6 smaller beams spinning in a cone that converge into a central laser; dodgeable)
 * 3. Spears of Light (spawns 1 spear every 0.1s / 2t, fires 1 spear every 0.2s / 4t, up to 6s / 120t)
 */
public class AetherialHarpyEntity extends Monster {
    public static final int ATTACK_NONE = 0;
    public static final int ATTACK_HOLY_BOLT = 1;
    public static final int ATTACK_CONVERGING_LASER = 2;
    public static final int ATTACK_SPEARS_OF_LIGHT = 3;

    public static final int LASER_DURATION = 66;
    public static final int LASER_CONVERGE_TICK = 24;
    public static final int LASER_FIRE_END_TICK = 58;
    public static final double LASER_RANGE = 80.0D;
    public static final int SPEARS_DURATION = 124;
    public static final int SPEARS_FIRE_LIMIT_TICKS = 120; // 6.0 seconds

    public static final EntityType<AetherialHarpyEntity> TYPE = registerType();

    private static final EntityDataAccessor<Integer> DATA_ATTACK_TYPE =
            SynchedEntityData.defineId(AetherialHarpyEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_ATTACK_TICK =
            SynchedEntityData.defineId(AetherialHarpyEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Vector3fc> DATA_LASER_TARGET =
            SynchedEntityData.defineId(AetherialHarpyEntity.class, EntityDataSerializers.VECTOR3);

    private Vec3 laserDir = new Vec3(0.0D, 0.0D, 1.0D);
    /**
     * Ponto que o laser está mirando. Ele persegue o jogador com velocidade LINEAR limitada (blocos/tick),
     * independente da distância — assim andar de lado sempre tira o jogador do feixe. Girar com limite
     * angular não funcionava: perto da harpia, poucos graus por tick já acompanham qualquer corrida.
     */
    private Vec3 laserAim;
    /** Velocidade do ponto de mira: no aquecimento (6 feixes) e com o laser cheio. Andar = 0,216 b/t. */
    private static final double LASER_AIM_SPEED_CHARGE = 0.13D;
    private static final double LASER_AIM_SPEED_FIRE = 0.10D;

    /** Intervalo mínimo entre dois ataques quaisquer, contado só depois que o ataque anterior TERMINA. */
    private int attackCooldown = 40;
    private int nextAttackCycle = 0;
    /** Recarga própria de cada skill (ticks), também contada só depois que a skill termina. */
    private int boltCooldown = 0;
    private int laserCooldown = 120;
    private int spearsCooldown = 160;
    private static final int GLOBAL_GAP = 50;      // 2,5 s entre ataques
    private static final int BOLT_RECHARGE = 100;  // 5 s
    private static final int LASER_RECHARGE = 300; // 15 s
    private static final int SPEARS_RECHARGE = 360; // 18 s
    private final Deque<LightSpearEntity> activeSpears = new ArrayDeque<>();
    private int spearSlotCounter = 0;
    private Vec3 patrolAnchor;

    private static EntityType<AetherialHarpyEntity> registerType() {
        Identifier id = Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "aetherial_harpy");
        EntityType<AetherialHarpyEntity> type = Registry.register(
                BuiltInRegistries.ENTITY_TYPE,
                id,
                EntityType.Builder.<AetherialHarpyEntity>of(AetherialHarpyEntity::new, MobCategory.MONSTER)
                        .sized(0.9F, 2.05F)
                        .clientTrackingRange(64)
                        .updateInterval(2)
                        .build(ResourceKey.create(Registries.ENTITY_TYPE, id))
        );
        FabricDefaultAttributeRegistry.register(type, createAttributes());
        return type;
    }

    public static void register() { /* Trigger static initialization before registries freeze. */ }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 300.0D)
                .add(Attributes.ATTACK_DAMAGE, 25.0D)
                .add(Attributes.ARMOR, 6.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.45D)
                .add(Attributes.MOVEMENT_SPEED, 0.32D)
                .add(Attributes.FLYING_SPEED, 0.38D)
                .add(Attributes.FOLLOW_RANGE, 48.0D);
    }

    public AetherialHarpyEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.moveControl = new FlyingMoveControl(this, 24, true);
        this.setNoGravity(true);
        this.xpReward = 45;
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        FlyingPathNavigation nav = new FlyingPathNavigation(this, level);
        nav.setCanOpenDoors(false);
        nav.setCanFloat(true);
        return nav;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_ATTACK_TYPE, ATTACK_NONE)
                .define(DATA_ATTACK_TICK, 0)
                .define(DATA_LASER_TARGET, new Vector3f(0.0F, 0.0F, 12.0F));
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(1, new HarpyHolyCombatGoal(this));
        this.goalSelector.addGoal(2, new HarpySkyPatrolGoal(this));
        this.goalSelector.addGoal(3, new LookAtPlayerGoal(this, Player.class, 24.0F));
        this.goalSelector.addGoal(4, new RandomLookAroundGoal(this));

        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 10, true, false,
                (entity, level) -> !isPlayerProtectedInColosseum(entity)));
    }

    public int attackType() { return entityData.get(DATA_ATTACK_TYPE); }
    public int attackTick() { return entityData.get(DATA_ATTACK_TICK); }
    public Vec3 laserTargetOffset() {
        Vector3fc v = entityData.get(DATA_LASER_TARGET);
        return new Vec3(v.x(), v.y(), v.z());
    }

    public static Vec3 chestOriginOffset() {
        return new Vec3(0.0D, 1.38D, 0.0D);
    }

    @Override
    public void tick() {
        super.tick();
        if (patrolAnchor == null) {
            patrolAnchor = position();
        }
        if (level().isClientSide()) {
            if ((tickCount % 4) == 0) {
                level().addParticle(ParticleTypes.END_ROD,
                        getX() + (random.nextDouble() - 0.5) * 1.1,
                        getY() + 0.6 + random.nextDouble() * 1.2,
                        getZ() + (random.nextDouble() - 0.5) * 1.1,
                        0.0, -0.02, 0.0);
            }
            return;
        }

        if (!(level() instanceof ServerLevel server)) return;
        this.fallDistance = 0.0F;
        // As recargas só correm com a harpia livre: antes elas corriam durante o próprio ataque e o
        // próximo saía assim que o laser (66 ticks) ou as lanças (124 ticks) terminavam.
        if (attackType() == ATTACK_NONE) {
            if (attackCooldown > 0) attackCooldown--;
            if (boltCooldown > 0) boltCooldown--;
            if (laserCooldown > 0) laserCooldown--;
            if (spearsCooldown > 0) spearsCooldown--;
        }
        if (getTarget() != null && isPlayerProtectedInColosseum(getTarget())) {
            setTarget(null);
            if (attackType() != ATTACK_NONE) {
                clearHoveringSpears();
                PrayerLighting.release(getUUID());
                finishAttack();
            }
        }

        int atk = attackType();
        if (atk != ATTACK_NONE) {
            int t = attackTick() + 1;
            entityData.set(DATA_ATTACK_TICK, t);
            if (atk == ATTACK_CONVERGING_LASER) {
                tickConvergingLaser(server, t);
            } else if (atk == ATTACK_SPEARS_OF_LIGHT) {
                tickSpearsOfLight(server, t);
            } else if (atk == ATTACK_HOLY_BOLT) {
                if (t >= 26) finishAttack();
            }
        }
    }

    private void startHolyBolt(ServerLevel server, LivingEntity target) {
        entityData.set(DATA_ATTACK_TYPE, ATTACK_HOLY_BOLT);
        entityData.set(DATA_ATTACK_TICK, 0);
        Vec3 origin = position().add(chestOriginOffset());
        Vec3 impact = target.position().add(0.0D, target.getBbHeight() * 0.5D, 0.0D);
        PrayerVisualEffects.play(server, origin, impact, PrayerAbility.HOLY_BOLT, 45, this, visual ->
                visual.setMobSpellPayload(getUUID(), target.getUUID(), impact, PrayerAbility.HOLY_BOLT, 26.0F));
        boltCooldown = BOLT_RECHARGE;
    }

    private void startConvergingLaser(ServerLevel server, LivingEntity target) {
        entityData.set(DATA_ATTACK_TYPE, ATTACK_CONVERGING_LASER);
        entityData.set(DATA_ATTACK_TICK, 0);
        Vec3 origin = position().add(chestOriginOffset());
        this.laserAim = target.position().add(0.0D, target.getBbHeight() * 0.5D, 0.0D);
        Vec3 toTarget = this.laserAim.subtract(origin);
        this.laserDir = toTarget.lengthSqr() > 1.0E-4 ? toTarget.normalize() : getLookAngle().normalize();
        syncLaserTarget(origin);
        server.playSound(null, blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 1.15F, 1.45F);
        server.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.HOSTILE, 1.1F, 1.65F);
        laserCooldown = LASER_RECHARGE;
    }

    private void tickConvergingLaser(ServerLevel server, int t) {
        LivingEntity target = getTarget();
        Vec3 origin = position().add(chestOriginOffset());

        // O ponto de mira (laserAim) persegue o jogador mais devagar do que ele anda; o feixe aponta para ele.
        if (t <= LASER_FIRE_END_TICK && target != null && target.isAlive()) {
            Vec3 desiredPos = target.position().add(0.0D, target.getBbHeight() * 0.5D, 0.0D);
            Vec3 toDesired = desiredPos.subtract(origin);
            if (this.laserAim == null) this.laserAim = origin.add(this.laserDir.scale(Math.max(4.0D, toDesired.length())));
            double step = t < LASER_CONVERGE_TICK ? LASER_AIM_SPEED_CHARGE : LASER_AIM_SPEED_FIRE;
            Vec3 chase = desiredPos.subtract(this.laserAim);
            double chaseLen = chase.length();
            this.laserAim = chaseLen <= step ? desiredPos : this.laserAim.add(chase.scale(step / chaseLen));
            Vec3 toAim = this.laserAim.subtract(origin);
            if (toAim.lengthSqr() > 1.0E-4) this.laserDir = toAim.normalize();
            Vec3 lookPt = origin.add(this.laserDir.scale(16.0D));
            getLookControl().setLookAt(lookPt.x, lookPt.y, lookPt.z, 35.0F, 35.0F);
        }

        // Full 80-block beam forward along laserDir — never stops at the player!
        Vec3 dir = this.laserDir;
        Vec3 beamEnd = origin.add(dir.scale(LASER_RANGE));
        syncLaserTarget(origin);

        // Subtle charge hum & ColorLight illumination
        if (t == 12) {
            server.playSound(null, blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.HOSTILE, 1.0F, 1.75F);
        } else if (t == LASER_CONVERGE_TICK) {
            server.playSound(null, blockPosition(), SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, SoundSource.HOSTILE, 1.25F, 1.15F);
            server.playSound(null, blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.HOSTILE, 1.1F, 1.35F);
            server.sendParticles(ParticleTypes.END_ROD, origin.x + dir.x * 10.0, origin.y + dir.y * 10.0,
                    origin.z + dir.z * 10.0, 10, 0.5, 0.5, 0.5, 0.12);
        }

        Vec3 lightPos = origin.add(dir.scale(t < LASER_CONVERGE_TICK ? 8.0D : 16.0D));
        int lightLvl = t < LASER_CONVERGE_TICK ? 11 : (t <= LASER_FIRE_END_TICK ? 15 : 7);
        PrayerLighting.updatePoint(getUUID(), server, PrayerLightingBlocks.ANGELIC_LASER, lightLvl, lightPos, tickCount);

        // Phase 1: 6 smaller rotating cone beams deal partial damage (~42% of central laser) to anything in their path!
        if (t >= 4 && t < LASER_CONVERGE_TICK && (t % 4 == 0)) {
            double converge = Math.min(1.0D, t / (double) LASER_CONVERGE_TICK);
            double openFactor = Math.pow(1.0D - converge, 1.45D);
            double spinAngle = t * (0.16D + 0.22D * converge);
            Vec3 upRef = Math.abs(dir.y) > 0.92D ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
            Vec3 right = dir.cross(upRef).normalize();
            Vec3 up = right.cross(dir).normalize();
            double maxConeR = Math.min(11.0D, (0.35D + LASER_RANGE * 0.14D) * openFactor + 0.06D);
            double r0 = 0.32D * openFactor + 0.05D;
            AABB coneBox = new AABB(origin, beamEnd).inflate(maxConeR + 1.2D);

            for (LivingEntity victim : server.getEntitiesOfClass(LivingEntity.class, coneBox,
                    e -> e.isAlive() && !e.isSpectator()
                            && !(e instanceof AetherialHarpyEntity)
                            && !(e instanceof AetherialWispEntity))) {
                Vec3 vc = victim.position().add(0.0D, victim.getBbHeight() * 0.5D, 0.0D);
                double proj = vc.subtract(origin).dot(dir);
                if (proj < 0.5D || proj > LASER_RANGE) continue;
                double u = proj / LASER_RANGE;
                double rAt = r0 + (maxConeR - r0) * u;
                Vec3 axisPt = origin.add(dir.scale(proj));
                double hitR = 0.62D + victim.getBbWidth() * 0.40D;
                double hitRSq = hitR * hitR;

                for (int i = 0; i < 6; i++) {
                    double a = spinAngle + i * (Math.PI * 2.0D / 6.0D);
                    Vec3 rayPt = axisPt.add(right.scale(Math.cos(a) * rAt)).add(up.scale(Math.sin(a) * rAt));
                    if (vc.distanceToSqr(rayPt) <= hitRSq) {
                        victim.damageCooldownTime = 0;
                        victim.hurtServer(server, damageSources().indirectMagic(this, this), 4.2F);
                        server.sendParticles(ParticleTypes.END_ROD, vc.x, vc.y, vc.z, 3, 0.2, 0.2, 0.2, 0.05);
                        break;
                    }
                }
            }
        }

        // Phase 2: Concentrated 80-block central holy laser damages EVERYTHING in its path!
        if (t >= LASER_CONVERGE_TICK && t <= LASER_FIRE_END_TICK && (t - LASER_CONVERGE_TICK) % 5 == 0) {
            AABB sweep = new AABB(origin, beamEnd).inflate(1.65D);
            for (LivingEntity victim : server.getEntitiesOfClass(LivingEntity.class, sweep,
                    e -> e.isAlive() && !e.isSpectator()
                            && !(e instanceof AetherialHarpyEntity)
                            && !(e instanceof AetherialWispEntity))) {
                Vec3 vc = victim.position().add(0.0D, victim.getBbHeight() * 0.5D, 0.0D);
                double proj = vc.subtract(origin).dot(dir);
                if (proj < 0.0D || proj > LASER_RANGE) continue;
                Vec3 closest = origin.add(dir.scale(proj));
                double hitR = 1.05D + victim.getBbWidth() * 0.38D;
                if (vc.distanceToSqr(closest) <= hitR * hitR) {
                    victim.damageCooldownTime = 0;
                    victim.hurtServer(server, damageSources().indirectMagic(this, this), 10.5F);
                    server.sendParticles(ParticleTypes.END_ROD, vc.x, vc.y, vc.z, 6, 0.25, 0.25, 0.25, 0.09);
                }
            }
        }

        if (t >= LASER_DURATION) {
            PrayerLighting.release(getUUID());
            finishAttack();
        }
    }

    private void startSpearsOfLight(ServerLevel server, LivingEntity target) {
        entityData.set(DATA_ATTACK_TYPE, ATTACK_SPEARS_OF_LIGHT);
        entityData.set(DATA_ATTACK_TICK, 0);
        spearsCooldown = SPEARS_RECHARGE;
        this.spearSlotCounter = 0;
        clearHoveringSpears();
        server.playSound(null, blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 1.1F, 1.75F);
        server.playSound(null, blockPosition(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.HOSTILE, 1.0F, 1.55F);
    }

    /**
     * Spawns 1 LightSpearEntity every 2 ticks (0.1s) in an angelic arc behind the Harpy
     * and launches 1 spear every 4 ticks (0.2s) toward the target, up to 120 ticks (6.0s).
     */
    private void tickSpearsOfLight(ServerLevel server, int t) {
        LivingEntity target = getTarget();
        if (target == null || !target.isAlive() || distanceToSqr(target) > 48.0D * 48.0D) {
            clearHoveringSpears();
            PrayerLighting.release(getUUID());
            finishAttack();
            return;
        }

        getLookControl().setLookAt(target, 30.0F, 30.0F);
        // Hover smoothly in place while channeling spears
        setDeltaMovement(getDeltaMovement().scale(0.82D));

        while (!activeSpears.isEmpty() && (!activeSpears.peek().isAlive() || !activeSpears.peek().isHovering())) {
            activeSpears.poll();
        }

        // Spawn 1 spear every 0.1s (2 ticks) up to 116 ticks
        if (t <= SPEARS_FIRE_LIMIT_TICKS - 4 && t % 2 == 0 && activeSpears.size() < 18) {
            int slot = spearSlotCounter++;
            double arcAngle = ((slot % 10) - 4.5D) * 0.30D;
            double radius = 1.95D + (slot % 2) * 0.40D;
            Vec3 localOffset = new Vec3(
                    Math.sin(arcAngle) * radius,
                    1.65D + Math.cos(arcAngle) * 1.05D + (slot % 3) * 0.16D,
                    -0.85D - (slot % 2) * 0.25D
            );
            float yawRad = (float) Math.toRadians(getYRot());
            double sin = Math.sin(yawRad);
            double cos = Math.cos(yawRad);
            Vec3 spawnPos = new Vec3(
                    getX() + localOffset.x * cos - localOffset.z * sin,
                    getY() + localOffset.y,
                    getZ() + localOffset.x * sin + localOffset.z * cos
            );
            LightSpearEntity spear = new LightSpearEntity(
                    server, this, target, spawnPos, localOffset, slot, 11.5F, false, false);
            server.addFreshEntity(spear);
            activeSpears.add(spear);
        }

        // Launch 1 spear every 0.2s (4 ticks) up to the 6-second (120-tick) limit
        if (t >= 6 && t <= SPEARS_FIRE_LIMIT_TICKS && (t % 4 == 2)) {
            LightSpearEntity next = activeSpears.poll();
            if (next != null && next.isAlive() && next.isHovering()) {
                Vec3 aimPos = target.position().add(0.0D, target.getBbHeight() * 0.52D, 0.0D);
                next.launchToward(aimPos, 1.28D);
            }
        }

        PrayerLighting.updatePoint(getUUID(), server, PrayerLightingBlocks.LIGHT_SPEAR, 13,
                position().add(0.0D, 1.8D, 0.0D), tickCount);

        if (t >= SPEARS_FIRE_LIMIT_TICKS) {
            clearHoveringSpears();
        }
        if (t >= SPEARS_DURATION) {
            PrayerLighting.release(getUUID());
            finishAttack();
        }
    }

    private void clearHoveringSpears() {
        while (!activeSpears.isEmpty()) {
            LightSpearEntity s = activeSpears.poll();
            if (s != null && s.isAlive() && s.isHovering()) {
                s.discard();
            }
        }
    }

    private void syncLaserTarget(Vec3 origin) {
        Vec3 beamEnd = origin.add(this.laserDir.scale(LASER_RANGE));
        entityData.set(DATA_LASER_TARGET, new Vector3f(
                (float) (beamEnd.x - getX()),
                (float) (beamEnd.y - getY()),
                (float) (beamEnd.z - getZ())
        ));
    }

    private void finishAttack() {
        if (attackType() != ATTACK_NONE) attackCooldown = GLOBAL_GAP + random.nextInt(20);
        this.laserAim = null;
        entityData.set(DATA_ATTACK_TYPE, ATTACK_NONE);
        entityData.set(DATA_ATTACK_TICK, 0);
    }

    @Override
    public void remove(RemovalReason reason) {
        if (level() instanceof ServerLevel) {
            clearHoveringSpears();
            PrayerLighting.release(getUUID());
        }
        super.remove(reason);
    }

    @Override
    public boolean causeFallDamage(double fallDistance, float damageMultiplier, DamageSource source) {
        return false;
    }

    @Override
    protected void checkFallDamage(double y, boolean onGround, BlockState state, BlockPos pos) {
        // Flying entity
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.PHANTOM_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.ALLAY_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.ALLAY_DEATH;
    }

    @Override
    public float getVoicePitch() {
        return 1.25F + (random.nextFloat() - 0.5F) * 0.2F;
    }

    private boolean isPlayerProtectedInColosseum(LivingEntity entity) {
        if (!(level() instanceof ServerLevel server)) return false;
        return AetherialWorldgen.isInsideColosseum(server.getSeed(), entity.getX(), entity.getY(), entity.getZ());
    }

    public static boolean checkHarpySpawnRules(EntityType<AetherialHarpyEntity> type,
                                               ServerLevelAccessor level,
                                               EntitySpawnReason reason,
                                               BlockPos pos,
                                               RandomSource random) {
        return pos.getY() >= AetherialWorldgen.MIN_Y && level.getDifficulty() != net.minecraft.world.Difficulty.PEACEFUL;
    }

    /** Aerial combat goal: orbits the player at 11..20 blocks while alternating the 3 Holy spells. */
    private static final class HarpyHolyCombatGoal extends Goal {
        private final AetherialHarpyEntity harpy;
        private double orbitAngle;
        private int orbitDir = 1;

        HarpyHolyCombatGoal(AetherialHarpyEntity harpy) {
            this.harpy = harpy;
            this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity t = harpy.getTarget();
            return t != null && t.isAlive();
        }

        @Override
        public void start() {
            this.orbitAngle = harpy.random.nextDouble() * Math.PI * 2.0D;
            this.orbitDir = harpy.random.nextBoolean() ? 1 : -1;
        }

        @Override
        public void tick() {
            LivingEntity target = harpy.getTarget();
            if (target == null || !target.isAlive()) return;

            double distSq = harpy.distanceToSqr(target);
            harpy.getLookControl().setLookAt(target, 30.0F, 30.0F);

            int currentAtk = harpy.attackType();
            if (currentAtk == ATTACK_CONVERGING_LASER || currentAtk == ATTACK_SPEARS_OF_LIGHT) {
                // Hold a commanding aerial hover while channeling Laser or Spears of Light
                double desiredY = Math.max(AetherialWorldgen.MAIN_BASE_Y + 3.0D, target.getY() + 4.5D);
                double vy = Mth.clamp((desiredY - harpy.getY()) * 0.08D, -0.12D, 0.14D);
                harpy.setDeltaMovement(harpy.getDeltaMovement().x * 0.85D, vy, harpy.getDeltaMovement().z * 0.85D);
                return;
            }

            // Circle gracefully in the sky around the target
            orbitAngle += 0.042D * orbitDir;
            if (harpy.random.nextInt(140) == 0) orbitDir = -orbitDir;
            double desiredDist = 14.0D;
            double goalX = target.getX() + Math.cos(orbitAngle) * desiredDist;
            double goalZ = target.getZ() + Math.sin(orbitAngle) * desiredDist;
            double goalY = Mth.clamp(target.getY() + 5.5D + Math.sin(harpy.tickCount * 0.08D) * 1.8D,
                    AetherialWorldgen.MAIN_BASE_Y + 2.0D, AetherialWorldgen.MAX_Y - 8.0D);

            Vec3 toGoal = new Vec3(goalX - harpy.getX(), goalY - harpy.getY(), goalZ - harpy.getZ());
            double len = toGoal.length();
            if (len > 0.5D) {
                Vec3 desiredVel = toGoal.scale(Math.min(0.42D, 0.14D + len * 0.04D) / len);
                harpy.setDeltaMovement(harpy.getDeltaMovement().lerp(desiredVel, 0.18D));
            }

            // Trigger Holy attacks when ready and within sight/range
            if (currentAtk == ATTACK_NONE && harpy.attackCooldown <= 0
                    && distSq <= 34.0D * 34.0D && harpy.hasLineOfSight(target)
                    && harpy.level() instanceof ServerLevel server) {
                // Rodízio entre as skills, pulando as que ainda estão recarregando.
                for (int i = 0; i < 3; i++) {
                    int pick = harpy.nextAttackCycle++ % 3;
                    if (pick == 0 && harpy.boltCooldown <= 0) {
                        harpy.startHolyBolt(server, target);
                        break;
                    } else if (pick == 1 && harpy.laserCooldown <= 0) {
                        harpy.startConvergingLaser(server, target);
                        break;
                    } else if (pick == 2 && harpy.spearsCooldown <= 0) {
                        harpy.startSpearsOfLight(server, target);
                        break;
                    }
                }
            }
        }
    }

    /** Majestic soaring patrol loop around the sky islands when idle. */
    private static final class HarpySkyPatrolGoal extends Goal {
        private final AetherialHarpyEntity harpy;
        private double patrolAngle;
        private double patrolRadius = 26.0D;

        HarpySkyPatrolGoal(AetherialHarpyEntity harpy) {
            this.harpy = harpy;
            this.setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return harpy.getTarget() == null && harpy.attackType() == ATTACK_NONE;
        }

        @Override
        public void start() {
            patrolAngle = harpy.random.nextDouble() * Math.PI * 2.0D;
            patrolRadius = 22.0D + harpy.random.nextDouble() * 28.0D;
        }

        @Override
        public void tick() {
            Vec3 anchor = harpy.patrolAnchor != null ? harpy.patrolAnchor : harpy.position();
            patrolAngle += 0.018D;
            double gx = anchor.x + Math.cos(patrolAngle) * patrolRadius;
            double gz = anchor.z + Math.sin(patrolAngle) * patrolRadius;
            double gy = Mth.clamp(AetherialWorldgen.MAIN_BASE_Y + 14.0D + Math.sin(patrolAngle * 2.0D) * 5.0D,
                    AetherialWorldgen.MAIN_BASE_Y + 6.0D, AetherialWorldgen.MAX_Y - 10.0D);

            Vec3 delta = new Vec3(gx - harpy.getX(), gy - harpy.getY(), gz - harpy.getZ());
            double len = delta.length();
            if (len > 0.5D) {
                Vec3 vel = delta.scale(0.22D / len);
                harpy.setDeltaMovement(harpy.getDeltaMovement().lerp(vel, 0.12D));
                float yaw = (float) (Mth.atan2(vel.z, vel.x) * (180.0D / Math.PI)) - 90.0F;
                harpy.setYRot(Mth.rotLerp(0.15F, harpy.getYRot(), yaw));
                harpy.yBodyRot = harpy.getYRot();
            }
        }
    }
}
