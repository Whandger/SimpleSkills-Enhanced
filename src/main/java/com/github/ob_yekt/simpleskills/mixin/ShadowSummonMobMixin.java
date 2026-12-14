package com.github.ob_yekt.simpleskills.mixin;

import com.github.ob_yekt.simpleskills.summoning.ShadowAppearance;
import com.github.ob_yekt.simpleskills.summoning.ShadowSummonAccess;
import com.github.ob_yekt.simpleskills.summoning.ShadowSummonBehavior;
import com.github.ob_yekt.simpleskills.summoning.ShadowRecord;
import com.github.ob_yekt.simpleskills.summoning.SummoningBalance;
import com.github.ob_yekt.simpleskills.summoning.SummoningConfig;
import com.github.ob_yekt.simpleskills.summoning.SummoningTags;
import com.github.ob_yekt.simpleskills.summoning.ShadowTier;
import com.github.ob_yekt.simpleskills.summoning.WorldMobVariantAccess;
import com.github.ob_yekt.simpleskills.summoning.WorldMobScaling;
import java.util.UUID;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Adds only shadow ownership and progression data to a mob; its native goals and renderer stay in place. */
@Mixin(Mob.class)
public abstract class ShadowSummonMobMixin implements ShadowSummonAccess, WorldMobVariantAccess {
    @Unique private static final EntityDataAccessor<Integer> simpleskills$APPEARANCE =
            SynchedEntityData.defineId(Mob.class, EntityDataSerializers.INT);
    @Unique private static final EntityDataAccessor<Integer> simpleskills$LEVEL =
            SynchedEntityData.defineId(Mob.class, EntityDataSerializers.INT);
    @Unique private static final EntityDataAccessor<String> simpleskills$OWNER_NAME =
            SynchedEntityData.defineId(Mob.class, EntityDataSerializers.STRING);
    @Unique private static final EntityDataAccessor<Float> simpleskills$MOISTURE =
            SynchedEntityData.defineId(Mob.class, EntityDataSerializers.FLOAT);
    @Unique private static final EntityDataAccessor<Boolean> simpleskills$IS_SHADOW =
            SynchedEntityData.defineId(Mob.class, EntityDataSerializers.BOOLEAN);
    @Unique private static final EntityDataAccessor<Integer> simpleskills$WILD_LEVEL =
            SynchedEntityData.defineId(Mob.class, EntityDataSerializers.INT);
    @Unique private static final EntityDataAccessor<Integer> simpleskills$WILD_TIER =
            SynchedEntityData.defineId(Mob.class, EntityDataSerializers.INT);
    @Unique private static final EntityDataAccessor<Integer> simpleskills$WILD_POWERS =
            SynchedEntityData.defineId(Mob.class, EntityDataSerializers.INT);
    @Unique private static final EntityDataAccessor<Integer> simpleskills$WILD_SPELL =
            SynchedEntityData.defineId(Mob.class, EntityDataSerializers.INT);

    @Unique private @Nullable UUID simpleskills$ownerUuid;
    @Unique private boolean simpleskills$regeneration;
    @Unique private boolean simpleskills$lifesteal;
    @Unique private boolean simpleskills$configured;
    @Unique private double simpleskills$passiveAttackDamage;

