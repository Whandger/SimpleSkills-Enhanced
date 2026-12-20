package com.github.ob_yekt.simpleskills.imbuement;

import java.util.Locale;
import net.minecraft.ChatFormatting;

/**
 * How well a rune was traced at the Rune Table. A failed attempt is not a quality: nothing is engraved and
 * nothing is spent. Runes engraved before qualities existed count as {@link #STABLE}.
 */
public enum EngravingQuality {
    /** Engraved, but shaky: a small cooldown penalty. */
    UNSTABLE(ChatFormatting.YELLOW),
    /** The normal result. */
    STABLE(ChatFormatting.WHITE),
    /** Clean, precise tracing: a small cooldown bonus. */
    PERFECT(ChatFormatting.GOLD);

    private final ChatFormatting chatColor;

    EngravingQuality(ChatFormatting chatColor) {
        this.chatColor = chatColor;
    }

    public ChatFormatting chatColor() { return chatColor; }

    public String id() { return name().toLowerCase(Locale.ROOT); }

    public String translationKey() { return "engraving_quality.simpleskills." + id(); }

    public static EngravingQuality byId(String id) {
        if (id == null || id.isEmpty()) return null;
        for (EngravingQuality value : values()) if (value.id().equalsIgnoreCase(id)) return value;
        return null;
    }

    /** Network code: 1 + ordinal, so 0 never means a quality. */
    public int code() { return ordinal() + 1; }

    public static EngravingQuality byCode(int code) {
        EngravingQuality[] values = values();
        return code >= 1 && code <= values.length ? values[code - 1] : null;
    }
}
