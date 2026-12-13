package com.github.ob_yekt.simpleskills.aetherial;

/**
 * Shared client visibility hint for Sanctuary ambient particles.
 * Because particles are depth-tested against the Refractor GPU depth mask, ambient particles
 * can run normally when inside/above the veil while staying cleanly occluded from below.
 */
public final class AetherialVisibilityState {
    private static volatile boolean revealed = true;

    private AetherialVisibilityState() {}

    public static boolean isRevealed() {
        return revealed;
    }

    public static void setRevealed(boolean value) {
        revealed = value;
    }
}
