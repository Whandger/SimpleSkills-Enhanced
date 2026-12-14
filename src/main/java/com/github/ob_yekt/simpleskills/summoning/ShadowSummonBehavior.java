package com.github.ob_yekt.simpleskills.summoning;

import java.util.EnumSet;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import com.github.ob_yekt.simpleskills.mixin.MobGoalSelectorAccessor;

/** Owner handling for native mobs while leaving their own movement and combat goals intact. */
public final class ShadowSummonBehavior {
    private static final Map<Mob, Integer> SHADOW_BOLT_COOLDOWNS = new WeakHashMap<>();

    private ShadowSummonBehavior() {}

    public static void installGoals(Mob mob) {
        MobGoalSelectorAccessor selectors = (MobGoalSelectorAccessor) mob;
        selectors.simpleskills$goalSelector().addGoal(7, new FollowOwnerGoal(mob));
        selectors.simpleskills$targetSelector().addGoal(1, new DefendOwnerGoal(mob));
        selectors.simpleskills$targetSelector().addGoal(2, new AssistOwnerGoal(mob));
        if (!(mob instanceof Enemy) && mob.getType().getCategory() == MobCategory.CREATURE
                && mob instanceof net.minecraft.world.entity.PathfinderMob pathfinderMob) {
            selectors.simpleskills$goalSelector().addGoal(3, new MeleeAttackGoal(pathfinderMob, 1.0, true));
        }
        selectors.simpleskills$targetSelector().addGoal(3, new NearestAttackableTargetGoal<>(mob, Mob.class, 10,
                true, false, (target, level) -> isValidTarget(mob, target)));
    }

    public static boolean isValidTarget(Mob shadow, LivingEntity target) {
        if (target == null || !target.isAlive() || target == shadow || target instanceof Player) return false;
        if (!(target instanceof Mob mob) || target instanceof ShadowSummonAccess access && access.simpleskills$isShadowSummon()) return false;
        ShadowSummonAccess self = (ShadowSummonAccess) shadow;
        UUID ownerId = self.simpleskills$ownerUuid();
        if (target instanceof OwnableEntity ownable) {
            var ref = ownable.getOwnerReference();
            if (ref != null && ownerId != null && ownerId.equals(ref.getUUID())) return false;
        }
        // Passive creature shadows have no native combat target goal, so let them engage mobs as summons.
        if (!(shadow instanceof Enemy) && shadow.getType().getCategory() == MobCategory.CREATURE) return true;
        if (target instanceof Enemy) return true;
        ServerPlayer owner = self.simpleskills$ownerPlayer();
        return mob.getTarget() == shadow || owner != null && (mob.getTarget() == owner || owner.getLastHurtMob() == target);
    }

    public static boolean isFriendlyFire(Mob shadow, Entity attacker) {
        if (!(shadow instanceof ShadowSummonAccess self) || !self.simpleskills$isShadowSummon()) return false;
        UUID owner = self.simpleskills$ownerUuid();
        if (owner == null) return false;
        if (owner.equals(attacker.getUUID())) return true;
        return attacker instanceof ShadowSummonAccess other && other.simpleskills$isShadowSummon()
                && owner.equals(other.simpleskills$ownerUuid());
    }

    public static void setBase(Mob mob, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute,
                               double value) {
        AttributeInstance instance = mob.getAttribute(attribute);
        if (instance != null) instance.setBaseValue(value);
    }

    public static void tick(Mob mob) {
        if (!(mob instanceof ShadowSummonAccess shadow) || !shadow.simpleskills$isShadowSummon()
                || !(mob.level() instanceof ServerLevel level)) return;
        ServerPlayer owner = shadow.simpleskills$ownerPlayer();
        if (owner == null || owner.level() != mob.level() || !owner.isAlive() || owner.isSpectator()) {
            ShadowSummonManager.onOwnerLost(mob);
            return;
        }
        if (ShadowSummonManager.isFading(mob)) return; // afundando no chão: sem cura, tiro ou teleporte
        if (shadow.simpleskills$regeneration()
                && mob.tickCount % 20 == 0 && mob.getTarget() == null && mob.hurtTime == 0
                && mob.getHealth() < mob.getMaxHealth()) {
            mob.heal((float) (mob.getMaxHealth() * SummoningConfig.regenPerSecondFraction));
        }
        tickShadowBolt(mob, shadow, level);
        if (shadow.simpleskills$movement().aquatic()) tickMoisture(mob, shadow, level);
        double teleport = SummoningConfig.summonTeleportDistance;
        if (mob.distanceToSqr(owner) > teleport * teleport) teleportToOwner(mob, owner);
    }

