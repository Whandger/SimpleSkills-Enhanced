package com.github.ob_yekt.simpleskills.imbuement;

import com.github.ob_yekt.simpleskills.Slaying;
import com.github.ob_yekt.simpleskills.prayer.PrayerManager;
import com.github.ob_yekt.simpleskills.summoning.ShadowTier;
import com.github.ob_yekt.simpleskills.summoning.SummoningTags;
import com.github.ob_yekt.simpleskills.summoning.WorldMobScaling;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Server-authoritative rune abilities. Damage goes through the Prayer damage path, so magic defenses,
 * boss resistances and friendly-fire rules apply exactly as they do for spells. Entity searches happen
 * once per cast or once every few ticks for lingering effects, never every tick for every player.
 */
public final class RunicAbilities {
    private static final List<Task> TASKS = new ArrayList<>();

    private RunicAbilities() {}

    static void clear() {
        TASKS.clear();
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

        public double cooldownMultiplier(RuneFamily family) {
            if (!enabled() || family != RuneFamily.ARCANE || counts.getOrDefault(family, 0) < 3) return 1.0;
            return 1.0 - capped(RunicConfig.get().resonance.arcaneCooldownReductionAtThree);
        }
    }

    public static Resonance resonance(Map<RuneFamily, Integer> counts) {
        return new Resonance(counts == null ? new EnumMap<>(RuneFamily.class) : counts);
    }

    // ------------------------------------------------------------------ entry point

    /** Casts the rune. Returns false when nothing happened (no cooldown is started then). */
    public static boolean cast(ServerPlayer player, RuneType type, Resonance res) {
        if (!(player.level() instanceof ServerLevel level) || !player.isAlive()) return false;
        Context c = new Context(player, level, type, res);
        return switch (type) {
            case INFERNO_SLASH -> infernoSlash(c);
            case FLAMEBURST -> flameburst(c);
            case PHOENIX_STRIKE -> phoenixStrike(c);
            case METEOR_BRAND -> meteorBrand(c);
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
            case EARTHSHATTER -> earthshatter(c);
            case NATURES_EMBRACE -> naturesEmbrace(c);
            case STORM_DASH -> stormDash(c);
            case THUNDERCLAP -> thunderclap(c);
            case CHAIN_LIGHTNING -> chainLightning(c);
            case OVERCHARGE -> overcharge(c);
            case CRIMSON_HARVEST -> crimsonHarvest(c);
            case RADIANT_JUDGMENT -> radiantJudgment(c);
            case SINGULARITY -> singularity(c);
            case SOUL_WAVE -> soulWave(c);
        };
    }

    /** Per-cast values. */
    private static final class Context {
        final ServerPlayer player;
        final ServerLevel level;
        final RuneType type;
        final Resonance res;
        final float damage;
        final int duration;

        Context(ServerPlayer player, ServerLevel level, RuneType type, Resonance res) {
            this.player = player;
            this.level = level;
            this.type = type;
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

        Vec3 flatLook() {
            Vec3 look = player.getLookAngle();
            Vec3 flat = new Vec3(look.x, 0.0, look.z);
            return flat.lengthSqr() < 1.0E-4 ? new Vec3(0.0, 0.0, 1.0) : flat.normalize();
        }
    }

    // ------------------------------------------------------------------ fire

    private static boolean infernoSlash(Context c) {
        Vec3 dir = c.flatLook();
        Vec3 start = c.player.position().add(0.0, 0.2, 0.0);
        double length = clipLength(c, start.add(0.0, 0.5, 0.0), dir, 11.0);
        Set<UUID> hit = new HashSet<>();
        sound(c, SoundEvents.FLINTANDSTEEL_USE, 1.0F, 0.8F);
        vfx(c, 0, -1, new double[]{length}, start, start.add(dir.scale(length)));
        schedule(new Task(c, 11) {
            @Override void step(int age) {
                double from = Math.min(length, age);
                double to = Math.min(length, age + 1.0);
                if (from >= length) { finish(); return; }
                Vec3 a = start.add(dir.scale(from));
                Vec3 b = start.add(dir.scale(to));
                line(c.level, ParticleTypes.FLAME, a, b, 6, 0.35, 0.15);
                line(c.level, ParticleTypes.LAVA, a, b, 1, 0.3, 0.1);
                for (LivingEntity e : enemiesOnSegment(c, a.add(0, 0.6, 0), b.add(0, 0.6, 0), 1.3)) {
                    if (hit.add(e.getUUID()) && damage(c, e, c.damage)) e.igniteForSeconds(4.0F);
                }
            }
        });
        return true;
    }

    private static boolean flameburst(Context c) {
        Vec3 center = c.player.position().add(0.0, 0.8, 0.0);
        ring(c.level, ParticleTypes.FLAME, center, 4.5, 48, 0.05);
        vfx(c, 0, -1, new double[]{5.0}, c.player.position());
        ring(c.level, ParticleTypes.SMALL_FLAME, center, 2.5, 24, 0.05);
        c.level.sendParticles(ParticleTypes.EXPLOSION, center.x, center.y, center.z, 2, 0.6, 0.3, 0.6, 0.0);
        c.level.playSound(null, center.x, center.y, center.z, SoundEvents.GENERIC_EXPLODE.value(),
                SoundSource.PLAYERS, 0.8F, 1.3F);
        for (LivingEntity e : enemiesAround(c, center, 5.0)) {
            if (damage(c, e, c.damage)) {
                e.igniteForSeconds(Math.max(1, c.duration / 20));
                push(e, center, 0.6, 0.25);
            }
        }
        return true;
    }

