package com.github.ob_yekt.simpleskills.imbuement.anim;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * First person: the sword follows the very path its slash trail is drawn along.
 *
 * <p>The hand renderer's own layout puts the sword somewhere at rest; this class knows where (measured from
 * the sword renderer while the sword is drawn at rest) and turns the sweep of the technique, given in the
 * caster's frame, into the transform that lays the blade along it: hilt on the sweep's inner point, blade
 * along the sweep, flat face turned into the cut. Because the trail is drawn from the same sweep, the sword
 * and its trail always move together, whatever the technique.
 */
public final class FirstPersonBlade {
    /** Field of view the hand is drawn with (vanilla's fixed value). */
    private static final float HAND_FOV = 70.0F;

    /** Hilt, tip and face normal of the sword at rest in the hand renderer's space; [0] right hand, [1] left. */
    private static final Vector3f[][] IDLE = {
            {new Vector3f(0.631F, -0.393F, -0.676F), new Vector3f(0.631F, 0.099F, -0.497F), new Vector3f(-1.0F, 0.0F, 0.0F)},
            {new Vector3f(-0.631F, -0.393F, -0.676F), new Vector3f(-0.631F, 0.099F, -0.497F), new Vector3f(1.0F, 0.0F, 0.0F)},
    };

    private static Matrix4f measureInverse;
    private static int measureHand;

    private FirstPersonBlade() {}

    public record Target(Vector3f pos, Quaternionf rot) {}

    // ------------------------------------------------------------------ measuring the rest position

    /** The first-person renderer is about to draw the sword at rest from {@code entry}: measure it. */
    public static void beginMeasure(Matrix4fc entry, boolean rightHand) {
        measureInverse = new Matrix4f(entry).invert();
        measureHand = rightHand ? 0 : 1;
    }

    public static void endMeasure() {
        measureInverse = null;
    }

    /** Called by the sword renderer with the pose the sword is drawn with. */
    public static void measure(Matrix4fc pose, Vec3 bladeStart, Vec3 bladeTip, double centerZ) {
        if (measureInverse == null) return;
        Matrix4f local = new Matrix4f(measureInverse).mul(pose);
        Vector3f hilt = local.transformPosition((float) bladeStart.x, (float) bladeStart.y, (float) centerZ, new Vector3f());
        Vector3f tip = local.transformPosition((float) bladeTip.x, (float) bladeTip.y, (float) centerZ, new Vector3f());
        Vector3f normal = local.transformDirection(0.0F, 0.0F, 1.0F, new Vector3f());
        if (!finite(hilt) || !finite(tip) || normal.lengthSquared() < 1.0E-8F || hilt.distanceSquared(tip) < 1.0E-6F) return;
        Vector3f[] into = IDLE[measureHand];
        into[0].set(hilt);
        into[1].set(tip);
        into[2].set(normal.normalize());
    }

    // ------------------------------------------------------------------ targets

    public static Target rest(boolean rightHand) {
        return new Target(new Vector3f(IDLE[rightHand ? 0 : 1][0]), new Quaternionf());
    }

    /**
     * The sword laid along {@code sweep} at progress {@code u}, as seen from the eyes.
     *
     * @param pitch the camera's pitch in degrees (positive looks down)
     * @param worldFov the field of view the world (and so the trail) is drawn with
     */
    public static Target along(RuneMotionLibrary.Sweep sweep, double u, boolean rightHand, float pitch, double eyeHeight,
                               float worldFov) {
        float side = rightHand ? 1.0F : -1.0F;
        Vec3[] blade = sweep.blade(u);
        float k = fovScale(worldFov);
        Vector3f hilt = toView(blade[0], side, pitch, eyeHeight, k);
        Vector3f tip = toView(blade[1], side, pitch, eyeHeight, k);
        // The blade's direction, and the way its edge travels (for the flat of the blade to face the cut).
        Vector3f dir = new Vector3f(tip).sub(hilt);
        if (dir.lengthSquared() < 1.0E-8F) dir.set(0.0F, 0.0F, -1.0F);
        dir.normalize();
        Vec3[] ahead = sweep.blade(Math.min(1.0, u + 0.05));
        Vec3[] behind = sweep.blade(Math.max(0.0, u - 0.05));
        Vector3f travel = toView(ahead[1], side, pitch, eyeHeight, k).sub(toView(behind[1], side, pitch, eyeHeight, k));
        Vector3f normal = new Vector3f(dir).cross(travel);
        if (normal.lengthSquared() < 1.0E-6F) {
            // A thrust (the blade moves along itself): keep the flat upright, facing the side.
            normal = new Vector3f(dir).cross(0.0F, 1.0F, 0.0F);
            if (normal.lengthSquared() < 1.0E-6F) normal.set(side, 0.0F, 0.0F);
        }
        normal.normalize();
        // Keep the hilt in front of the eyes and near the view, so the sword is seen rather than clipped.
        hilt.z = Math.min(hilt.z, -0.55F);
        hilt.x = Math.max(-0.95F, Math.min(0.95F, hilt.x));
        hilt.y = Math.max(-0.95F, Math.min(0.3F, hilt.y));
        Vector3f[] idle = IDLE[rightHand ? 0 : 1];
        Quaternionf rot = frameRotation(idle, dir, normal);
        return new Target(hilt, rot);
    }

