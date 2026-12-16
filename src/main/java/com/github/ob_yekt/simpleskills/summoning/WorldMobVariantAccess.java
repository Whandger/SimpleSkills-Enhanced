package com.github.ob_yekt.simpleskills.summoning;

/** Synchronized numeric level assigned to a natural mob variant. */
public interface WorldMobVariantAccess {
    int simpleskills$wildLevel();
    void simpleskills$setWildLevel(int level);
    int simpleskills$wildTierOrdinal();
    void simpleskills$setWildTierOrdinal(int ordinal);
    /** Bit mask of {@link WildMobPower} ordinals rolled by this variant. */
    int simpleskills$wildPowers();
    void simpleskills$setWildPowers(int mask);
    /** Prayer ability ordinal cast by the {@link WildMobPower#MAGIC} power, or -1. */
    int simpleskills$wildSpell();
    void simpleskills$setWildSpell(int ordinal);
}
