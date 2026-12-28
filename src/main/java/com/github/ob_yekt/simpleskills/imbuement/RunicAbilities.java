package com.github.ob_yekt.simpleskills.imbuement;

import com.github.ob_yekt.simpleskills.DefenseCombat;
import com.github.ob_yekt.simpleskills.SimpleSkillsSounds;
import com.github.ob_yekt.simpleskills.Slaying;
import com.github.ob_yekt.simpleskills.prayer.PrayerManager;
import com.github.ob_yekt.simpleskills.summoning.ShadowTier;
import com.github.ob_yekt.simpleskills.summoning.SummoningTags;
import com.github.ob_yekt.simpleskills.summoning.WorldMobScaling;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Server-authoritative rune abilities. Every rune is a sword technique: the caster first performs the
 * rune's {@link RuneMotion} (sent to every nearby client so they see the swing, thrust or strike), and the
 * power is released when that motion lands. Damage goes through the Prayer damage path, so magic
 * defenses, boss resistances and friendly-fire rules apply exactly as they do for spells. Entity searches
 * happen once per cast or once every few ticks for lingering effects, never every tick for every player.
 */
public final class RunicAbilities {
    private static final List<Task> TASKS = new ArrayList<>();
    /** Game time until which a player is busy with a rune technique and cannot start another one. */
    private static final Map<UUID, Long> CASTING_UNTIL = new HashMap<>();
    /** Game time until which an entity shrugs off hard control (roots, freezes, stuns) after one ended. */
    private static final Map<UUID, Long> CONTROL_IMMUNE_UNTIL = new HashMap<>();
    /** How long, after a root, freeze or stun ends, the same target only gets a light slow from new ones. */
    private static final int CONTROL_IMMUNITY_TICKS = 40;

    private RunicAbilities() {}

    static void clear() {
        TASKS.clear();
        CASTING_UNTIL.clear();
        CONTROL_IMMUNE_UNTIL.clear();
        LAST_GOD_SLASH.clear();
        RunicLightningState.clear();
        RunicLighting.clearAll();
    }

    // ------------------------------------------------------------------ resonance

    /** Rune Resonance: modest bonuses for repeating a family on one sword. */
    public static final class Resonance {
        private final Map<RuneFamily, Integer> counts;

        Resonance(Map<RuneFamily, Integer> counts) {
            this.counts = counts;
        }

        private int extra(RuneFamily family) {
            return Math.max(0, counts.getOrDefault(family, 0) - 1);
        }

        private static double capped(double value) {
            return Math.min(Math.max(0.0, RunicConfig.get().resonance.maxBonus), value);
        }

        private static boolean enabled() {
            return RunicConfig.get().resonance.enabled;
        }

        public double damageMultiplier(RuneFamily family) {
            if (!enabled()) return 1.0;
            RunicConfig.Resonance cfg = RunicConfig.get().resonance;
            return switch (family) {
                case FIRE -> 1.0 + capped(cfg.fireDamagePerExtraRune * extra(family));
                case FROST, NATURE, LIGHTNING, ARCANE -> 1.0;
                default -> 1.0 + capped(cfg.otherDamagePerExtraRune * extra(family));
            };
        }

        public double durationMultiplier(RuneFamily family) {
            if (!enabled() || family != RuneFamily.FROST) return 1.0;
            return 1.0 + capped(RunicConfig.get().resonance.frostDurationPerExtraRune * extra(family));
        }

        public double healingMultiplier(RuneFamily family) {
            if (!enabled() || family != RuneFamily.NATURE) return 1.0;
            return 1.0 + capped(RunicConfig.get().resonance.natureHealingPerExtraRune * extra(family));
        }

        public int extraChains(RuneFamily family) {
            if (!enabled() || family != RuneFamily.LIGHTNING) return 0;
            return Math.max(0, Math.min(3, RunicConfig.get().resonance.lightningExtraChainsPerExtraRune * extra(family)));
        }
    }

    public static Resonance resonance(Map<RuneFamily, Integer> counts) {
        return new Resonance(counts == null ? new EnumMap<>(RuneFamily.class) : counts);
    }

    // ------------------------------------------------------------------ entry point

    /** True while the player is still in the windup or the strike of a rune technique. */
    public static boolean isCasting(ServerPlayer player) {
        Long until = CASTING_UNTIL.get(player.getUUID());
        return until != null && until > player.level().getGameTime();
    }

    /**
     * Starts the rune: the sword technique begins at once on every client and the power is released when
     * it lands. Returns false when nothing happened (no cooldown is started then): the caster is still in
     * another technique, Blink has nowhere safe to go or Chain Lightning has nothing to strike.
     */
    public static boolean cast(ServerPlayer player, RuneType type, String cooldownKey, Resonance res) {
        if (!(player.level() instanceof ServerLevel level) || !player.isAlive()) return false;
        if (isCasting(player)) return false;
        Context c = new Context(player, level, type, cooldownKey, res);
        if (!canRelease(c)) return false;
        RuneMotion motion = type.motion();
        CASTING_UNTIL.put(player.getUUID(), level.getGameTime() + motion.lockTicks());
        RunicVfx.sendMotion(player, type, motion);
        int delay = motion.impactTick();
        // The blade lights its surroundings in the rune's colour while power runs into it.
        RunicLighting.follow(level, type.family(), player, 7, 0, Math.max(1, delay), 0, 6);
        schedule(new Task(c, delay + 1) {
            @Override void step(int age) {
                if (age < delay) return;
                finish();
                if (c.player.isAlive()) release(c);
            }
        });
        return true;
    }

    /** Checks that need an answer before the cooldown starts. */
    private static boolean canRelease(Context c) {
        return switch (c.type) {
            case BLINK -> {
                if (blinkDestination(c) != null) yield true;
                c.player.sendSystemMessage(Component.translatable("message.simpleskills.runic.blink_blocked"), true);
                yield false;
            }
            case OVERCHARGE -> {
                if (!RunicLightningState.thunderGodRunning(c.player)) yield true;
                c.player.sendSystemMessage(Component.translatable("message.simpleskills.runic.thunder_god_active"), true);
                yield false;
            }
            default -> true;
        };
    }

    /** The moment the technique lands. */
    private static void release(Context c) {
        switch (c.type) {
            case INFERNO_SLASH -> infernalStrike(c);
            case FLAMEBURST -> blazingExplosion(c);
            case PHOENIX_STRIKE -> phoenixStrike(c);
            case METEOR_BRAND -> meteorMark(c);
            case ICE_LANCE -> iceLance(c);
            case FROST_NOVA -> frostNova(c);
            case GLACIAL_STEP -> glacialStep(c);
            case ABSOLUTE_ZERO -> absoluteZero(c);
            case VOID_SLASH -> voidSlash(c);
            case BLINK -> blink(c);
            case ARCANE_NOVA -> arcaneNova(c);
            case GRAVITON -> graviton(c);
            case RIFT -> rift(c);
            case ENTANGLE -> entangle(c);
            case THORN_PRISON -> thornPrison(c);
            case EARTHSHATTER -> earthRend(c);
            case NATURES_EMBRACE -> naturesEmbrace(c);
            case STORM_DASH -> flashStrike(c);
            case THUNDERCLAP -> thunderclap(c);
            case CHAIN_LIGHTNING -> thunderExecution(c);
            case OVERCHARGE -> thunderGod(c);
            case CRIMSON_HARVEST -> crimsonHarvest(c);
            case RADIANT_JUDGMENT -> radiantJudgment(c);
            case SINGULARITY -> singularity(c);
            case SOUL_WAVE -> soulWave(c);
        }
    }

    /** Per-cast values. Positions are read live, so a power leaves from where the caster is when it lands. */
    private static final class Context {
        final ServerPlayer player;
        final ServerLevel level;
        final RuneType type;
        final String cooldownKey;
        final Resonance res;
        final float damage;
        final int duration;

        Context(ServerPlayer player, ServerLevel level, RuneType type, String cooldownKey, Resonance res) {
            this.player = player;
            this.level = level;
            this.type = type;
            this.cooldownKey = cooldownKey;
            this.res = res;
            RunicConfig.Ability ability = RunicConfig.ability(type);
            double slaying = 1.0 + Slaying.getSkillLevelFromCache(player.getUUID())
                    * RunicConfig.get().damagePerSlayingLevel;
            this.damage = (float) Math.max(0.0, ability.damage * RunicConfig.get().damageMultiplier
                    * slaying * res.damageMultiplier(type.family()));
            this.duration = (int) Math.max(1, Math.round(ability.durationSeconds * 20.0
                    * res.durationMultiplier(type.family())));
        }

        Vec3 chest() { return player.position().add(0.0, player.getBbHeight() * 0.6, 0.0); }

        Vec3 look() { return player.getLookAngle(); }

        Vec3 flatLook() {
            Vec3 look = player.getLookAngle();
            Vec3 flat = new Vec3(look.x, 0.0, look.z);
            return flat.lengthSqr() < 1.0E-4 ? new Vec3(0.0, 0.0, 1.0) : flat.normalize();
        }