    private static boolean phoenixStrike(Context c) {
        Vec3 origin = c.chest();
        Vec3 look = c.player.getLookAngle();
        vfx(c, 0, c.player.getId(), new double[]{6.0}, origin, origin.add(look.scale(6.0)));
        float dealt = 0.0F;
        for (LivingEntity e : enemiesInCone(c, origin, look, 6.0, 0.5)) {
            float before = e.getHealth();
            if (damage(c, e, c.damage)) {
                dealt += Math.max(0.0F, before - e.getHealth());
                e.igniteForSeconds(Math.max(1, c.duration / 20));
            }
        }
        cone(c.level, ParticleTypes.FLAME, origin, look, 6.0, 40);
        c.level.sendParticles(ParticleTypes.FIREWORK, origin.x, origin.y, origin.z, 20, 0.6, 0.6, 0.6, 0.15);
        sound(c, SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 1.0F, 0.7F);
        float heal = Math.min(8.0F, dealt * 0.3F);
        if (heal > 0.0F) {
            c.player.heal(heal);
            c.level.sendParticles(ParticleTypes.HEART, c.player.getX(), c.player.getY() + 2.0, c.player.getZ(),
                    3, 0.3, 0.2, 0.3, 0.0);
        }
        return true;
    }

    private static boolean meteorBrand(Context c) {
        Vec3 target = groundBelow(c, aimPoint(c, 24.0));
        Vec3 sky = target.add(0.0, 16.0, 0.0);
        vfx(c, 0, -1, new double[]{4.0}, target, sky);
        sound(c, SoundEvents.FLINTANDSTEEL_USE, 0.9F, 0.5F);
        schedule(new Task(c, 32) {
            @Override void step(int age) {
                if (age < 16) {
                    if (age % 3 == 0) ring(c.level, dust(RuneFamily.FIRE.color(), 1.4F), target.add(0, 0.15, 0), 3.5, 24, 0.0);
                    return;
                }
                if (age < 30) {
                    double t = (age - 16) / 14.0;
                    Vec3 p = sky.add(target.subtract(sky).scale(t));
                    c.level.sendParticles(ParticleTypes.FLAME, p.x, p.y, p.z, 14, 0.35, 0.35, 0.35, 0.02);
                    c.level.sendParticles(ParticleTypes.LARGE_SMOKE, p.x, p.y + 0.6, p.z, 4, 0.3, 0.3, 0.3, 0.01);
                    return;
                }
                c.level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, target.x, target.y + 0.5, target.z, 1, 0, 0, 0, 0);
                ring(c.level, ParticleTypes.FLAME, target.add(0, 0.3, 0), 4.0, 40, 0.08);
                c.level.playSound(null, target.x, target.y, target.z, SoundEvents.GENERIC_EXPLODE.value(),
                        SoundSource.PLAYERS, 1.4F, 0.8F);
                for (LivingEntity e : enemiesAround(c, target, 4.0)) {
                    if (damage(c, e, c.damage)) {
                        e.igniteForSeconds(Math.max(1, c.duration / 20));
                        push(e, target, 0.7, 0.4);
                    }
                }
                finish();
            }
        });
        return true;
    }

    // ------------------------------------------------------------------ frost

    private static boolean iceLance(Context c) {
        Vec3 start = c.player.getEyePosition();
        Vec3 look = c.player.getLookAngle();
        double length = clipLength(c, start, look, 20.0);
        Vec3 end = start.add(look.scale(length));
        int pierce = 4;
        int slowTicks = (int) Math.round(60 * c.res.durationMultiplier(RuneFamily.FROST));
        List<LivingEntity> targets = enemiesOnSegment(c, start, end, 0.5);
        targets.sort((a, b) -> Double.compare(a.distanceToSqr(c.player), b.distanceToSqr(c.player)));
        List<Vec3> lancePoints = new ArrayList<>();
        lancePoints.add(start.add(0.0, -0.25, 0.0));
        lancePoints.add(end);
        for (int i = 0; i < targets.size() && i < pierce; i++) {
            LivingEntity e = targets.get(i);
            if (damage(c, e, c.damage)) effect(e, MobEffects.SLOWNESS, slowTicks, 1);
            lancePoints.add(e.getBoundingBox().getCenter());
        }
        vfx(c, 0, -1, new double[]{length}, lancePoints.toArray(new Vec3[0]));
        sound(c, SoundEvents.GLASS_BREAK, 0.8F, 1.6F);
        schedule(new Task(c, 4) {
            @Override void step(int age) {
                double from = length * age / 4.0;
                double to = length * (age + 1) / 4.0;
                line(c.level, ParticleTypes.SNOWFLAKE, start.add(look.scale(from)), start.add(look.scale(to)), 8, 0.05, 0.0);
                line(c.level, dust(RuneFamily.FROST.color(), 1.0F), start.add(look.scale(from)), start.add(look.scale(to)), 4, 0.03, 0.0);
            }
        });
        return true;
    }

