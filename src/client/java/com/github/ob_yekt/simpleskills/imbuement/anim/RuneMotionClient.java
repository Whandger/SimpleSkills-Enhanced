package com.github.ob_yekt.simpleskills.imbuement.anim;

import com.github.ob_yekt.simpleskills.imbuement.RuneMotion;
import com.github.ob_yekt.simpleskills.imbuement.RuneType;
import com.github.ob_yekt.simpleskills.imbuement.SwordRunes;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import com.github.ob_yekt.simpleskills.imbuement.vfx.RuneClock;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * Which players are performing a rune technique right now, and their pose at this instant. Driven by the
 * server's motion message, so every client sees the same swing at the same time as the power it releases.
 */
public final class RuneMotionClient {
    /** One running technique. */
    public record Active(int entityId, RuneType type, RuneMotion motion, double startTick, boolean rightHanded) {
        public double age() {
            return RuneClock.now() - startTick;
        }

        public boolean finished() {
            return age() >= motion.duration();
        }
    }

    private static final Map<Integer, Active> ACTIVE = new HashMap<>();

    private RuneMotionClient() {}

    public static void start(int entityId, RuneType type, RuneMotion motion, boolean rightHanded) {
        if (motion == null || type == null) return;
        ACTIVE.put(entityId, new Active(entityId, type, motion, RuneClock.now(), rightHanded));
    }

    public static void clear() {
        ACTIVE.clear();
    }

    public static Active get(int entityId) {
        Active active = ACTIVE.get(entityId);
        if (active == null) return null;
        if (active.finished()) {
            ACTIVE.remove(entityId);
            return null;
        }
        return active;
    }

    /** How much the technique owns the pose: eases in over the first tick and out over the last ticks. */
    public static float weight(Active active) {
        double age = active.age();
        double in = smooth(age / 1.2);
        double out = smooth((active.motion().duration() - age) / 3.0);
        return (float) Math.min(in, out);
    }

    public static RunePose pose(Active active) {
        RuneMotionLibrary.Clip clip = RuneMotionLibrary.clip(active.motion());
        return clip == null ? RunePose.NEUTRAL : clip.sample(active.age());
    }

    /** The local player's technique, when the item drawn in first person is the sword performing it. */
    public static Active localFor(ItemStack stack) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !SwordRunes.isEligibleSword(stack)) return null;
        return get(mc.player.getId());
    }

    /** The blade of a sweep at strike progress {@code u}, in world space: {@code [hilt side, tip]}. */
    public static Vec3[] blade(RuneMotionLibrary.Sweep sweep, Entity caster, double u, boolean rightHanded,
                               float partialTick) {
        Vec3[] local = sweep.blade(u);
        return new Vec3[]{toWorld(caster, local[0], rightHanded, partialTick),
                toWorld(caster, local[1], rightHanded, partialTick)};
    }

    /** Converts a point in the caster's frame (x to the sword side, y up, z forward) to world space. */
    public static Vec3 toWorld(Entity caster, Vec3 local, boolean rightHanded, float partialTick) {
        float yaw = caster.getYRot(partialTick);
        double rad = Math.toRadians(yaw);
        Vec3 forward = new Vec3(-Math.sin(rad), 0.0, Math.cos(rad));
        // Facing south (+Z) the right hand is to the west (-X).
        Vec3 right = new Vec3(-forward.z, 0.0, forward.x);
        double side = rightHanded ? 1.0 : -1.0;
        Vec3 base = caster.getPosition(partialTick);
        return base.add(right.scale(local.x * side)).add(0.0, local.y * caster.getBbHeight() / 1.8, 0.0)
                .add(forward.scale(local.z));
    }

    private static double smooth(double t) {
        double k = Math.max(0.0, Math.min(1.0, t));
        return k * k * (3.0 - 2.0 * k);
    }
}
