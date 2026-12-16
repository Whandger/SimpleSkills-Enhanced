package com.github.ob_yekt.simpleskills.summoning;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

/**
 * Shared look of the summoning screens: the Rune Legacy frame (layered border, corner gems, dark panels)
 * recoloured in the shadow palette (violet frame, gold accents for titles and highlights).
 */
final class ShadowUi {
    static final int FRAME_OUTER = 0xCC07050C;
    static final int VIOLET_DARK = 0xFF3B2163;
    static final int VIOLET = 0xFF8A5CD6;
    static final int VIOLET_BRIGHT = 0xFFC79BFF;
    static final int GOLD = 0xFFE3C26B;
    static final int GOLD_DARK = 0xFF7A6230;
    static final int FRAME_BG = 0xF0120C1C;
    static final int PANEL_BG = 0xF0181026;
    static final int CARD_BG = 0xFF1E1430;
    static final int CARD_HOVER = 0xFF2A1C44;
    static final int CARD_SELECTED = 0xFF35205A;
    static final int TEXT = 0xFFE9E2F5;
    static final int MUTED = 0xFF9C90B3;
    static final int GOOD = 0xFF7CE38E;
    static final int BAD = 0xFFFF6A6A;
    static final int BAR_BG = 0xFF0C0814;

    // Concept palette (text over the baked stone art)
    static final int TITLE = 0xFFF1E8FF;
    static final int HEADER = 0xFFC79BFF;
    static final int LABEL = 0xFFB9AECF;
    static final int VALUE = 0xFFF4EEFF;
    static final int INK = 0xFF3B2414;
    static final int INK_GOOD = 0xFF1F6B2E;
    static final int INK_BAD = 0xFF8E1B1B;

