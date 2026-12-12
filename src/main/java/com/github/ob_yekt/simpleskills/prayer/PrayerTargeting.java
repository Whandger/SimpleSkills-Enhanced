package com.github.ob_yekt.simpleskills.prayer;

import com.github.ob_yekt.simpleskills.aetherial.entity.CelestialSeraphimEntity;
import com.github.ob_yekt.simpleskills.aetherial.entity.SeraphimPartEntity;
import java.util.Optional;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/** Server-side aim resolution shared by Prayer spells. Player hits can be enabled per cast. */
public final class PrayerTargeting {
    private static final Vec3 UP = new Vec3(0, 1, 0);

    private PrayerTargeting() {}

    /**
     * Ponto do corpo do alvo a uma fração da altura da hitbox (0 = base, 0.5 = centro). Usa a hitbox,
     * não os pés: em mobs comuns dá no mesmo, mas há chefes (o Serafim) cuja hitbox fica longe dos pés.
     */
    public static Vec3 bodyPoint(Entity entity, double heightFraction) {
        AABB box = entity.getBoundingBox();
        return new Vec3(entity.getX(), box.minY + box.getYsize() * heightFraction, entity.getZ());
    }

    /** Altura, a partir dos pés, do ponto {@link #bodyPoint}. Serve para posições interpoladas no cliente. */
    public static double bodyOffsetY(Entity entity, double heightFraction) {
        AABB box = entity.getBoundingBox();
        return box.minY - entity.getY() + box.getYsize() * heightFraction;
    }

    public record Aim(Vec3 point, LivingEntity entity, Vec3 normal, boolean blockHit) {}

    public static Aim aim(ServerPlayer caster, double range) {
        return aim(caster, range, false);
    }

