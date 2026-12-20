package com.github.ob_yekt.simpleskills.imbuement;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/** Small 2D drawing helpers for the Rune Table and the tracing minigame. */
final class RunicGui {
    /** Blade of a vanilla-shaped sword sprite, in texels: from the hilt to the tip. */
    static final double BLADE_START_X = 7.2;
    static final double BLADE_START_Y = 8.8;
    static final double BLADE_TIP_X = 15.3;
    static final double BLADE_TIP_Y = 0.7;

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
    static void glyph(GuiGraphicsExtractor g, RuneType type, double cx, double cy, double ax, double ay,
                      double bx, double by, double hx, double hy, double thickness, int rgb, float alpha, boolean hot) {
        for (double[] stroke : RuneGlyphs.strokes(type)) {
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

    /**
     * Neon rune as in the reference: a dark rim so the letter reads on any blade, then either light grey
     * (inactive) or a wide coloured bloom, the coloured stroke and a white-hot core (active).
     */
    static void neonGlyph(GuiGraphicsExtractor g, RuneType type, double cx, double cy, double ax, double ay,
                          double bx, double by, double hx, double hy, double thickness, boolean active, float pulse) {
        int rgb = type.family().color();
        // Busy glyphs get thinner strokes so they stay readable at this size.
        thickness *= RuneGlyphs.lineScale(type);
        // A soft shadow keeps the letter readable on light blades such as diamond, then the glow around it.
        glyph(g, type, cx, cy, ax, ay, bx, by, hx, hy, thickness + 2.0, 0x101014, active ? 0.35F : 0.5F, false);
        if (active) {
            glyph(g, type, cx, cy, ax, ay, bx, by, hx, hy, thickness * 4.5, rgb, 0.12F * pulse, false);
            glyph(g, type, cx, cy, ax, ay, bx, by, hx, hy, thickness * 2.6, rgb, 0.30F * pulse, false);
        }
        if (active) {
            glyph(g, type, cx, cy, ax, ay, bx, by, hx, hy, thickness, rgb, 1.0F, false);
            glyph(g, type, cx, cy, ax, ay, bx, by, hx, hy, Math.max(1.0, thickness * 0.5), mix(rgb, 0xFFFFFF, 0.22), 1.0F, false);
        } else {
            glyph(g, type, cx, cy, ax, ay, bx, by, hx, hy, thickness, 0xBDBDC4, 1.0F, false);
            glyph(g, type, cx, cy, ax, ay, bx, by, hx, hy, Math.max(1.0, thickness * 0.4), 0xE2E2E6, 0.7F, false);
        }
    }

    static void frame(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int argb) {
        g.fill(x0, y0, x1, y0 + 1, argb);
        g.fill(x0, y1 - 1, x1, y1, argb);
        g.fill(x0, y0, x0 + 1, y1, argb);
        g.fill(x1 - 1, y0, x1, y1, argb);
    }

    static final Identifier STONE = Identifier.withDefaultNamespace("textures/block/polished_blackstone_bricks.png");
    static final Identifier STAGE_STONE = Identifier.withDefaultNamespace("textures/block/deepslate_tiles.png");
    static final int GOLD = 0xFFE9CF7A;
    static final int GOLD_DARK = 0xFF7A5A22;

    /** Tiles a vanilla block texture over a rectangle at 2 screen pixels per texel, then darkens it. */
    static void stone(GuiGraphicsExtractor g, Identifier texture, int x0, int y0, int x1, int y1, int darken) {
        g.enableScissor(x0, y0, x1, y1);
        for (int y = y0; y < y1; y += 32) {
            for (int x = x0; x < x1; x += 32) {
                g.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, 0.0F, 0.0F, 32, 32, 16, 16, 16, 16);
            }
        }
        g.disableScissor();
        if (darken != 0) g.fill(x0, y0, x1, y1, darken);
    }

    /** Gold rivet with a highlight. */
    static void rivet(GuiGraphicsExtractor g, int cx, int cy) {
        g.fill(cx - 3, cy - 3, cx + 4, cy + 4, 0xFF2A2013);
        g.fill(cx - 2, cy - 2, cx + 3, cy + 3, 0xFFB8892F);
        g.fill(cx - 1, cy - 1, cx + 2, cy + 2, 0xFFF2D27A);
        g.fill(cx - 1, cy - 1, cx, cy, 0xFFFFF4C8);
    }

    /** Bevelled panel: dark outline, light top-left edge, dark bottom-right edge. */
    static void panel(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int fill) {
        g.fill(x0 - 1, y0 - 1, x1 + 1, y1 + 1, 0xFF0C0A08);
        g.fill(x0, y0, x1, y1, fill);
        g.fill(x0, y0, x1, y0 + 1, 0x30FFFFFF);
        g.fill(x0, y0, x0 + 1, y1, 0x30FFFFFF);
        g.fill(x0, y1 - 1, x1, y1, 0x50000000);
        g.fill(x1 - 1, y0, x1, y1, 0x50000000);
    }

    /** Gold corner brackets around a rectangle. */
    static void brackets(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int len, int argb) {
        g.fill(x0, y0, x0 + len, y0 + 2, argb); g.fill(x0, y0, x0 + 2, y0 + len, argb);
        g.fill(x1 - len, y0, x1, y0 + 2, argb); g.fill(x1 - 2, y0, x1, y0 + len, argb);
        g.fill(x0, y1 - 2, x0 + len, y1, argb); g.fill(x0, y1 - len, x0 + 2, y1, argb);
        g.fill(x1 - len, y1 - 2, x1, y1, argb); g.fill(x1 - 2, y1 - len, x1, y1, argb);
    }

    /** Golden (primary) or stone (secondary) button. */
    static void button(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean primary, boolean hovered, boolean active) {
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xFF0C0A08);
        if (!active) {
            g.fill(x, y, x + w, y + h, 0xFF3A342C);
            return;
        }
        if (primary) {
            for (int i = 0; i < h; i++) {
                int c = mix(hovered ? 0xFFE7A6 : 0xF2CC6A, hovered ? 0xC08A2C : 0x9C6D22, i / (double) h);
                g.fill(x, y + i, x + w, y + i + 1, 0xFF000000 | c);
            }
            g.fill(x + 1, y + 1, x + w - 1, y + 2, 0x80FFFFFF);
        } else {
            for (int i = 0; i < h; i++) {
                int c = mix(hovered ? 0x6A665F : 0x55524C, hovered ? 0x3F3C37 : 0x2F2D29, i / (double) h);
                g.fill(x, y + i, x + w, y + i + 1, 0xFF000000 | c);
            }
            g.fill(x + 1, y + 1, x + w - 1, y + 2, 0x40FFFFFF);
        }
    }