    @Inject(method = "defineSynchedData", at = @At("TAIL"))
    private void simpleskills$defineShadowData(SynchedEntityData.Builder builder, CallbackInfo ci) {
        builder.define(simpleskills$APPEARANCE, 0)
                .define(simpleskills$LEVEL, 1)
                .define(simpleskills$OWNER_NAME, "")
                .define(simpleskills$MOISTURE, 1.0F)
                .define(simpleskills$IS_SHADOW, false)
                .define(simpleskills$WILD_LEVEL, 0)
                .define(simpleskills$WILD_TIER, -1)
                .define(simpleskills$WILD_POWERS, 0)
                .define(simpleskills$WILD_SPELL, -1);
    }

    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void simpleskills$saveWildLevel(ValueOutput output, CallbackInfo ci) {
        int wildLevel = ((Mob) (Object) this).getEntityData().get(simpleskills$WILD_LEVEL);
        if (wildLevel > 0) output.putInt("simpleskills_wild_level", wildLevel);
        int powers = ((Mob) (Object) this).getEntityData().get(simpleskills$WILD_POWERS);
        if (powers != 0) output.putInt("simpleskills_wild_powers", powers);
        int spell = ((Mob) (Object) this).getEntityData().get(simpleskills$WILD_SPELL);
        if (spell >= 0) output.putInt("simpleskills_wild_spell", spell);
    }

    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void simpleskills$loadWildLevel(ValueInput input, CallbackInfo ci) {
        int wildLevel = input.getIntOr("simpleskills_wild_level", 0);
        Mob mob = (Mob) (Object) this;
        if (wildLevel > 0) mob.getEntityData().set(simpleskills$WILD_LEVEL, wildLevel);
        mob.getEntityData().set(simpleskills$WILD_POWERS, input.getIntOr("simpleskills_wild_powers", 0));
        mob.getEntityData().set(simpleskills$WILD_SPELL, input.getIntOr("simpleskills_wild_spell", -1));
        WorldMobScaling.refreshLoadedVariantName(mob);
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void simpleskills$tickShadow(CallbackInfo ci) {
        Mob self = (Mob) (Object) this;
        if (self.level() instanceof ServerLevel serverLevel && self.getEntityData().get(simpleskills$WILD_POWERS) != 0) {
            com.github.ob_yekt.simpleskills.summoning.WildMobPowers.tick(self, serverLevel);
        }
        if (this.simpleskills$configured && !((Object) this instanceof com.github.ob_yekt.simpleskills.summoning.ShadowSummonEntity)) {
            ShadowSummonBehavior.tick((Mob) (Object) this);
        }
    }

    @Inject(method = "canAttack", at = @At("HEAD"), cancellable = true)
    private void simpleskills$filterShadowTargets(LivingEntity target, CallbackInfoReturnable<Boolean> cir) {
        Mob mob = (Mob) (Object) this;
        if (simpleskills$enabled() && !ShadowSummonBehavior.isValidTarget(mob, target)) cir.setReturnValue(false);
    }

    @Inject(method = "setTarget", at = @At("HEAD"), cancellable = true)
    private void simpleskills$preventInvalidShadowTargets(@Nullable LivingEntity target, CallbackInfo ci) {
        Mob mob = (Mob) (Object) this;
        if (target != null && simpleskills$enabled() && !ShadowSummonBehavior.isValidTarget(mob, target)) ci.cancel();
    }

    @Inject(method = "doHurtTarget", at = @At("HEAD"), cancellable = true)
    private void simpleskills$attackWithoutVanillaDamageAttribute(ServerLevel level, Entity target,
                                                                  CallbackInfoReturnable<Boolean> cir) {
        Mob mob = (Mob) (Object) this;
        if (!simpleskills$enabled() || mob.getAttribute(Attributes.ATTACK_DAMAGE) != null) return;
        cir.setReturnValue(target.hurtServer(level, mob.damageSources().mobAttack(mob),
                (float) Math.max(0.0, simpleskills$passiveAttackDamage)));
    }

    @Override public boolean simpleskills$isShadowSummon() { return simpleskills$enabled(); }
    @Override public String simpleskills$mobId() {
        return EntityType.getKey(((Mob) (Object) this).getType()).toString();
    }
    @Override public ShadowAppearance simpleskills$appearance() {
        return ShadowAppearance.byOrdinal(((Mob) (Object) this).getEntityData().get(simpleskills$APPEARANCE));
    }
    @Override public void simpleskills$setAppearance(ShadowAppearance appearance) {
        ((Mob) (Object) this).getEntityData().set(simpleskills$APPEARANCE, appearance.ordinal());
    }
    @Override public int simpleskills$shadowLevel() {
        return ((Mob) (Object) this).getEntityData().get(simpleskills$LEVEL);
    }
    @Override public int simpleskills$wildLevel() {
        return ((Mob) (Object) this).getEntityData().get(simpleskills$WILD_LEVEL);
    }
    @Override public void simpleskills$setWildLevel(int level) {
        ((Mob) (Object) this).getEntityData().set(simpleskills$WILD_LEVEL, Math.max(0, Math.min(99, level)));
    }
    @Override public int simpleskills$wildTierOrdinal() {
        return ((Mob) (Object) this).getEntityData().get(simpleskills$WILD_TIER);
    }
    @Override public void simpleskills$setWildTierOrdinal(int ordinal) {
        ((Mob) (Object) this).getEntityData().set(simpleskills$WILD_TIER, ordinal >= 0 && ordinal < 5 ? ordinal : -1);
    }
    @Override public int simpleskills$wildPowers() {
        return ((Mob) (Object) this).getEntityData().get(simpleskills$WILD_POWERS);
    }
    @Override public void simpleskills$setWildPowers(int mask) {
        ((Mob) (Object) this).getEntityData().set(simpleskills$WILD_POWERS, mask);
    }
    @Override public int simpleskills$wildSpell() {
        return ((Mob) (Object) this).getEntityData().get(simpleskills$WILD_SPELL);
    }
    @Override public void simpleskills$setWildSpell(int ordinal) {
        ((Mob) (Object) this).getEntityData().set(simpleskills$WILD_SPELL, ordinal);
    }
    @Override public UUID simpleskills$ownerUuid() { return simpleskills$ownerUuid; }
    @Override public String simpleskills$ownerName() {
        return ((Mob) (Object) this).getEntityData().get(simpleskills$OWNER_NAME);
    }
    @Override public @Nullable ServerPlayer simpleskills$ownerPlayer() {
        Mob mob = (Mob) (Object) this;
        if (simpleskills$ownerUuid == null || !(mob.level() instanceof ServerLevel level)) return null;
        return level.getServer().getPlayerList().getPlayer(simpleskills$ownerUuid);
    }
    @Override public SummoningTags.Movement simpleskills$movement() {
        return SummoningTags.movement(((Mob) (Object) this).getType());
    }
    @Override public float simpleskills$moisture() {
        return ((Mob) (Object) this).getEntityData().get(simpleskills$MOISTURE);
    }
    @Override public void simpleskills$setMoisture(float moisture) {
        ((Mob) (Object) this).getEntityData().set(simpleskills$MOISTURE, Math.max(0.0F, Math.min(1.0F, moisture)));
    }
    @Override public boolean simpleskills$regeneration() { return simpleskills$regeneration; }
    @Override public boolean simpleskills$lifesteal() { return simpleskills$lifesteal; }

    @Override
    public void simpleskills$configure(ServerPlayer owner, EntityType<?> mobType, ShadowRecord record,
                                       int summoningLevel, double originalSpeed) {
        Mob mob = (Mob) (Object) this;
        simpleskills$configured = true;
        simpleskills$ownerUuid = owner.getUUID();
        mob.getEntityData().set(simpleskills$IS_SHADOW, true);
        mob.getEntityData().set(simpleskills$APPEARANCE, ShadowAppearance.byId(record.appearance()).ordinal());
        mob.getEntityData().set(simpleskills$LEVEL, SummoningBalance.shadowLevel(record.mobLevel(), record.rank()));
        mob.getEntityData().set(simpleskills$OWNER_NAME, owner.getName().getString());
        mob.getEntityData().set(simpleskills$MOISTURE, 1.0F);
        mob.setPersistenceRequired();
        mob.setCustomName(net.minecraft.network.chat.Component.translatable(
                "summoning.simpleskills.plate.name", mobType.getDescription(), simpleskills$shadowLevel()));
        mob.setCustomNameVisible(true);

        SummoningBalance.SummonStats stats = SummoningBalance.summonStats(summoningLevel, record, originalSpeed);
        simpleskills$passiveAttackDamage = stats.attackDamage();
        ShadowSummonBehavior.setBase(mob, Attributes.MAX_HEALTH, stats.maxHealth());
        ShadowSummonBehavior.setBase(mob, Attributes.ATTACK_DAMAGE, stats.attackDamage());
        // The creature's powers come with its shadow. Max Health and Giant's health are already in the captured
        // max health; Giant still makes the shadow bigger and slower.
        int powers = record.powers();
        boolean giant = com.github.ob_yekt.simpleskills.summoning.WildMobPower.GIANT.in(powers);
        mob.getEntityData().set(simpleskills$WILD_POWERS, powers);
        mob.getEntityData().set(simpleskills$WILD_SPELL,
                com.github.ob_yekt.simpleskills.summoning.WildMobPower.MAGIC.in(powers) ? record.spell() : -1);
        double speed = stats.movementSpeed() * (giant ? 0.5 : 1.0);
        ShadowSummonBehavior.setBase(mob, Attributes.MOVEMENT_SPEED, speed);
        ShadowSummonBehavior.setBase(mob, Attributes.FLYING_SPEED, speed * 1.4);
        ShadowSummonBehavior.setBase(mob, Attributes.ARMOR, stats.armor());
        // The shadow is exactly as big as the creature it was extracted from (rarity size and Giant included).
        // Use the mob's scale attribute so its hitbox, model and native attack reach remain aligned.
        ShadowSummonBehavior.setBase(mob, Attributes.SCALE,
                WorldMobScaling.creatureScale(ShadowTier.byId(record.tier()), powers));
        mob.refreshDimensions();
        mob.setHealth(mob.getMaxHealth());
        simpleskills$regeneration = stats.regeneration();
        simpleskills$lifesteal = stats.lifesteal();
        ShadowSummonBehavior.installGoals(mob);
    }

    @Unique private boolean simpleskills$enabled() {
        return ((Mob) (Object) this).getEntityData().get(simpleskills$IS_SHADOW);
    }
}