    private static boolean frostNova(Context c) {
        Vec3 center = c.player.position().add(0.0, 0.6, 0.0);
        ring(c.level, ParticleTypes.SNOWFLAKE, center, 4.5, 56, 0.08);
        vfx(c, 0, -1, new double[]{5.0}, c.player.position());
        c.level.sendParticles(ParticleTypes.CLOUD, center.x, center.y, center.z, 24, 2.0, 0.3, 2.0, 0.02);
        sound(c, SoundEvents.GLASS_BREAK, 1.0F, 0.7F);
        for (LivingEntity e : enemiesAround(c, center, 5.0)) {
            if (damage(c, e, c.damage)) effect(e, MobEffects.SLOWNESS, resisted(e, c.duration), 2);
        }
        return true;
    }

    private static boolean glacialStep(Context c) {
        Vec3 dir = movementDirection(c);
        dash(c.player, dir, 1.6, 0.12);
        sound(c, SoundEvents.GLASS_BREAK, 0.6F, 1.8F);
        List<Vec3> trail = new ArrayList<>();
        Set<UUID> hit = new HashSet<>();
        int trailTicks = Math.max(20, c.duration);
        vfx(c, 0, c.player.getId(), new double[]{trailTicks}, c.player.position());
        schedule(new Task(c, 10 + trailTicks) {
            @Override void step(int age) {
                if (age < 10) {
                    trail.add(c.player.position());
                    c.level.sendParticles(ParticleTypes.SNOWFLAKE, c.player.getX(), c.player.getY() + 0.2,
                            c.player.getZ(), 6, 0.3, 0.1, 0.3, 0.01);
                    c.player.resetFallDistance();
                }
                if (age % 5 != 0 || trail.isEmpty()) return;
                for (Vec3 p : trail) {
                    c.level.sendParticles(dust(RuneFamily.FROST.color(), 1.2F), p.x, p.y + 0.1, p.z, 2, 0.4, 0.05, 0.4, 0.0);
                }
                for (LivingEntity e : enemiesNearPoints(c, trail, 1.4)) {
                    effect(e, MobEffects.SLOWNESS, resisted(e, 50), 2);
                    if (hit.add(e.getUUID())) damage(c, e, c.damage);
                }
            }
        });
        return true;
    }

    private static boolean absoluteZero(Context c) {
        Vec3 center = c.player.position().add(0.0, 0.8, 0.0);
        boolean any = false;
        List<Vec3> frozen = new ArrayList<>();
        List<Double> extra = new ArrayList<>();
        extra.add(6.0);
        extra.add((double) c.duration);
        frozen.add(c.player.position());
        for (LivingEntity e : enemiesAround(c, center, 6.0)) {
            if (frozen.size() < 24) {
                frozen.add(e.position());
                extra.add((double) e.getBbWidth());
                extra.add((double) e.getBbHeight());
            }
            int ticks = resisted(e, c.duration);
            boolean strong = isBoss(e);
            effect(e, MobEffects.SLOWNESS, ticks, strong ? 2 : 9);
            e.setTicksFrozen(Math.max(e.getTicksFrozen(), e.getTicksRequiredToFreeze() + ticks * 2));
            if (!strong) e.setDeltaMovement(0.0, Math.min(0.0, e.getDeltaMovement().y), 0.0);
            damage(c, e, c.damage);
            c.level.sendParticles(ParticleTypes.SNOWFLAKE, e.getX(), e.getY() + e.getBbHeight() * 0.5, e.getZ(),
                    14, 0.4, 0.6, 0.4, 0.01);
            any = true;
        }
        ring(c.level, ParticleTypes.SNOWFLAKE, center, 6.0, 64, 0.02);
        ring(c.level, dust(0xDFF6FF, 1.6F), center.add(0, -0.6, 0), 5.0, 40, 0.0);
        vfx(c, 0, -1, toArray(extra), frozen.toArray(new Vec3[0]));
        sound(c, SoundEvents.GLASS_BREAK, 1.2F, 0.5F);
        return any || true;
    }

    // ------------------------------------------------------------------ arcane

    private static boolean voidSlash(Context c) {
        Vec3 start = c.chest();
        Vec3 dir = c.flatLook();
        double length = clipLength(c, start, dir, 12.0);
        Set<UUID> hit = new HashSet<>();
        sound(c, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0F, 0.6F);
        vfx(c, 0, -1, new double[]{length}, start, start.add(dir.scale(length)));
        schedule(new Task(c, 6) {
            @Override void step(int age) {
                double from = length * age / 6.0;
                double to = length * (age + 1) / 6.0;
                Vec3 a = start.add(dir.scale(from));
                Vec3 b = start.add(dir.scale(to));
                Vec3 side = new Vec3(-dir.z, 0.0, dir.x).scale(1.4);
                line(c.level, ParticleTypes.WITCH, b.subtract(side), b.add(side), 10, 0.05, 0.0);
                line(c.level, dust(RuneFamily.ARCANE.color(), 1.3F), b.subtract(side), b.add(side), 8, 0.05, 0.0);
                c.level.sendParticles(ParticleTypes.SWEEP_ATTACK, b.x, b.y, b.z, 1, 0, 0, 0, 0);
                for (LivingEntity e : enemiesOnSegment(c, a, b, 1.8)) {
                    if (hit.add(e.getUUID())) damage(c, e, c.damage);
                }
            }
        });
        return true;
    }

