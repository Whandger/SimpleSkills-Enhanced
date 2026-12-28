package com.github.ob_yekt.simpleskills.imbuement.anim;

/**
 * One frame of a rune technique, in degrees and blocks.
 *
 * <p>Third person: absolute rotations of the arms, the body twist and the legs of the player model, plus
 * the sword's turn inside the hand ({@code gripPitch} tips the point down, {@code gripRoll} turns the edge).
 * For the right arm a negative X raises the arm forward and a negative Z brings it across the body.
 *
 * <p>First person: where the sword goes on screen, as an offset of the hand ({@code fx}, {@code fy},
 * {@code fz}, in view space, +Z towards the camera) and a turn around the hand ({@code fPitch} tips the point
 * forward, {@code fYaw} swings it to the left, {@code fRoll} lays it towards the left).
 */
public record RunePose(
        float rArmX, float rArmY, float rArmZ,
        float lArmX, float lArmY, float lArmZ,
        float bodyY, float rLegX, float lLegX,
        float gripPitch, float gripRoll,
        float fx, float fy, float fz, float fPitch, float fYaw, float fRoll) {

    public static final RunePose NEUTRAL = new RunePose(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);

    public static RunePose lerp(RunePose a, RunePose b, float t) {
        return new RunePose(
                l(a.rArmX, b.rArmX, t), l(a.rArmY, b.rArmY, t), l(a.rArmZ, b.rArmZ, t),
                l(a.lArmX, b.lArmX, t), l(a.lArmY, b.lArmY, t), l(a.lArmZ, b.lArmZ, t),
                l(a.bodyY, b.bodyY, t), l(a.rLegX, b.rLegX, t), l(a.lLegX, b.lLegX, t),
                l(a.gripPitch, b.gripPitch, t), l(a.gripRoll, b.gripRoll, t),
                l(a.fx, b.fx, t), l(a.fy, b.fy, t), l(a.fz, b.fz, t),
                l(a.fPitch, b.fPitch, t), l(a.fYaw, b.fYaw, t), l(a.fRoll, b.fRoll, t));
    }

    private static float l(float a, float b, float t) {
        return a + (b - a) * t;
    }
}
