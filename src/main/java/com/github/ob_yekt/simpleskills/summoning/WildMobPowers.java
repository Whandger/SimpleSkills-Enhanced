package com.github.ob_yekt.simpleskills.summoning;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.github.ob_yekt.simpleskills.aetherial.entity.SeraphicLightSlashEntity;
import com.github.ob_yekt.simpleskills.managers.ConfigManager;
import com.github.ob_yekt.simpleskills.prayer.PrayerAbility;
import com.github.ob_yekt.simpleskills.prayer.PrayerVisualEffects;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.monster.skeleton.AbstractSkeleton;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Server behaviour of {@link WildMobPower}: rolling, stat powers, active abilities and on-hit effects. */
public final class WildMobPowers {
    private static final String ROLLED_TAG = "simpleskills_wild_powers_v1";
    /** Debug: a mob with this tag logs every power it uses and every hit it deals or takes. */
    private static final String TRACE_TAG = "simpleskills_power_trace";
    private static final Identifier BERSERK_SPEED = Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "wild_berserk_speed");
    private static final float BERSERK_THRESHOLD = 0.30F;

    /** Offensive spells a mob can learn; heals, buffs, summons and channelled beams stay with players. */
    private static final List<PrayerAbility> MOB_SPELLS = List.of(
            PrayerAbility.HOLY_BOLT, PrayerAbility.DIVINE_SMITE, PrayerAbility.RADIANT_NOVA,
            PrayerAbility.LIFE_DRAIN, PrayerAbility.CURSE_OF_WEAKNESS, PrayerAbility.CORRUPTION,
            PrayerAbility.SOUL_EXPLOSION, PrayerAbility.UNHOLY_GROUND,
            PrayerAbility.SPARK, PrayerAbility.FIREBALL, PrayerAbility.ICE_SHARD,
            PrayerAbility.LIGHTNING_BOLT, PrayerAbility.FLAME_BURST, PrayerAbility.FROST_NOVA,
            PrayerAbility.CHAIN_LIGHTNING, PrayerAbility.BURNING_GROUND, PrayerAbility.ICE_PRISON,
            PrayerAbility.THUNDERSTORM, PrayerAbility.INFERNO, PrayerAbility.BLIZZARD,
            PrayerAbility.STORM_JUDGMENT, PrayerAbility.METEOR, PrayerAbility.ABSOLUTE_ZERO);

    /** Game time at which each power of a mob is ready again (server thread only). */
    private static final Map<Mob, long[]> READY_AT = new WeakHashMap<>();
    private static final List<Volley> VOLLEYS = new ArrayList<>();

    private record Volley(Mob mob, LivingEntity target, long fireAt) {}

    private WildMobPowers() {}

    public static void register() {
        ServerLivingEntityEvents.AFTER_DAMAGE.register(WildMobPowers::afterDamage);
        ServerTickEvents.END_SERVER_TICK.register(server -> tickVolleys());
    }

    // ------------------------------------------------------------------ rolling

    public static int powers(Entity entity) {
        return entity instanceof Mob && entity instanceof WorldMobVariantAccess variant ? variant.simpleskills$wildPowers() : 0;
    }

    public static boolean has(Entity entity, WildMobPower power) {
        return power.in(powers(entity));
    }

    public static int spellOrdinal(Entity entity) {
        return entity instanceof Mob && entity instanceof WorldMobVariantAccess variant ? variant.simpleskills$wildSpell() : -1;
    }

    /** Extracted shadows keep the powers of their creature and fight for their owner. */
    public static boolean isShadow(Entity entity) {
        return entity instanceof ShadowSummonAccess summon && summon.simpleskills$isShadowSummon();
    }

    /** Wild powers follow the World Danger switch; a shadow's inherited powers follow the Summons switch. */
    private static boolean enabledFor(Entity entity) {
        return isShadow(entity) ? ConfigManager.isSummonsEnabled() : ConfigManager.isWorldDangerEnabled();
    }

    static void trace(Entity entity, String event, Object... args) {
        if (entity != null && entity.entityTags().contains(TRACE_TAG)) {
            Simpleskills.LOGGER.info("[power-trace] {} #{} {}", EntityType.getKey(entity.getType()).getPath(),
                    entity.getId(), String.format(java.util.Locale.ROOT, event, args));
        }
    }

    /** Rolls the powers of a fresh variant once; later loads keep what was rolled. */
    public static void roll(Mob mob, ShadowTier tier, int level) {
        if (!(mob instanceof WorldMobVariantAccess variant) || mob.entityTags().contains(ROLLED_TAG)) return;
        mob.addTag(ROLLED_TAG);
        if (variant.simpleskills$wildPowers() != 0) {
            // Powers given by a command or data pack: keep them and apply their stats once.
            int preset = variant.simpleskills$wildPowers();
            if (WildMobPower.MAGIC.in(preset) && variant.simpleskills$wildSpell() < 0) {
                variant.simpleskills$setWildSpell(pickSpell(mob, level).ordinal());
            }
            applyStatPowers(mob, preset);
            trace(mob, "preset powers %s", WildMobPower.fromMask(preset));
            return;
        }
        int count = WildMobPower.countFor(tier);
        if (count <= 0) return;
        boolean archer = mob instanceof AbstractSkeleton;
        boolean melee = !(mob instanceof RangedAttackMob) && mob.getAttribute(Attributes.ATTACK_DAMAGE) != null;
        List<WildMobPower> pool = new ArrayList<>();
        for (WildMobPower power : WildMobPower.values()) {
            boolean allowed = switch (power.use()) {
                case ANY -> true;
                case MELEE -> melee;
                case ARCHER -> archer;
            };
            if (allowed) pool.add(power);
        }
        int mask = 0;
        for (int i = 0; i < count && !pool.isEmpty(); i++) {
            mask |= pool.remove(mob.getRandom().nextInt(pool.size())).bit();
        }
        variant.simpleskills$setWildPowers(mask);
        if (WildMobPower.MAGIC.in(mask)) variant.simpleskills$setWildSpell(pickSpell(mob, level).ordinal());
        applyStatPowers(mob, mask);
        trace(mob, "rolled %s", WildMobPower.fromMask(mask));
    }

    /** Higher-level spells only unlock for higher-level mobs and are favoured once they do. */
    private static PrayerAbility pickSpell(Mob mob, int level) {
        List<PrayerAbility> eligible = new ArrayList<>();
        int totalWeight = 0;
        for (PrayerAbility spell : MOB_SPELLS) {
            if (spell.requiredLevel() <= Math.max(1, level)) {
                eligible.add(spell);
                totalWeight += 1 + spell.requiredLevel() / 10;
            }
        }
        int roll = mob.getRandom().nextInt(Math.max(1, totalWeight));
        for (PrayerAbility spell : eligible) {
            roll -= 1 + spell.requiredLevel() / 10;
            if (roll < 0) return spell;
        }
        return PrayerAbility.FIREBALL;
    }

    private static void applyStatPowers(Mob mob, int mask) {
        double healthBefore = mob.getMaxHealth();
        if (WildMobPower.MAX_HEALTH.in(mask)) multiply(mob, Attributes.MAX_HEALTH, 1.5);
        if (WildMobPower.GIANT.in(mask)) {
            multiply(mob, Attributes.SCALE, 3.0);
            multiply(mob, Attributes.MAX_HEALTH, 2.0);
            multiply(mob, Attributes.MOVEMENT_SPEED, 0.5);
            mob.refreshDimensions();
        }
        mob.setHealth(mob.getMaxHealth());
        trace(mob, "stat powers: max health %.1f -> %.1f, scale %.2f", healthBefore, mob.getMaxHealth(), mob.getScale());
    }

    /** Takes a creature's powers away, undoing what Max Health and Giant did to its attributes. */
    public static void clear(Mob mob) {
        if (!(mob instanceof WorldMobVariantAccess variant)) return;
        int mask = variant.simpleskills$wildPowers();
        if (mob.entityTags().contains(ROLLED_TAG)) {
            if (WildMobPower.MAX_HEALTH.in(mask)) multiply(mob, Attributes.MAX_HEALTH, 1.0 / 1.5);
            if (WildMobPower.GIANT.in(mask)) {
                multiply(mob, Attributes.SCALE, 1.0 / 3.0);
                multiply(mob, Attributes.MAX_HEALTH, 0.5);
                multiply(mob, Attributes.MOVEMENT_SPEED, 2.0);
            }
        }
        mob.removeTag(ROLLED_TAG);
        variant.simpleskills$setWildPowers(0);
        variant.simpleskills$setWildSpell(-1);
    }

    private static void multiply(Mob mob, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> type,
                                 double multiplier) {
        AttributeInstance attribute = mob.getAttribute(type);
        if (attribute != null && attribute.getBaseValue() > 0.0) {
            attribute.setBaseValue(type.value().sanitizeValue(attribute.getBaseValue() * multiplier));
        }
    }

    // ------------------------------------------------------------------ damage multipliers

    /** Final damage multiplier of everything a powered mob deals (melee, arrows, spells). */
    public static float outgoingMultiplier(Entity attacker) {
        int mask = powers(attacker);
        if (mask == 0 || !enabledFor(attacker)) return 1.0F;
        float multiplier = 1.0F;
        if (WildMobPower.MORE_DAMAGE.in(mask)) multiplier *= 2.0F;
        if (WildMobPower.GIANT.in(mask)) multiplier *= 2.0F;
        return multiplier;
    }

    /** Damage taken by a powered mob after its defensive powers. */
    public static float incomingMultiplier(LivingEntity victim, DamageSource source) {
        int mask = powers(victim);
        if (mask == 0 || !enabledFor(victim)) return 1.0F;
        float multiplier = 1.0F;
        if (WildMobPower.MORE_DEFENSE.in(mask)) multiplier *= 0.5F;
        if (WildMobPower.STONE_SKIN.in(mask) && !source.is(DamageTypeTags.WITCH_RESISTANT_TO)
                && !source.is(DamageTypeTags.IS_FIRE)) multiplier *= 0.7F;
        if (WildMobPower.BERSERK.in(mask) && isBerserk(victim)) multiplier *= 0.5F;
        return multiplier;
    }

    public static boolean isBerserk(LivingEntity mob) {
        return has(mob, WildMobPower.BERSERK) && mob.isAlive() && mob.getMaxHealth() > 0.0F
                && mob.getHealth() / mob.getMaxHealth() <= BERSERK_THRESHOLD;
    }

    // ------------------------------------------------------------------ ticking abilities

    public static void tick(Mob mob, ServerLevel level) {
        if (!mob.isAlive()) return;
        int mask = powers(mob);
        boolean enabled = enabledFor(mob);
        updateBerserk(mob, level, enabled && WildMobPower.BERSERK.in(mask));
        if (!enabled) return;
        long now = level.getGameTime();
        int age = mob.tickCount;

        if (WildMobPower.REGENERATION.in(mask) && age % 20 == 0 && mob.getHealth() < mob.getMaxHealth()) {
            mob.heal(Math.max(0.5F, mob.getMaxHealth() * 0.02F));
            trace(mob, "REGENERATION health %.1f/%.1f", mob.getHealth(), mob.getMaxHealth());
            if (age % 40 == 0) level.sendParticles(ParticleTypes.HEART, mob.getX(), mob.getY() + mob.getBbHeight() + 0.2,
                    mob.getZ(), 1, 0.2, 0.1, 0.2, 0.0);
        }
        if (WildMobPower.JUMP.in(mask) && age % 40 == 0) {
            mob.addEffect(new MobEffectInstance(MobEffects.JUMP_BOOST, 60, 1, true, false));
            if (age % 200 == 0) trace(mob, "JUMP boost refreshed");
        }
        if (WildMobPower.FROST_AREA.in(mask) && age % 10 == 0) frostArea(mob, level);

        LivingEntity target = mob.getTarget();
        if (target == null || !target.isAlive() || target.level() != level
                || (target instanceof Player player && (player.isCreative() || player.isSpectator()))) return;
        double distance = mob.distanceTo(target);
        if (distance > 32.0) return;
        long[] ready = READY_AT.computeIfAbsent(mob, ignored -> new long[WildMobPower.values().length]);

        if (WildMobPower.DASH.in(mask) && ready(ready, WildMobPower.DASH, now)
                && distance > 4.0 && distance < 12.0 && mob.onGround() && mob.hasLineOfSight(target)) {
            Vec3 dir = horizontalTo(mob, target);
            mob.setDeltaMovement(dir.x * 1.25, 0.28, dir.z * 1.25);
            mob.needsSync = true;
            level.sendParticles(ParticleTypes.CLOUD, mob.getX(), mob.getY() + 0.3, mob.getZ(), 8, 0.3, 0.1, 0.3, 0.02);
            level.playSound(null, mob.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 0.8F, 1.4F);
            trace(mob, "DASH at distance %.1f", distance);
            cooldown(ready, WildMobPower.DASH, now, 80);
        }
        if (WildMobPower.JUMP.in(mask) && ready(ready, WildMobPower.JUMP, now) && mob.onGround()
                && distance < 10.0 && target.getY() - mob.getY() > 1.5) {
            Vec3 dir = horizontalTo(mob, target);
            mob.setDeltaMovement(dir.x * 0.6, 0.95, dir.z * 0.6);
            mob.needsSync = true;
            level.sendParticles(ParticleTypes.POOF, mob.getX(), mob.getY(), mob.getZ(), 6, 0.3, 0.05, 0.3, 0.02);
            trace(mob, "JUMP leap toward a target %.1f blocks higher", target.getY() - mob.getY());
            cooldown(ready, WildMobPower.JUMP, now, 60);
        }
        if (WildMobPower.BLINK.in(mask) && ready(ready, WildMobPower.BLINK, now) && distance > 10.0 && distance < 28.0) {
            if (blink(mob, level, target)) {
                trace(mob, "BLINK from distance %.1f to %.1f", distance, mob.distanceTo(target));
                cooldown(ready, WildMobPower.BLINK, now, 160);
            }
        }
        if (WildMobPower.THUNDER.in(mask) && ready(ready, WildMobPower.THUNDER, now)
                && distance < 20.0 && mob.hasLineOfSight(target)) {
            thunder(mob, level, target);
            trace(mob, "THUNDER on %s", EntityType.getKey(target.getType()).getPath());
            cooldown(ready, WildMobPower.THUNDER, now, 140);
        }
        if (WildMobPower.MAGIC.in(mask) && ready(ready, WildMobPower.MAGIC, now)
                && distance > 3.0 && distance < 22.0 && mob.hasLineOfSight(target)) {
            PrayerAbility spell = spellOf(mob);
            castSpell(mob, level, target, spell);
            trace(mob, "MAGIC cast %s at distance %.1f", spell.name(), distance);
            cooldown(ready, WildMobPower.MAGIC, now, Math.max(80, Math.min(240, spell.baseCooldownTicks())));
        }
        if (WildMobPower.CELESTIAL_RANGE.in(mask) && ready(ready, WildMobPower.CELESTIAL_RANGE, now)
                && distance > 2.5 && distance < 6.5 && mob.hasLineOfSight(target)) {
            celestialStrike(mob, level, target);
            trace(mob, "CELESTIAL_RANGE strike at distance %.1f", distance);
            cooldown(ready, WildMobPower.CELESTIAL_RANGE, now, 30);
        }
        if (WildMobPower.GROUND_SLAM.in(mask) && ready(ready, WildMobPower.GROUND_SLAM, now)
                && distance < 3.5 && mob.onGround()) {
            groundSlam(mob, level, target);
            trace(mob, "GROUND_SLAM at distance %.1f", distance);
            cooldown(ready, WildMobPower.GROUND_SLAM, now, 120);
        }
    }

    private static boolean ready(long[] ready, WildMobPower power, long now) {
        return now >= ready[power.ordinal()];
    }

    private static void cooldown(long[] ready, WildMobPower power, long now, int ticks) {
        ready[power.ordinal()] = now + ticks;
    }

    private static Vec3 horizontalTo(Mob mob, LivingEntity target) {
        Vec3 d = new Vec3(target.getX() - mob.getX(), 0.0, target.getZ() - mob.getZ());
        return d.lengthSqr() < 1.0E-4 ? Vec3.ZERO : d.normalize();
    }

    private static float attackDamage(Mob mob) {
        AttributeInstance attack = mob.getAttribute(Attributes.ATTACK_DAMAGE);
        return attack != null && attack.getValue() > 0.0 ? (float) attack.getValue() : 4.0F;
    }

    private static void updateBerserk(Mob mob, ServerLevel level, boolean powerActive) {
        AttributeInstance speed = mob.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) return;
        boolean berserk = powerActive && isBerserk(mob);
        boolean applied = speed.hasModifier(BERSERK_SPEED);
        if (berserk && !applied) {
            speed.addTransientModifier(new AttributeModifier(BERSERK_SPEED, 1.0,
                    AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            level.playSound(null, mob.blockPosition(), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 0.9F, 1.3F);
            trace(mob, "BERSERK on at %.1f/%.1f health, speed %.3f", mob.getHealth(), mob.getMaxHealth(), speed.getValue());
        } else if (!berserk && applied) {
            speed.removeModifier(BERSERK_SPEED);
        }
        if (berserk && mob.tickCount % 5 == 0) {
            level.sendParticles(ParticleTypes.ANGRY_VILLAGER, mob.getX(), mob.getY() + mob.getBbHeight() * 0.8,
                    mob.getZ(), 1, mob.getBbWidth() * 0.4, 0.2, mob.getBbWidth() * 0.4, 0.0);
        }
    }

    /** Frost Area: snow on the ground and frozen water in a 5x5 area, with snowflakes falling over it. */
    private static void frostArea(Mob mob, ServerLevel level) {
        level.sendParticles(ParticleTypes.SNOWFLAKE, mob.getX(), mob.getY() + mob.getBbHeight() + 1.2, mob.getZ(),
                6, 2.2, 0.4, 2.2, 0.0);
        if (mob.tickCount % 100 == 0) trace(mob, "FROST_AREA snowing");
        if (!level.getGameRules().get(GameRules.MOB_GRIEFING)) return;
        BlockPos center = mob.blockPosition();
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (mob.getRandom().nextFloat() > 0.35F) continue;
                for (int dy = 1; dy >= -2; dy--) {
                    BlockPos pos = center.offset(dx, dy, dz);
                    BlockState state = level.getBlockState(pos);
                    if (state.is(Blocks.WATER) && state.getFluidState().isSource()
                            && level.getBlockState(pos.above()).isAir()) {
                        trace(mob, "FROST_AREA froze water at %s", pos.toShortString());
                        level.setBlockAndUpdate(pos, Blocks.FROSTED_ICE.defaultBlockState());
                        level.scheduleTick(pos, Blocks.FROSTED_ICE, Mth.nextInt(mob.getRandom(), 60, 120));
                        break;
                    }
                    BlockState snow = Blocks.SNOW.defaultBlockState();
                    if (state.isAir() && snow.canSurvive(level, pos)) {
                        trace(mob, "FROST_AREA snow at %s", pos.toShortString());
                        level.setBlockAndUpdate(pos, snow);
                        break;
                    }
                    if (!state.isAir()) break;
                }
            }
        }
    }

    private static boolean blink(Mob mob, ServerLevel level, LivingEntity target) {
        for (int attempt = 0; attempt < 8; attempt++) {
            double angle = mob.getRandom().nextDouble() * Math.PI * 2.0;
            double x = target.getX() + Math.cos(angle) * 2.5;
            double z = target.getZ() + Math.sin(angle) * 2.5;
            double y = target.getY();
            AABB box = mob.getBoundingBox().move(x - mob.getX(), y - mob.getY(), z - mob.getZ());
            if (!level.noCollision(mob, box) || level.getBlockState(BlockPos.containing(x, y - 0.5, z)).isAir()) continue;
            level.sendParticles(ParticleTypes.REVERSE_PORTAL, mob.getX(), mob.getY() + mob.getBbHeight() / 2, mob.getZ(),
                    24, 0.3, 0.6, 0.3, 0.1);
            mob.teleportTo(x, y, z);
            level.sendParticles(ParticleTypes.PORTAL, x, y + mob.getBbHeight() / 2, z, 24, 0.3, 0.6, 0.3, 0.2);
            level.playSound(null, BlockPos.containing(x, y, z), SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 0.8F, 1.1F);
            return true;
        }
        return false;
    }

    private static void thunder(Mob mob, ServerLevel level, LivingEntity target) {
        EntityType<?> type = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getValue(
                Identifier.parse("minecraft:lightning_bolt"));
        if (type != null && type.create(level, EntitySpawnReason.TRIGGERED) instanceof LightningBolt bolt) {
            bolt.setPos(target.getX(), target.getY(), target.getZ());
            bolt.setVisualOnly(true);
            level.addFreshEntity(bolt);
        }
        target.hurtServer(level, mob.damageSources().indirectMagic(mob, mob), Math.max(3.0F, attackDamage(mob) * 0.8F));
    }

    public static PrayerAbility spellOf(Mob mob) {
        int ordinal = mob instanceof WorldMobVariantAccess variant ? variant.simpleskills$wildSpell() : -1;
        PrayerAbility[] all = PrayerAbility.values();
        return ordinal >= 0 && ordinal < all.length ? all[ordinal] : PrayerAbility.FIREBALL;
    }

    /** Same carrier the Aetherial casters use: the spell's own visual travels and hits on its impact tick. */
    private static void castSpell(Mob mob, ServerLevel level, LivingEntity target, PrayerAbility spell) {
        Vec3 origin = mob.position().add(0.0, mob.getBbHeight() * 0.75, 0.0);
        Vec3 impact = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0);
        // The damage mixin applies More Damage / Giant to the impact, like any other hit of this mob.
        float damage = Math.max(3.0F, attackDamage(mob) * 1.2F);
        PrayerVisualEffects.play(level, origin, impact, spell, 35, mob, visual ->
                visual.setMobSpellPayload(mob.getUUID(), target.getUUID(), impact, spell, damage));
        mob.swing(net.minecraft.world.InteractionHand.MAIN_HAND,
                net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);
    }

    /** Celestial Range: a radiant strike that reaches up to 6.5 blocks instead of the mob's arm length. */
    private static void celestialStrike(Mob mob, ServerLevel level, LivingEntity target) {
        Vec3 from = mob.position().add(0.0, mob.getBbHeight() * 0.7, 0.0);
        Vec3 to = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0);
        Vec3 step = to.subtract(from).scale(1.0 / 10.0);
        for (int i = 0; i <= 10; i++) {
            Vec3 p = from.add(step.scale(i));
            level.sendParticles(ParticleTypes.END_ROD, p.x, p.y, p.z, 1, 0.02, 0.02, 0.02, 0.0);
        }
        mob.swing(net.minecraft.world.InteractionHand.MAIN_HAND,
                net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);
        mob.doHurtTarget(level, target);
        level.playSound(null, target.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE, 0.8F, 1.6F);
    }

    private static void groundSlam(Mob mob, ServerLevel level, LivingEntity target) {
        float damage = attackDamage(mob) * 0.8F;
        boolean shadow = isShadow(mob);
        for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, mob.getBoundingBox().inflate(4.0, 1.5, 4.0),
                entity -> entity != mob && entity.isAlive() && (entity == target || (shadow
                        ? entity instanceof net.minecraft.world.entity.monster.Enemy && !isShadow(entity)
                                && ShadowSummonBehavior.isValidTarget(mob, entity)
                        : entity instanceof Player player && !player.isCreative() && !player.isSpectator())))) {
            if (victim.hurtServer(level, mob.damageSources().mobAttack(mob), damage)) {
                Vec3 push = horizontalTo(mob, victim);
                victim.setDeltaMovement(victim.getDeltaMovement().add(push.x * 0.9, 0.55, push.z * 0.9));
                victim.needsSync = true;
                victim.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 30, 3));
            }
        }
        level.sendParticles(ParticleTypes.EXPLOSION, mob.getX(), mob.getY() + 0.2, mob.getZ(), 3, 1.2, 0.1, 1.2, 0.0);
        level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, mob.getX(), mob.getY() + 0.1, mob.getZ(), 12, 2.0, 0.05, 2.0, 0.01);
        level.playSound(null, mob.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 0.6F, 0.8F);
        mob.swing(net.minecraft.world.InteractionHand.MAIN_HAND,
                net.minecraft.world.item.component.SwingAnimation.DEFAULT, true);
    }

    // ------------------------------------------------------------------ on-hit effects

    private static void afterDamage(LivingEntity victim, DamageSource source, float baseDamage, float damageTaken,
                                    boolean blocked) {
        if (blocked || damageTaken <= 0.0F || !(victim.level() instanceof ServerLevel level)) return;
        trace(victim, "took %.2f (raw %.2f) from %s", damageTaken, baseDamage, source.getMsgId());
        if (source.getEntity() instanceof Mob attackerMob) {
            trace(attackerMob, "hit %s for %.2f (raw %.2f, %s; attack attribute %.2f, x%.1f from powers)",
                    EntityType.getKey(victim.getType()).getPath(), damageTaken, baseDamage, source.getMsgId(),
                    attackerMob.getAttribute(Attributes.ATTACK_DAMAGE) == null ? 0.0
                            : attackerMob.getAttribute(Attributes.ATTACK_DAMAGE).getValue(), outgoingMultiplier(attackerMob));
        }

        // Thorns: the powered mob reflects part of a melee blow.
        if (has(victim, WildMobPower.THORNS) && enabledFor(victim) && source.getEntity() instanceof LivingEntity attacker
                && source.getDirectEntity() == attacker && attacker != victim && !source.is(DamageTypeTags.AVOIDS_GUARDIAN_THORNS)) {
            attacker.hurtServer(level, victim.damageSources().thorns(victim), Math.max(1.0F, damageTaken * 0.25F));
            trace(victim, "THORNS reflected %.2f", Math.max(1.0F, damageTaken * 0.25F));
        }

        if (!(source.getEntity() instanceof Mob mob) || mob == victim || !enabledFor(mob)) return;
        int mask = powers(mob);
        if (mask == 0) return;
        boolean melee = source.getDirectEntity() == mob && !source.is(DamageTypeTags.IS_PROJECTILE)
                && !source.is(DamageTypeTags.WITCH_RESISTANT_TO);

        if (WildMobPower.VAMPIRISM.in(mask)) {
            mob.heal(damageTaken * 0.35F);
            trace(mob, "VAMPIRISM healed %.2f", damageTaken * 0.35F);
            level.sendParticles(ParticleTypes.DAMAGE_INDICATOR, victim.getX(), victim.getY() + victim.getBbHeight() * 0.6,
                    victim.getZ(), 3, 0.2, 0.2, 0.2, 0.05);
        }
        if (WildMobPower.FROSTBITE.in(mask)) {
            victim.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 1));
            victim.setTicksFrozen(Math.min(victim.getTicksRequiredToFreeze() + 60, victim.getTicksFrozen() + 80));
            trace(mob, "FROSTBITE slowed and froze the victim");
            level.sendParticles(ParticleTypes.SNOWFLAKE, victim.getX(), victim.getY() + victim.getBbHeight() * 0.6,
                    victim.getZ(), 6, 0.3, 0.3, 0.3, 0.02);
        }
        if (WildMobPower.FIRE_ASPECT.in(mask)) {
            victim.igniteForSeconds(4.0F);
            trace(mob, "FIRE_ASPECT ignited the victim");
        }
        if (WildMobPower.VENOM.in(mask)) {
            victim.addEffect(new MobEffectInstance(MobEffects.POISON, 80, 1));
            trace(mob, "VENOM poisoned the victim");
        }
        if (WildMobPower.DOUBLE_HIT.in(mask) && melee) {
            var random = mob.getRandom();
            double spread = Math.max(0.32, victim.getBbWidth() * 0.48);
            Vec3 offset = new Vec3((random.nextDouble() - 0.5) * spread,
                    victim.getBbHeight() * (0.22 + random.nextDouble() * 0.62), (random.nextDouble() - 0.5) * spread);
            level.addFreshEntity(new SeraphicLightSlashEntity(level, mob, victim, random.nextFloat() * 360.0F,
                    (random.nextFloat() - 0.5F) * 0.9F, random.nextFloat() * (float) (Math.PI * 2.0), offset,
                    damageTaken * 0.5F / outgoingMultiplier(mob)));
            level.playSound(null, victim.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.HOSTILE, 0.7F, 1.75F);
            trace(mob, "DOUBLE_HIT slash queued for %.2f", damageTaken * 0.5F / outgoingMultiplier(mob));
        }
    }

    // ------------------------------------------------------------------ archers

    /** Called after a skeleton's own shot: Multi Shot fans two more arrows, Triple Shot queues two more volleys. */
    public static void afterSkeletonShot(AbstractSkeleton skeleton, LivingEntity target, boolean queuedVolley) {
        if (!(skeleton.level() instanceof ServerLevel level) || !enabledFor(skeleton)) return;
        int mask = powers(skeleton);
        if (WildMobPower.MULTI_SHOT.in(mask)) {
            fireArrow(skeleton, level, target, -12.0);
            fireArrow(skeleton, level, target, 12.0);
            trace(skeleton, "MULTI_SHOT fanned 2 arrows%s", queuedVolley ? " (volley)" : "");
        }
        if (!queuedVolley && WildMobPower.TRIPLE_SHOT.in(mask)) trace(skeleton, "TRIPLE_SHOT queued 2 volleys");
        if (!queuedVolley && WildMobPower.TRIPLE_SHOT.in(mask)) {
            long now = level.getGameTime();
            VOLLEYS.add(new Volley(skeleton, target, now + 6));
            VOLLEYS.add(new Volley(skeleton, target, now + 12));
        }
    }

    private static void tickVolleys() {
        Iterator<Volley> it = VOLLEYS.iterator();
        while (it.hasNext()) {
            Volley volley = it.next();
            Mob mob = volley.mob();
            if (!mob.isAlive() || !volley.target().isAlive() || !(mob.level() instanceof ServerLevel level)) {
                it.remove();
                continue;
            }
            if (level.getGameTime() < volley.fireAt()) continue;
            it.remove();
            fireArrow(mob, level, volley.target(), 0.0);
            if (mob instanceof AbstractSkeleton skeleton) afterSkeletonShot(skeleton, volley.target(), true);
        }
    }

    private static void fireArrow(Mob mob, ServerLevel level, LivingEntity target, double yawOffsetDegrees) {
        ItemStack ammo = new ItemStack(Items.ARROW);
        AbstractArrow arrow = ProjectileUtil.getMobArrow(mob, ammo, 1.0F, mob.getMainHandItem());
        arrow.pickup = AbstractArrow.Pickup.DISALLOWED;
        double dx = target.getX() - mob.getX();
        double dy = target.getY(0.3333) - arrow.getY();
        double dz = target.getZ() - mob.getZ();
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        double yaw = Math.toRadians(yawOffsetDegrees);
        double rx = dx * Math.cos(yaw) - dz * Math.sin(yaw);
        double rz = dx * Math.sin(yaw) + dz * Math.cos(yaw);
        Projectile.spawnProjectileUsingShoot(arrow, level, ammo, rx, dy + horizontal * 0.2, rz, 1.6F, 6.0F);
        level.playSound(null, mob.blockPosition(), SoundEvents.SKELETON_SHOOT, SoundSource.HOSTILE, 0.8F,
                1.0F / (mob.getRandom().nextFloat() * 0.4F + 0.8F));
    }
}