    private static boolean blink(Context c) {
        Vec3 eye = c.player.getEyePosition();
        Vec3 look = c.player.getLookAngle();
        double length = clipLength(c, eye, look, 8.0);
        Vec3 dest = null;
        for (double back = 0.6; back <= 3.6 && dest == null; back += 1.0) {
            Vec3 point = eye.add(look.scale(Math.max(0.0, length - back)));
            Vec3 feet = point.subtract(0.0, c.player.getEyeHeight(), 0.0);
            for (double dy : new double[]{0.0, 1.0, -1.0, 2.0}) {
                Vec3 candidate = feet.add(0.0, dy, 0.0);
                if (candidate.distanceToSqr(c.player.position()) < 1.0) continue;
                AABB box = c.player.getBoundingBox().move(candidate.subtract(c.player.position()));
                if (c.level.noCollision(c.player, box)) {
                    dest = candidate;
                    break;
                }
            }
        }
        if (dest == null) {
            c.player.sendSystemMessage(net.minecraft.network.chat.Component.translatable(
                    "message.simpleskills.runic.blink_blocked"), true);
            return false;
        }
        c.level.sendParticles(ParticleTypes.PORTAL, c.player.getX(), c.player.getY() + 1.0, c.player.getZ(),
                30, 0.3, 0.6, 0.3, 0.3);
        vfx(c, 0, -1, new double[0], c.player.position(), dest);
        c.player.stopRiding();
        c.player.resetFallDistance();
        c.player.teleportTo(dest.x, dest.y, dest.z);
        c.level.sendParticles(ParticleTypes.REVERSE_PORTAL, dest.x, dest.y + 1.0, dest.z, 30, 0.3, 0.6, 0.3, 0.05);
        c.level.playSound(null, dest.x, dest.y, dest.z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.9F, 1.3F);
        return true;
    }

    private static boolean arcaneNova(Context c) {
        Vec3 center = c.player.position().add(0.0, 0.9, 0.0);
        ring(c.level, ParticleTypes.END_ROD, center, 5.5, 60, 0.04);
        vfx(c, 0, -1, new double[]{6.0}, c.player.position());
        c.level.sendParticles(ParticleTypes.ENCHANT, center.x, center.y, center.z, 80, 2.5, 1.0, 2.5, 0.8);
        c.level.sendParticles(ColorParticleOption.create(ParticleTypes.FLASH, 0xFFB05CFF), center.x, center.y, center.z,
                1, 0, 0, 0, 0);
        sound(c, SoundEvents.ILLUSIONER_CAST_SPELL, 1.0F, 1.2F);
        for (LivingEntity e : enemiesAround(c, center, 6.0)) {
            if (damage(c, e, c.damage)) push(e, center, 0.9, 0.3);
        }
        return true;
    }

    private static boolean graviton(Context c) {
        Vec3 center = aimPoint(c, 16.0).add(0.0, 0.8, 0.0);
        sound(c, SoundEvents.EVOKER_PREPARE_ATTACK, 0.9F, 0.6F);
        vfx(c, 0, -1, new double[]{c.duration, 7.0}, center);
        schedule(new Task(c, c.duration) {
            @Override void step(int age) {
                spiral(c.level, ParticleTypes.PORTAL, center, 3.0, age, 12);
                if (age % 4 == 0) {
                    for (LivingEntity e : enemiesAround(c, center, 7.0)) pull(e, center, isBoss(e) ? 0.04 : 0.16);
                }
                if (age % 20 == 0) {
                    for (LivingEntity e : enemiesAround(c, center, 2.5)) damage(c, e, c.damage);
                }
            }
        });
        return true;
    }

    private static boolean rift(Context c) {
        Vec3 center = aimPoint(c, 12.0).add(0.0, 1.0, 0.0);
        sound(c, SoundEvents.END_PORTAL_SPAWN, 0.4F, 1.6F);
        vfx(c, 0, -1, new double[]{c.duration, 4.0}, center);
        schedule(new Task(c, c.duration) {
            @Override void step(int age) {
                line(c.level, ParticleTypes.REVERSE_PORTAL, center.add(0, -1.2, 0), center.add(0, 1.2, 0), 8, 0.08, 0.0);
                c.level.sendParticles(ParticleTypes.WITCH, center.x, center.y, center.z, 3, 0.6, 0.8, 0.6, 0.0);
                if (age % 10 == 0) {
                    ring(c.level, dust(RuneFamily.ARCANE.color(), 1.0F), center.add(0, -0.9, 0), 4.0, 24, 0.0);
                    for (LivingEntity e : enemiesAround(c, center, 4.0)) damage(c, e, c.damage);
                }
            }
        });
        return true;
    }

    // ------------------------------------------------------------------ nature