    private static void tickShadowBolt(Mob mob, ShadowSummonAccess shadow, ServerLevel level) {
        if (!shadow.simpleskills$shadowBolt()) return;
        int cooldown = SHADOW_BOLT_COOLDOWNS.getOrDefault(mob, 0);
        if (cooldown > 0) {
            SHADOW_BOLT_COOLDOWNS.put(mob, cooldown - 1);
            return;
        }
        LivingEntity target = mob.getTarget();
        if (target == null || !isValidTarget(mob, target)) return;
        double range = SummoningConfig.shadowBoltRange;
        if (mob.distanceToSqr(target) > range * range || mob.distanceToSqr(target) < 9.0 || !mob.hasLineOfSight(target)) return;

        Vec3 from = mob.position().add(0, mob.getBbHeight() * 0.7, 0);
        Vec3 to = target.position().add(0, target.getBbHeight() * 0.5, 0);
        Vec3 step = to.subtract(from);
        int points = Math.max(4, (int) (step.length() * 3));
        int tint = shadow.simpleskills$appearance().primaryColor();
        for (int i = 0; i <= points; i++) {
            Vec3 p = from.add(step.scale(i / (double) points));
            level.sendParticles(ShadowAuraEntity.dust(tint, 1.1F), p.x, p.y, p.z, 1, 0.02, 0.02, 0.02, 0.0);
        }
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, to.x, to.y, to.z, 12, 0.2, 0.2, 0.2, 0.05);
        level.playSound(null, mob.getX(), mob.getY(), mob.getZ(), SoundEvents.ILLUSIONER_CAST_SPELL,
                SoundSource.NEUTRAL, 0.7F, 1.4F);
        mob.swingForAttack(InteractionHand.MAIN_HAND);
        float damage = (float) (mob.getAttributeValue(Attributes.ATTACK_DAMAGE) * SummoningConfig.shadowBoltDamageFraction);
        target.hurtServer(level, mob.damageSources().mobAttack(mob), damage);
        SHADOW_BOLT_COOLDOWNS.put(mob, SummoningConfig.shadowBoltCooldownTicks);
    }

    public static void teleportToOwner(Mob mob, ServerPlayer owner) {
        Vec3 from = mob.position();
        SummoningTags.Movement movement = ((ShadowSummonAccess) mob).simpleskills$movement();
        if (movement.aquatic()) {
            for (int i = 0; i < 20; i++) {
                double x = owner.getX() + (mob.getRandom().nextDouble() - 0.5) * 6.0;
                double y = owner.getY() + mob.getRandom().nextInt(3) - 1;
                double z = owner.getZ() + (mob.getRandom().nextDouble() - 0.5) * 6.0;
                var pos = net.minecraft.core.BlockPos.containing(x, y, z);
                if (!mob.level().getFluidState(pos).is(net.minecraft.tags.FluidTags.WATER)
                        || !mob.level().noCollision(mob, mob.getBoundingBox().move(x - mob.getX(), y - mob.getY(), z - mob.getZ()))) continue;
                mob.snapTo(x, y, z, mob.getYRot(), mob.getXRot());
                mob.getNavigation().stop();
                ShadowAuraEntity.burst((ServerLevel) mob.level(), from.add(0, 0.5, 0), 16, 0.3);
                ShadowAuraEntity.burst((ServerLevel) mob.level(), mob.position().add(0, 0.5, 0), 16, 0.3);
                return;
            }
        }
        boolean flying = movement == SummoningTags.Movement.FLY;
        for (int i = 0; i < 12; i++) {
            double x = owner.getX() + (mob.getRandom().nextDouble() - 0.5) * 4.0;
            double z = owner.getZ() + (mob.getRandom().nextDouble() - 0.5) * 4.0;
            double y = flying ? owner.getY() + 1.0 + mob.getRandom().nextDouble() : owner.getY();
            var pos = net.minecraft.core.BlockPos.containing(x, y, z);
            if (!flying && !mob.level().getBlockState(pos.below()).isFaceSturdy(mob.level(), pos.below(), net.minecraft.core.Direction.UP)) continue;
            if (!mob.level().noCollision(mob, mob.getBoundingBox().move(x - mob.getX(), y - mob.getY(), z - mob.getZ()))) continue;
            mob.snapTo(x, y, z, mob.getYRot(), mob.getXRot());
            mob.getNavigation().stop();
            if (mob.level() instanceof ServerLevel level) {
                ShadowAuraEntity.burst(level, from.add(0, 0.5, 0), 16, 0.3);
                ShadowAuraEntity.burst(level, mob.position().add(0, 0.5, 0), 16, 0.3);
            }
            return;
        }
        mob.snapTo(owner.getX(), owner.getY(), owner.getZ(), mob.getYRot(), mob.getXRot());
        mob.getNavigation().stop();
    }

    private static void tickMoisture(Mob mob, ShadowSummonAccess shadow, ServerLevel level) {
        // Native aquatic mobs keep their own swimming and air behavior. Moisture remains a HUD hint only.
        if (mob.tickCount % 5 == 0) shadow.simpleskills$setMoisture(mob.isInWaterOrRain() ? 1.0F : 0.0F);
    }

    private static ServerPlayer owner(Mob mob) {
        return mob instanceof ShadowSummonAccess shadow ? shadow.simpleskills$ownerPlayer() : null;
    }

    private static final class FollowOwnerGoal extends Goal {
        private final Mob shadow;
        private int recalc;

        private FollowOwnerGoal(Mob shadow) {
            this.shadow = shadow;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override public boolean canUse() {
            ServerPlayer owner = owner(shadow);
            return owner != null && shadow.getTarget() == null && shadow.distanceToSqr(owner) > 36.0;
        }

        @Override public boolean canContinueToUse() {
            ServerPlayer owner = owner(shadow);
            return owner != null && shadow.getTarget() == null && shadow.distanceToSqr(owner) > 6.25
                    && !shadow.getNavigation().isDone();
        }

        @Override public void start() { recalc = 0; }
        @Override public void stop() { shadow.getNavigation().stop(); }

        @Override public void tick() {
            ServerPlayer owner = owner(shadow);
            if (owner == null) return;
            shadow.getLookControl().setLookAt(owner, 10.0F, shadow.getMaxHeadXRot());
            if (--recalc <= 0) {
                recalc = adjustedTickDelay(10);
                shadow.getNavigation().moveTo(owner, 1.15);
            }
        }
    }

    private static final class DefendOwnerGoal extends TargetGoal {
        private final Mob shadow;
        private LivingEntity attacker;
        private int timestamp;
        private DefendOwnerGoal(Mob mob) { super(mob, false); shadow = mob; setFlags(EnumSet.of(Flag.TARGET)); }
        @Override public boolean canUse() {
            ServerPlayer owner = owner(shadow);
            if (owner == null) return false;
            attacker = owner.getLastHurtByMob();
            return owner.getLastHurtByMobTimestamp() != timestamp && attacker != null
                    && isValidTarget(shadow, attacker) && canAttack(attacker, TargetingConditions.DEFAULT);
        }
        @Override public void start() {
            mob.setTarget(attacker);
            ServerPlayer owner = owner(shadow);
            if (owner != null) timestamp = owner.getLastHurtByMobTimestamp();
            super.start();
        }
    }

    private static final class AssistOwnerGoal extends TargetGoal {
        private final Mob shadow;
        private LivingEntity victim;
        private int timestamp;
        private AssistOwnerGoal(Mob mob) { super(mob, false); shadow = mob; setFlags(EnumSet.of(Flag.TARGET)); }
        @Override public boolean canUse() {
            ServerPlayer owner = owner(shadow);
            if (owner == null) return false;
            victim = owner.getLastHurtMob();
            return owner.getLastHurtMobTimestamp() != timestamp && victim != null
                    && isValidTarget(shadow, victim) && canAttack(victim, TargetingConditions.DEFAULT);
        }
        @Override public void start() {
            mob.setTarget(victim);
            ServerPlayer owner = owner(shadow);
            if (owner != null) timestamp = owner.getLastHurtMobTimestamp();
            super.start();
        }
    }
}
