package com.github.ob_yekt.simpleskills.imbuement;

import java.util.EnumMap;
import java.util.Map;

/**
 * Runic script shared by the blade engravings, the Rune Table and the tracing minigame, so a rune always
 * looks the same wherever it is drawn. Every {@link RuneType} has its own glyph; runes of one family share
 * the family's letter as their root and grow more elaborate with their power.
 *
 * <p>A glyph is a list of strokes; a stroke is a polyline {@code x0, y0, x1, y1, ...} in a letter box where
 * x runs from -1 (left) to 1 (right) and y from -1 (bottom) to 1 (top). The order of the strokes and of
 * their points is the order in which the player traces them in the minigame.
 */
public final class RuneGlyphs {
    private static final Map<RuneType, double[][]> GLYPHS = new EnumMap<>(RuneType.class);
    /** Total stroke length of the simplest glyphs, used to keep busy glyphs readable. */
    private static final double REFERENCE_LENGTH = 4.6;

    static {
        // Fehu: a stem with two branches rising towards the tip (the reference letter).
        put(RuneType.INFERNO_SLASH, new double[][]{
                {-0.45, -1.00, -0.45, 1.00},
                {-0.45, 0.30, 0.55, 0.95},
                {-0.45, -0.30, 0.55, 0.35}});
        // Kenaz on a stem: the torch flaring open.
        put(RuneType.FLAMEBURST, new double[][]{
                {-0.45, -1.00, -0.45, 1.00},
                {0.55, 0.95, -0.45, 0.15, 0.55, -0.65}});
        // Fehu with hooked wings and a tail feather.
        put(RuneType.PHOENIX_STRIKE, new double[][]{
                {-0.30, -1.00, -0.30, 1.00},
                {-0.30, 0.40, 0.55, 0.95, 0.55, 0.45},
                {-0.30, -0.15, 0.55, 0.40, 0.55, -0.10},
                {-0.30, -0.60, -0.75, -1.00}});
        // Fehu struck by a falling streak, the meteor's diamond beside it.
        put(RuneType.METEOR_BRAND, new double[][]{
                {-0.40, -1.00, -0.40, 1.00},
                {-0.40, 0.35, 0.55, 0.95},
                {-0.40, -0.20, 0.55, 0.40},
                {-0.75, -0.35, 0.05, -0.85},
                {0.35, -0.25, 0.65, -0.55, 0.35, -0.85, 0.05, -0.55, 0.35, -0.25}});
        // Haegl: two stems and one bar (the reference letter).
        put(RuneType.ICE_LANCE, new double[][]{
                {-0.60, 1.00, -0.60, -1.00},
                {0.60, 1.00, 0.60, -1.00},
                {-0.60, 0.00, 0.60, 0.00}});
        // Haegl with two slanted bars, frost spreading.
        put(RuneType.FROST_NOVA, new double[][]{
                {-0.60, 1.00, -0.60, -1.00},
                {0.60, 1.00, 0.60, -1.00},
                {-0.60, 0.50, 0.60, 0.05},
                {-0.60, -0.05, 0.60, -0.50}});
        // A stem crossed by a stair of ice.
        put(RuneType.GLACIAL_STEP, new double[][]{
                {0.00, 1.00, 0.00, -1.00},
                {-0.65, -0.75, -0.65, -0.30, -0.25, -0.30, -0.25, 0.10, 0.20, 0.10, 0.20, 0.50, 0.65, 0.50}});
        // A six-armed snowflake with crowned ends.
        put(RuneType.ABSOLUTE_ZERO, new double[][]{
                {0.00, 1.00, 0.00, -1.00},
                {-0.65, 0.60, 0.65, -0.60},
                {0.65, 0.60, -0.65, -0.60},
                {-0.30, 0.95, 0.00, 0.65, 0.30, 0.95},
                {-0.30, -0.95, 0.00, -0.65, 0.30, -0.95}});
        // Othala: a diamond whose legs cross at the bottom.
        put(RuneType.VOID_SLASH, new double[][]{
                {-0.60, -1.00, 0.50, 0.15, 0.00, 1.00, -0.50, 0.15, 0.60, -1.00}});
        // Dagaz: one closed bow tie, there and back.
        put(RuneType.BLINK, new double[][]{
                {-0.60, 1.00, -0.60, -1.00, 0.60, 1.00, 0.60, -1.00, -0.60, 1.00}});
        // A diamond with a cross of power inside.
        put(RuneType.ARCANE_NOVA, new double[][]{
                {0.00, 1.00, 0.65, 0.00, 0.00, -1.00, -0.65, 0.00, 0.00, 1.00},
                {-0.40, 0.00, 0.40, 0.00},
                {0.00, 0.55, 0.00, -0.55}});
        // A square spiral pulled inwards, cut by one slash.
        put(RuneType.GRAVITON, new double[][]{
                {-0.65, 1.00, 0.65, 1.00, 0.65, -1.00, -0.65, -1.00, -0.65, 0.45, 0.30, 0.45, 0.30, -0.50, -0.25, -0.50, -0.25, 0.05},
                {-0.45, -0.80, 0.50, 0.80}});
        // A jagged tear between two brackets, split by a bar.
        put(RuneType.RIFT, new double[][]{
                {-0.45, 1.00, -0.75, 0.60, -0.75, -0.60, -0.45, -1.00},
                {0.45, 1.00, 0.75, 0.60, 0.75, -0.60, 0.45, -1.00},
                {0.00, 1.00, -0.35, 0.45, 0.25, 0.10, -0.30, -0.35, 0.10, -1.00},
                {-0.75, 0.00, 0.75, 0.00}});
        // Berkano: a stem with two pointed loops.
        put(RuneType.ENTANGLE, new double[][]{
                {-0.50, -1.00, -0.50, 1.00},
                {-0.50, 1.00, 0.50, 0.50, -0.50, 0.00, 0.50, -0.50, -0.50, -1.00}});
        // A stem barbed with three pairs of thorns.
        put(RuneType.THORN_PRISON, new double[][]{
                {0.00, 1.00, 0.00, -1.00},
                {-0.60, 0.70, 0.00, 0.40, 0.60, 0.70},
                {-0.60, 0.10, 0.00, -0.20, 0.60, 0.10},
                {-0.60, -0.50, 0.00, -0.80, 0.60, -0.50}});
        // Cracks breaking through the ground line.
        put(RuneType.EARTHSHATTER, new double[][]{
                {-0.70, -0.20, 0.70, -0.20},
                {0.00, 1.00, -0.25, 0.35, 0.20, -0.20, -0.15, -1.00},
                {0.50, 0.60, 0.20, -0.20, 0.55, -0.80}});
        // Berkano mirrored: a tree embracing its stem.
        put(RuneType.NATURES_EMBRACE, new double[][]{
                {0.00, -1.00, 0.00, 1.00},
                {0.00, 1.00, -0.60, 0.50, 0.00, 0.00, -0.60, -0.50, 0.00, -1.00},
                {0.00, 1.00, 0.60, 0.50, 0.00, 0.00, 0.60, -0.50, 0.00, -1.00},
                {-0.45, 0.00, 0.45, 0.00}});
        // Sowilo: a sharp S of three strokes (the reference letter).
        put(RuneType.STORM_DASH, new double[][]{
                {0.50, 1.00, -0.50, 0.35, 0.50, -0.35, -0.50, -1.00}});
        // Two bolts struck together across one bar.
        put(RuneType.THUNDERCLAP, new double[][]{
                {0.10, 1.00, -0.60, 0.35, 0.10, -0.35, -0.60, -1.00},
                {0.65, 0.85, 0.00, 0.30, 0.65, -0.30, 0.00, -0.85},
                {-0.75, 0.00, 0.75, 0.00}});
        // Sowilo forking at both turns.
        put(RuneType.CHAIN_LIGHTNING, new double[][]{
                {0.50, 1.00, -0.40, 0.30, 0.40, -0.30, -0.50, -1.00},
                {-0.40, 0.30, -0.75, -0.15},
                {0.40, -0.30, 0.75, -0.75}});
        // A bolt locked in a charged diamond.
        put(RuneType.OVERCHARGE, new double[][]{
                {0.00, 1.00, 0.70, 0.00, 0.00, -1.00, -0.70, 0.00, 0.00, 1.00},
                {0.30, 0.75, -0.25, 0.10, 0.25, -0.10, -0.30, -0.75},
                {-0.70, 0.00, 0.70, 0.00}});
        // Thurisaz doubled under a scythe, with falling drops.
        put(RuneType.CRIMSON_HARVEST, new double[][]{
                {0.00, 0.85, 0.00, -1.00},
                {-0.70, 0.70, -0.30, 1.00, 0.30, 1.00, 0.70, 0.70},
                {0.00, 0.55, 0.60, 0.10, 0.00, -0.35},
                {0.00, 0.10, -0.60, -0.35, 0.00, -0.80},
                {-0.55, 0.45, -0.55, 0.15},
                {0.55, -0.45, 0.55, -0.75}});
        // Ansuz raised as scales of judgment under a halo.
        put(RuneType.RADIANT_JUDGMENT, new double[][]{
                {0.00, -1.00, 0.00, 0.50},
                {0.00, 0.50, 0.45, 0.75, 0.00, 1.00, -0.45, 0.75, 0.00, 0.50},
                {-0.65, 0.10, 0.65, 0.10},
                {-0.75, -0.35, -0.60, 0.10, -0.45, -0.35},
                {0.45, -0.35, 0.60, 0.10, 0.75, -0.35},
                {-0.35, -1.00, 0.35, -1.00}});
        // A collapsing diamond: two chains around the axis, the horizon marked.
        put(RuneType.SINGULARITY, new double[][]{
                {0.00, 1.00, 0.70, 0.00, 0.00, -1.00, -0.70, 0.00, 0.00, 1.00},
                {-0.35, 0.65, 0.35, 0.00, -0.35, -0.65},
                {0.35, 0.65, -0.35, 0.00, 0.35, -0.65},
                {0.00, 1.00, 0.00, -1.00},
                {-0.70, 0.00, -0.45, 0.00},
                {0.45, 0.00, 0.70, 0.00}});
        // Algiz above, its mirror below, a wave between.
        put(RuneType.SOUL_WAVE, new double[][]{
                {0.00, 1.00, 0.00, -1.00},
                {-0.60, 1.00, -0.60, 0.60, 0.00, 0.25},
                {0.60, 1.00, 0.60, 0.60, 0.00, 0.25},
                {-0.60, -1.00, -0.60, -0.60, 0.00, -0.25},
                {0.60, -1.00, 0.60, -0.60, 0.00, -0.25},
                {-0.75, -0.05, -0.35, 0.12, 0.35, -0.12, 0.75, 0.05}});
        for (RuneType type : RuneType.values()) {
            if (!GLYPHS.containsKey(type)) throw new IllegalStateException("Rune " + type + " has no glyph");
        }
    }

