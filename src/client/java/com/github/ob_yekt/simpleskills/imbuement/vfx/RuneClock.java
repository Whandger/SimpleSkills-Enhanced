package com.github.ob_yekt.simpleskills.imbuement.vfx;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;

/**
 * The clock of rune animations and effects: the level's game time plus the partial tick, so effects stay in
 * step with the game (they freeze when the game is paused or frozen and follow a changed tick rate).
 */
public final class RuneClock {
    private RuneClock() {}

    public static double now() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return Util.getMillis() / 50.0;
        return mc.level.getGameTime() + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
    }
}
