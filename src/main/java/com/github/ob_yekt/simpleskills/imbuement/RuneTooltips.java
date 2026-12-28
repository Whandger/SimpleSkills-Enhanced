package com.github.ob_yekt.simpleskills.imbuement;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * Rune lines for item tooltips, shared by the rune items and the engraved swords so both read the same.
 * Long texts are wrapped so a tooltip never runs off the screen.
 */
public final class RuneTooltips {
    /** About the width of a vanilla tooltip line before it starts to feel wide. */
    public static final int WRAP = 42;

    private RuneTooltips() {}

    /** Ability name of a rune, e.g. "Flameburst" (the rune item is "Fire Rune: Flameburst"). */
    public static Component abilityName(RuneType type) {
        return Component.translatable("rune_ability.simpleskills." + type.id());
    }

    public static Component rarity(RuneType type) {
        return Component.translatable("rune_rarity.simpleskills." + type.rarity().id()).withStyle(type.rarity().chatColor());
    }

    public static Component family(RuneType type) {
        return Component.translatable("rune_family.simpleskills." + type.family().id())
                .withStyle(style -> style.withColor(type.family().color()));
    }

    public static Component complexity(RuneComplexity complexity) {
        return Component.translatable(complexity.translationKey()).withStyle(complexity.chatColor());
    }

    public static Component quality(EngravingQuality quality) {
        return Component.translatable(quality.translationKey()).withStyle(quality.chatColor());
    }

    /** The equipment kinds as one list, e.g. "Swords". */
    public static Component equipment(List<RuneEquipment> kinds) {
        MutableComponent list = Component.empty();
        for (int i = 0; i < kinds.size(); i++) {
            if (i > 0) list.append(Component.literal(", "));
            list.append(Component.translatable(kinds.get(i).translationKey()));
        }
        if (kinds.isEmpty()) list.append(Component.translatable("rune_equipment.simpleskills.none"));
        return list;
    }

    public static String seconds(double seconds) {
        double rounded = Math.round(seconds * 10.0) / 10.0;
        return rounded == Math.floor(rounded) ? Integer.toString((int) rounded)
                : String.format(java.util.Locale.ROOT, "%.1f", rounded);
    }

    /** Adds {@code label: text}, wrapping the text onto indented lines when it is long. */
    public static void labelled(Consumer<Component> out, String labelKey, String text, ChatFormatting labelColor,
                                ChatFormatting textColor, int width) {
        String label = Component.translatable(labelKey).getString();
        List<String> lines = wrap(text, Math.max(16, width - label.length() - 2));
        for (int i = 0; i < lines.size(); i++) {
            if (i == 0) {
                out.accept(Component.literal(label + ": ").withStyle(labelColor)
                        .append(Component.literal(lines.get(i)).withStyle(textColor)));
            } else {
                out.accept(Component.literal("  " + lines.get(i)).withStyle(textColor));
            }
        }
    }

    /** Splits text at spaces into lines of at most {@code width} characters (a longer word keeps its line). */
    public static List<String> wrap(String text, int width) {
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.trim().split("\\s+")) {
            if (word.isEmpty()) continue;
            if (line.length() > 0 && line.length() + 1 + word.length() > width) {
                lines.add(line.toString());
                line.setLength(0);
            }
            if (line.length() > 0) line.append(' ');
            line.append(word);
        }
        if (line.length() > 0) lines.add(line.toString());
        if (lines.isEmpty()) lines.add("");
        return lines;
    }
}