        /** Where the point of the sword is, roughly, when the arm is stretched forward. */
        Vec3 bladeTip() { return chest().add(look().scale(1.1)); }
    }

    // ------------------------------------------------------------------ fire

    /** Infernal Strike: the diagonal slash ends on the ground and a wave of fire runs on from there. */
    private static void infernalStrike(Context c) {
        Vec3 dir = c.flatLook();
        Vec3 contact = groundAhead(c, 1.6);
        double length = clipLength(c, contact.add(0.0, 0.5, 0.0), dir, 11.0);
        Set<UUID> hit = new HashSet<>();
        sound(c, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0F, 0.7F);
        sound(c, SoundEvents.FIRECHARGE_USE, 0.9F, 0.8F);
        vfx(c, 0, -1, new double[]{length}, contact, contact.add(dir.scale(length)));
        int ticks = (int) Math.ceil(length) + 1;
        lightAlong(c, contact.add(0.0, 0.8, 0.0), contact.add(dir.scale(length)).add(0.0, 0.8, 0.0), 13, 0, ticks, 16);
        schedule(new Task(c, ticks) {
            @Override void step(int age) {
                double from = Math.max(0.0, age - 0.5);
                double to = Math.min(length, age + 1.0);
                if (from >= length) { finish(); return; }
                Vec3 a = contact.add(dir.scale(from)).add(0.0, 0.6, 0.0);
                Vec3 b = contact.add(dir.scale(to)).add(0.0, 0.6, 0.0);
                for (LivingEntity e : enemiesOnSegment(c, a, b, 1.3)) {
                    if (hit.add(e.getUUID()) && damage(c, e, c.damage)) e.igniteForSeconds(4.0F);
                }
                if (age % 3 == 0) {
                    Vec3 p = contact.add(dir.scale(to));
                    c.level.playSound(null, p.x, p.y, p.z, SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 0.35F, 1.2F);
                }
            }
        });
    }

    /** Blazing Explosion: the blade strikes the ground and the fire bursts out all around the caster. */
    private static void blazingExplosion(Context c) {
        Vec3 feet = c.player.position();
        Vec3 contact = groundAhead(c, 1.5);
        Vec3 center = feet.add(0.0, 0.8, 0.0);
        double radius = 5.0;
        vfx(c, 0, -1, new double[]{radius}, feet, contact);
        light(c, center, 15, 0, 0, 3, 22);
        sound(c, SoundEvents.MACE_SMASH_GROUND, 1.0F, 0.9F);
        c.level.playSound(null, center.x, center.y, center.z, SoundEvents.GENERIC_EXPLODE.value(),
                SoundSource.PLAYERS, 0.7F, 1.3F);
        for (LivingEntity e : enemiesAround(c, center, radius)) {
            if (damage(c, e, c.damage)) {
                e.igniteForSeconds(Math.max(1, c.duration / 20));
                push(e, center, 0.6, 0.25);
            }
        }
    }

    /** Phoenix Strike: a step in with a burning strike; part of the damage dealt returns as health. */
    private static void phoenixStrike(Context c) {
        lunge(c.player, c.flatLook(), 0.75);
        Vec3 origin = c.chest();
        Vec3 look = c.look();
        double range = 6.0;
        float dealt = 0.0F;
        // The flames follow the swordsman through the step in, about a block forward: the strike is judged
        // from there, or the far end of the flames would burn mobs without hurting them.
        Vec3 strikeFrom = origin.add(c.flatLook().scale(PHOENIX_STEP));
        for (LivingEntity e : enemiesInCone(c, strikeFrom, look, range, 0.5)) {
            float before = e.getHealth();
            if (damage(c, e, c.damage)) {
                dealt += Math.max(0.0F, before - e.getHealth());
                e.igniteForSeconds(Math.max(1, c.duration / 20));
            }
        }
        float heal = Math.min(8.0F, dealt * 0.3F);
        if (heal > 0.0F) c.player.heal(heal);
        vfx(c, 0, c.player.getId(), new double[]{range, heal}, origin, origin.add(look.scale(range)));
        lightAlong(c, strikeFrom, strikeFrom.add(look.scale(range)), 13, 0, 5, 14);
        sound(c, SoundEvents.PLAYER_ATTACK_STRONG, 1.0F, 0.8F);
        sound(c, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 1.0F, 0.7F);
    }

    /**
     * Meteor Mark: the rising slash ends pointing at the sky; a streak of fire leaves the blade, the aimed
     * ground is marked and a small meteor falls onto the mark.
     */
    private static void meteorMark(Context c) {
        Vec3 target = groundBelow(c, aimPoint(c, 24.0));
        Vec3 sky = target.add(0.0, 16.0, 0.0);
        double radius = 4.0;
        int markTicks = 16;
        int fallTicks = 14;
        vfx(c, 0, -1, new double[]{radius, markTicks, fallTicks}, target, sky, c.chest().add(0.0, 1.4, 0.0));
        // The mark glows faintly, the meteor lights the ground as it comes down, and the impact flares.
        Vec3 mark = target.add(0.0, 1.0, 0.0);
        light(c, mark, 6, 0, 6, markTicks - 6, 2);
        lightAlong(c, sky, mark, 12, markTicks, fallTicks, 1);
        light(c, mark, 15, markTicks + fallTicks, 0, 6, 30);
        sound(c, SoundEvents.BLAZE_SHOOT, 0.9F, 0.6F);
        c.level.playSound(null, target.x, target.y, target.z, SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 1.0F, 0.6F);
        schedule(new Task(c, markTicks + fallTicks + 1) {
            @Override void step(int age) {
                if (age == markTicks) {
                    c.level.playSound(null, sky.x, sky.y - 4.0, sky.z, SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 1.2F, 0.5F);
                }
                if (age < markTicks + fallTicks) return;
                c.level.playSound(null, target.x, target.y, target.z, SoundEvents.GENERIC_EXPLODE.value(),
                        SoundSource.PLAYERS, 1.4F, 0.8F);
                c.level.playSound(null, target.x, target.y, target.z, SoundEvents.MACE_SMASH_GROUND_HEAVY,
                        SoundSource.PLAYERS, 1.0F, 0.7F);
                for (LivingEntity e : enemiesAround(c, target.add(0.0, 0.5, 0.0), radius)) {
                    if (damage(c, e, c.damage)) {
                        e.igniteForSeconds(Math.max(1, c.duration / 20));
                        push(e, target, 0.7, 0.4);
                    }
                }
                finish();
            }
        });
    }

    // ------------------------------------------------------------------ frost

    /** Ice Lance: the thrust launches a lance of ice from the point of the blade; it pierces and slows. */
    private static void iceLance(Context c) {
        Vec3 look = c.look();
        Vec3 start = c.player.getEyePosition().add(look.scale(0.9)).add(0.0, -0.25, 0.0);
        double length = clipLength(c, start, look, 20.0);
        Vec3 end = start.add(look.scale(length));
        int travel = 4;
        int pierce = 4;
        int slowTicks = (int) Math.round(60 * c.res.durationMultiplier(RuneFamily.FROST));
        List<LivingEntity> targets = enemiesOnSegment(c, start, end, 0.5);
        targets.sort((a, b) -> Double.compare(a.distanceToSqr(start), b.distanceToSqr(start)));
        List<Vec3> points = new ArrayList<>();
        points.add(start);
        points.add(end);
        List<LivingEntity> pierced = new ArrayList<>();
        for (int i = 0; i < targets.size() && i < pierce; i++) {
            pierced.add(targets.get(i));
            points.add(targets.get(i).getBoundingBox().getCenter());
        }
        vfx(c, 0, -1, new double[]{length, travel}, points.toArray(new Vec3[0]));
        lightAlong(c, start, end, 11, 0, travel, 10);
        sound(c, SoundEvents.TRIDENT_THROW.value(), 1.0F, 1.5F);
        Set<UUID> hit = new HashSet<>();
        schedule(new Task(c, travel + 1) {
            @Override void step(int age) {
                double reach = length * (age + 1) / (double) travel;
                for (LivingEntity e : pierced) {
                    if (hit.contains(e.getUUID()) || !e.isAlive()) continue;
                    if (e.getBoundingBox().getCenter().distanceTo(start) > reach + 0.6) continue;
                    hit.add(e.getUUID());
                    if (damage(c, e, c.damage)) effect(e, MobEffects.SLOWNESS, resisted(e, slowTicks), 1);
                    c.level.playSound(null, e.getX(), e.getY(), e.getZ(), SoundEvents.GLASS_BREAK,
                            SoundSource.PLAYERS, 0.6F, 1.6F);
                }
                if (age >= travel) finish();
            }
        });
    }