    public static Aim aim(ServerPlayer caster, double range, boolean allowPlayerTargets) {
        ServerLevel level = (ServerLevel) caster.level();
        Vec3 eye = caster.getEyePosition();
        Vec3 end = eye.add(caster.getLookAngle().normalize().scale(range));
        BlockHitResult block = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, caster));
        boolean hitBlock = block.getType() != HitResult.Type.MISS;
        Vec3 limit = hitBlock ? block.getLocation() : end;

        EntityHit hit = firstEntity(level, caster, eye, limit, allowPlayerTargets, 0.12);
        LivingEntity nearest = hit != null ? hit.entity() : null;
        Vec3 nearestPoint = hit != null ? hit.point() : null;

        if (nearest != null) {
            Vec3 center = bodyPoint(nearest, 0.5);
            Vec3 normal = nearestPoint.subtract(center);
            normal = normal.lengthSqr() < 1.0E-6 ? UP : normal.normalize();
            return new Aim(nearestPoint, nearest, normal, false);
        }
        if (hitBlock) {
            Direction face = block.getDirection();
            return new Aim(block.getLocation(), null,
                    new Vec3(face.getStepX(), face.getStepY(), face.getStepZ()), true);
        }
        return new Aim(end, null, UP, false);
    }

    /** A living target hit along a segment, and the point where the segment met it. */
    public record EntityHit(LivingEntity entity, Vec3 point) {}

    /** What a projectile ran into: an entity (entity != null), a block, or nothing (null). */
    public record SweepHit(Vec3 point, LivingEntity entity, boolean block) {}

    /**
     * First living target the segment from..to touches. Seraphim parts count as the Seraphim itself
     * (the point stays on the part, so hurtAtPoint knows which eye was hit); extinguished eyes are
     * skipped. extraMargin widens every hitbox a little (aim assist), on top of the entity's pick radius.
     */
    public static EntityHit firstEntity(ServerLevel level, Entity caster, Vec3 from, Vec3 to,
                                        boolean allowPlayerTargets, double extraMargin) {
        double nearestDistance = from.distanceToSqr(to) + 1.0E-4;
        EntityHit nearest = null;
        AABB search = new AABB(from, to).inflate(1.25);
        for (Entity entity : level.getEntities(caster, search, candidate -> isSpellTarget(level, candidate,
                caster, allowPlayerTargets))) {
            LivingEntity owner = entity instanceof SeraphimPartEntity part ? part.parentBoss(level)
                    : (LivingEntity) entity;
            if (owner == null || owner == caster) continue;
            AABB body = entity.getBoundingBox();
            double margin = Math.max(0.0, entity.getPickRadius()) + extraMargin;
            Optional<Vec3> forgivingPoint = body.inflate(margin).clip(from, to);
            if (forgivingPoint.isEmpty()) {
                if (!body.inflate(margin).contains(from)) continue;
                forgivingPoint = Optional.of(from);
            }
            Vec3 point = body.clip(from, to).orElse(forgivingPoint.get());
            double distance = from.distanceToSqr(point);
            if (distance < nearestDistance) {
                nearestDistance = distance;
                nearest = new EntityHit(owner, point);
            }
        }
        return nearest;
    }

    private static boolean isSpellTarget(ServerLevel level, Entity candidate, Entity caster, boolean allowPlayers) {
        if (candidate == caster) return false;
        if (candidate instanceof SeraphimPartEntity part) return part.isSpellSolid(level);
        return candidate instanceof LivingEntity living && living.isAlive()
                && !living.isSpectator() && living.isPickable()
                && (allowPlayers || !(living instanceof Player));
    }

    /**
     * Swept collision for one tick of a projectile: the first block or living target between from and to.
     * Blocks use their collision shapes, so grass and flowers do not stop a spell.
     */
    public static SweepHit sweep(ServerLevel level, Entity caster, Vec3 from, Vec3 to, boolean allowPlayers) {
        if (from.distanceToSqr(to) < 1.0E-8) return null;
        BlockHitResult block = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, caster));
        boolean hitBlock = block.getType() != HitResult.Type.MISS;
        Vec3 limit = hitBlock ? block.getLocation() : to;
        EntityHit entity = firstEntity(level, caster, from, limit, allowPlayers, 0.15);
        if (entity != null) return new SweepHit(entity.point(), entity.entity(), false);
        return hitBlock ? new SweepHit(block.getLocation(), null, true) : null;
    }

    /**
     * Distance from a point to the target's body: its hitbox and, for the Seraphim, its lit eyes and core.
     * Used to check that a delayed impact really landed on the target.
     */
    public static double distanceToBody(ServerLevel level, LivingEntity target, Vec3 point) {
        double best = distanceToBox(target.getBoundingBox(), point);
        if (target instanceof CelestialSeraphimEntity) {
            for (SeraphimPartEntity part : level.getEntitiesOfClass(SeraphimPartEntity.class,
                    target.getBoundingBox().inflate(16.0), p -> p.parentBoss(level) == target && p.isSpellSolid(level))) {
                best = Math.min(best, distanceToBox(part.getBoundingBox(), point));
            }
        }
        return best;
    }

    private static double distanceToBox(AABB box, Vec3 p) {
        double dx = Math.max(box.minX - p.x, Math.max(0.0, p.x - box.maxX));
        double dy = Math.max(box.minY - p.y, Math.max(0.0, p.y - box.maxY));
        double dz = Math.max(box.minZ - p.z, Math.max(0.0, p.z - box.maxZ));
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /** Até onde procurar o chão abaixo da mira para assentar uma magia de área. */
    private static final double GROUND_SEARCH = 48.0;

    /**
     * Centro de uma magia de área a partir da mira: os pés do mob mirado, o ponto do bloco mirado
     * (paredes e tetos descem até o chão logo à frente deles) ou, mirando o ar, o chão abaixo do
     * ponto final. Sem chão a até {@link #GROUND_SEARCH} blocos, fica no próprio ponto mirado.
     */
    public static Vec3 groundPoint(ServerLevel level, Aim aim) {
        if (aim.entity() != null) return bodyPoint(aim.entity(), 0.0);
        Vec3 from = aim.point();
        if (aim.blockHit()) {
            if (aim.normal().y > 0.5) return from;
            // Parede ou teto: sai meio bloco da face antes de descer, para não cair dentro do bloco.
            from = from.add(aim.normal().scale(0.5));
        }
        BlockHitResult down = level.clip(new ClipContext(from, from.add(0, -GROUND_SEARCH, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
        return down.getType() != HitResult.Type.MISS ? down.getLocation() : aim.point();
    }
}
