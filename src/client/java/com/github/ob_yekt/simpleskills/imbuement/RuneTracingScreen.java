package com.github.ob_yekt.simpleskills.imbuement;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;

/**
 * The engraving minigame: the blade is shown up close and the rune appears as a dotted path of light.
 * Hold the left button on the glowing point and follow each line with the wand. Straying too far makes the
 * magic falter and costs stability; at zero the rune comes apart and nothing is spent. When every line is
 * traced, the rune flares and the engraving request goes to the server with the quality of the tracing.
 *
 * <p>Every rune has its own drawing, and elaborate runes give a tighter window. Smithing widens the window,
 * softens small slips and helps win back stability lost to them, level by level; it never shortens the
 * drawing, never traces any part of it and never decides the quality, which comes from how the player
 * actually traced: accuracy, falters and the stability left.
 */
public final class RuneTracingScreen extends Screen {
    private static final int CANVAS_W = 340;
    private static final int CANVAS_H = 206;
    private static final float SWORD_SCALE = 30.0F;
    /** Measured on the reference GIF: the rune is about 1.4 texels along the blade and 2.2 across. */
    private static final double GLYPH_HX = 21.0;
    private static final double GLYPH_HY = 33.0;
    private static final double SAMPLE_STEP = 2.0;
    /** Tracing distances for a Simple rune at Smithing 0; complexity and Smithing scale them. */
    private static final double BASE_GRAB_RADIUS = 13.0;
    private static final double BASE_FOLLOW_RADIUS = 13.0;
    private static final double BASE_FALTER_RADIUS = 30.0;
    private static final double LOOKAHEAD = 34.0;
    /** Inside this share of the follow radius the wand counts as on the line. */
    private static final double ON_LINE = 0.45;
    /** Stability lost per pixel traced at the very edge of the window, before complexity and Smithing. */
    private static final double SLIP_DRAIN = 0.0014;
    /** Stability won back per pixel traced cleanly, before Smithing (only what slips took). */
    private static final double RECOVERY = 0.0007;
    /** Stability lost to a real falter, before complexity and Smithing. */
    private static final double FALTER_LOSS = 0.25;

    private static final int GOLD = 0xFFE9CF7A;
    private static final int GOLD_DARK = 0xFF80612A;
    private static final int TEXT = 0xFFF3E8D2;
    private static final int MUTED = 0xFFB7A88D;
    private static final int RED = 0xFFE45A4A;
    /** The magic's own light, gold as in the reference, whatever the rune's element. */
    private static final int MAGIC = 0xFFC83C;
    private static final int MAGIC_HOT = 0xFFF2A8;

    private final RunicImbuementScreen parent;
    private final ItemStack sword;
    private final int swordSlot;
    private final int position;
    private final int runeInvSlot;
    private final RuneType rune;
    private final int color;
    private final RunicTuning tuning;
    private final RuneComplexity complexity;
    private final int smithingLevel;
    private final double grabRadius;
    private final double followRadius;
    private final double falterRadius;
    private final double slipLoss;
    private final double falterLoss;
    private final double recovery;

    /** Accuracy bookkeeping: summed distance from the line (in follow radii) per pixel traced. */
    private double deviationSum;
    private double tracedPixels;
    private double lastX = Double.NaN;
    private double lastY = Double.NaN;
    private double slipDrain;
    private int falters;
    private double accuracy = 1.0;
    private EngravingQuality quality;

    /** Samples of each stroke, in screen pixels relative to the canvas centre: x, y pairs. */
    private final List<double[]> strokes = new ArrayList<>();
    private final List<Double> strokeLengths = new ArrayList<>();
    private double totalLength;

    private int strokeIndex;
    private double progress;
    private boolean tracing;
    private float stability = 1.0F;
    private long finishedAt = -1L;
    private long failedAt = -1L;
    private long falterAt = -1L;
    private long openedAt;
    private boolean sent;

    private final List<double[]> sparks = new ArrayList<>();
    private final Random random = new Random();
    private int left;
    private int top;
    /** Below 1 when the screen is too small for the whole panel: everything is drawn smaller around the centre. */
    private float fit = 1.0F;

