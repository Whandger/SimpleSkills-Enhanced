package com.github.ob_yekt.simpleskills.abyss.entity;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.animal.golem.SnowGolem;
import net.minecraft.world.phys.AABB;

/**
 * Abyss bosses only ever aim at players, so golems parked next to them could kill a boss for free.
 * Each boss calls {@link #tick} from its server tick: every golem that comes close is marked with a
 * crimson cut ({@link CrimsonExecutionSlashEntity}) and dies when it lands. Damage a golem deals to a
 * boss before that is ignored ({@link #isGolemDamage}).
 */
public final class BossGolemExecution {
    /** Horizontal reach of the execution around the boss. */
    public static final double RADIUS = 20.0D;
    private static final double VERTICAL = 12.0D;
    private static final int SCAN_INTERVAL = 5;

    private BossGolemExecution() {}

    public static boolean isFightingGolem(Entity entity) {
        return entity instanceof IronGolem || entity instanceof SnowGolem;
    }

    /** True if the damage comes from a golem: its punch, or a snowball it threw. */
    public static boolean isGolemDamage(DamageSource source) {
        return isFightingGolem(source.getEntity()) || isFightingGolem(source.getDirectEntity());
    }

    public static void tick(LivingEntity boss, ServerLevel level) {
        if (!boss.isAlive() || boss.tickCount % SCAN_INTERVAL != 0) return;

        AABB area = boss.getBoundingBox().inflate(RADIUS, VERTICAL, RADIUS);
        List<LivingEntity> golems = level.getEntitiesOfClass(LivingEntity.class, area,
                e -> e.isAlive() && isFightingGolem(e)
                        && Mth.square(e.getX() - boss.getX()) + Mth.square(e.getZ() - boss.getZ()) <= RADIUS * RADIUS);
        if (golems.isEmpty()) return;

        List<CrimsonExecutionSlashEntity> pending = level.getEntitiesOfClass(CrimsonExecutionSlashEntity.class,
                area.inflate(4.0D), e -> true);
        boolean marked = false;
        for (LivingEntity golem : golems) {
            boolean already = false;
            for (CrimsonExecutionSlashEntity cut : pending) {
                if (cut.isPendingOn(golem.getUUID())) { already = true; break; }
            }
            if (already) continue;

            float yaw = (float) (Mth.atan2(golem.getZ() - boss.getZ(), golem.getX() - boss.getX()) * Mth.RAD_TO_DEG) - 90.0F;
            float roll = (boss.getRandom().nextBoolean() ? 1.0F : -1.0F) * (0.55F + boss.getRandom().nextFloat() * 0.45F);
            level.addFreshEntity(new CrimsonExecutionSlashEntity(level, boss, golem, yaw, roll));
            level.playSound(null, golem.blockPosition(), SoundEvents.EVOKER_PREPARE_ATTACK, SoundSource.HOSTILE, 1.0F, 0.55F);
            marked = true;
        }

        if (marked) {
            Component warning = Component.translatable("message.simpleskills.boss.golem_execution", boss.getDisplayName());
            for (ServerPlayer player : level.getEntitiesOfClass(ServerPlayer.class, area.inflate(12.0D))) {
                player.sendOverlayMessage(warning);
            }
        }
    }
}
