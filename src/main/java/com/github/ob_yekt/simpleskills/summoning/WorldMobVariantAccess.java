package com.github.ob_yekt.simpleskills.summoning;

/** Synchronized numeric level assigned to a natural mob variant. */
public interface WorldMobVariantAccess {
    int simpleskills$wildLevel();
    void simpleskills$setWildLevel(int level);
    int simpleskills$wildTierOrdinal();
    void simpleskills$setWildTierOrdinal(int ordinal);
}