    public static Target blend(Target a, Target b, float k) {
        float t = Math.max(0.0F, Math.min(1.0F, k));
        Vector3f pos = new Vector3f(a.pos()).lerp(b.pos(), t);
        Quaternionf rot = new Quaternionf(a.rot()).slerp(b.rot(), t);
        return new Target(pos, rot);
    }

    /** Applies {@code target} to the hand renderer's pose: the sword rest pose is moved onto it. */
    public static void apply(PoseStack poseStack, Target target, boolean rightHand) {
        Vector3f idleHilt = IDLE[rightHand ? 0 : 1][0];
        poseStack.translate(target.pos().x, target.pos().y, target.pos().z);
        poseStack.rotate(target.rot());
        poseStack.translate(-idleHilt.x, -idleHilt.y, -idleHilt.z);
    }

    // ------------------------------------------------------------------ helpers

    /** The caster frame (x sword side, y up from the feet, z forward) to the eyes' view (pitch included). */
    private static Vector3f toView(Vec3 p, float side, float pitch, double eyeHeight, float k) {
        Vector3f v = new Vector3f((float) p.x * side, (float) (p.y - eyeHeight), (float) -p.z);
        v.rotateX((float) Math.toRadians(pitch));
        // Same place on screen with the hand's field of view as with the world's.
        v.x *= k;
        v.y *= k;
        return v;
    }

    private static float fovScale(float worldFov) {
        if (worldFov <= 1.0F || worldFov >= 179.0F) return 1.0F;
        double hand = Math.tan(Math.toRadians(HAND_FOV) * 0.5);
        double world = Math.tan(Math.toRadians(worldFov) * 0.5);
        return (float) (hand / world);
    }

    /** The rotation taking the rest blade (direction, face) onto {@code dir} and {@code normal}. */
    private static Quaternionf frameRotation(Vector3f[] idle, Vector3f dir, Vector3f normal) {
        Vector3f restDir = new Vector3f(idle[1]).sub(idle[0]).normalize();
        Vector3f restNormal = orthogonal(idle[2], restDir);
        Vector3f targetNormal = orthogonal(normal, dir);
        Matrix3f rest = basis(restDir, restNormal);
        Matrix3f target = basis(dir, targetNormal);
        Matrix3f rot = target.mul(rest.transpose());
        return new Quaternionf().setFromNormalized(rot).normalize();
    }

    private static Vector3f orthogonal(Vector3f v, Vector3f axis) {
        Vector3f out = new Vector3f(v).sub(new Vector3f(axis).mul(v.dot(axis)));
        if (out.lengthSquared() < 1.0E-8F) {
            out = new Vector3f(axis).cross(0.0F, 1.0F, 0.0F);
            if (out.lengthSquared() < 1.0E-8F) out = new Vector3f(axis).cross(1.0F, 0.0F, 0.0F);
        }
        return out.normalize();
    }

    /** Columns: the blade, its face normal, and the third axis. */
    private static Matrix3f basis(Vector3f dir, Vector3f normal) {
        Vector3f third = new Vector3f(dir).cross(normal).normalize();
        return new Matrix3f(dir, normal, third);
    }

    private static boolean finite(Vector3f v) {
        return Float.isFinite(v.x) && Float.isFinite(v.y) && Float.isFinite(v.z);
    }
}
