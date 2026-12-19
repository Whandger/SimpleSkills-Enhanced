package com.github.ob_yekt.simpleskills.imbuement;

/**
 * Runic script of each family, shared by the blade engravings, the Rune Table and the tracing minigame.
 * Each glyph is a list of strokes; a stroke is a polyline {@code x0, y0, x1, y1, ...} in a box where
 * x runs from -1 (towards the hilt) to 1 (towards the tip) and y from -1 (bottom) to 1 (top).
 * The order of the strokes and of their points is the order in which the player traces them.
 */
public final class RuneGlyphs {
    private static final double[][][] GLYPHS = new double[RuneFamily.values().length][][];

    static {
        // Fire: Fehu, a stem with two branches rising towards the tip.
        GLYPHS[RuneFamily.FIRE.ordinal()] = new double[][]{
                {-0.45, -1.0, -0.45, 1.0},
                {-0.45, 0.30, 0.55, 0.95},
                {-0.45, -0.30, 0.55, 0.35}};
        // Frost: Haegl, two stems joined by one bar, as in the reference GIF.
        GLYPHS[RuneFamily.FROST.ordinal()] = new double[][]{
                {-0.6, 1.0, -0.6, -1.0},
                {0.6, 1.0, 0.6, -1.0},
                {-0.6, 0.0, 0.6, 0.0}};
        // Arcane: Othala, a diamond whose legs cross at the bottom.
        GLYPHS[RuneFamily.ARCANE.ordinal()] = new double[][]{
                {-0.6, -1.0, 0.5, 0.15, 0.0, 1.0, -0.5, 0.15, 0.6, -1.0}};
        // Nature: Berkano, a stem with two pointed loops.
        GLYPHS[RuneFamily.NATURE.ordinal()] = new double[][]{
                {-0.5, -1.0, -0.5, 1.0},
                {-0.5, 1.0, 0.5, 0.5, -0.5, 0.0, 0.5, -0.5, -0.5, -1.0}};
        // Lightning: Sowilo, a sharp S of three slanted strokes, as in the reference GIF.
        GLYPHS[RuneFamily.LIGHTNING.ordinal()] = new double[][]{
                {0.5, 1.0, -0.5, 0.35, 0.5, -0.35, -0.5, -1.0}};
        // Blood: Thurisaz, a stem with a thorn.
        GLYPHS[RuneFamily.BLOOD.ordinal()] = new double[][]{
                {-0.4, 1.0, -0.4, -1.0},
                {-0.4, 0.6, 0.5, 0.0, -0.4, -0.6}};
        // Divine: Ansuz, a stem with two branches falling towards the tip.
        GLYPHS[RuneFamily.DIVINE.ordinal()] = new double[][]{
                {-0.5, -1.0, -0.5, 1.0},
                {-0.5, 1.0, 0.55, 0.45},
                {-0.5, 0.40, 0.55, -0.15}};
        // Void: two crossings stacked, a chain that closes on itself.
        GLYPHS[RuneFamily.VOID.ordinal()] = new double[][]{
                {-0.5, 1.0, 0.5, 0.0, -0.5, -1.0},
                {0.5, 1.0, -0.5, 0.0, 0.5, -1.0}};
        // Soul: Algiz with raised arms.
        GLYPHS[RuneFamily.SOUL.ordinal()] = new double[][]{
                {0.0, 1.0, 0.0, -1.0},
                {-0.65, 1.0, -0.65, 0.35, 0.0, -0.15},
                {0.65, 1.0, 0.65, 0.35, 0.0, -0.15}};
    }

    private RuneGlyphs() {}

    public static double[][] strokes(RuneFamily family) {
        return GLYPHS[family.ordinal()];
    }

    /** Total length of the glyph in box units, scaled by the given half extents. */
    public static double length(RuneFamily family, double halfWidth, double halfHeight) {
        double total = 0.0;
        for (double[] stroke : strokes(family)) {
            for (int i = 0; i + 3 < stroke.length; i += 2) {
                double dx = (stroke[i + 2] - stroke[i]) * halfWidth;
                double dy = (stroke[i + 3] - stroke[i + 1]) * halfHeight;
                total += Math.sqrt(dx * dx + dy * dy);
            }
        }
        return total;
    }
}