    /** A red button for actions that destroy something (shattering a rune). */
    static void dangerButton(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean hovered, boolean active) {
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xFF0C0A08);
        if (!active) {
            g.fill(x, y, x + w, y + h, 0xFF3A342C);
            return;
        }
        for (int i = 0; i < h; i++) {
            int c = mix(hovered ? 0xE0675A : 0xB8433A, hovered ? 0x8E2A22 : 0x6E1F19, i / (double) h);
            g.fill(x, y + i, x + w, y + i + 1, 0xFF000000 | c);
        }
        g.fill(x + 1, y + 1, x + w - 1, y + 2, 0x50FFFFFF);
    }

    private static double frac(double v) {
        return v - Math.floor(v);
    }

    private static double hash(int i, int salt) {
        double s = Math.sin(i * 127.1 + salt * 311.7) * 43758.5453;
        return s - Math.floor(s);
    }

    /** The element's life around a lit letter drawn on screen (embers, snow, sparks, leaves, rays...). */
    static void elementLife(GuiGraphicsExtractor g, RuneFamily family, double cx, double cy, double size, double time) {
        int rgb = family.color();
        switch (family) {
            case FIRE -> {
                for (int i = 0; i < 8; i++) {
                    double life = frac(time * (0.8 + hash(i, 1) * 0.5) + hash(i, 2));
                    double x = cx + (hash(i, 3) - 0.5) * size * 1.2 + Math.sin(time * 4 + i) * 1.5;
                    double y = cy - size * 0.3 - life * size * 2.2;
                    int c = mix(0xF9D544, 0xD57134, life);
                    int sz = life < 0.5 ? 2 : 1;
                    g.fill((int) x, (int) y, (int) x + sz, (int) y + sz, argb(c, (float) (1.0 - life)));
                }
                for (int k = 0; k < 3; k++) {
                    double f = 0.6 + 0.4 * Math.sin(time * 9 + k * 2);
                    int fx = (int) (cx - size * 0.4 + k * size * 0.4);
                    int h = (int) (size * 0.6 * f);
                    g.fill(fx, (int) (cy - size * 0.2) - h, fx + 2, (int) (cy - size * 0.2), argb(0xF5741C, 0.55F));
                    g.fill(fx, (int) (cy - size * 0.2) - h / 2, fx + 2, (int) (cy - size * 0.2), argb(0xFACA4F, 0.7F));
                }
            }
            case FROST -> {
                for (int i = 0; i < 5; i++) {
                    double life = frac(time * (0.3 + hash(i, 4) * 0.2) + hash(i, 5));
                    double ang = hash(i, 6) * Math.PI * 2 + time * 0.6;
                    double r = size * (0.9 + life * 0.8);
                    int x = (int) (cx + Math.cos(ang) * r);
                    int y = (int) (cy + Math.sin(ang) * r);
                    float a = (float) Math.sin(life * Math.PI);
                    g.fill(x - 2, y, x + 3, y + 1, argb(0xC5FCFB, a));
                    g.fill(x, y - 2, x + 1, y + 3, argb(0xC5FCFB, a));
                    g.fill(x - 1, y - 1, x + 2, y + 2, argb(0x9BC6CE, a * 0.6F));
                }
            }
            case LIGHTNING -> {
                long tick = (long) Math.floor(time * 12.0);
                for (int arc = 0; arc < 3; arc++) {
                    int seed = (int) (tick * 7 + arc * 131);
                    double ang = hash(seed, 7) * Math.PI * 2;
                    double px = cx + Math.cos(ang) * size * 0.4;
                    double py = cy + Math.sin(ang) * size * 0.4;
                    double reach = size * (1.0 + hash(seed, 8));
                    for (int s = 1; s <= 4; s++) {
                        double t = s / 4.0;
                        double jag = (hash(seed + s, 9) - 0.5) * size * 0.6;
                        double nx = cx + Math.cos(ang) * reach * t - Math.sin(ang) * jag;
                        double ny = cy + Math.sin(ang) * reach * t + Math.cos(ang) * jag;
                        line(g, px, py, nx, ny, 1.0, argb(0xF8FBAF, 0.95F));
                        line(g, px, py, nx, ny, 3.0, argb(0xECE17F, 0.25F));
                        px = nx;
                        py = ny;
                    }
                }
            }
            case NATURE -> {
                for (int i = 0; i < 4; i++) {
                    double ang = time * (0.9 + i * 0.15) + i * Math.PI / 2;
                    double r = size * (1.2 + 0.3 * Math.sin(time * 1.3 + i));
                    int x = (int) (cx + Math.cos(ang) * r);
                    int y = (int) (cy + Math.sin(ang) * r * 0.8);
                    g.fill(x - 2, y - 1, x + 2, y + 1, 0xF072AA65);
                    g.fill(x - 1, y - 2, x + 1, y + 2, 0xF072AA65);
                    g.fill(x - 1, y - 1, x, y, 0xFFB3F8A7);
                }
            }
            case DIVINE -> {
                for (int i = 0; i < 8; i++) {
                    double ang = time * 0.35 + i * Math.PI / 4;
                    double len = size * (1.8 + 0.5 * Math.sin(time * 1.7 + i));
                    line(g, cx + Math.cos(ang) * size * 0.5, cy + Math.sin(ang) * size * 0.5,
                            cx + Math.cos(ang) * len, cy + Math.sin(ang) * len, 1.0, argb(0xE0D08A, 0.35F));
                }
            }
            default -> {
                for (int i = 0; i < 4; i++) {
                    double ang = time * 1.6 + i * Math.PI / 2;
                    int x = (int) (cx + Math.cos(ang) * size * 1.2);
                    int y = (int) (cy + Math.sin(ang) * size * 1.2);
                    g.fill(x - 1, y - 1, x + 2, y + 2, argb(mix(rgb, 0xFFFFFF, 0.4), 0.9F));
                }
            }
        }
    }
}