    /** Frost Nova: a reverse-grip stab into the ground at the feet and the ice bursts out around the caster. */
    private static void frostNova(Context c) {
        Vec3 feet = c.player.position();
        Vec3 center = feet.add(0.0, 0.6, 0.0);
        double radius = 5.0;
        vfx(c, 0, -1, new double[]{radius}, feet, groundAhead(c, 0.45));
        light(c, center, 13, 0, 0, 4, 26);
        sound(c, SoundEvents.MACE_SMASH_GROUND, 0.8F, 1.2F);
        sound(c, SoundEvents.GLASS_BREAK, 1.0F, 0.7F);
        for (LivingEntity e : enemiesAround(c, center, radius)) {
            if (damage(c, e, c.damage)) effect(e, MobEffects.SLOWNESS, resisted(e, c.duration), 2);
        }
    }

    /** Glacial Step: a dash forward with the blade wrapped in ice, leaving a freezing trail. */
    private static void glacialStep(Context c) {
        Vec3 dir = c.flatLook();
        // The slide covers about GLACIAL_SLIDE blocks per unit of speed. It ends a step short of the first
        // enemy in its way, instead of running into its body (in first person, the camera ended up inside
        // the mob's head); that enemy takes the strike when the slide stops in front of it.
        double speed = 1.6;
        LivingEntity blocker = firstEnemyAhead(c, c.player.position(), dir, speed * GLACIAL_SLIDE);
        if (blocker != null) {
            double room = Math.max(0.0, blocker.position().subtract(c.player.position()).dot(dir) - blocker.getBbWidth() * 0.5);
            speed = Math.min(speed, Math.max(0.0, room - 1.0) / GLACIAL_SLIDE);
        }
        if (speed > 0.05) dash(c.player, dir, speed, 0.12);
        sound(c, SoundEvents.BREEZE_JUMP, 0.9F, 1.4F);
        sound(c, SoundEvents.GLASS_BREAK, 0.5F, 1.8F);
        List<Vec3> trail = new ArrayList<>();
        Set<UUID> hit = new HashSet<>();
        int trailTicks = Math.max(20, c.duration);
        vfx(c, 0, c.player.getId(), new double[]{trailTicks}, c.player.position());
        lightOn(c, c.player, 10, 0, 0, 10, 20);
        schedule(new Task(c, 10 + trailTicks) {
            @Override void step(int age) {
                if (age < 10) {
                    trail.add(c.player.position());
                    c.player.resetFallDistance();
                }
                // The slide ends right in front of the enemy that stopped it: that one takes the strike.
                if (age == 9 && blocker != null && blocker.isAlive() && blocker.distanceTo(c.player) < 3.0
                        && hit.add(blocker.getUUID())) {
                    effect(blocker, MobEffects.SLOWNESS, resisted(blocker, 50), 2);
                    damage(c, blocker, c.damage);
                }
                if (age % 5 != 0 || trail.isEmpty()) return;
                for (LivingEntity e : enemiesNearPoints(c, trail, 1.4)) {
                    effect(e, MobEffects.SLOWNESS, resisted(e, 50), 2);
                    if (hit.add(e.getUUID())) damage(c, e, c.damage);
                }
            }
        });
    }

    /**
     * Absolute Zero: the sword is driven into the ground and a wave of extreme cold runs out from it,
     * freezing what it reaches. Bosses and elites resist the freeze.
     */
    private static void absoluteZero(Context c) {
        Vec3 plant = groundAhead(c, 1.4);
        double radius = 6.0;
        int wave = 8;
        Vec3 center = plant.add(0.0, 0.8, 0.0);
        List<Vec3> points = new ArrayList<>();
        List<Double> params = new ArrayList<>();
        params.add(radius);
        params.add((double) c.duration);
        params.add((double) wave);
        points.add(plant);
        for (LivingEntity e : enemiesAround(c, center, radius + 1.0)) {
            if (points.size() >= 24) break;
            double dist = Math.min(radius, horizontalDistance(e.position(), plant));
            points.add(e.position());
            params.add((double) e.getBbWidth());
            params.add((double) e.getBbHeight());
            params.add(Math.floor(dist / radius * wave));
        }
        vfx(c, 0, -1, toArray(params), points.toArray(new Vec3[0]));
        light(c, center, 13, 0, 2, Math.max(20, c.duration), 20);
        sound(c, SoundEvents.MACE_SMASH_GROUND_HEAVY, 0.9F, 1.1F);
        sound(c, SoundEvents.GLASS_BREAK, 1.2F, 0.5F);
        Set<UUID> frozen = new HashSet<>();
        schedule(new Task(c, wave + 1) {
            @Override void step(int age) {
                double reach = radius * Math.min(1.0, (age + 1) / (double) wave);
                for (LivingEntity e : enemiesAround(c, center, radius + 1.0)) {
                    if (frozen.contains(e.getUUID()) || horizontalDistance(e.position(), plant) > reach) continue;
                    frozen.add(e.getUUID());
                    int ticks = hardControl(c, e, c.duration, true);
                    if (ticks > 0) e.setTicksFrozen(Math.max(e.getTicksFrozen(), e.getTicksRequiredToFreeze() + ticks * 2));
                    damage(c, e, c.damage);
                }
            }
        });
    }

    // ------------------------------------------------------------------ arcane

    /** Void Slash: the horizontal slash leaves the blade as a crescent of purple energy. */
    private static void voidSlash(Context c) {
        Vec3 dir = c.flatLook();
        Vec3 start = c.chest().add(dir.scale(0.6));
        double length = clipLength(c, start, dir, 12.0);
        Set<UUID> hit = new HashSet<>();
        sound(c, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0F, 0.6F);
        sound(c, SoundEvents.ILLUSIONER_MIRROR_MOVE, 0.8F, 1.2F);
        vfx(c, 0, -1, new double[]{length}, start, start.add(dir.scale(length)));
        lightAlong(c, start, start.add(dir.scale(length)), 11, 0, 6, 8);
        schedule(new Task(c, 6) {
            @Override void step(int age) {
                Vec3 a = start.add(dir.scale(length * age / 6.0));
                Vec3 b = start.add(dir.scale(length * (age + 1) / 6.0));
                for (LivingEntity e : enemiesOnSegment(c, a, b, 1.8)) {
                    if (hit.add(e.getUUID())) damage(c, e, c.damage);
                }
            }
        });
    }

    private static Vec3 blinkDestination(Context c) {
        Vec3 eye = c.player.getEyePosition();
        Vec3 look = c.look();
        double length = clipLength(c, eye, look, 8.0);
        for (double back = 0.6; back <= 3.6; back += 1.0) {
            Vec3 point = eye.add(look.scale(Math.max(0.0, length - back)));
            Vec3 feet = point.subtract(0.0, c.player.getEyeHeight(), 0.0);
            for (double dy : new double[]{0.0, 1.0, -1.0, 2.0}) {
                Vec3 candidate = feet.add(0.0, dy, 0.0);
                if (candidate.distanceToSqr(c.player.position()) < 1.0) continue;
                AABB box = c.player.getBoundingBox().move(candidate.subtract(c.player.position()));
                if (c.level.noCollision(c.player, box)) return candidate;
            }
        }
        return null;
    }

    /** Blink: arcane energy runs through the sword and the caster reappears where they look. */
    private static void blink(Context c) {
        Vec3 dest = blinkDestination(c);
        if (dest == null) {
            c.player.sendSystemMessage(Component.translatable("message.simpleskills.runic.blink_blocked"), true);
            return;
        }
        Vec3 from = c.player.position();
        vfx(c, 0, -1, new double[0], from, dest);
        light(c, from.add(0.0, 1.0, 0.0), 11, 0, 0, 0, 12);
        light(c, dest.add(0.0, 1.0, 0.0), 13, 0, 0, 2, 18);
        c.level.playSound(null, from.x, from.y, from.z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.7F, 1.5F);
        c.player.stopRiding();
        c.player.resetFallDistance();
        c.player.teleportTo(dest.x, dest.y, dest.z);
        c.level.playSound(null, dest.x, dest.y, dest.z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.9F, 1.3F);
    }

    /** Arcane Nova: a full turn and a strike to the ground release an arcane blast that throws enemies back. */
    private static void arcaneNova(Context c) {
        Vec3 feet = c.player.position();
        Vec3 center = feet.add(0.0, 0.9, 0.0);
        double radius = 6.0;
        vfx(c, 0, -1, new double[]{radius}, feet, groundAhead(c, 1.4));
        light(c, center, 15, 0, 0, 3, 24);
        sound(c, SoundEvents.MACE_SMASH_GROUND, 1.0F, 1.0F);
        sound(c, SoundEvents.ILLUSIONER_CAST_SPELL, 1.0F, 1.2F);
        for (LivingEntity e : enemiesAround(c, center, radius)) {
            if (damage(c, e, c.damage)) push(e, center, 0.9, 0.3);
        }
    }