    RuneTracingScreen(RunicImbuementScreen parent, ItemStack sword, int swordSlot, int position, int runeInvSlot,
                      RuneType rune) {
        super(Component.translatable("gui.simpleskills.runic.trace.title"));
        this.parent = parent;
        this.sword = sword;
        this.swordSlot = swordSlot;
        this.position = position;
        this.runeInvSlot = runeInvSlot;
        this.rune = rune;
        this.color = rune.family().color();
        this.tuning = RunicTuning.display();
        this.complexity = tuning.complexity(rune);
        this.smithingLevel = RunicClientState.smithingLevel();
        double tolerance = tuning.toleranceScale(rune, smithingLevel);
        this.followRadius = Math.min(LOOKAHEAD * 0.75, BASE_FOLLOW_RADIUS * tolerance);
        this.grabRadius = BASE_GRAB_RADIUS * tolerance;
        this.falterRadius = BASE_FALTER_RADIUS * tolerance;
        this.slipLoss = tuning.slipLossScale(rune, smithingLevel);
        this.falterLoss = FALTER_LOSS * tuning.falterLossScale(rune, smithingLevel);
        this.recovery = tuning.recoveryScale(smithingLevel);
        // Busy glyphs are drawn larger so their strokes stay apart; the path itself is never simplified.
        double glyphScale = RuneGlyphs.traceScale(rune);
        double hx = GLYPH_HX * glyphScale;
        double hy = GLYPH_HY * glyphScale;
        // The glyph lies along the blade: x towards the tip, y across the blade (upper edge).
        double ax = RunicGui.BLADE_TIP_X - RunicGui.BLADE_START_X;
        double ay = RunicGui.BLADE_TIP_Y - RunicGui.BLADE_START_Y;
        double alen = Math.sqrt(ax * ax + ay * ay);
        ax /= alen;
        ay /= alen;
        double bx = ay;
        double by = -ax;
        if (by > 0) { bx = -bx; by = -by; }
        for (double[] stroke : RuneGlyphs.strokes(rune)) {
            List<Double> pts = new ArrayList<>();
            double length = 0.0;
            for (int i = 0; i + 3 < stroke.length; i += 2) {
                double x0 = ax * stroke[i] * hx + bx * stroke[i + 1] * hy;
                double y0 = ay * stroke[i] * hx + by * stroke[i + 1] * hy;
                double x1 = ax * stroke[i + 2] * hx + bx * stroke[i + 3] * hy;
                double y1 = ay * stroke[i + 2] * hx + by * stroke[i + 3] * hy;
                double seg = Math.hypot(x1 - x0, y1 - y0);
                int n = Math.max(1, (int) Math.ceil(seg / SAMPLE_STEP));
                for (int k = (i == 0 ? 0 : 1); k <= n; k++) {
                    double t = k / (double) n;
                    pts.add(x0 + (x1 - x0) * t);
                    pts.add(y0 + (y1 - y0) * t);
                }
                length += seg;
            }
            double[] arr = new double[pts.size()];
            for (int i = 0; i < arr.length; i++) arr[i] = pts.get(i);
            strokes.add(arr);
            strokeLengths.add(length);
            totalLength += length;
        }
    }

    RunicImbuementScreen parent() {
        return parent;
    }

    @Override
    protected void init() {
        left = (width - CANVAS_W) / 2;
        top = (height - CANVAS_H) / 2 - 10;
        // The panel (title row, canvas, progress, hints) is about 301 by 366 pixels.
        fit = Math.min(1.0F, Math.min((height - 6) / 301.0F, (width - 6) / (CANVAS_W + 26.0F)));
        if (openedAt == 0L) {
            openedAt = RunicTime.millis();
            if (ClientPlayNetworking.canSend(RunicActionPayload.TYPE)) {
                ClientPlayNetworking.send(new RunicActionPayload(RunicActionPayload.TABLE_TRACE, swordSlot, position, runeInvSlot));
            }
        }
    }

    /** Screen position to panel position (the panel may be drawn smaller on small screens). */
    private double localX(double x) { return width / 2.0 + (x - width / 2.0) / fit; }
    private double localY(double y) { return height / 2.0 + (y - height / 2.0) / fit; }

    private double cx() { return left + CANVAS_W / 2.0; }
    private double cy() { return top + CANVAS_H / 2.0; }

    // ------------------------------------------------------------------ path helpers

    private int sampleCount(int stroke) {
        return strokes.get(stroke).length / 2;
    }

    private double sampleX(int stroke, int i) { return cx() + strokes.get(stroke)[i * 2]; }
    private double sampleY(int stroke, int i) { return cy() + strokes.get(stroke)[i * 2 + 1]; }

    private int progressIndex() {
        return (int) Math.min(sampleCount(strokeIndex) - 1, Math.round(progress / SAMPLE_STEP));
    }

    private double tracedLength() {
        double done = 0.0;
        for (int i = 0; i < strokeIndex && i < strokeLengths.size(); i++) done += strokeLengths.get(i);
        if (strokeIndex < strokeLengths.size()) done += Math.min(progress, strokeLengths.get(strokeIndex));
        return done;
    }

    private boolean finished() {
        return strokeIndex >= strokes.size();
    }

