package com.github.ob_yekt.simpleskills.imbuement;

/**
 * The sword technique a rune is performed with. The server waits {@link #impactTick()} ticks after the
 * activation before the power is released, so the power leaves the blade at the moment the swing, thrust or
 * strike lands. Clients play the matching animation for {@link #duration()} ticks.
 */
public enum RuneMotion {
    /** Horizontal slash from the sword arm's side across the body. */
    SLASH(4, 14),
    /** Horizontal backhand slash, the other way. */
    SLASH_BACKHAND(4, 14),
    /** Diagonal slash from high on the sword side down to the ground in front. */
    SLASH_DIAGONAL(4, 15),
    /** Rising slash from the ground up to the sky, held up for a moment. */
    SLASH_RISING(6, 19),
    /** Straight overhead cut, top to bottom. */
    SLASH_VERTICAL(4, 15),
    /** Low sweep skimming the ground. */
    SWEEP_LOW(4, 14),
    /** Wide reaping sweep with the whole body. */
    REAP(5, 17),
    /** Pull back and stab straight forward. */
    THRUST(3, 12),
    /** Step in with a powerful forward strike. */
    LUNGE(4, 15),
    /** Both hands overhead, then down into the ground in front. */
    SLAM(5, 17),
    /** Crouch and rise with the sword high, then come down on the ground with the whole body. */
    LEAP_SLAM(6, 18),
    /** A full turn with the blade sweeping around the body, ending in a strike to the ground. */
    SPIN_SLAM(6, 18),
    /** Reverse grip, stab into the ground at the feet. */
    STAB_DOWN(4, 15),
    /** Drive the sword point first into the ground in front and keep it there. */
    PLANT(6, 22),
    /** Raise the sword to the sky and hold it there. */
    RAISE(7, 22),
    /** Hold the sword upright before the face while power runs into it. */
    CHANNEL(6, 20),
    /** Dash with the sword carried low and back. */
    DASH(1, 12),
    /** Charge with the sword pointed forward like a lance. */
    CHARGE(1, 12),
    /** Quick flick of the point towards where the caster vanishes. */
    BLINK(2, 10),
    /** Low draw stance, then a cut delivered at lightning speed while crossing the field. */
    FLASH(3, 15),
    /** Draw stance held while targets are marked; the power starts at once and the stance lasts the window. */
    MARK_STANCE(1, 64),
    /** One cut of a lightning execution, sent for every target reached. */
    EXECUTE_SLASH(1, 7),
    /** The sword is raised and lightning strikes it, charging the blade. */
    THUNDER_RAISE(6, 20);

    private final int impactTick;
    private final int duration;

    RuneMotion(int impactTick, int duration) {
        this.impactTick = impactTick;
        this.duration = duration;
    }

    /** Ticks from the activation to the moment the power is released. */
    public int impactTick() { return impactTick; }

    /** Length of the animation in ticks. */
    public int duration() { return duration; }

    /**
     * Ticks during which the caster cannot start another rune: the windup and the strike, but not the
     * recovery at the end, so chaining two runes feels responsive without the animations overlapping.
     */
    public int lockTicks() { return Math.max(impactTick + 2, duration - 4); }

    public static RuneMotion byOrdinal(int ordinal) {
        RuneMotion[] values = values();
        return ordinal >= 0 && ordinal < values.length ? values[ordinal] : null;
    }
}
