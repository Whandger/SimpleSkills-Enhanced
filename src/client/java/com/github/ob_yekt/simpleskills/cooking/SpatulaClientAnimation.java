package com.github.ob_yekt.simpleskills.cooking;

import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;

/**
 * Client-side first-person spatula animation state for crisp flip-scoop and lift-collect motions.
 */
public final class SpatulaClientAnimation {
    private static final long FLIP_DURATION_NS = 360_000_000L;    // 0.36s snappy scoop + flick
    private static final long COLLECT_DURATION_NS = 320_000_000L; // 0.32s smooth scoop + lift

    private static InteractionHand activeHand = InteractionHand.MAIN_HAND;
    private static boolean isFlip;
    private static long startNanos;

    private SpatulaClientAnimation() {}

    public static void trigger(InteractionHand hand, boolean flip) {
        activeHand = hand;
        isFlip = flip;
        startNanos = System.nanoTime();
    }

    public static boolean isActive(InteractionHand hand) {
        if (startNanos == 0L || hand != activeHand) return false;
        long elapsed = System.nanoTime() - startNanos;
        long duration = isFlip ? FLIP_DURATION_NS : COLLECT_DURATION_NS;
        if (elapsed < 0L || elapsed >= duration) {
            startNanos = 0L;
            return false;
        }
        return true;
    }

    public static boolean isFlipAction() {
        return isFlip;
    }

    public static float progress() {
        if (startNanos == 0L) return 1.0F;
        long duration = isFlip ? FLIP_DURATION_NS : COLLECT_DURATION_NS;
        return Mth.clamp((System.nanoTime() - startNanos) / (float) duration, 0.0F, 1.0F);
    }
}