    private static boolean entangle(Context c) {
        Vec3 center = groundBelow(c, aimPoint(c, 14.0));
        sound(c, SoundEvents.WARDEN_DIG, 1.0F, 0.6F);
        vfx(c, 0, -1, new double[]{4.5, c.duration}, center);
        schedule(new Task(c, c.duration) {
            @Override void step(int age) {
                if (age % 5 == 0) {
                    ring(c.level, dust(RuneFamily.NATURE.color(), 1.3F), center.add(0, 0.2, 0), 4.5, 30, 0.0);
                    c.level.sendParticles(ParticleTypes.HAPPY_VILLAGER, center.x, center.y + 0.3, center.z, 8, 2.5, 0.2, 2.5, 0.0);
                }
                if (age % 10 == 0) {
                    for (LivingEntity e : enemiesAround(c, center.add(0, 1.0, 0), 5.0)) {
                        effect(e, MobEffects.SLOWNESS, resisted(e, 30), 3);
                        if (age % 20 == 0) damage(c, e, c.damage);
                    }
                }
            }
        });
        return true;
    }

    private static boolean thornPrison(Context c) {
        Vec3 center = c.player.position().add(0.0, 0.8, 0.0);
        boolean any = false;
        List<Vec3> caged = new ArrayList<>();
        List<Double> extra = new ArrayList<>();
        extra.add(6.0);
        extra.add((double) c.duration);
        caged.add(c.player.position());
        for (LivingEntity e : enemiesAround(c, center, 6.0)) {
            if (caged.size() < 24) {
                caged.add(e.position());
                extra.add((double) e.getBbWidth());
                extra.add((double) e.getBbHeight());
            }
            int ticks = resisted(e, c.duration);
            effect(e, MobEffects.SLOWNESS, ticks, isBoss(e) ? 2 : 9);
            if (!isBoss(e)) e.setDeltaMovement(0.0, Math.min(0.0, e.getDeltaMovement().y), 0.0);
            damage(c, e, c.damage);
            Vec3 base = e.position();
            for (int i = 0; i < 6; i++) {
                double ang = i * Math.PI / 3.0;
                Vec3 p = base.add(Math.cos(ang) * 0.7, 0.0, Math.sin(ang) * 0.7);
                line(c.level, dust(0x3E7A2A, 1.2F), p, p.add(0.0, e.getBbHeight() + 0.3, 0.0), 6, 0.02, 0.0);
            }
            any = true;
        }
        c.level.sendParticles(ParticleTypes.HAPPY_VILLAGER, center.x, center.y, center.z, 20, 3.0, 0.4, 3.0, 0.0);
        sound(c, SoundEvents.WARDEN_DIG, 1.0F, 0.5F);
        vfx(c, 0, -1, toArray(extra), caged.toArray(new Vec3[0]));
        return any || true;
    }