    /**
     * Graviton: the sword is driven into the ground and its place becomes a gravity core that pulls enemies
     * towards it. A spectral copy of the blade stays planted at the core while the field lasts.
     */
    private static void graviton(Context c) {
        Vec3 core = groundAhead(c, 1.6);
        Vec3 center = core.add(0.0, 0.8, 0.0);
        double reach = 7.0;
        vfx(c, 0, -1, new double[]{c.duration, reach}, core);
        light(c, center, 11, 0, 6, c.duration, 12);
        sound(c, SoundEvents.MACE_SMASH_GROUND, 0.9F, 0.7F);
        sound(c, SoundEvents.EVOKER_PREPARE_ATTACK, 0.9F, 0.6F);
        schedule(new Task(c, c.duration) {
            @Override void step(int age) {
                if (age % 4 == 0) {
                    for (LivingEntity e : enemiesAround(c, center, reach)) pull(e, center, isBoss(e) ? 0.04 : 0.16);
                }
                if (age % 20 == 10) {
                    for (LivingEntity e : enemiesAround(c, center, 2.5)) damage(c, e, c.damage);
                }
            }
        });
    }

    /** Rift: a vertical cut tears space open in front of the caster; the tear keeps hurting what is near it. */
    private static void rift(Context c) {
        Vec3 chest = c.chest();
        Vec3 aim = aimPoint(c, 8.0);
        Vec3 offset = aim.subtract(c.player.getEyePosition());
        if (offset.length() < 2.5) aim = c.player.getEyePosition().add(c.look().scale(2.5));
        Vec3 center = groundBelow(c, aim).add(0.0, 1.2, 0.0);
        double radius = 4.0;
        sound(c, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0F, 0.5F);
        c.level.playSound(null, center.x, center.y, center.z, SoundEvents.END_PORTAL_SPAWN, SoundSource.PLAYERS, 0.4F, 1.6F);
        vfx(c, 0, -1, new double[]{c.duration, radius}, center, chest);
        light(c, center, 10, 0, 6, c.duration, 14);
        schedule(new Task(c, c.duration) {
            @Override void step(int age) {
                if (age % 10 == 4) {
                    for (LivingEntity e : enemiesAround(c, center, radius)) damage(c, e, c.damage);
                }
            }
        });
    }

    // ------------------------------------------------------------------ nature

    /** Entangle: the low sweep sends vines along the ground; the first enemies they reach are bound. */
    private static void entangle(Context c) {
        Vec3 dir = c.flatLook();
        Vec3 start = groundAhead(c, 1.2);
        double length = clipLength(c, start.add(0.0, 0.5, 0.0), dir, 12.0);
        int travel = 8;
        vfx(c, 0, -1, new double[]{length, travel}, start, start.add(dir.scale(length)));
        lightAlong(c, start.add(0.0, 0.6, 0.0), start.add(dir.scale(length)).add(0.0, 0.6, 0.0), 9, 0, travel, 12);
        sound(c, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0F, 0.9F);
        sound(c, SoundEvents.ROOTS_BREAK, 1.0F, 0.7F);
        Set<UUID> hit = new HashSet<>();
        schedule(new Task(c, travel + 1) {
            @Override void step(int age) {
                double from = length * age / (double) travel;
                double to = length * (age + 1) / (double) travel;
                Vec3 a = start.add(dir.scale(from)).add(0.0, 0.5, 0.0);
                Vec3 b = start.add(dir.scale(Math.min(length, to))).add(0.0, 0.5, 0.0);
                for (LivingEntity e : enemiesOnSegment(c, a, b, 1.4)) {
                    if (!hit.add(e.getUUID())) continue;
                    damage(c, e, c.damage);
                    int ticks = hardControl(c, e, c.duration, false);
                    vfx(c, 1, e.getId(), new double[]{Math.max(10, ticks), e.getBbWidth(), e.getBbHeight()}, e.position());
                    c.level.playSound(null, e.getX(), e.getY(), e.getZ(), SoundEvents.ROOTS_BREAK, SoundSource.PLAYERS, 0.8F, 1.1F);
                }
                if (age >= travel) finish();
            }
        });
    }

    /** Thorn Prison: a stab into the ground; roots and thorns burst up around nearby enemies and hold them. */
    private static void thornPrison(Context c) {
        Vec3 feet = c.player.position();
        Vec3 center = feet.add(0.0, 0.8, 0.0);
        double radius = 6.0;
        List<Vec3> caged = new ArrayList<>();
        List<Double> params = new ArrayList<>();
        params.add(radius);
        params.add((double) c.duration);
        caged.add(feet);
        for (LivingEntity e : enemiesAround(c, center, radius)) {
            int ticks = hardControl(c, e, c.duration, false);
            damage(c, e, c.damage);
            if (caged.size() < 24 && ticks > 0) {
                caged.add(e.position());
                params.add((double) e.getBbWidth());
                params.add((double) e.getBbHeight());
            }
        }
        sound(c, SoundEvents.MACE_SMASH_GROUND, 0.8F, 1.1F);
        sound(c, SoundEvents.ROOTS_BREAK, 1.2F, 0.5F);
        vfx(c, 0, -1, toArray(params), caged.toArray(new Vec3[0]));
        light(c, center, 10, 0, 4, Math.max(20, c.duration), 14);
    }

    /** Earth Rend: the sword hits the ground and stone spikes burst out in a line ahead. */
    private static void earthRend(Context c) {
        Vec3 dir = c.flatLook();
        Vec3 start = groundAhead(c, 1.4);
        double length = clipLength(c, start.add(0, 0.5, 0), dir, 12.0);
        Set<UUID> hit = new HashSet<>();
        sound(c, SoundEvents.MACE_SMASH_GROUND_HEAVY, 1.0F, 0.8F);
        vfx(c, 0, -1, new double[]{length}, start, start.add(dir.scale(length)));
        lightAlong(c, start.add(0.0, 0.8, 0.0), start.add(dir.scale(length)).add(0.0, 0.8, 0.0), 10, 0, 13, 12);
        schedule(new Task(c, 13) {
            @Override void step(int age) {
                double d = age + 1.0;
                if (d > length) { finish(); return; }
                Vec3 p = start.add(dir.scale(d));
                if (age % 3 == 0) c.level.playSound(null, p.x, p.y, p.z, SoundEvents.STONE_BREAK, SoundSource.PLAYERS, 0.7F, 0.7F);
                for (LivingEntity e : enemiesAround(c, p.add(0, 0.8, 0), 1.6)) {
                    if (hit.add(e.getUUID()) && damage(c, e, c.damage)) {
                        e.setDeltaMovement(e.getDeltaMovement().add(0.0, isBoss(e) ? 0.1 : 0.55, 0.0));
                        impulse(e);
                    }
                }
            }
        });
    }

    /**
     * Nature's Embrace: natural energy runs through the sword and wraps the caster in an aura that restores
     * health a little at a time. Healing goes through the normal healing path, so effects that block or
     * reduce healing still apply. Casting again only replaces the aura, it never stacks.
     */
    private static void naturesEmbrace(Context c) {
        double perSecond = Math.max(0.5, c.damage * 0.5) * c.res.healingMultiplier(RuneFamily.NATURE);
        int duration = c.duration;
        TASKS.removeIf(task -> task.c.type == RuneType.NATURES_EMBRACE && task.c.player == c.player);
        vfx(c, 0, c.player.getId(), new double[]{duration}, c.player.position());
        lightOn(c, c.player, 9, 0, 6, Math.max(0, duration - 6), 10);
        sound(c, SoundEvents.AMETHYST_BLOCK_CHIME, 1.0F, 0.8F);
        sound(c, SoundEvents.ZOMBIE_VILLAGER_CURE, 0.25F, 1.8F);
        schedule(new Task(c, duration + 1) {
            @Override void step(int age) {
                if (age == 0 || age % 20 != 0) return;
                if (c.player.getHealth() < c.player.getMaxHealth()) {
                    c.player.heal((float) perSecond);
                    vfx(c, 1, c.player.getId(), new double[]{perSecond}, c.player.position());
                    c.level.playSound(null, c.player.getX(), c.player.getY(), c.player.getZ(),
                            SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 0.35F, 1.6F);
                }
            }
        });
    }

    // ------------------------------------------------------------------ lightning
    //
    // The Lightning runes are a swordsman's arts of speed: every one of them is a cut, a dash or the blade
    // itself charged with power. Their look and sound are entirely the mod's own (custom geometry on the
    // client, custom samples), never vanilla particles or sounds.

    /** Ticks between two cuts of Thunder Execution. */
    /** Blocks Glacial Step's slide covers per unit of starting speed (four ticks airborne, then sand). */
    private static final double GLACIAL_SLIDE = 4.4;
    /** How far Phoenix Strike's step in carries the swordsman. */
    private static final double PHOENIX_STEP = 1.0;
    private static final int EXECUTION_HOP = 3;
    /** How far a target can be marked from, and how far an execution dash may reach for the next target. */
    private static final double EXECUTION_REACH = 24.0;

