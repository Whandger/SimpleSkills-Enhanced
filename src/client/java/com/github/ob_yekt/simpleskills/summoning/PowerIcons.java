package com.github.ob_yekt.simpleskills.summoning;

import com.github.ob_yekt.simpleskills.prayer.PrayerAbility;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;

/** Wild-creature power icons (from the mob health bar atlas) and their tooltips, shared by the summoning screens. */
final class PowerIcons {
    private PowerIcons() {}

    static void draw(GuiGraphicsExtractor g, WildMobPower power, int x, int y, int size) {
        int index = power.ordinal();
        g.blit(RenderPipelines.GUI_TEXTURED, MobHealthBarRenderer.ATLAS, x, y,
                (index % MobHealthBarRenderer.ICONS_PER_ROW) * MobHealthBarRenderer.ICON_PX,
                MobHealthBarRenderer.ICON_TOP + (index / MobHealthBarRenderer.ICONS_PER_ROW) * MobHealthBarRenderer.ICON_PX,
                size, size, MobHealthBarRenderer.ICON_PX, MobHealthBarRenderer.ICON_PX, 512, 512);
    }

    /** Name, wrapped description and, for Magic, the spell the creature casts. */
    static void tooltip(List<Component> out, Font font, WildMobPower power, int spell) {
        String key = "summoning.simpleskills.power." + power.name().toLowerCase(Locale.ROOT);
        out.add(Component.translatable(key).withStyle(ChatFormatting.GOLD));
        for (var line : font.getSplitter().splitLines(Component.translatable(key + ".desc"), 170, Style.EMPTY)) {
            out.add(Component.literal(line.getString()).withStyle(ChatFormatting.GRAY));
        }
        Component spellName = spellName(power, spell);
        if (spellName != null) {
            out.add(Component.translatable("summoning.simpleskills.replace.spell", spellName)
                    .withStyle(ChatFormatting.LIGHT_PURPLE));
        }
    }

    /** The spell a Magic creature casts, or null when the power is not Magic or the spell is unknown. */
    static Component spellName(WildMobPower power, int spell) {
        PrayerAbility[] all = PrayerAbility.values();
        if (power != WildMobPower.MAGIC || spell < 0 || spell >= all.length) return null;
        return Component.translatable(all[spell].translationKey());
    }
}
