package com.github.ob_yekt.simpleskills.imbuement;

import java.util.Locale;
import net.minecraft.ChatFormatting;

/**
 * How elaborate a rune's drawing is. Harder runes give a tighter tracing window and lose stability faster
 * on small slips; Smithing widens the window and softens the slips, but never shortens the drawing.
 * The tuning below is the default; {@link RunicConfig} can override it per category.
 */
public enum RuneComplexity {
    /** Short paths, basic shapes, few turns. */
    SIMPLE(ChatFormatting.GREEN, 1.00, 0.85),
    /** Longer paths, more turns, extra connected segments. */
    INTERMEDIATE(ChatFormatting.YELLOW, 0.92, 1.00),
    /** Several connected paths and crossings, more precision. */
    ADVANCED(ChatFormatting.GOLD, 0.84, 1.15),
    /** Highly elaborate symbols with many segments and turns. */
    MASTERWORK(ChatFormatting.LIGHT_PURPLE, 0.76, 1.30);

    private final ChatFormatting chatColor;
    private final double defaultTolerance;
    private final double defaultStabilityLoss;

    RuneComplexity(ChatFormatting chatColor, double defaultTolerance, double defaultStabilityLoss) {
        this.chatColor = chatColor;
        this.defaultTolerance = defaultTolerance;
        this.defaultStabilityLoss = defaultStabilityLoss;
    }

    public ChatFormatting chatColor() { return chatColor; }

    /** Multiplier on the tracing distances (follow, grab, falter) before Smithing. */
    public double defaultTolerance() { return defaultTolerance; }

    /** Multiplier on the stability lost to slips and falters before Smithing. */
    public double defaultStabilityLoss() { return defaultStabilityLoss; }

    public String id() { return name().toLowerCase(Locale.ROOT); }

    public String translationKey() { return "rune_complexity.simpleskills." + id(); }

    public static RuneComplexity byId(String id) {
        if (id == null) return null;
        for (RuneComplexity value : values()) if (value.id().equalsIgnoreCase(id.trim())) return value;
        return null;
    }
}