    /**
     * Flash Strike: from a low draw stance the swordsman crosses up to 8 blocks towards where they aim in a
     * single flash, cutting every enemy on the way once and stopping before any wall.
     */
    private static void flashStrike(Context c) {
        Vec3 start = c.player.position();
        Vec3 dest = dashDestination(c, start, flashTarget(c, 8.0));
        RunicLightningState.phase(c.player, 6);
        List<LivingEntity> crossed = dest.distanceToSqr(start) < 0.04 ? List.of()
                : enemiesOnSegment(c, start.add(0.0, 0.9, 0.0), dest.add(0.0, 0.9, 0.0), 0.9);
        List<Vec3> points = new ArrayList<>();
        points.add(start);
        points.add(dest);
        lightningSound(c, start, SimpleSkillsSounds.RUNE_LIGHTNING_DASH, 1.0F, 1.0F);
        moveTo(c.player, dest);
        for (LivingEntity e : crossed) {
            if (!swordStrike(c, e, c.damage)) continue;
            if (points.size() < 20) points.add(e.getBoundingBox().getCenter());
            lightningSound(c, e.position(), SimpleSkillsSounds.RUNE_LIGHTNING_SLASH, 0.9F, 0.9F + c.level.getRandom().nextFloat() * 0.25F);
        }
        vfx(c, 0, c.player.getId(), new double[]{points.size() - 2}, points.toArray(new Vec3[0]));
        light(c, start.add(0.0, 1.0, 0.0), 12, 0, 0, 0, 8);
        lightAlong(c, start.add(0.0, 1.0, 0.0), dest.add(0.0, 1.0, 0.0), 15, 0, 2, 12);
        lightningSound(c, dest, SimpleSkillsSounds.RUNE_LIGHTNING_ACTIVATE, 0.6F, 1.25F);
    }

    /** Thunderclap: the sword comes down on the ground and an electric shockwave runs out, stunning briefly. */
    private static void thunderclap(Context c) {
        Vec3 feet = c.player.position();
        Vec3 center = feet.add(0.0, 0.8, 0.0);
        double radius = 5.0;
        List<Vec3> points = new ArrayList<>();
        points.add(feet);
        points.add(groundAhead(c, 1.4));
        for (LivingEntity e : enemiesAround(c, center, radius)) {
            if (!damage(c, e, c.damage)) continue;
            hardControl(c, e, c.duration, true);
            if (points.size() < 18) points.add(e.getBoundingBox().getCenter());
        }
        vfx(c, 0, -1, new double[]{radius, c.duration}, points.toArray(new Vec3[0]));
        light(c, center, 15, 0, 0, 2, 18);
        lightningSound(c, feet, SimpleSkillsSounds.RUNE_THUNDERCLAP, 1.2F, 1.0F);
    }

    /**
     * Thunder Execution. For a few seconds the swordsman holds a draw stance and every enemy they aim at is
     * marked, up to three (Lightning Rune Resonance adds one more per extra Lightning rune on the sword, as
     * it added jumps to the old Chain Lightning); then they cut through the marked enemies one after the
     * other, in the order they were marked, faster than they can react, and reappear behind the last one.
     * Targets that died, left, or cannot be reached are skipped. With nothing marked the technique ends
     * without executing and the rune's cooldown is given back.
     */
    private static void thunderExecution(Context c) {
        int window = Math.max(20, c.duration);
        int maxMarks = 3 + c.res.extraChains(RuneFamily.LIGHTNING);
        extendCasting(c.player, window + EXECUTION_HOP * maxMarks + 6);
        List<LivingEntity> marked = new ArrayList<>();
        vfx(c, 0, c.player.getId(), new double[]{window}, c.player.position());
        lightOn(c, c.player, 7, 0, 4, window, 2);
        lightningSound(c, c.player.position(), SimpleSkillsSounds.RUNE_LIGHTNING_CHARGE, 0.9F, 1.0F);
        schedule(new Task(c, window + 1) {
            @Override void step(int age) {
                if (!canKeepTechnique(c)) {
                    clearMarks(c);
                    finish();
                    return;
                }
                marked.removeIf(e -> !validTarget(c, e, EXECUTION_REACH + 8.0));
                if (marked.size() < maxMarks && age < window) {
                    LivingEntity aimed = aimedEnemy(c, EXECUTION_REACH);
                    if (aimed != null && !marked.contains(aimed)) {
                        marked.add(aimed);
                        vfx(c, 1, aimed.getId(), new double[]{marked.size(), c.player.getId(), window - age + 30},
                                aimed.position());
                        lightningSound(c, aimed.position(), SimpleSkillsSounds.RUNE_LIGHTNING_MARK, 0.9F,
                                0.9F + marked.size() * 0.1F);
                        c.level.playSound(null, c.player.getX(), c.player.getY(), c.player.getZ(),
                                SimpleSkillsSounds.RUNE_LIGHTNING_MARK, SoundSource.PLAYERS, 0.35F, 1.3F);
                    }
                }
                if (age < window) return;
                finish();
                if (marked.isEmpty()) {
                    clearMarks(c);
                    RunicImbuement.refundCooldown(c.player, c.cooldownKey);
                    c.player.sendSystemMessage(Component.translatable("message.simpleskills.runic.no_marks"), true);
                    return;
                }
                execute(c, new ArrayList<>(marked));
            }
        });
    }

    private static void execute(Context c, List<LivingEntity> order) {
        int hops = order.size();
        RunicLightningState.phase(c.player, hops * EXECUTION_HOP + 10);
        extendCasting(c.player, hops * EXECUTION_HOP + 6);
        c.player.stopRiding();
        vfx(c, 4, c.player.getId(), new double[]{hops}, c.player.position());
        lightOn(c, c.player, 15, 0, 0, 2, 4);
        lightningSound(c, c.player.position(), SimpleSkillsSounds.RUNE_LIGHTNING_ACTIVATE, 1.0F, 1.0F);
        schedule(new Task(c, hops * EXECUTION_HOP + 2) {
            int index = 0;
            int done = 0;

            @Override void step(int age) {
                if (age % EXECUTION_HOP != 0) return;
                if (index >= hops || !canKeepTechnique(c)) {
                    clearMarks(c);
                    finish();
                    return;
                }
                LivingEntity target = order.get(index++);
                boolean last = index >= hops;
                Vec3 from = c.player.position();
                if (!validTarget(c, target, EXECUTION_REACH)) return;
                Vec3 to = target.position();
                Vec3 dir = new Vec3(to.x - from.x, 0.0, to.z - from.z);
                dir = dir.lengthSqr() < 1.0E-4 ? c.flatLook() : dir.normalize();
                Vec3 behind = to.add(dir.scale(target.getBbWidth() * 0.5 + 1.1));
                Vec3 dest = dashDestination(c, from, behind);
                // Unreachable: a wall, a drop or another obstacle keeps the swordsman from getting to it.
                if (horizontalDistance(dest, to) > target.getBbWidth() * 0.5 + 2.2
                        || !hasLineOfSight(c, from.add(0.0, 1.0, 0.0), target.getBoundingBox().getCenter())) return;
                moveTo(c.player, dest);
                float amount = last ? c.damage * 1.5F : c.damage;
                if (swordStrike(c, target, amount)) {
                    target.setDeltaMovement(target.getDeltaMovement().add(dir.x * 0.25, last ? 0.35 : 0.15, dir.z * 0.25));
                    impulse(target);
                }
                done++;
                RunicVfx.sendMotion(c.player, c.type, RuneMotion.EXECUTE_SLASH);
                light(c, dest.add(0.0, 1.0, 0.0), last ? 15 : 13, 0, 0, 1, last ? 14 : 8);
                vfx(c, 2, target.getId(), new double[]{done, last ? 1 : 0, index}, from, dest,
                        target.getBoundingBox().getCenter());
                lightningSound(c, target.position(),
                        last ? SimpleSkillsSounds.RUNE_LIGHTNING_EXECUTE_FINAL : SimpleSkillsSounds.RUNE_LIGHTNING_EXECUTE,
                        1.0F, 0.95F + done * 0.05F);
                if (last) {
                    clearMarks(c);
                    finish();
                }
            }
        });
    }

    /** Removes the red marks of this caster's Thunder Execution on every client. */
    private static void clearMarks(Context c) {
        vfx(c, 3, c.player.getId(), new double[0], c.player.position());
        lightOn(c, c.player, 15, 0, 0, 3, 20);
    }

    /**
     * Thunder God: lightning strikes the raised sword and the stored power lifts the sword's attack cooldown
     * for a few seconds, so blows follow one another without the usual recovery. It never stacks: the rune
     * cannot be cast again while it runs.
     */
    private static void thunderGod(Context c) {
        if (!RunicLightningState.startThunderGod(c.player, c.duration)) return;
        vfx(c, 0, c.player.getId(), new double[]{c.duration}, c.player.position());
        lightOn(c, c.player, 15, 0, 0, 2, 10);
        lightOn(c, c.player, 10, 12, 0, Math.max(0, c.duration - 12), 10);
        lightningSound(c, c.player.position(), SimpleSkillsSounds.RUNE_THUNDER_GOD_ACTIVATE, 1.0F, 1.0F);
    }

