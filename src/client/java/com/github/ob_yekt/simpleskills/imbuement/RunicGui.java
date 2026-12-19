package com.github.ob_yekt.simpleskills.imbuement;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Small 2D drawing helpers for the Rune Table and the tracing minigame. */
final class RunicGui {
    /** Blade of a vanilla-shaped sword sprite, in texels: from the hilt to the tip. */
    static final double BLADE_START_X = 5.4;
    static final double BLADE_START_Y = 10.6;
    static final double BLADE_TIP_X = 15.0;
    static final double BLADE_TIP_Y = 0.9;

    private RunicGui() {}

    static double bladeX(double along) {
        return BLADE_START_X + (BLADE_TIP_X - BLADE_START_X) * along;
    }

    static double bladeY(double along) {
        return BLADE_START_Y + (BLADE_TIP_Y - BLADE_START_Y) * along;
    }

    static int argb(int rgb, float alpha) {
        int a = Math.max(0, Math.min(255, Math.round(alpha * 255.0F)));
        return (a << 24) | (rgb & 0xFFFFFF);
    }

    static int mix(int a, int b, double t) {
        double k = Math.max(0.0, Math.min(1.0, t));
        int r = (int) Math.round(((a >> 16) & 0xFF) + ((((b >> 16) & 0xFF) - ((a >> 16) & 0xFF)) * k));
        int g = (int) Math.round(((a >> 8) & 0xFF) + ((((b >> 8) & 0xFF) - ((a >> 8) & 0xFF)) * k));
        int bl = (int) Math.round((a & 0xFF) + (((b & 0xFF) - (a & 0xFF)) * k));
        return (r << 16) | (g << 8) | bl;
    }

    /** Thick line made of small squares. */
    static void line(GuiGraphicsExtractor g, double x0, double y0, double x1, double y1, double thickness, int argb) {
        double dx = x1 - x0;
        double dy = y1 - y0;
        double len = Math.sqrt(dx * dx + dy * dy);
        int steps = Math.max(1, (int) Math.ceil(len / Math.max(0.75, thickness * 0.5)));
        int half = (int) Math.max(0, Math.floor(thickness / 2.0));
        int size = Math.max(1, (int) Math.round(thickness));
        for (int i = 0; i <= steps; i++) {
            double t = i / (double) steps;
            int x = (int) Math.round(x0 + dx * t) - half;
            int y = (int) Math.round(y0 + dy * t) - half;
            g.fill(x, y, x + size, y + size, argb);
        }
    }

    /** Glow line: wide translucent halo, coloured stroke and a hot core. */
    static void glowLine(GuiGraphicsExtractor g, double x0, double y0, double x1, double y1, double thickness,
                         int rgb, float alpha) {
        line(g, x0, y0, x1, y1, thickness * 2.6, argb(rgb, alpha * 0.18F));
        line(g, x0, y0, x1, y1, thickness, argb(rgb, alpha));
        line(g, x0, y0, x1, y1, Math.max(1.0, thickness * 0.4), argb(mix(rgb, 0xFFFFFF, 0.75), alpha));
    }

    /**
     * Draws a glyph with its x axis along (ax, ay) and its y axis along (bx, by), both unit vectors in
     * screen space; {@code hx}/{@code hy} are the half sizes in pixels.
     */
    static void glyph(GuiGraphicsExtractor g, RuneFamily family, double cx, double cy, double ax, double ay,
                      double bx, double by, double hx, double hy, double thickness, int rgb, float alpha, boolean hot) {
        for (double[] stroke : RuneGlyphs.strokes(family)) {
            for (int i = 0; i + 3 < stroke.length; i += 2) {
                double x0 = cx + ax * stroke[i] * hx + bx * stroke[i + 1] * hy;
                double y0 = cy + ay * stroke[i] * hx + by * stroke[i + 1] * hy;
                double x1 = cx + ax * stroke[i + 2] * hx + bx * stroke[i + 3] * hy;
                double y1 = cy + ay * stroke[i + 2] * hx + by * stroke[i + 3] * hy;
                if (hot) {
                    glowLine(g, x0, y0, x1, y1, thickness, rgb, alpha);
                } else {
                    line(g, x0, y0, x1, y1, thickness, argb(rgb, alpha));
                }
            }
        }
    }

    static void frame(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int argb) {
        g.fill(x0, y0, x1, y0 + 1, argb);
        g.fill(x0, y1 - 1, x1, y1, argb);
        g.fill(x0, y0, x0 + 1, y1, argb);
        g.fill(x1 - 1, y0, x1, y1, argb);
    }
}
