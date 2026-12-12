package com.github.ob_yekt.simpleskills.cooking;

/** Doneness tiers and their food / Cooking XP rewards. */
public enum FryingPanQuality {
    RAW("raw", 0.25F, 0.15F),
    RARE("rare", 0.60F, 0.45F),
    MEDIUM_RARE("medium_rare", 0.85F, 0.80F),
    MEDIUM("medium", 1.25F, 1.20F),
    MEDIUM_WELL("medium_well", 1.10F, 1.05F),
    WELL_DONE("well_done", 0.90F, 0.85F),
    BURNT("burnt", 0.10F, 0.00F);

    private final String id;
    private final float foodMultiplier;
    private final float xpMultiplier;

    FryingPanQuality(String id, float foodMultiplier, float xpMultiplier) {
        this.id = id;
        this.foodMultiplier = foodMultiplier;
        this.xpMultiplier = xpMultiplier;
    }

    public String id() { return id; }
    public float foodMultiplier() { return foodMultiplier; }
    public float xpMultiplier() { return xpMultiplier; }
    public String translationKey() { return "item.simpleskills.frying_pan.quality." + id; }

    /**
     * Cooking skill widens the ideal five-second flip window and delays burning,
     * while preserving every doneness tier (never skipping RARE and always matching burnThreshold).
     */
    public static FryingPanQuality fromFlipTick(int ticks, int cookingLevel) {
        return fromFlipTick(ticks, cookingLevel, 1);
    }

    /**
     * Scaled variant supporting dense meats (e.g. 3x cook time for Burrower meat)
     * while preserving exact doneness curve, RARE tier, and burnThreshold agreement.
     */
    public static FryingPanQuality fromFlipTick(int ticks, int cookingLevel, int timeMultiplier) {
        int scale = Math.max(1, timeMultiplier);
        int rawCutoff = 40 * scale;
        if (ticks < rawCutoff) return RAW;
        int burnAt = burnThreshold(cookingLevel, scale);
        if (ticks >= burnAt) return BURNT;

        int level = Math.max(0, Math.min(99, cookingLevel));
        int target = TARGET_TICKS * scale;
        int adjustedTicks;
        if (ticks <= target) {
            float frac = (ticks - rawCutoff) / (float) (target - rawCutoff);
            float exponent = 1.0F - (level / 99.0F) * 0.45F;
            adjustedTicks = Math.round(40.0F + (float) Math.pow(frac, exponent) * (TARGET_TICKS - 40));
        } else {
            float overFrac = (ticks - target) / (float) Math.max(1, burnAt - target);
            adjustedTicks = Math.min(150, Math.round(TARGET_TICKS + overFrac * 50.0F));
        }
        return fromAdjustedTicks(adjustedTicks);
    }

    private static final int TARGET_TICKS = 100;

    private static FryingPanQuality fromAdjustedTicks(int ticks) {
        if (ticks < 40) return RAW;
        if (ticks < 70) return RARE;
        if (ticks < 90) return MEDIUM_RARE;
        if (ticks <= 110) return MEDIUM;
        if (ticks <= 130) return MEDIUM_WELL;
        if (ticks <= 150) return WELL_DONE;
        return BURNT;
    }

    public static boolean isPerfectFlip(int ticks, int cookingLevel) {
        return isPerfectFlip(ticks, cookingLevel, 1);
    }

    public static boolean isPerfectFlip(int ticks, int cookingLevel, int timeMultiplier) {
        int scale = Math.max(1, timeMultiplier);
        int level = Math.max(0, Math.min(99, cookingLevel));
        int window = (3 + level / 8) * scale;
        return Math.abs(ticks - TARGET_TICKS * scale) <= window;
    }

    public static int burnThreshold(int cookingLevel) {
        return 151 + Math.max(0, Math.min(99, cookingLevel)) / 2;
    }

    public static int burnThreshold(int cookingLevel, int timeMultiplier) {
        return burnThreshold(cookingLevel) * Math.max(1, timeMultiplier);
    }

    public static FryingPanQuality byId(String id) {
        if (id == null || id.isBlank()) return RAW;
        for (FryingPanQuality quality : values()) {
            if (quality.id.equals(id)) return quality;
        }
        return RAW;
    }
}