    /** Called when a player swings: under Thunder God every swing throws an electric slash from the blade. */
    public static void onSwing(ServerPlayer player) {
        if (!RunicLightningState.noAttackCooldown(player) || !(player.level() instanceof ServerLevel level)) return;
        long now = level.getGameTime();
        Long last = LAST_GOD_SLASH.get(player.getUUID());
        if (last != null && now - last < 2) return;
        LAST_GOD_SLASH.put(player.getUUID(), now);
        int variant = (int) (now % 4);
        RunicVfx.send(level, player.getX(), player.getY(), player.getZ(), RunicVfx.ABILITY, RuneType.OVERCHARGE, 1,
                player.getId(), RunicVfx.points(player.position()), new double[]{variant});
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SimpleSkillsSounds.RUNE_LIGHTNING_SLASH,
                SoundSource.PLAYERS, 0.55F, 1.15F + variant * 0.08F);
    }

    private static final Map<UUID, Long> LAST_GOD_SLASH = new HashMap<>();

    /** Ends the Thunder God of players whose time ran out, with its ending burst. */
    private static void tickThunderGod(MinecraftServer server) {
        List<UUID> ended = RunicLightningState.expireThunderGod(server.overworld().getGameTime());
        for (UUID id : ended) {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            LAST_GOD_SLASH.remove(id);
            if (player == null || !(player.level() instanceof ServerLevel level)) continue;
            RunicVfx.send(level, player.getX(), player.getY(), player.getZ(), RunicVfx.ABILITY, RuneType.OVERCHARGE, 2,
                    player.getId(), RunicVfx.points(player.position()), new double[0]);
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SimpleSkillsSounds.RUNE_THUNDER_GOD_EXPIRE,
                    SoundSource.PLAYERS, 0.9F, 1.0F);
        }
    }

    /** The point the caster selects with their aim for a dash of at most {@code range} blocks. */
    private static Vec3 flashTarget(Context c, double range) {
        Vec3 eye = c.player.getEyePosition();
        Vec3 look = c.look();
        double reach = clipLength(c, eye, look, range);
        Vec3 aim = eye.add(look.scale(Math.max(0.0, reach - 0.4)));
        // Looking up lifts the dash a little; looking down keeps it on the ground instead of into it.
        double rise = Math.max(0.0, aim.y - eye.y);
        return new Vec3(aim.x, c.player.getY() + Math.min(3.0, rise), aim.z);
    }

    /**
     * The farthest safe place on the way from {@code from} to {@code to}: the body never passes through a
     * block (thin ones included), climbs steps of up to a block, never ends inside a block and never enters
     * an unloaded chunk. Returns {@code from} when there is no room at all.
     */
    private static Vec3 dashDestination(Context c, Vec3 from, Vec3 to) {
        Vec3 flat = new Vec3(to.x - from.x, 0.0, to.z - from.z);
        double length = flat.length();
        if (length < 1.0E-3) return from;
        Vec3 dir = flat.scale(1.0 / length);
        double rise = (to.y - from.y) / length;
        Vec3 best = from;
        for (double d = 0.35; d < length + 0.35; d += 0.35) {
            double step = Math.min(d, length);
            Vec3 sample = new Vec3(from.x + dir.x * step, best.y + rise * 0.35, from.z + dir.z * step);
            Vec3 free = null;
            for (double up : new double[]{0.0, 0.55, 1.05}) {
                Vec3 candidate = sample.add(0.0, up, 0.0);
                if (!c.level.hasChunkAt(net.minecraft.core.BlockPos.containing(candidate))) break;
                AABB box = c.player.getBoundingBox().move(candidate.subtract(c.player.position()));
                if (!c.level.noCollision(c.player, box)) continue;
                if (!hasLineOfSight(c, best.add(0.0, 0.4, 0.0), candidate.add(0.0, 0.4, 0.0))) continue;
                if (!hasLineOfSight(c, best.add(0.0, 1.5, 0.0), candidate.add(0.0, 1.5, 0.0))) continue;
                free = candidate;
                break;
            }
            if (free == null) break;
            best = free;
            if (step >= length) break;
        }
        // Settle on the ground below when the dash ends just above it.
        BlockHitResult ground = c.level.clip(new ClipContext(best.add(0.0, 0.2, 0.0), best.subtract(0.0, 1.2, 0.0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, c.player));
        if (ground.getType() == HitResult.Type.BLOCK) {
            Vec3 settled = ground.getLocation();
            AABB box = c.player.getBoundingBox().move(settled.subtract(c.player.position()));
            if (c.level.noCollision(c.player, box)) best = settled;
        }
        return best;
    }

    /** Moves the caster at once without turning their view (a flash, not a teleport screen). */
    private static void moveTo(ServerPlayer player, Vec3 dest) {
        player.resetFallDistance();
        player.connection.teleport(new net.minecraft.world.entity.PositionMoveRotation(dest, Vec3.ZERO, 0.0F, 0.0F),
                net.minecraft.world.entity.Relative.ROTATION);
        player.resetFallDistance();
    }

    /** The enemy under the caster's aim, or null. Uses the server's copy of the aim, never the client's word. */
    private static LivingEntity aimedEnemy(Context c, double range) {
        Vec3 eye = c.player.getEyePosition();
        Vec3 look = c.look();
        LivingEntity best = null;
        double bestScore = Double.MAX_VALUE;
        for (LivingEntity e : enemiesAround(c, eye, range)) {
            AABB box = e.getBoundingBox().inflate(0.35);
            Vec3 center = box.getCenter();
            Vec3 to = center.subtract(eye);
            double dist = to.length();
            if (dist < 1.0E-3) continue;
            boolean onRay = box.clip(eye, eye.add(look.scale(range))).isPresent();
            double angle = Math.acos(Math.max(-1.0, Math.min(1.0, to.scale(1.0 / dist).dot(look))));
            double allowed = Math.atan2(Math.max(e.getBbWidth(), 0.6) * 0.9 + 0.35, dist);
            if (!onRay && angle > allowed) continue;
            if (!hasLineOfSight(c, eye, center)) continue;
            double score = angle * 10.0 + dist * 0.01;
            if (score < bestScore) {
                bestScore = score;
                best = e;
            }
        }
        return best;
    }

    /** A target that can still be executed: alive, here, not too far. */
    private static boolean validTarget(Context c, LivingEntity e, double range) {
        return e != null && e.isAlive() && !e.isRemoved() && e.level() == c.level && canHit(c, e)
                && e.distanceTo(c.player) <= range
                && c.level.hasChunkAt(e.blockPosition());
    }

    /** The caster can go on with a long technique: alive, here, awake and still holding a sword. */
    private static boolean canKeepTechnique(Context c) {
        return c.player.isAlive() && !c.player.isRemoved() && c.player.level() == c.level && !c.player.isSleeping()
                && !c.player.isSpectator() && !DefenseCombat.isStunned(c.player)
                && SwordRunes.isEligibleSword(c.player.getMainHandItem());
    }

    /** A sword cut: physical damage from the caster, through the same rules as every rune hit. */
    private static boolean swordStrike(Context c, LivingEntity victim, float amount) {
        if (amount <= 0.0F || victim == null || !victim.isAlive()) return false;
        return PrayerManager.hurtPrayerAt(c.level, victim, c.player.damageSources().playerAttack(c.player),
                amount, false, victim.getBoundingBox().getCenter());
    }

    private static void lightningSound(Context c, Vec3 at, SoundEvent sound, float volume, float pitch) {
        c.level.playSound(null, at.x, at.y, at.z, sound, SoundSource.PLAYERS, volume, pitch);
    }

    /** Keeps the caster busy for at least {@code ticks} more ticks (long techniques). */
    private static void extendCasting(ServerPlayer player, int ticks) {
        long until = player.level().getGameTime() + ticks;
        CASTING_UNTIL.merge(player.getUUID(), until, Math::max);
    }

    // ------------------------------------------------------------------ special

    /** Crimson Harvest: a wide blood-soaked sweep; part of the damage is drawn back as health. */
    private static void crimsonHarvest(Context c) {
        Vec3 origin = c.chest();
        Vec3 look = c.look();
        double range = 6.0;
        float dealt = 0.0F;
        List<Vec3> points = new ArrayList<>();
        points.add(origin);
        points.add(origin.add(look.scale(range)));
        for (LivingEntity e : enemiesInCone(c, origin, look, range, 0.25)) {
            float before = e.getHealth();
            if (damage(c, e, c.damage)) {
                if (points.size() < 26) points.add(e.getBoundingBox().getCenter());
                dealt += Math.max(0.0F, before - e.getHealth());
            }
        }
        float heal = Math.min(10.0F, dealt * 0.35F);
        if (heal > 0.0F) c.player.heal(heal);
        vfx(c, 0, c.player.getId(), new double[]{range, heal}, points.toArray(new Vec3[0]));
        lightAlong(c, origin, origin.add(c.flatLook().scale(range * 0.7)), 12, 0, 6, 14);
        sound(c, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0F, 0.6F);
        sound(c, SoundEvents.WARDEN_HURT, 0.6F, 1.5F);
    }

    /**
     * Radiant Judgment: light comes down onto the raised sword and explodes from it, hurting enemies and
     * healing the caster and nearby players who are not their enemies.
     */
    private static void radiantJudgment(Context c) {
        Vec3 feet = c.player.position();
        Vec3 center = feet.add(0.0, 1.0, 0.0);
        double radius = 7.0;
        for (LivingEntity e : enemiesAround(c, center, radius)) damage(c, e, c.damage);
        List<Vec3> points = new ArrayList<>();
        points.add(feet);
        AABB area = new AABB(center.x - radius, center.y - radius, center.z - radius,
                center.x + radius, center.y + radius, center.z + radius);
        for (Player ally : c.level.getEntitiesOfClass(Player.class, area, p -> p.isAlive() && !p.isSpectator())) {
            if (ally != c.player && PrayerManager.canPrayerDamageEntity(ally, c.player, false)) continue;
            if (ally.position().distanceTo(feet) > radius) continue;
            ally.heal(6.0F);
            effect(ally, MobEffects.REGENERATION, Math.max(40, c.duration), 0);
            if (points.size() < 16) points.add(ally.position());
        }
        vfx(c, 0, -1, new double[]{radius}, points.toArray(new Vec3[0]));
        light(c, center.add(0.0, 0.5, 0.0), 15, 0, 2, 8, 30);
        sound(c, SoundEvents.TOTEM_USE, 0.6F, 1.4F);
        sound(c, SoundEvents.BEACON_POWER_SELECT, 1.0F, 1.2F);
    }

    /**
     * Singularity: the sword is driven into the ground and a small black hole forms above it, pulling enemies
     * to its center before it explodes.
     */
    private static void singularity(Context c) {
        // Four blocks ahead and well above the ground: close in front of the eyes it hid the whole view of
        // the caster in first person for its three seconds.
        Vec3 plant = groundAhead(c, 4.0);
        Vec3 center = plant.add(0.0, 2.6, 0.0);
        double reach = 9.0;
        double blast = 5.0;
        int pullTicks = Math.max(20, c.duration);
        vfx(c, 0, -1, new double[]{pullTicks, reach, blast}, center, plant);
        light(c, center, 8, 0, 6, Math.max(0, pullTicks - 6), 1);
        light(c, center, 15, pullTicks, 0, 2, 24);
        sound(c, SoundEvents.MACE_SMASH_GROUND_HEAVY, 0.9F, 0.6F);
        c.level.playSound(null, center.x, center.y, center.z, SoundEvents.WARDEN_SONIC_CHARGE, SoundSource.PLAYERS, 0.8F, 0.6F);
        schedule(new Task(c, pullTicks + 1) {
            @Override void step(int age) {
                if (age % 2 == 0 && age < pullTicks) {
                    for (LivingEntity e : enemiesAround(c, center, reach)) pull(e, center, isBoss(e) ? 0.05 : 0.22);
                }
                if (age < pullTicks) return;
                c.level.playSound(null, center.x, center.y, center.z, SoundEvents.GENERIC_EXPLODE.value(),
                        SoundSource.PLAYERS, 1.5F, 0.6F);
                c.level.playSound(null, center.x, center.y, center.z, SoundEvents.WARDEN_SONIC_BOOM,
                        SoundSource.PLAYERS, 0.6F, 0.8F);
                for (LivingEntity e : enemiesAround(c, center, blast)) {
                    if (damage(c, e, c.damage)) push(e, center, 0.8, 0.4);
                }
                finish();
            }
        });
    }

    /** Soul Wave: a backhand slash releases a wave of spirit energy that passes through enemies and walls. */
    private static void soulWave(Context c) {
        Vec3 start = c.chest();
        Vec3 dir = c.look();
        double length = 20.0;
        int travel = 10;
        Set<UUID> hit = new HashSet<>();
        sound(c, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0F, 0.5F);
        sound(c, SoundEvents.SOUL_ESCAPE.value(), 1.2F, 0.7F);
        vfx(c, 0, -1, new double[]{length, travel}, start, start.add(dir.scale(length)));
        lightAlong(c, start, start.add(dir.scale(length)), 12, 0, travel, 10);
        schedule(new Task(c, travel) {
            @Override void step(int age) {
                Vec3 a = start.add(dir.scale(length * age / travel));
                Vec3 b = start.add(dir.scale(length * (age + 1) / travel));
                for (LivingEntity e : enemiesOnSegment(c, a, b, 1.8)) {
                    if (hit.add(e.getUUID())) damage(c, e, c.damage);
                }
            }
        });
    }

    // ------------------------------------------------------------------ helpers

    /** Light standing at {@code at} in the rune's colour (see {@link RunicLighting#pulse}). */
    private static void light(Context c, Vec3 at, int peak, int delay, int rise, int hold, int fade) {
        RunicLighting.pulse(c.level, c.type.family(), at, peak, delay, rise, hold, fade);
    }

    /** Light running along an effect that travels (see {@link RunicLighting#travel}). */
    private static void lightAlong(Context c, Vec3 from, Vec3 to, int peak, int delay, int travel, int fade) {
        RunicLighting.travel(c.level, c.type.family(), from, to, peak, delay, travel, fade);
    }

    /** Light carried by an entity (see {@link RunicLighting#follow}). */
    private static void lightOn(Context c, Entity e, int peak, int delay, int rise, int hold, int fade) {
        RunicLighting.follow(c.level, c.type.family(), e, peak, delay, rise, hold, fade);
    }

    /** Sends the rune's visual effect to nearby players. */
    private static void vfx(Context c, int stage, int follow, double[] params, Vec3... points) {
        RunicVfx.send(c.level, c.player.getX(), c.player.getY(), c.player.getZ(), RunicVfx.ABILITY, c.type, stage,
                follow, RunicVfx.points(points), params);
    }

    private static double[] toArray(List<Double> values) {
        double[] out = new double[values.size()];
        for (int i = 0; i < out.length; i++) out[i] = values.get(i);
        return out;
    }

    private static boolean damage(Context c, LivingEntity victim, float amount) {
        if (amount <= 0.0F || victim == null || !victim.isAlive()) return false;
        return PrayerManager.hurtPrayerAt(c.level, victim, c.player.damageSources().indirectMagic(c.player, c.player),
                amount, false, victim.getBoundingBox().getCenter());
    }

    private static boolean canHit(Context c, LivingEntity e) {
        return e != c.player && e.isAlive() && !e.isSpectator()
                && PrayerManager.canPrayerDamageEntity(e, c.player, false);
    }

    private static List<LivingEntity> enemiesAround(Context c, Vec3 center, double radius) {
        AABB box = new AABB(center.x - radius, center.y - radius, center.z - radius,
                center.x + radius, center.y + radius, center.z + radius);
        double r2 = radius * radius;
        // Measured to the nearest point of the body, not to its centre: a mob the effect visibly reaches is
        // hit even when its middle is just outside (the tip of a cone, a large mob at the edge of a blast).
        return c.level.getEntitiesOfClass(LivingEntity.class, box,
                e -> canHit(c, e) && e.getBoundingBox().distanceToSqr(center) <= r2);
    }

    /** The nearest enemy whose body lies on the way from {@code feet} along {@code dir}, within {@code reach}. */
    private static LivingEntity firstEnemyAhead(Context c, Vec3 feet, Vec3 dir, double reach) {
        Vec3 from = feet.add(0.0, 0.9, 0.0);
        LivingEntity first = null;
        double best = Double.MAX_VALUE;
        for (LivingEntity e : enemiesOnSegment(c, from, from.add(dir.scale(reach)), 0.6)) {
            double along = e.position().subtract(feet).dot(dir);
            if (along > 0.0 && along < best) {
                best = along;
                first = e;
            }
        }
        return first;
    }

    private static List<LivingEntity> enemiesOnSegment(Context c, Vec3 a, Vec3 b, double width) {
        AABB box = new AABB(Math.min(a.x, b.x), Math.min(a.y, b.y), Math.min(a.z, b.z),
                Math.max(a.x, b.x), Math.max(a.y, b.y), Math.max(a.z, b.z)).inflate(width);
        return c.level.getEntitiesOfClass(LivingEntity.class, box, e -> {
            if (!canHit(c, e)) return false;
            AABB body = e.getBoundingBox().inflate(width * 0.5);
            return body.contains(a) || body.clip(a, b).isPresent();
        });
    }

    private static List<LivingEntity> enemiesNearPoints(Context c, List<Vec3> points, double radius) {
        double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE, minZ = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;
        for (Vec3 p : points) {
            minX = Math.min(minX, p.x); minY = Math.min(minY, p.y); minZ = Math.min(minZ, p.z);
            maxX = Math.max(maxX, p.x); maxY = Math.max(maxY, p.y); maxZ = Math.max(maxZ, p.z);
        }
        AABB box = new AABB(minX, minY, minZ, maxX, maxY + 2.0, maxZ).inflate(radius);
        double r2 = radius * radius;
        return c.level.getEntitiesOfClass(LivingEntity.class, box, e -> {
            if (!canHit(c, e)) return false;
            for (Vec3 p : points) if (e.position().distanceToSqr(p) <= r2) return true;
            return false;
        });
    }

    private static List<LivingEntity> enemiesInCone(Context c, Vec3 origin, Vec3 look, double range, double minDot) {
        List<LivingEntity> result = new ArrayList<>();
        for (LivingEntity e : enemiesAround(c, origin, range)) {
            Vec3 to = e.getBoundingBox().getCenter().subtract(origin);
            double len = to.length();
            if (len < 1.0E-3 || to.scale(1.0 / len).dot(look) >= minDot) result.add(e);
        }
        return result;
    }

    private static double horizontalDistance(Vec3 a, Vec3 b) {
        double dx = a.x - b.x;
        double dz = a.z - b.z;
        return Math.sqrt(dx * dx + dz * dz);
    }

    private static boolean isBoss(LivingEntity e) {
        if (e.getType().builtInRegistryHolder().is(SummoningTags.BOSSES)) return true;
        return e instanceof Mob mob && WorldMobScaling.variantTier(mob) == ShadowTier.BOSS;
    }

    private static boolean isElite(LivingEntity e) {
        if (e.getType().builtInRegistryHolder().is(SummoningTags.ELITES)) return true;
        return e instanceof Mob mob && WorldMobScaling.variantTier(mob) == ShadowTier.ELITE;
    }

    /** Control effects last a quarter as long on bosses and half as long on elites. */
    private static int resisted(LivingEntity e, int ticks) {
        if (isBoss(e)) return Math.max(5, ticks / 4);
        if (isElite(e)) return Math.max(5, ticks / 2);
        return ticks;
    }

    /**
     * Roots, freezes and stuns. Bosses and elites resist them (shorter, and bosses are never fully held in
     * place), and a target that was just released shrugs off new hard control for a short while and only
     * gets a light slow, so several runes in a row can never keep an enemy locked down.
     *
     * @param stun true for a freeze or stun (the target cannot act, through the same immobilization Defense
     *             parries use), false for a root (the target cannot walk away)
     * @return the ticks of hard control applied, 0 when the target resisted
     */
    private static int hardControl(Context c, LivingEntity e, int ticks, boolean stun) {
        long now = c.level.getGameTime();
        Long immune = CONTROL_IMMUNE_UNTIL.get(e.getUUID());
        if (immune != null && immune > now) {
            controlEffect(e, MobEffects.SLOWNESS, Math.min(ticks, 30), 1);
            return 0;
        }
        int held = resisted(e, ticks);
        boolean boss = isBoss(e);
        controlEffect(e, MobEffects.SLOWNESS, held, boss ? 2 : 9);
        if (!boss) {
            e.setDeltaMovement(0.0, Math.min(0.0, e.getDeltaMovement().y), 0.0);
            impulse(e);
            if (stun) DefenseCombat.applyStun(e, held);
        }
        CONTROL_IMMUNE_UNTIL.put(e.getUUID(), now + held + CONTROL_IMMUNITY_TICKS);
        return held;
    }

    private static void effect(LivingEntity e, Holder<MobEffect> effect, int ticks, int amplifier) {
        if (ticks <= 0) return;
        e.addEffect(new MobEffectInstance(effect, ticks, amplifier, false, true));
    }

    /**
     * The slow behind a root, freeze or stun. Its swirl particles are hidden (the HUD icon stays): each rune
     * shows the hold with its own effect for as long as it lasts (vines, ice, thorns, lightning).
     */
    private static void controlEffect(LivingEntity e, Holder<MobEffect> effect, int ticks, int amplifier) {
        if (ticks <= 0) return;
        e.addEffect(new MobEffectInstance(effect, ticks, amplifier, false, false, true));
    }

    /**
     * The entity's new velocity must reach the clients: trackers through the impulse flag, and a player's
     * own client (which moves the player) through the velocity flag, as vanilla knockback does.
     */
    private static void impulse(Entity e) {
        e.needsSync = true;
        e.syncVelocity = true;
    }

    private static void push(LivingEntity e, Vec3 from, double strength, double up) {
        Vec3 away = e.position().subtract(from);
        Vec3 flat = new Vec3(away.x, 0.0, away.z);
        if (flat.lengthSqr() < 1.0E-4) return;
        double scale = isBoss(e) ? 0.15 : 1.0;
        Vec3 push = flat.normalize().scale(strength * scale);
        e.setDeltaMovement(e.getDeltaMovement().add(push.x, up * scale, push.z));
        impulse(e);
    }

    private static void pull(LivingEntity e, Vec3 center, double strength) {
        Vec3 to = center.subtract(e.position().add(0.0, e.getBbHeight() * 0.5, 0.0));
        double len = to.length();
        if (len < 0.6) return;
        Vec3 v = to.scale(strength / len);
        e.setDeltaMovement(e.getDeltaMovement().scale(0.6).add(v));
        impulse(e);
    }

    private static void dash(ServerPlayer player, Vec3 dir, double speed, double up) {
        player.setDeltaMovement(dir.x * speed, Math.max(up, player.getDeltaMovement().y * 0.2), dir.z * speed);
        impulse(player);
        player.resetFallDistance();
    }

    /** A short step forward that keeps the caster on the ground. */
    private static void lunge(ServerPlayer player, Vec3 dir, double speed) {
        Vec3 v = player.getDeltaMovement();
        player.setDeltaMovement(v.x * 0.3 + dir.x * speed, Math.min(0.1, Math.max(v.y, 0.0)), v.z * 0.3 + dir.z * speed);
        impulse(player);
    }

    private static Vec3 aimPoint(Context c, double range) {
        Vec3 eye = c.player.getEyePosition();
        Vec3 end = eye.add(c.look().scale(range));
        BlockHitResult hit = c.level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, c.player));
        return hit.getType() == HitResult.Type.BLOCK ? hit.getLocation() : end;
    }

    private static Vec3 groundBelow(Context c, Vec3 point) {
        Vec3 down = point.subtract(0.0, 12.0, 0.0);
        BlockHitResult hit = c.level.clip(new ClipContext(point.add(0, 0.5, 0), down, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, c.player));
        return hit.getType() == HitResult.Type.BLOCK ? hit.getLocation() : point;
    }

    /**
     * The spot on the ground the sword reaches, {@code distance} blocks in front of the caster (closer when
     * a wall is in the way), so ground strikes start where the blade actually lands.
     */
    private static Vec3 groundAhead(Context c, double distance) {
        Vec3 dir = c.flatLook();
        Vec3 from = c.player.position().add(0.0, 0.6, 0.0);
        double reach = clipLength(c, from, dir, distance);
        Vec3 point = from.add(dir.scale(Math.max(0.3, reach - 0.15)));
        BlockHitResult hit = c.level.clip(new ClipContext(point.add(0.0, 0.4, 0.0), point.subtract(0.0, 2.5, 0.0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, c.player));
        return hit.getType() == HitResult.Type.BLOCK ? hit.getLocation() : new Vec3(point.x, c.player.getY(), point.z);
    }

    private static double clipLength(Context c, Vec3 start, Vec3 dir, double max) {
        Vec3 end = start.add(dir.scale(max));
        BlockHitResult hit = c.level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, c.player));
        return hit.getType() == HitResult.Type.BLOCK ? Math.max(0.5, hit.getLocation().distanceTo(start)) : max;
    }

    private static boolean hasLineOfSight(Context c, Vec3 from, Vec3 to) {
        BlockHitResult hit = c.level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, c.player));
        return hit.getType() != HitResult.Type.BLOCK;
    }

    private static void sound(Context c, SoundEvent sound, float volume, float pitch) {
        c.level.playSound(null, c.player.getX(), c.player.getY(), c.player.getZ(), sound, SoundSource.PLAYERS, volume, pitch);
    }

    // ------------------------------------------------------------------ scheduler

    private static void schedule(Task task) {
        TASKS.add(task);
    }

    static void tick(MinecraftServer server) {
        tickThunderGod(server);
        RunicLighting.tick();
        if (server.getTickCount() % 200 == 0) {
            long now = server.overworld().getGameTime();
            CONTROL_IMMUNE_UNTIL.values().removeIf(until -> until < now);
            CASTING_UNTIL.values().removeIf(until -> until < now);
            LAST_GOD_SLASH.values().removeIf(at -> now - at > 200);
        }
        if (TASKS.isEmpty()) return;
        Iterator<Task> it = new ArrayList<>(TASKS).iterator();
        List<Task> done = new ArrayList<>();
        while (it.hasNext()) {
            Task task = it.next();
            if (task.c.player.isRemoved() || task.c.player.level() != task.c.level || task.age >= task.lifetime) {
                done.add(task);
                continue;
            }
            try {
                task.step(task.age);
            } catch (RuntimeException e) {
                task.finished = true;
            }
            task.age++;
            if (task.finished) done.add(task);
        }
        TASKS.removeAll(done);
    }

    /** A short lingering effect advanced once per server tick. */
    private abstract static class Task {
        final Context c;
        final int lifetime;
        int age;
        boolean finished;

        Task(Context c, int lifetime) {
            this.c = c;
            this.lifetime = Math.max(1, lifetime);
        }

        abstract void step(int age);

        void finish() {
            finished = true;
        }
    }
}