    private static boolean earthshatter(Context c) {
        Vec3 dir = c.flatLook();
        Vec3 start = c.player.position();
        double length = clipLength(c, start.add(0, 0.5, 0), dir, 12.0);
        Set<UUID> hit = new HashSet<>();
        BlockParticleOption stone = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.STONE.defaultBlockState());
        sound(c, SoundEvents.STONE_BREAK, 1.2F, 0.6F);
        vfx(c, 0, -1, new double[]{length}, start, start.add(dir.scale(length)));
        schedule(new Task(c, 13) {
            @Override void step(int age) {
                double d = age + 1.0;
                if (d > length) { finish(); return; }
                Vec3 p = start.add(dir.scale(d));
                c.level.sendParticles(stone, p.x, p.y + 0.3, p.z, 18, 0.35, 0.5, 0.35, 0.15);
                line(c.level, dust(0x8A7A66, 1.6F), p, p.add(0, 1.4, 0), 5, 0.1, 0.0);
                if (age % 3 == 0) c.level.playSound(null, p.x, p.y, p.z, SoundEvents.STONE_BREAK, SoundSource.PLAYERS, 0.6F, 0.7F);
                for (LivingEntity e : enemiesAround(c, p.add(0, 0.8, 0), 1.6)) {
                    if (hit.add(e.getUUID()) && damage(c, e, c.damage)) {
                        e.setDeltaMovement(e.getDeltaMovement().add(0.0, isBoss(e) ? 0.1 : 0.55, 0.0));
                        e.needsSync = true;
                    }
                }
            }
        });
        return true;
    }

    private static boolean naturesEmbrace(Context c) {
        double heal = c.res.healingMultiplier(RuneFamily.NATURE);
        c.player.heal((float) (c.damage <= 0.0F ? 2.0 : Math.min(6.0, c.damage) * heal));
        effect(c.player, MobEffects.REGENERATION, (int) Math.round(c.duration * heal), 1);
        vfx(c, 0, c.player.getId(), new double[]{60.0}, c.player.position());
        c.level.sendParticles(ParticleTypes.HAPPY_VILLAGER, c.player.getX(), c.player.getY() + 1.0, c.player.getZ(),
                24, 0.6, 0.8, 0.6, 0.0);
        c.level.sendParticles(ParticleTypes.HEART, c.player.getX(), c.player.getY() + 2.1, c.player.getZ(),
                4, 0.4, 0.2, 0.4, 0.0);
        sound(c, SoundEvents.AMETHYST_BLOCK_CHIME, 1.0F, 0.8F);
        return true;
    }

    // ------------------------------------------------------------------ lightning

    private static boolean stormDash(Context c) {
        Vec3 dir = movementDirection(c);
        dash(c.player, dir, 2.4, 0.1);
        vfx(c, 0, c.player.getId(), new double[]{12.0}, c.player.position());
        sound(c, SoundEvents.LIGHTNING_BOLT_IMPACT, 0.6F, 1.6F);
        Set<UUID> hit = new HashSet<>();
        schedule(new Task(c, 9) {
            @Override void step(int age) {
                Vec3 p = c.player.position().add(0.0, 1.0, 0.0);
                c.level.sendParticles(ParticleTypes.ELECTRIC_SPARK, p.x, p.y, p.z, 14, 0.5, 0.7, 0.5, 0.1);
                c.player.resetFallDistance();
                for (LivingEntity e : enemiesAround(c, p, 2.4)) {
                    if (hit.add(e.getUUID())) damage(c, e, c.damage);
                }
            }
        });
        return true;
    }

    private static boolean thunderclap(Context c) {
        Vec3 center = c.player.position().add(0.0, 0.8, 0.0);
        ring(c.level, ParticleTypes.ELECTRIC_SPARK, center, 4.5, 60, 0.2);
        vfx(c, 0, -1, new double[]{5.0}, c.player.position());
        c.level.sendParticles(ColorParticleOption.create(ParticleTypes.FLASH, 0xFFFFE14D), center.x, center.y, center.z,
                1, 0, 0, 0, 0);
        c.level.playSound(null, center.x, center.y, center.z, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS,
                0.5F, 1.4F);
        for (LivingEntity e : enemiesAround(c, center, 5.0)) {
            if (damage(c, e, c.damage)) effect(e, MobEffects.SLOWNESS, resisted(e, Math.max(10, c.duration * 15)), isBoss(e) ? 1 : 9);
        }
        return true;
    }

    private static boolean chainLightning(Context c) {
        Vec3 eye = c.player.getEyePosition();
        Vec3 look = c.player.getLookAngle();
        LivingEntity first = null;
        double best = Double.MAX_VALUE;
        for (LivingEntity e : enemiesAround(c, eye, 16.0)) {
            Vec3 to = e.getBoundingBox().getCenter().subtract(eye);
            double dist = to.length();
            if (dist < 1.0E-3 || to.scale(1.0 / dist).dot(look) < 0.93) continue;
            if (dist < best && hasLineOfSight(c, eye, e.getBoundingBox().getCenter())) {
                best = dist;
                first = e;
            }
        }
        if (first == null) {
            c.player.sendSystemMessage(net.minecraft.network.chat.Component.translatable(
                    "message.simpleskills.runic.no_target"), true);
            return false;
        }
        int jumps = 4 + c.res.extraChains(RuneFamily.LIGHTNING);
        List<Vec3> chain = new ArrayList<>();
        chain.add(c.chest().add(c.player.getLookAngle().scale(0.6)));
        Set<UUID> hit = new HashSet<>();
        Vec3 from = eye;
        LivingEntity current = first;
        float dmg = c.damage;
        for (int i = 0; i <= jumps && current != null; i++) {
            Vec3 to = current.getBoundingBox().getCenter();
            chain.add(to);
            zigzag(c.level, from, to);
            damage(c, current, dmg);
            hit.add(current.getUUID());
            dmg *= 0.85F;
            from = to;
            LivingEntity next = null;
            double nearest = Double.MAX_VALUE;
            for (LivingEntity e : enemiesAround(c, to, 6.0)) {
                if (hit.contains(e.getUUID())) continue;
                double d = e.distanceToSqr(to);
                if (d < nearest) { nearest = d; next = e; }
            }
            current = next;
        }
        vfx(c, 0, -1, new double[0], chain.toArray(new Vec3[0]));
        c.level.playSound(null, first.getX(), first.getY(), first.getZ(), SoundEvents.LIGHTNING_BOLT_IMPACT,
                SoundSource.PLAYERS, 0.8F, 1.3F);
        return true;
    }

    private static boolean overcharge(Context c) {
        effect(c.player, MobEffects.HASTE, c.duration, 2);
        effect(c.player, MobEffects.SPEED, c.duration, 0);
        vfx(c, 0, c.player.getId(), new double[]{Math.min(400, c.duration)}, c.player.position());
        c.level.sendParticles(ParticleTypes.ELECTRIC_SPARK, c.player.getX(), c.player.getY() + 1.0, c.player.getZ(),
                30, 0.5, 0.8, 0.5, 0.15);
        sound(c, SoundEvents.BEACON_ACTIVATE, 0.6F, 1.8F);
        return true;
    }

    // ------------------------------------------------------------------ special

    private static boolean crimsonHarvest(Context c) {
        Vec3 origin = c.chest();
        Vec3 look = c.player.getLookAngle();
        float dealt = 0.0F;
        List<Vec3> harvest = new ArrayList<>();
        harvest.add(origin);
        harvest.add(origin.add(look.scale(6.0)));
        for (LivingEntity e : enemiesInCone(c, origin, look, 6.0, 0.25)) {
            float before = e.getHealth();
            if (damage(c, e, c.damage)) {
                if (harvest.size() < 26) harvest.add(e.getBoundingBox().getCenter());
                dealt += Math.max(0.0F, before - e.getHealth());
                line(c.level, dust(RuneFamily.BLOOD.color(), 1.2F), e.getBoundingBox().getCenter(), origin, 10, 0.05, 0.0);
            }
        }
        cone(c.level, dust(RuneFamily.BLOOD.color(), 1.6F), origin, look, 6.0, 50);
        vfx(c, 0, c.player.getId(), new double[]{6.0}, harvest.toArray(new Vec3[0]));
        c.level.sendParticles(ParticleTypes.DAMAGE_INDICATOR, origin.x, origin.y, origin.z, 10, 0.8, 0.5, 0.8, 0.1);
        sound(c, SoundEvents.WARDEN_HURT, 0.6F, 1.5F);
        float heal = Math.min(10.0F, dealt * 0.35F);
        if (heal > 0.0F) c.player.heal(heal);
        return true;
    }

    private static boolean radiantJudgment(Context c) {
        Vec3 center = c.player.position().add(0.0, 1.0, 0.0);
        ring(c.level, ParticleTypes.END_ROD, center, 6.5, 72, 0.06);
        vfx(c, 0, -1, new double[]{7.0}, c.player.position());
        c.level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, center.x, center.y, center.z, 60, 2.5, 1.2, 2.5, 0.4);
        c.level.sendParticles(ColorParticleOption.create(ParticleTypes.FLASH, 0xFFFFE7A0), center.x, center.y, center.z,
                1, 0, 0, 0, 0);
        sound(c, SoundEvents.TOTEM_USE, 0.6F, 1.4F);
        for (LivingEntity e : enemiesAround(c, center, 7.0)) damage(c, e, c.damage);
        AABB area = new AABB(center.x - 7, center.y - 7, center.z - 7, center.x + 7, center.y + 7, center.z + 7);
        for (Player ally : c.level.getEntitiesOfClass(Player.class, area, p -> p.isAlive() && !p.isSpectator())) {
            ally.heal(6.0F);
            effect(ally, MobEffects.REGENERATION, Math.max(40, c.duration), 0);
            c.level.sendParticles(ParticleTypes.HEART, ally.getX(), ally.getY() + 2.0, ally.getZ(), 3, 0.3, 0.2, 0.3, 0.0);
        }
        return true;
    }

    private static boolean singularity(Context c) {
        Vec3 center = aimPoint(c, 14.0).add(0.0, 1.2, 0.0);
        sound(c, SoundEvents.WARDEN_SONIC_CHARGE, 0.8F, 0.6F);
        int pullTicks = Math.max(20, c.duration);
        vfx(c, 0, -1, new double[]{pullTicks, 9.0}, center);
        schedule(new Task(c, pullTicks + 1) {
            @Override void step(int age) {
                spiral(c.level, ParticleTypes.REVERSE_PORTAL, center, 4.0, age, 16);
                c.level.sendParticles(ParticleTypes.SQUID_INK, center.x, center.y, center.z, 4, 0.2, 0.2, 0.2, 0.0);
                if (age % 2 == 0 && age < pullTicks) {
                    for (LivingEntity e : enemiesAround(c, center, 9.0)) pull(e, center, isBoss(e) ? 0.05 : 0.22);
                }
                if (age >= pullTicks) {
                    c.level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, center.x, center.y, center.z, 1, 0, 0, 0, 0);
                    ring(c.level, dust(RuneFamily.VOID.color(), 2.0F), center, 5.0, 60, 0.0);
                    c.level.playSound(null, center.x, center.y, center.z, SoundEvents.GENERIC_EXPLODE.value(),
                            SoundSource.PLAYERS, 1.5F, 0.6F);
                    for (LivingEntity e : enemiesAround(c, center, 5.0)) {
                        if (damage(c, e, c.damage)) push(e, center, 0.8, 0.4);
                    }
                    finish();
                }
            }
        });
        return true;
    }

    private static boolean soulWave(Context c) {
        Vec3 start = c.chest();
        Vec3 dir = c.player.getLookAngle();
        Set<UUID> hit = new HashSet<>();
        sound(c, SoundEvents.SOUL_ESCAPE.value(), 1.2F, 0.7F);
        vfx(c, 0, -1, new double[]{20.0}, start, start.add(dir.scale(20.0)));
        schedule(new Task(c, 10) {
            @Override void step(int age) {
                Vec3 a = start.add(dir.scale(age * 2.0));
                Vec3 b = start.add(dir.scale(age * 2.0 + 2.0));
                c.level.sendParticles(ParticleTypes.SOUL, b.x, b.y, b.z, 12, 0.9, 0.9, 0.9, 0.02);
                c.level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, b.x, b.y, b.z, 8, 0.7, 0.7, 0.7, 0.01);
                for (LivingEntity e : enemiesOnSegment(c, a, b, 1.8)) {
                    if (hit.add(e.getUUID())) damage(c, e, c.damage);
                }
            }
        });
        return true;
    }

    // ------------------------------------------------------------------ helpers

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
        return c.level.getEntitiesOfClass(LivingEntity.class, box,
                e -> canHit(c, e) && e.getBoundingBox().getCenter().distanceToSqr(center) <= r2);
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

    private static void effect(LivingEntity e, Holder<MobEffect> effect, int ticks, int amplifier) {
        if (ticks <= 0) return;
        e.addEffect(new MobEffectInstance(effect, ticks, amplifier, false, true));
    }

    private static void push(LivingEntity e, Vec3 from, double strength, double up) {
        Vec3 away = e.position().subtract(from);
        Vec3 flat = new Vec3(away.x, 0.0, away.z);
        if (flat.lengthSqr() < 1.0E-4) return;
        double scale = isBoss(e) ? 0.15 : 1.0;
        Vec3 push = flat.normalize().scale(strength * scale);
        e.setDeltaMovement(e.getDeltaMovement().add(push.x, up * scale, push.z));
        e.needsSync = true;
    }

    private static void pull(LivingEntity e, Vec3 center, double strength) {
        Vec3 to = center.subtract(e.position().add(0.0, e.getBbHeight() * 0.5, 0.0));
        double len = to.length();
        if (len < 0.6) return;
        Vec3 v = to.scale(strength / len);
        e.setDeltaMovement(e.getDeltaMovement().scale(0.6).add(v));
        e.needsSync = true;
    }

    private static void dash(ServerPlayer player, Vec3 dir, double speed, double up) {
        player.setDeltaMovement(dir.x * speed, Math.max(up, player.getDeltaMovement().y * 0.2), dir.z * speed);
        player.needsSync = true;
        player.resetFallDistance();
    }

    private static Vec3 movementDirection(Context c) {
        Vec3 velocity = c.player.getDeltaMovement();
        Vec3 flat = new Vec3(velocity.x, 0.0, velocity.z);
        return flat.lengthSqr() > 0.003 ? flat.normalize() : c.flatLook();
    }

    private static Vec3 aimPoint(Context c, double range) {
        Vec3 eye = c.player.getEyePosition();
        Vec3 end = eye.add(c.player.getLookAngle().scale(range));
        BlockHitResult hit = c.level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, c.player));
        return hit.getType() == HitResult.Type.BLOCK ? hit.getLocation() : end;
    }

    private static Vec3 groundBelow(Context c, Vec3 point) {
        Vec3 down = point.subtract(0.0, 12.0, 0.0);
        BlockHitResult hit = c.level.clip(new ClipContext(point.add(0, 0.5, 0), down, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, c.player));
        return hit.getType() == HitResult.Type.BLOCK ? hit.getLocation() : point;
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

    private static DustParticleOptions dust(int rgb, float scale) {
        return new DustParticleOptions(rgb, scale);
    }

    private static void line(ServerLevel level, ParticleOptions particle, Vec3 a, Vec3 b, int points,
                             double spread, double speed) {
        int n = Math.max(1, points);
        for (int i = 0; i <= n; i++) {
            Vec3 p = a.add(b.subtract(a).scale(i / (double) n));
            level.sendParticles(particle, p.x, p.y, p.z, 1, spread, spread, spread, speed);
        }
    }

    private static void ring(ServerLevel level, ParticleOptions particle, Vec3 center, double radius, int points,
                             double speed) {
        for (int i = 0; i < points; i++) {
            double ang = i * Math.PI * 2.0 / points;
            level.sendParticles(particle, center.x + Math.cos(ang) * radius, center.y, center.z + Math.sin(ang) * radius,
                    1, 0.0, 0.0, 0.0, speed);
        }
    }

    private static void spiral(ServerLevel level, ParticleOptions particle, Vec3 center, double radius, int age, int points) {
        for (int i = 0; i < points; i++) {
            double ang = age * 0.35 + i * Math.PI * 2.0 / points;
            double r = radius * (1.0 - ((age + i) % 10) / 10.0);
            level.sendParticles(particle, center.x + Math.cos(ang) * r, center.y + Math.sin(age * 0.2 + i) * 0.3,
                    center.z + Math.sin(ang) * r, 1, 0.0, 0.0, 0.0, 0.0);
        }
    }

    private static void cone(ServerLevel level, ParticleOptions particle, Vec3 origin, Vec3 look, double range, int points) {
        Vec3 side = new Vec3(-look.z, 0.0, look.x);
        if (side.lengthSqr() < 1.0E-4) side = new Vec3(1.0, 0.0, 0.0);
        side = side.normalize();
        for (int i = 0; i < points; i++) {
            double t = (i % 10 + 1) / 10.0;
            double spread = ((i * 37) % 21 - 10) / 10.0 * t * range * 0.5;
            Vec3 p = origin.add(look.scale(t * range)).add(side.scale(spread));
            level.sendParticles(particle, p.x, p.y, p.z, 1, 0.05, 0.1, 0.05, 0.01);
        }
    }

    private static void zigzag(ServerLevel level, Vec3 from, Vec3 to) {
        Vec3 diff = to.subtract(from);
        int segments = Math.max(3, (int) (diff.length() * 2.0));
        Vec3 prev = from;
        for (int i = 1; i <= segments; i++) {
            Vec3 base = from.add(diff.scale(i / (double) segments));
            Vec3 jitter = i == segments ? Vec3.ZERO
                    : new Vec3(Mth.sin(i * 12.9898F) * 0.25, Mth.sin(i * 78.233F) * 0.25, Mth.sin(i * 37.719F) * 0.25);
            Vec3 point = base.add(jitter);
            line(level, ParticleTypes.ELECTRIC_SPARK, prev, point, 3, 0.02, 0.0);
            prev = point;
        }
    }

    // ------------------------------------------------------------------ scheduler

    private static void schedule(Task task) {
        TASKS.add(task);
    }

    static void tick(MinecraftServer server) {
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