    private RuneGlyphs() {}

    private static void put(RuneType type, double[][] strokes) {
        GLYPHS.put(type, strokes);
    }

    /** The glyph of one rune. */
    public static double[][] strokes(RuneType type) {
        return GLYPHS.get(type);
    }

    /** The family's root letter: the glyph of its first rune (used by family-wide decorations). */
    public static double[][] strokes(RuneFamily family) {
        for (RuneType type : RuneType.values()) if (type.family() == family) return GLYPHS.get(type);
        return GLYPHS.get(RuneType.INFERNO_SLASH);
    }

    /** Total length of the glyph in box units, scaled by the given half extents. */
    public static double length(RuneType type, double halfWidth, double halfHeight) {
        double total = 0.0;
        for (double[] stroke : strokes(type)) {
            for (int i = 0; i + 3 < stroke.length; i += 2) {
                double dx = (stroke[i + 2] - stroke[i]) * halfWidth;
                double dy = (stroke[i + 3] - stroke[i + 1]) * halfHeight;
                total += Math.sqrt(dx * dx + dy * dy);
            }
        }
        return total;
    }

    /**
     * Size of the glyph in the tracing minigame relative to the simplest ones: busy glyphs are drawn
     * larger so their strokes stay apart. Between 1.0 and 1.45.
     */
    public static double traceScale(RuneType type) {
        return Math.max(1.0, Math.min(1.45, Math.sqrt(length(type, 1.0, 1.0) / REFERENCE_LENGTH)));
    }

    /**
     * Stroke thickness factor for small drawings (blade, Rune Table): busy glyphs get thinner lines so
     * they do not blur together. Between 0.62 and 1.0.
     */
    public static double lineScale(RuneType type) {
        return Math.max(0.62, Math.min(1.0, Math.sqrt(REFERENCE_LENGTH / length(type, 1.0, 1.0))));
    }
}