    static final Identifier GRIMOIRE_BG = Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "textures/gui/summoning/grimoire_bg.png");
    static final Identifier EXTRACTION_BG = Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "textures/gui/summoning/extraction_bg.png");
    static final Identifier MAGIC_CIRCLE = Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "textures/gui/summoning/magic_circle.png");
    private static final int CIRCLE_FRAMES = 12;

    private ShadowUi() {}

    // ---------------------------------------------------------------- art

    static Identifier spriteId(String name) {
        return Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "summoning/" + name);
    }

    /** A GUI-atlas sprite of the summoning set (nine-sliced when its .mcmeta says so). */
    static void sprite(GuiGraphicsExtractor g, String name, int x, int y, int w, int h) {
        g.blitSprite(RenderPipelines.GUI_TEXTURED, spriteId(name), x, y, w, h);
    }

    static void sprite(GuiGraphicsExtractor g, String name, int x, int y, int w, int h, int argb) {
        g.blitSprite(RenderPipelines.GUI_TEXTURED, spriteId(name), x, y, w, h, argb);
    }

    /** Baked 2x screen art drawn at 1 GUI pixel per 2 texels, at the local origin. */
    static void background(GuiGraphicsExtractor g, Identifier texture, int w, int h) {
        g.blit(RenderPipelines.GUI_TEXTURED, texture, 0, 0, 0.0F, 0.0F, w, h, w * 2, h * 2, w * 2, h * 2);
    }

    /** The rotating floor circle (12-frame sheet of 240x64 texels). */
    static void magicCircle(GuiGraphicsExtractor g, int x, int y, int w, int h, float ticks, int argb) {
        int frame = Math.floorMod((int) (ticks / 2.0F), CIRCLE_FRAMES);
        g.blit(RenderPipelines.GUI_TEXTURED, MAGIC_CIRCLE, x, y, 0.0F, frame * 64.0F, w, h, 240, 64, 240, 64 * CIRCLE_FRAMES, argb);
    }

    /** A sprite bar: the fill is drawn full width and clipped, so its pattern never stretches. */
    static void spriteBar(GuiGraphicsExtractor g, String fill, int x, int y, int w, int h, double progress) {
        int filled = (int) Math.round(w * Mth.clamp(progress, 0.0D, 1.0D));
        if (filled <= 0) return;
        g.enableScissor(x, y, x + filled, y + h);
        sprite(g, fill, x, y, w, h);
        g.disableScissor();
    }

    // ---------------------------------------------------------------- text

    /** Largest scale (up to {@code max}) at which {@code text} fits {@code maxWidth}. */
    static float fit(Font font, Component text, int maxWidth, float max) {
        int w = font.width(text);
        return w <= 0 ? max : Math.min(max, maxWidth / (float) w);
    }

    static void text(GuiGraphicsExtractor g, Font font, Component text, float x, float y, float scale, int color, boolean shadow) {
        if (scale == 1.0F && x == (int) x && y == (int) y) {
            g.text(font, text, (int) x, (int) y, color, shadow);
            return;
        }
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);
        g.text(font, text, 0, 0, color, shadow);
        g.pose().popMatrix();
    }

    static void centered(GuiGraphicsExtractor g, Font font, Component text, float cx, float y, float scale, int color, boolean shadow) {
        text(g, font, text, cx - font.width(text) * scale / 2.0F, y, scale, color, shadow);
    }

    static void right(GuiGraphicsExtractor g, Font font, Component text, float rx, float y, float scale, int color, boolean shadow) {
        text(g, font, text, rx - font.width(text) * scale, y, scale, color, shadow);
    }

    /** Centred text scaled down (never up past {@code max}) to fit {@code maxWidth}. */
    static void centeredFit(GuiGraphicsExtractor g, Font font, Component text, float cx, float y, int maxWidth, float max,
                            int color, boolean shadow) {
        float scale = fit(font, text, maxWidth, max);
        float lineH = 8.0F * max;
        centered(g, font, text, cx, y + (lineH - 8.0F * scale) / 2.0F, scale, color, shadow);
    }

    /** Text with a dark outline (and optional glow colour) for titles over busy art. */
    static void outlined(GuiGraphicsExtractor g, Font font, Component text, float x, float y, float scale, int color, int outline) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                if (dx != 0 || dy != 0) g.text(font, text, dx, dy, outline, false);
            }
        }
        g.text(font, text, 0, 0, color, false);
        g.pose().popMatrix();
    }

    static void outlinedCentered(GuiGraphicsExtractor g, Font font, Component text, float cx, float y, float scale, int color, int outline) {
        outlined(g, font, text, cx - font.width(text) * scale / 2.0F, y, scale, color, outline);
    }

    /** Word-wrapped text at any scale; returns the number of lines drawn. */
    static int wrapped(GuiGraphicsExtractor g, Font font, Component text, float x, float y, int width, float scale,
                       int color, boolean shadow, int maxLines) {
        List<FormattedCharSequence> lines = font.split(text, Math.max(1, (int) (width / scale)));
        int count = Math.min(maxLines, lines.size());
        for (int i = 0; i < count; i++) {
            g.pose().pushMatrix();
            g.pose().translate(x, y + i * 9.0F * scale);
            g.pose().scale(scale, scale);
            g.text(font, lines.get(i), 0, 0, color, shadow);
            g.pose().popMatrix();
        }
        return count;
    }

    static List<FormattedText> lines(Font font, Component text, int width) {
        return new ArrayList<>(font.getSplitter().splitLines(text, width, net.minecraft.network.chat.Style.EMPTY));
    }

    /** Thousands separators, US style, as in the concept ("14,850 / 22,000"). */
    static String grouped(long value) {
        return String.format(java.util.Locale.US, "%,d", value);
    }

    static void frame(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        g.fill(x - 4, y - 4, x + w + 4, y + h + 4, FRAME_OUTER);
        g.fill(x - 3, y - 3, x + w + 3, y + h + 3, VIOLET_DARK);
        g.fill(x - 2, y - 2, x + w + 2, y + h + 2, VIOLET);
        g.fill(x, y, x + w, y + h, FRAME_BG);
        g.fill(x + 6, y + 6, x + w - 6, y + h - 6, PANEL_BG);
        int[][] corners = {{x + 3, y + 3}, {x + w - 3, y + 3}, {x + 3, y + h - 3}, {x + w - 3, y + h - 3}};
        for (int[] c : corners) {
            g.fill(c[0] - 2, c[1], c[0] + 3, c[1] + 1, GOLD);
            g.fill(c[0], c[1] - 2, c[0] + 1, c[1] + 3, GOLD);
        }
    }

    static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean highlight) {
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, highlight ? VIOLET : VIOLET_DARK);
        g.fill(x, y, x + w, y + h, CARD_BG);
    }

    static void divider(GuiGraphicsExtractor g, int x0, int x1, int y) {
        g.fill(x0, y, x1, y + 1, VIOLET_DARK);
    }

    /** Rune Legacy button: dark slab with a coloured edge; disabled buttons are greyed out. */
    static void button(GuiGraphicsExtractor g, Font font, Component label, int x, int y, int w, int h,
                       boolean hovered, boolean enabled, int accent) {
        int edge = !enabled ? 0xFF3A3346 : hovered ? accent : darken(accent);
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, edge);
        g.fill(x, y, x + w, y + h, !enabled ? 0xFF16121D : hovered ? CARD_HOVER : CARD_BG);
        g.fill(x, y, x + w, y + 1, enabled ? accent & 0x60FFFFFF : 0x20FFFFFF);
        g.centeredText(font, label, x + w / 2, y + (h - 8) / 2, enabled ? (hovered ? 0xFFFFFFFF : TEXT) : 0xFF6A6178);
    }

    static void bar(GuiGraphicsExtractor g, int x, int y, int w, int h, double progress, int color) {
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, VIOLET_DARK);
        g.fill(x, y, x + w, y + h, BAR_BG);
        int filled = (int) Math.round(w * Mth.clamp(progress, 0.0D, 1.0D));
        if (filled > 0) {
            g.fill(x, y, x + filled, y + h, color);
            g.fill(x, y, x + filled, y + 1, 0x40FFFFFF);
        }
    }

    /** A small diamond "orb" used for attempt counters and lock icons. */
    static void orb(GuiGraphicsExtractor g, int cx, int cy, int r, int color) {
        for (int dy = -r; dy <= r; dy++) {
            int half = r - Math.abs(dy);
            g.fill(cx - half, cy + dy, cx + half + 1, cy + dy + 1, color);
        }
    }

    static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    static int darken(int argb) {
        int r = ((argb >> 16) & 0xFF) / 2;
        int gr = ((argb >> 8) & 0xFF) / 2;
        int b = (argb & 0xFF) / 2;
        return (argb & 0xFF000000) | (r << 16) | (gr << 8) | b;
    }

    static String percent(double chance) {
        return String.format(java.util.Locale.ROOT, "%.1f%%", chance * 100.0D);
    }

    static String signedPercent(double chance) {
        return (chance >= 0 ? "+" : "") + String.format(java.util.Locale.ROOT, "%.1f%%", chance * 100.0D);
    }

    static Component mobName(String mobId) {
        var type = ShadowPreview.type(mobId);
        return type == null ? Component.literal(mobId) : type.getDescription();
    }

    static String str(JsonObject o, String key, String def) {
        JsonElement e = o.get(key);
        return e == null || e.isJsonNull() ? def : e.getAsString();
    }

    static int i(JsonObject o, String key, int def) {
        JsonElement e = o.get(key);
        return e == null || e.isJsonNull() ? def : e.getAsInt();
    }

    static double d(JsonObject o, String key, double def) {
        JsonElement e = o.get(key);
        return e == null || e.isJsonNull() ? def : e.getAsDouble();
    }

    static boolean b(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e != null && !e.isJsonNull() && e.getAsBoolean();
    }

    static String fmt(double v) {
        return v == Math.rint(v) ? Integer.toString((int) v) : String.format(java.util.Locale.ROOT, "%.1f", v);
    }
}
