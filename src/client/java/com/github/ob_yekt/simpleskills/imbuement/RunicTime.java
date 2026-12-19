package com.github.ob_yekt.simpleskills.imbuement;

import net.minecraft.util.Util;

/** Clock for the rune visuals. The recording gametest drives it at exactly 50 ms per tick. */
public final class RunicTime {
    public static volatile long override = -1L;

    private RunicTime() {}

    public static long millis() {
        long value = override;
        return value >= 0L ? value : Util.getMillis();
    }
}
