package com.github.ob_yekt.simpleskills.imbuement.anim;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Third person: the sword arm and the grip are solved so the drawn blade lies along the technique's sweep.
 *
 * <p>The arm is aimed from the shoulder at the sweep's inner point; the sword is then turned inside the hand
 * so its blade points along the sweep with the flat facing the cut. How the item sits in the hand (the
 * display transform of the model) is measured from the sword renderer, so any sword model works. Together
 * with {@link BladeTracker}, the trail other players see follows this very blade.
 */
public final class ThirdPersonBlade {
    /** Player models are drawn at 15/16 size: one model pixel in blocks. */
    private static final float PX = 0.9375F / 16.0F;
    /** Height above the feet of the model's y = 0 (the neck). */
    private static final float NECK = 1.501F * 0.9375F;
    /** The hand turns vanilla applies after the arm before the item: X -90 degrees, then Y 180 degrees. */
    private static final Quaternionf HAND_TURN = new Quaternionf().rotationX((float) Math.toRadians(-90.0))
            .rotateY((float) Math.PI);

    /** Blade direction and face normal in the frame the item is drawn from (measured; vanilla handheld). */
    private static final Vector3f LOCAL_DIR = new Vector3f(0.0F, 0.70F, -0.71F).normalize();
    private static final Vector3f LOCAL_NORMAL = new Vector3f(1.0F, 0.0F, 0.0F);

    private static Matrix4f gripInverse;
    private static final Map<Integer, Quaternionf> GRIPS = new HashMap<>();

    private ThirdPersonBlade() {}

    /** Arm angles in radians and the grip rotation for the sword hand. */
    public record Pose(float xRot, float yRot, float zRot, Quaternionf grip) {}

    // ------------------------------------------------------------------ measuring the item in the hand

    /** The item-in-hand layer is about to draw a sword from {@code pose}: measure how it sits. */
    public static void beginMeasure(Matrix4fc pose) {
        gripInverse = new Matrix4f(pose).invert();
    }

    /** Called by the sword renderer (third person) with the pose the sword is drawn with. */
    public static void measure(Matrix4fc pose, Vec3 bladeStart, Vec3 bladeTip, double centerZ) {
        if (gripInverse == null) return;
        Matrix4f local = new Matrix4f(gripInverse).mul(pose);
        gripInverse = null;
        Vector3f hilt = local.transformPosition((float) bladeStart.x, (float) bladeStart.y, (float) centerZ, new Vector3f());
        Vector3f tip = local.transformPosition((float) bladeTip.x, (float) bladeTip.y, (float) centerZ, new Vector3f());
        Vector3f normal = local.transformDirection(0.0F, 0.0F, 1.0F, new Vector3f());
        Vector3f dir = tip.sub(hilt);
        if (!Float.isFinite(dir.x) || dir.lengthSquared() < 1.0E-8F || normal.lengthSquared() < 1.0E-8F) return;
        LOCAL_DIR.set(dir.normalize());
        LOCAL_NORMAL.set(normal.normalize());
    }

    // ------------------------------------------------------------------ grips for this frame

    public static void setGrip(int entityId, Quaternionf grip) {
        GRIPS.put(entityId, grip);
    }

    public static void clearGrip(int entityId) {
        GRIPS.remove(entityId);
    }

    public static Quaternionf grip(int entityId) {
        return GRIPS.get(entityId);
    }

    public static void clear() {
        GRIPS.clear();
    }

    // ------------------------------------------------------------------ solving

    /**
     * The arm and grip that lay the blade along {@code sweep} at progress {@code u}.
     *
     * @param shoulder the sword arm's pivot in model pixels (after the body's twist)
     */
    public static Pose along(RuneMotionLibrary.Sweep sweep, double u, boolean right, Vector3f shoulder) {
        float side = right ? 1.0F : -1.0F;
        Vec3[] blade = sweep.blade(u);
        Vector3f hilt = toModel(blade[0], side);
        Vector3f dir = toModelDir(blade[1].subtract(blade[0]), side);
        if (dir.lengthSquared() < 1.0E-8F) dir.set(0.0F, 0.0F, -1.0F);
        dir.normalize();
        Vec3[] ahead = sweep.blade(Math.min(1.0, u + 0.05));
        Vec3[] behind = sweep.blade(Math.max(0.0, u - 0.05));
        Vector3f travel = toModelDir(ahead[1].subtract(behind[1]), side);
        Vector3f normal = new Vector3f(dir).cross(travel);
        if (normal.lengthSquared() < 1.0E-6F) {
            normal = new Vector3f(dir).cross(0.0F, 1.0F, 0.0F);
            if (normal.lengthSquared() < 1.0E-6F) normal.set(1.0F, 0.0F, 0.0F);
        }
        normal.normalize();

        // The arm hangs along its +Y; aim it at the hilt.
        Vector3f aim = new Vector3f(hilt).sub(shoulder);
        if (aim.lengthSquared() < 1.0E-4F) aim.set(dir);
        aim.normalize();
        float xRot = (float) Math.acos(Math.max(-1.0F, Math.min(1.0F, aim.y)));
        float yRot = Math.abs(Math.sin(xRot)) < 1.0E-3 ? 0.0F : (float) Math.atan2(aim.x, aim.z);
        float zRot = 0.0F;

        // The hand's frame in model space, then the turn that lays the blade along the sweep.
        Quaternionf hand = new Quaternionf().rotationZYX(zRot, yRot, xRot).mul(HAND_TURN);
        Matrix3f target = basis(dir, orthogonal(normal, dir));
        Matrix3f rest = basis(new Vector3f(LOCAL_DIR), orthogonal(new Vector3f(LOCAL_NORMAL), LOCAL_DIR));
        Matrix3f wanted = target.mul(rest.transpose());
        Quaternionf world = new Quaternionf().setFromNormalized(wanted).normalize();
        Quaternionf grip = new Quaternionf(hand).conjugate().mul(world).normalize();
        return new Pose(xRot, yRot, zRot, grip);
    }

    /** The caster's frame (x sword side, y up from the feet, z forward; blocks) to model pixels. */
    private static Vector3f toModel(Vec3 p, float side) {
        return new Vector3f((float) (-side * p.x / PX), (float) ((NECK - p.y) / PX), (float) (-p.z / PX));
    }

    private static Vector3f toModelDir(Vec3 d, float side) {
        return new Vector3f((float) (-side * d.x), (float) -d.y, (float) -d.z);
    }

    private static Vector3f orthogonal(Vector3f v, Vector3f axis) {
        Vector3f out = new Vector3f(v).sub(new Vector3f(axis).mul(v.dot(axis)));
        if (out.lengthSquared() < 1.0E-8F) {
            out = new Vector3f(axis).cross(0.0F, 1.0F, 0.0F);
            if (out.lengthSquared() < 1.0E-8F) out = new Vector3f(axis).cross(1.0F, 0.0F, 0.0F);
        }
        return out.normalize();
    }

    private static Matrix3f basis(Vector3f dir, Vector3f normal) {
        Vector3f third = new Vector3f(dir).cross(normal).normalize();
        return new Matrix3f(dir, normal, third);
    }
}