    // ------------------------------------------------------------------ drawing

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int screenMouseX, int screenMouseY, float partialTick) {
        super.extractBackground(g, screenMouseX, screenMouseY, partialTick);
        int mouseX = (int) Math.round(localX(screenMouseX));
        int mouseY = (int) Math.round(localY(screenMouseY));
        g.pose().pushMatrix();
        g.pose().translate(width / 2.0F, height / 2.0F);
        g.pose().scale(fit, fit);
        g.pose().translate(-width / 2.0F, -height / 2.0F);
        drawPanel(g, mouseX, mouseY);
        g.pose().popMatrix();
    }

    private void drawPanel(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        long now = RunicTime.millis();
        double time = (now - openedAt) / 1000.0;

        // Frame.
        int x0 = left, y0 = top, x1 = left + CANVAS_W, y1 = top + CANVAS_H;
        // Plain grey stone panel, as in the reference GIF.
        g.fill(x0 - 9, y0 - 25, x1 + 9, y1 + 62, 0xFF121110);
        g.fill(x0 - 8, y0 - 26, x1 + 8, y1 + 63, 0xFF121110);
        g.fill(x0 - 8, y0 - 25, x1 + 8, y1 + 62, 0xFF6E6A63);
        g.fill(x0 - 7, y0 - 24, x1 + 7, y1 + 61, 0xFF34312D);
        g.fill(x0 - 7, y0 - 24, x1 + 7, y0 - 23, 0xFF4A4741);
        // How hard this drawing is (left) and how much the player's Smithing helps (right); the title sits
        // between them when there is room for all three.
        Component level = Component.literal("\u25C6 ").append(RuneTooltips.complexity(complexity));
        int bonus = (int) Math.round((tuning.toleranceScale(rune, smithingLevel) / tuning.toleranceScale(rune, 0) - 1.0) * 100.0);
        Component skill = Component.translatable("gui.simpleskills.runic.trace.smithing", smithingLevel, bonus);
        Component title = Component.translatable("gui.simpleskills.runic.trace.title");
        g.text(font, level, x0, y0 - 16, 0xFFE2DED6, false);
        g.text(font, skill, x1 - font.width(skill), y0 - 16, 0xFFB7A88D, false);
        int titleHalf = font.width(title) / 2 + 8;
        if (x0 + font.width(level) <= cx() - titleHalf && cx() + titleHalf <= x1 - font.width(skill)) {
            g.centeredText(font, title, (int) cx(), y0 - 16, 0xFFE2DED6);
        }
        g.fill(x0 - 2, y0 - 2, x1 + 2, y1 + 2, 0xFF55524C);
        g.fill(x0 - 1, y0 - 1, x1 + 1, y1 + 1, 0xFF161513);
        g.fill(x0, y0, x1, y1, 0xFF08090B);

        // Grid on the sword's own pixels, as in the reference.
        double alongGrid = SwordEngravingRenderer.positionAlong(position);
        double originX = cx() - RunicGui.bladeX(alongGrid) * SWORD_SCALE;
        double originY = cy() - RunicGui.bladeY(alongGrid) * SWORD_SCALE;
        int firstX = (int) Math.round(originX - Math.floor((originX - x0) / SWORD_SCALE) * SWORD_SCALE);
        int firstY = (int) Math.round(originY - Math.floor((originY - y0) / SWORD_SCALE) * SWORD_SCALE);
        for (int gx = firstX; gx < x1; gx += (int) SWORD_SCALE) g.fill(gx, y0, gx + 1, y1, 0xFF22252B);
        for (int gy = firstY; gy < y1; gy += (int) SWORD_SCALE) g.fill(x0, gy, x1, gy + 1, 0xFF22252B);

        // The player's own sword, up close (pixel-sharp, as in the inventory), with the chosen place in the middle.
        g.enableScissor(x0, y0, x1, y1);
        g.pose().pushMatrix();
        g.pose().translate((float) cx(), (float) cy());
        g.pose().scale(SWORD_SCALE, SWORD_SCALE);
        double along = SwordEngravingRenderer.positionAlong(position);
        g.pose().translate((float) -RunicGui.bladeX(along), (float) -RunicGui.bladeY(along));
        g.item(sword, 0, 0);
        g.pose().popMatrix();

        drawPath(g, time);
        drawSparks(g, now);
        drawWand(g, mouseX, mouseY, now);
        g.disableScissor();

        drawHud(g, now, time);
    }

    private void drawPath(GuiGraphicsExtractor g, double time) {
        boolean done = finished();
        float flash = done && finishedAt > 0 ? (float) Math.max(0.0, 1.0 - (RunicTime.millis() - finishedAt) / 900.0) : 0.0F;
        for (int s = 0; s < strokes.size(); s++) {
            int n = sampleCount(s);
            boolean complete = done || s < strokeIndex;
            int doneTo = complete ? n - 1 : s == strokeIndex ? progressIndex() : -1;
            // Guide: a dashed double outline of the letter, dark red with a grey centre line.
            boolean current = s == strokeIndex;
            for (int i = 0; i < n; i++) {
                if (i <= doneTo) continue;
                if ((i / 3) % 2 == 1) continue;
                int a = Math.max(0, i - 1);
                int b = Math.min(n - 1, i + 1);
                double tx = sampleX(s, b) - sampleX(s, a);
                double ty = sampleY(s, b) - sampleY(s, a);
                double tl = Math.max(0.001, Math.hypot(tx, ty));
                double nx = -ty / tl * 6.0;
                double ny = tx / tl * 6.0;
                double x = sampleX(s, i);
                double y = sampleY(s, i);
                int edge = current ? 0xE8A84A56 : 0x907A3A42;
                if (i + 1 < n) {
                    double xn = sampleX(s, i + 1), yn = sampleY(s, i + 1);
                    RunicGui.line(g, x + nx, y + ny, xn + nx, yn + ny, 2.0, edge);
                    RunicGui.line(g, x - nx, y - ny, xn - nx, yn - ny, 2.0, edge);
                }
                if ((i / 3) % 4 == 0) g.fill((int) x, (int) y, (int) x + 1, (int) y + 1, current ? 0xB0A8A8A8 : 0x60808080);
            }
            // Close the outline at both ends of the stroke, like the reference.
            for (int end = 0; end < 2 && n > 1; end++) {
                int i = end == 0 ? 0 : n - 1;
                if (i <= doneTo) continue;
                int j = end == 0 ? 1 : n - 2;
                double tx = sampleX(s, i) - sampleX(s, j);
                double ty = sampleY(s, i) - sampleY(s, j);
                double tl = Math.max(0.001, Math.hypot(tx, ty));
                double ex = sampleX(s, i) + tx / tl * 5.0, ey = sampleY(s, i) + ty / tl * 5.0;
                double nx = -ty / tl * 6.0, ny = tx / tl * 6.0;
                int edge = current ? 0xE8A84A56 : 0x907A3A42;
                RunicGui.line(g, sampleX(s, i) + nx, sampleY(s, i) + ny, ex, ey, 2.0, edge);
                RunicGui.line(g, sampleX(s, i) - nx, sampleY(s, i) - ny, ex, ey, 2.0, edge);
            }
            // Traced part: golden magic, white hot in the middle.
            for (int i = 1; i <= doneTo && i < n; i++) {
                float a = 0.9F + 0.1F * (float) Math.sin(time * 6 + i * 0.2);
                double x0 = sampleX(s, i - 1), y0 = sampleY(s, i - 1), x1 = sampleX(s, i), y1 = sampleY(s, i);
                RunicGui.line(g, x0, y0, x1, y1, 16.0 + flash * 10.0, RunicGui.argb(MAGIC, 0.06F * a));
                RunicGui.line(g, x0, y0, x1, y1, 9.0 + flash * 6.0, RunicGui.argb(MAGIC, 0.22F * a));
                RunicGui.glowLine(g, x0, y0, x1, y1, 4.0 + flash * 4.0, RunicGui.mix(MAGIC, 0xFFFFFF, 0.3 + flash * 0.6), a);
            }
            // Nodes at the ends of each stroke.
            for (int end = 0; end < 2; end++) {
                int i = end == 0 ? 0 : n - 1;
                double x = sampleX(s, i);
                double y = sampleY(s, i);
                boolean lit = complete || (s == strokeIndex && end == 0 && doneTo >= 0);
                int c = lit ? RunicGui.argb(MAGIC_HOT, 1.0F) : 0xAAA0322A;
                g.fill((int) x - 3, (int) y - 3, (int) x + 4, (int) y + 4, lit ? RunicGui.argb(MAGIC, 0.4F) : 0x55301010);
                g.fill((int) x - 2, (int) y - 2, (int) x + 3, (int) y + 3, c);
            }
        }
        if (done) {
            drawBurst(g, flash, time);
            return;
        }
        // Where to put the wand next: a pulsing ring and a few running dots showing the direction.
        int idx = progressIndex();
        double px = sampleX(strokeIndex, idx);
        double py = sampleY(strokeIndex, idx);
        double pulse = 6 + 3 * Math.sin(time * 6.0);
        for (int i = 0; i < 24; i++) {
            double a0 = i * Math.PI * 2 / 24;
            double a1 = (i + 1) * Math.PI * 2 / 24;
            RunicGui.line(g, px + Math.cos(a0) * pulse, py + Math.sin(a0) * pulse, px + Math.cos(a1) * pulse,
                    py + Math.sin(a1) * pulse, 1.5, tracing ? RunicGui.argb(MAGIC, 0.9F) : 0xEEFFFFFF);
        }
        int n = sampleCount(strokeIndex);
        double run = (time * 30.0) % 18.0;
        for (int k = 0; k < 3; k++) {
            int i = idx + (int) (run / SAMPLE_STEP) + k * 4;
            if (i >= n) break;
            double x = sampleX(strokeIndex, i);
            double y = sampleY(strokeIndex, i);
            g.fill((int) x - 2, (int) y - 2, (int) x + 2, (int) y + 2, RunicGui.argb(0xFFFFFF, 0.9F - k * 0.25F));
        }
    }

    /** The finish: radial golden rays and a flash from the centre of the rune, as in the reference. */
    private void drawBurst(GuiGraphicsExtractor g, float flash, double time) {
        double age = finishedAt > 0 ? (RunicTime.millis() - finishedAt) / 1000.0 : 1.0;
        float fade = (float) Math.max(0.0, 1.0 - age / 1.1);
        if (fade <= 0.0F) return;
        double cx = cx(), cy = cy();
        double reach = 40 + age * 260;
        for (int i = 0; i < 16; i++) {
            double ang = i * Math.PI / 8 + time * 0.4 + (i % 2) * 0.12;
            double len = reach * (i % 2 == 0 ? 1.0 : 0.65);
            double x1 = cx + Math.cos(ang) * len, y1 = cy + Math.sin(ang) * len;
            RunicGui.line(g, cx, cy, x1, y1, 14.0, RunicGui.argb(MAGIC, 0.10F * fade));
            RunicGui.line(g, cx, cy, x1, y1, 6.0, RunicGui.argb(MAGIC_HOT, 0.22F * fade));
            RunicGui.line(g, cx, cy, x1, y1, 2.0, RunicGui.argb(0xFFFFFF, 0.45F * fade));
        }
        double ring = 10 + age * 160;
        for (int i = 0; i < 48; i++) {
            double a0 = i * Math.PI * 2 / 48, a1 = (i + 1) * Math.PI * 2 / 48;
            RunicGui.line(g, cx + Math.cos(a0) * ring, cy + Math.sin(a0) * ring, cx + Math.cos(a1) * ring,
                    cy + Math.sin(a1) * ring, 2.0, RunicGui.argb(MAGIC_HOT, 0.7F * fade));
        }
        int core = (int) (6 + 30 * flash);
        g.fill((int) cx - core, (int) cy - core, (int) cx + core, (int) cy + core, RunicGui.argb(0xFFFFFF, 0.35F * flash));
        g.fill((int) cx - core / 2, (int) cy - core / 2, (int) cx + core / 2, (int) cy + core / 2, RunicGui.argb(0xFFFFFF, 0.7F * flash));
    }

    private void drawWand(GuiGraphicsExtractor g, int mouseX, int mouseY, long now) {
        if (RunicTime.override >= 0L) {
            // Recording only: screenshots do not include the system cursor, so draw an arrow like it.
            for (int i = 0; i < 11; i++) {
                int w = Math.min(i + 1, 7);
                if (i >= 8) w = 3;
                g.fill(mouseX - 1, mouseY + i - 1, mouseX + w + 1, mouseY + i + 2, 0xFF000000);
            }
            for (int i = 0; i < 11; i++) {
                int w = Math.min(i, 6);
                if (i >= 8) w = 2;
                g.fill(mouseX, mouseY + i, mouseX + w, mouseY + i + 1, 0xFFFFFFFF);
            }
        }
        // The cursor itself is the pen, as in the reference: only a golden glow at its tip while tracing.
        if (!tracing) return;
        float pulse = (float) (0.75 + 0.25 * Math.sin(now / 60.0));
        g.fill(mouseX - 6, mouseY - 6, mouseX + 7, mouseY + 7, RunicGui.argb(MAGIC, 0.18F * pulse));
        g.fill(mouseX - 4, mouseY - 4, mouseX + 5, mouseY + 5, RunicGui.argb(MAGIC, 0.4F * pulse));
        g.fill(mouseX - 2, mouseY - 2, mouseX + 3, mouseY + 3, RunicGui.argb(MAGIC_HOT, 0.9F));
        if (random.nextInt(2) == 0) addSparks(mouseX, mouseY, 1, MAGIC_HOT, 0.7);
    }


    private void drawSparks(GuiGraphicsExtractor g, long now) {
        List<double[]> dead = new ArrayList<>();
        for (double[] s : sparks) {
            double age = (now - s[4]) / 1000.0;
            if (age > s[5]) { dead.add(s); continue; }
            double x = s[0] + s[2] * age * 60;
            double y = s[1] + s[3] * age * 60 + 20 * age * age;
            float a = (float) (1.0 - age / s[5]);
            int c = (int) s[6];
            g.fill((int) x - 1, (int) y - 1, (int) x + 1, (int) y + 1, RunicGui.argb(c, a));
            if (s[5] > 0.65) {
                // Little four-pointed stars, as in the reference.
                g.fill((int) x - 3, (int) y, (int) x + 3, (int) y + 1, RunicGui.argb(c, a * 0.8F));
                g.fill((int) x, (int) y - 3, (int) x + 1, (int) y + 3, RunicGui.argb(c, a * 0.8F));
            }
        }
        sparks.removeAll(dead);
    }

    private void drawHud(GuiGraphicsExtractor g, long now, double time) {
        int x0 = left;
        int y = top + CANVAS_H + 8;
        double pct = finished() ? 1.0 : tracedLength() / Math.max(1.0, totalLength);
        Component label = Component.translatable("gui.simpleskills.runic.trace.progress", (int) Math.round(pct * 100));
        g.text(font, label, x0, y, 0xFFE2DED6, false);
        int barX = x0;
        int barY = y + 12;
        int barW = CANVAS_W;
        if (finished()) {
            // Success, as in the reference: a wide blue bar with moving diagonal stripes and the word on it.
            int barH = 13;
            g.fill(barX - 1, barY - 1, barX + barW + 1, barY + barH + 1, 0xFF1A2A55);
            int shift = (int) ((now / 40) % 12);
            for (int row = 0; row < barH; row++) {
                for (int x = -12; x < barW; x += 12) {
                    int a = Math.max(0, x + shift + row);
                    int b = Math.min(barW, x + shift + row + 6);
                    if (b > a) g.fill(barX + a, barY + row, barX + b, barY + row + 1, 0xFF4A8CFF);
                    int c = Math.max(0, x + shift + row + 6);
                    int d = Math.min(barW, x + shift + row + 12);
                    if (d > c) g.fill(barX + c, barY + row, barX + d, barY + row + 1, 0xFF2F63D8);
                }
            }
            g.fill(barX, barY, barX + barW, barY + 1, 0x70FFFFFF);
            Component done = Component.translatable("gui.simpleskills.runic.trace.success").copy().append(": 100%");
            g.centeredText(font, done, (int) cx(), barY + 3, 0xFFFFFFFF);
        } else {
            // A thin bar that fills from blue to gold while you trace.
            int barH = 5;
            g.fill(barX - 1, barY - 1, barX + barW + 1, barY + barH + 1, 0xFF55524C);
            g.fill(barX, barY, barX + barW, barY + barH, 0xFF1C1B19);
            int filled = (int) Math.round(barW * pct);
            for (int i = 0; i < filled; i++) {
                double t = i / (double) barW;
                int c = t < 0.5 ? RunicGui.mix(0x3E7BFF, 0x4FD6C0, t * 2.0) : RunicGui.mix(0x4FD6C0, 0xFFC040, t * 2.0 - 1.0);
                g.fill(barX + i, barY, barX + i + 1, barY + barH, 0xFF000000 | c);
            }
            if (filled > 0) g.fill(barX + filled - 1, barY - 1, barX + filled + 1, barY + barH + 1, 0xFFFFFFFF);
        }

        // Stability: three rune stones that crack when the magic falters.
        Component stab = Component.translatable("gui.simpleskills.runic.trace.stability");
        int sx = x0 + CANVAS_W - 58 - font.width(stab);
        g.text(font, stab, sx, y, MUTED, false);
        for (int i = 0; i < 4; i++) {
            boolean alive = stability > i * 0.25F + 0.001F;
            int bx = x0 + CANVAS_W - 54 + i * 14;
            g.fill(bx - 1, y - 2, bx + 11, y + 10, 0xFF0A0908);
            g.fill(bx, y - 1, bx + 10, y + 9, alive ? 0xFFB8892F : 0xFF3A3530);
            g.fill(bx + 1, y, bx + 9, y + 8, alive ? 0xFFF2CC6A : 0xFF2A2724);
            if (alive) g.fill(bx + 1, y, bx + 4, y + 2, 0xFFFFF4C8);
        }
        // The exact stability under the stones, so small slips show before a stone cracks.
        int stoneX = x0 + CANVAS_W - 55;
        g.fill(stoneX, y + 11, stoneX + 54, y + 13, 0xFF1C1B19);
        g.fill(stoneX, y + 11, stoneX + (int) Math.round(54 * Math.max(0.0F, stability)), y + 13,
                stability > 0.5F ? 0xFFF2CC6A : stability > 0.25F ? 0xFFE08A3C : 0xFFE45A4A);

        Component hint;
        int hintColor = MUTED;
        if (failedAt > 0) {
            hint = Component.translatable("gui.simpleskills.runic.trace.failed");
            hintColor = RED;
        } else if (finished()) {
            EngravingQuality grade = quality == null ? EngravingQuality.STABLE : quality;
            hint = Component.translatable("gui.simpleskills.runic.trace.quality", RuneTooltips.quality(grade),
                    (int) Math.round(accuracy * 100.0));
            hintColor = 0xFFE2DED6;
        } else if (falterAt > 0 && now - falterAt < 900) {
            hint = Component.translatable("gui.simpleskills.runic.trace.falter");
            hintColor = RED;
        } else {
            hint = Component.translatable(tracing ? "gui.simpleskills.runic.trace.follow" : "gui.simpleskills.runic.trace.hint");
        }
        g.centeredText(font, hint, (int) cx(), barY + 19, hintColor);
        g.centeredText(font, Component.translatable("gui.simpleskills.runic.trace.cancel"), (int) cx(), barY + 31, 0xFF6F6454);
        if (finished() && finishedAt > 0) {
            float f = (float) Math.max(0.0, 1.0 - (now - finishedAt) / 700.0);
            g.fill(left, top, left + CANVAS_W, top + CANVAS_H, RunicGui.argb(RunicGui.mix(MAGIC_HOT, 0xFFFFFF, 0.5), f * 0.45F));
        }
    }

    // ------------------------------------------------------------------ state

    @Override
    public void tick() {
        super.tick();
        tickState(RunicTime.millis());
    }

    private void tickState(long now) {
        if (finishedAt > 0 && !sent && now - finishedAt > 1100) {
            sent = true;
            if (ClientPlayNetworking.canSend(RunicActionPayload.TYPE)) {
                EngravingQuality grade = quality == null ? EngravingQuality.STABLE : quality;
                ClientPlayNetworking.send(new RunicActionPayload(RunicActionPayload.ENGRAVE, grade.code(), position, runeInvSlot));
            }
            Minecraft.getInstance().gui.setScreen(parent);
        }
        if (failedAt > 0 && now - failedAt > 1600) {
            parent.setStatus(RunicImbuementScreen.STATUS_TRACE_FAILED);
            Minecraft.getInstance().gui.setScreen(parent);
        }
    }

    private void addSparks(double x, double y, int count, int rgb, double speed) {
        long now = RunicTime.millis();
        for (int i = 0; i < count && sparks.size() < 220; i++) {
            double ang = random.nextDouble() * Math.PI * 2;
            double v = speed * (0.3 + random.nextDouble());
            sparks.add(new double[]{x, y, Math.cos(ang) * v, Math.sin(ang) * v - 0.4, now,
                    0.35 + random.nextDouble() * 0.5, rgb});
        }
    }

    private void play(net.minecraft.sounds.SoundEvent sound, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
    }

    private void follow(double mx, double my) {
        if (!tracing || finished() || failedAt > 0) return;
        int n = sampleCount(strokeIndex);
        int start = progressIndex();
        int end = Math.min(n - 1, start + (int) (LOOKAHEAD / SAMPLE_STEP));
        double moved = Double.isNaN(lastX) ? 0.0 : Math.min(25.0, Math.hypot(mx - lastX, my - lastY));
        lastX = mx;
        lastY = my;
        // The traced part follows the point of the line nearest to the wand, so the whole stroke has to be
        // drawn: a wider window lets the wand stray further from the line, never skip ahead along it.
        int best = -1;
        double bestDistance = Double.MAX_VALUE;
        double nearest = Double.MAX_VALUE;
        int back = (int) Math.ceil(followRadius / SAMPLE_STEP) + 2;
        for (int i = Math.max(0, start - back); i <= end; i++) {
            double d = Math.hypot(mx - sampleX(strokeIndex, i), my - sampleY(strokeIndex, i));
            nearest = Math.min(nearest, d);
            if (i >= start && d <= followRadius && d < bestDistance) {
                bestDistance = d;
                best = i;
            }
        }
        judge(nearest, moved, mx, my);
        if (failedAt > 0) return;
        if (best > start) {
            int before = start;
            progress = best * SAMPLE_STEP;
            for (int i = before + 1; i <= best; i += 2) {
                addSparks(sampleX(strokeIndex, i), sampleY(strokeIndex, i), 1, MAGIC_HOT, 0.9);
            }
            if (best >= n - 1) completeStroke();
            return;
        }
        double away = Math.hypot(mx - sampleX(strokeIndex, start), my - sampleY(strokeIndex, start));
        if (away > falterRadius && nearest > followRadius * 1.6) falter(mx, my);
    }

    /**
     * Accuracy and small slips: how far the wand is from the line, weighted by how far it moved. Drifting
     * towards the edge of the window drains a little stability; tracing cleanly again wins back what the
     * slips took (never what a falter took).
     */
    private void judge(double distance, double moved, double mx, double my) {
        if (moved <= 0.0) return;
        deviationSum += Math.min(distance, followRadius * 1.5) / followRadius * moved;
        tracedPixels += moved;
        double onLine = followRadius * ON_LINE;
        if (distance > onLine) {
            double severity = Math.min(1.5, (distance - onLine) / Math.max(1.0, followRadius - onLine));
            float drain = (float) (SLIP_DRAIN * moved * severity * slipLoss);
            stability = Math.max(0.0F, stability - drain);
            slipDrain += drain;
            if (stability <= 0.001F) {
                falters++;
                failedAt = RunicTime.millis();
                tracing = false;
                addSparks(mx, my, 16, 0xFF5040, 1.3);
                play(SoundEvents.GLASS_BREAK, 0.8F, 0.8F);
            }
        } else if (distance < onLine * 0.6 && slipDrain > 0.0) {
            double back = Math.min(slipDrain, RECOVERY * moved * recovery);
            slipDrain -= back;
            stability = (float) Math.min(1.0, stability + back);
        }
    }

    private void completeStroke() {
        addSparks(sampleX(strokeIndex, sampleCount(strokeIndex) - 1), sampleY(strokeIndex, sampleCount(strokeIndex) - 1),
                18, MAGIC_HOT, 1.6);
        strokeIndex++;
        progress = 0.0;
        tracing = false;
        if (finished()) {
            finishedAt = RunicTime.millis();
            double meanDeviation = tracedPixels > 0.0 ? deviationSum / tracedPixels : 0.0;
            accuracy = Math.max(0.0, Math.min(1.0, 1.0 - meanDeviation));
            quality = tuning.grade(accuracy, stability, falters);
            if (RunicTime.override >= 0L) {
                System.out.println("[rune-video] traced " + rune.id() + ": accuracy " + accuracy + ", stability " + stability
                        + ", falters " + falters + ", follow radius " + followRadius + ", traced px " + tracedPixels
                        + ", grade " + quality);
            }
            play(SoundEvents.AMETHYST_BLOCK_RESONATE, 1.1F, 1.0F);
            play(SoundEvents.ENCHANTMENT_TABLE_USE, 1.0F, 1.0F);
            for (int s = 0; s < strokes.size(); s++) {
                for (int i = 0; i < sampleCount(s); i += 4) addSparks(sampleX(s, i), sampleY(s, i), 2, i % 8 == 0 ? MAGIC_HOT : color, 1.4);
            }
        } else {
            play(SoundEvents.AMETHYST_BLOCK_CHIME, 1.2F + strokeIndex * 0.1F, 0.8F);
        }
    }

    private void falter(double mx, double my) {
        if (RunicTime.override >= 0L) {
            System.out.println("[rune-video] falter on " + rune.id() + " stroke " + strokeIndex + " at progress " + progressIndex());
        }
        tracing = false;
        falterAt = RunicTime.millis();
        falters++;
        stability = (float) Math.max(0.0, stability - falterLoss);
        addSparks(mx, my, 16, 0xFF5040, 1.3);
        play(SoundEvents.AMETHYST_BLOCK_BREAK, 0.7F, 0.9F);
        if (stability <= 0.001F) {
            failedAt = RunicTime.millis();
            play(SoundEvents.GLASS_BREAK, 0.8F, 0.8F);
        }
    }

    // ------------------------------------------------------------------ input

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != 0 || finished() || failedAt > 0) return super.mouseClicked(event, doubleClick);
        int idx = progressIndex();
        double ex = localX(event.x());
        double ey = localY(event.y());
        double d = Math.hypot(ex - sampleX(strokeIndex, idx), ey - sampleY(strokeIndex, idx));
        if (d <= grabRadius) {
            tracing = true;
            lastX = ex;
            lastY = ey;
            play(SoundEvents.AMETHYST_BLOCK_HIT, 1.4F, 0.6F);
            addSparks(ex, ey, 8, color, 1.0);
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (event.button() == 0 && tracing) {
            follow(localX(event.x()), localY(event.y()));
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (event.button() == 0 && tracing) {
            tracing = false;
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().gui.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
