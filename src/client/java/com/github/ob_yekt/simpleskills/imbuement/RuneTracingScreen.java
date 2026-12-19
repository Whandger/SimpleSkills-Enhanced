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
import net.minecraft.world.item.Items;

/**
 * The engraving minigame: the blade is shown up close and the rune appears as a dotted path of light.
 * Hold the left button on the glowing point and follow each line with the wand. Straying too far makes the
 * magic falter and costs stability; at zero the rune comes apart and nothing is spent. When every line is
 * traced, the rune flares and the engraving request goes to the server.
 */
public final class RuneTracingScreen extends Screen {
    private static final int CANVAS_W = 340;
    private static final int CANVAS_H = 206;
    private static final float SWORD_SCALE = 30.0F;
    private static final double GLYPH_HX = 34.0;
    private static final double GLYPH_HY = 46.0;
    private static final double SAMPLE_STEP = 2.0;
    private static final double GRAB_RADIUS = 13.0;
    private static final double FOLLOW_RADIUS = 13.0;
    private static final double FALTER_RADIUS = 30.0;
    private static final double LOOKAHEAD = 34.0;

    private static final int GOLD = 0xFFE9CF7A;
    private static final int GOLD_DARK = 0xFF80612A;
    private static final int TEXT = 0xFFF3E8D2;
    private static final int MUTED = 0xFFB7A88D;
    private static final int RED = 0xFFE45A4A;

    private final RunicImbuementScreen parent;
    private final ItemStack sword;
    private final int swordSlot;
    private final int position;
    private final int runeInvSlot;
    private final RuneType rune;
    private final int color;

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

    private final List<double[]> wandTrail = new ArrayList<>();
    private final List<double[]> sparks = new ArrayList<>();
    private final Random random = new Random();
    private double lastMouseX;
    private double lastMouseY;
    private int left;
    private int top;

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
        // The glyph lies along the blade: x towards the tip, y across the blade (upper edge).
        double ax = RunicGui.BLADE_TIP_X - RunicGui.BLADE_START_X;
        double ay = RunicGui.BLADE_TIP_Y - RunicGui.BLADE_START_Y;
        double alen = Math.sqrt(ax * ax + ay * ay);
        ax /= alen;
        ay /= alen;
        double bx = ay;
        double by = -ax;
        if (by > 0) { bx = -bx; by = -by; }
        for (double[] stroke : RuneGlyphs.strokes(rune.family())) {
            List<Double> pts = new ArrayList<>();
            double length = 0.0;
            for (int i = 0; i + 3 < stroke.length; i += 2) {
                double x0 = ax * stroke[i] * GLYPH_HX + bx * stroke[i + 1] * GLYPH_HY;
                double y0 = ay * stroke[i] * GLYPH_HX + by * stroke[i + 1] * GLYPH_HY;
                double x1 = ax * stroke[i + 2] * GLYPH_HX + bx * stroke[i + 3] * GLYPH_HY;
                double y1 = ay * stroke[i + 2] * GLYPH_HX + by * stroke[i + 3] * GLYPH_HY;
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
        if (openedAt == 0L) {
            openedAt = Util.getMillis();
            if (ClientPlayNetworking.canSend(RunicActionPayload.TYPE)) {
                ClientPlayNetworking.send(new RunicActionPayload(RunicActionPayload.TABLE_TRACE, swordSlot, position, runeInvSlot));
            }
        }
    }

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
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(g, mouseX, mouseY, partialTick);
        long now = Util.getMillis();
        double time = (now - openedAt) / 1000.0;
        if (Math.hypot(mouseX - lastMouseX, mouseY - lastMouseY) > 1.5) {
            wandTrail.add(new double[]{mouseX, mouseY, now});
            if (wandTrail.size() > 24) wandTrail.remove(0);
            lastMouseX = mouseX;
            lastMouseY = mouseY;
        }

        // Frame.
        int x0 = left, y0 = top, x1 = left + CANVAS_W, y1 = top + CANVAS_H;
        g.fill(x0 - 5, y0 - 26, x1 + 5, y1 + 52, 0xE60B0907);
        g.fill(x0 - 4, y0 - 25, x1 + 4, y1 + 51, GOLD_DARK);
        g.fill(x0 - 3, y0 - 24, x1 + 3, y1 + 50, 0xFF1C1712);
        g.centeredText(font, Component.translatable("gui.simpleskills.runic.trace.title"), (int) cx(), y0 - 17, GOLD);
        g.fill(x0 - 1, y0 - 1, x1 + 1, y1 + 1, 0xFF4A3A26);
        g.fill(x0, y0, x1, y1, 0xFF0A0908);

        // Faint grid like a smith's chalk lines.
        for (int gx = x0 + 10; gx < x1; gx += 20) g.fill(gx, y0, gx + 1, y1, 0x14FFFFFF);
        for (int gy = y0 + 13; gy < y1; gy += 20) g.fill(x0, gy, x1, gy + 1, 0x14FFFFFF);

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
        float flash = done && finishedAt > 0 ? (float) Math.max(0.0, 1.0 - (Util.getMillis() - finishedAt) / 900.0) : 0.0F;
        for (int s = 0; s < strokes.size(); s++) {
            int n = sampleCount(s);
            boolean complete = done || s < strokeIndex;
            int doneTo = complete ? n - 1 : s == strokeIndex ? progressIndex() : -1;
            // Dotted guide.
            for (int i = 0; i < n; i += 3) {
                if (i <= doneTo) continue;
                double x = sampleX(s, i);
                double y = sampleY(s, i);
                boolean current = s == strokeIndex;
                int alpha = current ? 0xE0 : 0x70;
                g.fill((int) x - 2, (int) y - 2, (int) x + 2, (int) y + 2, ((alpha / 2) << 24) | 0x0A0806);
                g.fill((int) x - 1, (int) y - 1, (int) x + 1, (int) y + 1, (alpha << 24) | 0xFFE9A0);
            }
            // Traced part: hot rune colour.
            for (int i = 1; i <= doneTo && i < n; i++) {
                float a = 0.9F + 0.1F * (float) Math.sin(time * 6 + i * 0.2);
                RunicGui.glowLine(g, sampleX(s, i - 1), sampleY(s, i - 1), sampleX(s, i), sampleY(s, i),
                        4.0 + flash * 4.0, RunicGui.mix(color, 0xFFFFFF, 0.15 + flash * 0.6), a);
            }
            // Nodes at the ends of each stroke.
            for (int end = 0; end < 2; end++) {
                int i = end == 0 ? 0 : n - 1;
                double x = sampleX(s, i);
                double y = sampleY(s, i);
                boolean lit = complete || (s == strokeIndex && end == 0 && doneTo >= 0);
                int c = lit ? RunicGui.argb(RunicGui.mix(color, 0xFFFFFF, 0.5), 1.0F) : 0xAAE9CF7A;
                g.fill((int) x - 3, (int) y - 3, (int) x + 4, (int) y + 4, lit ? RunicGui.argb(color, 0.35F) : 0x55402F18);
                g.fill((int) x - 2, (int) y - 2, (int) x + 3, (int) y + 3, c);
            }
        }
        if (done) return;
        // Where to put the wand next: a pulsing ring and a few running dots showing the direction.
        int idx = progressIndex();
        double px = sampleX(strokeIndex, idx);
        double py = sampleY(strokeIndex, idx);
        double pulse = 6 + 3 * Math.sin(time * 6.0);
        for (int i = 0; i < 24; i++) {
            double a0 = i * Math.PI * 2 / 24;
            double a1 = (i + 1) * Math.PI * 2 / 24;
            RunicGui.line(g, px + Math.cos(a0) * pulse, py + Math.sin(a0) * pulse, px + Math.cos(a1) * pulse,
                    py + Math.sin(a1) * pulse, 1.5, tracing ? RunicGui.argb(color, 0.9F) : 0xEEFFFFFF);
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

    private void drawWand(GuiGraphicsExtractor g, int mouseX, int mouseY, long now) {
        // Glowing trail of the wand tip.
        for (int i = 1; i < wandTrail.size(); i++) {
            double[] a = wandTrail.get(i - 1);
            double[] b = wandTrail.get(i);
            float age = (float) ((now - b[2]) / 350.0);
            if (age >= 1.0F) continue;
            RunicGui.line(g, a[0], a[1], b[0], b[1], 3.0 * (1 - age) + 1, RunicGui.argb(RunicGui.mix(color, 0xFFFFFF, 0.5), (1 - age) * 0.8F));
        }
        // The wand itself: a blaze rod held like a stylus.
        g.pose().pushMatrix();
        g.pose().translate(mouseX, mouseY);
        g.pose().rotate((float) (-Math.PI / 4.0));
        g.pose().scale(1.6F, 1.6F);
        g.item(new ItemStack(Items.BLAZE_ROD), -14, -2);
        g.pose().popMatrix();
        int glow = tracing ? RunicGui.argb(color, 0.6F) : 0x88FFFFFF;
        g.fill(mouseX - 3, mouseY - 3, mouseX + 4, mouseY + 4, glow);
        g.fill(mouseX - 1, mouseY - 1, mouseX + 2, mouseY + 2, 0xFFFFFFFF);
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
        }
        sparks.removeAll(dead);
    }

    private void drawHud(GuiGraphicsExtractor g, long now, double time) {
        int x0 = left;
        int y = top + CANVAS_H + 8;
        double pct = finished() ? 1.0 : tracedLength() / Math.max(1.0, totalLength);
        Component label = Component.translatable("gui.simpleskills.runic.trace.progress", (int) Math.round(pct * 100));
        g.text(font, label, x0, y, TEXT, false);
        int barX = x0;
        int barY = y + 11;
        int barW = CANVAS_W;
        g.fill(barX - 1, barY - 1, barX + barW + 1, barY + 7, GOLD_DARK);
        g.fill(barX, barY, barX + barW, barY + 6, 0xFF151210);
        int filled = (int) Math.round(barW * pct);
        for (int i = 0; i < filled; i++) {
            double t = i / (double) barW;
            int c = RunicGui.mix(0x5A8CFF, RunicGui.mix(color, 0xFFE9A0, 0.3), t);
            g.fill(barX + i, barY, barX + i + 1, barY + 6, 0xFF000000 | c);
        }
        if (filled > 0) g.fill(barX + filled - 2, barY - 1, barX + filled + 1, barY + 7, 0xFFFFFFFF);

        // Stability: three rune stones that crack when the magic falters.
        Component stab = Component.translatable("gui.simpleskills.runic.trace.stability");
        int sx = x0 + CANVAS_W - 58 - font.width(stab);
        g.text(font, stab, sx, y, MUTED, false);
        for (int i = 0; i < 4; i++) {
            boolean alive = stability > i * 0.25F + 0.001F;
            int bx = x0 + CANVAS_W - 54 + i * 14;
            g.fill(bx, y - 1, bx + 10, y + 9, alive ? RunicGui.argb(color, 0.9F) : 0xFF3A3530);
            g.fill(bx + 2, y + 1, bx + 8, y + 7, alive ? 0xFFFFFFFF : 0xFF242120);
        }

        Component hint;
        int hintColor = MUTED;
        if (failedAt > 0) {
            hint = Component.translatable("gui.simpleskills.runic.trace.failed");
            hintColor = RED;
        } else if (finished()) {
            hint = Component.translatable("gui.simpleskills.runic.trace.done");
            hintColor = 0xFF000000 | RunicGui.mix(color, 0xFFFFFF, 0.4);
        } else if (falterAt > 0 && now - falterAt < 900) {
            hint = Component.translatable("gui.simpleskills.runic.trace.falter");
            hintColor = RED;
        } else {
            hint = Component.translatable(tracing ? "gui.simpleskills.runic.trace.follow" : "gui.simpleskills.runic.trace.hint");
        }
        g.centeredText(font, hint, (int) cx(), barY + 12, hintColor);
        g.centeredText(font, Component.translatable("gui.simpleskills.runic.trace.cancel"), (int) cx(), barY + 24, 0xFF6F6454);
        if (finished() && finishedAt > 0) {
            float f = (float) Math.max(0.0, 1.0 - (now - finishedAt) / 700.0);
            g.fill(left, top, left + CANVAS_W, top + CANVAS_H, RunicGui.argb(RunicGui.mix(color, 0xFFFFFF, 0.6), f * 0.45F));
        }
    }

    // ------------------------------------------------------------------ state

    @Override
    public void tick() {
        super.tick();
        tickState(Util.getMillis());
    }

    private void tickState(long now) {
        if (finishedAt > 0 && !sent && now - finishedAt > 1100) {
            sent = true;
            if (ClientPlayNetworking.canSend(RunicActionPayload.TYPE)) {
                ClientPlayNetworking.send(new RunicActionPayload(RunicActionPayload.ENGRAVE, swordSlot, position, runeInvSlot));
            }
            Minecraft.getInstance().gui.setScreen(parent);
        }
        if (failedAt > 0 && now - failedAt > 1600) {
            parent.setStatus(RunicImbuementScreen.STATUS_TRACE_FAILED);
            Minecraft.getInstance().gui.setScreen(parent);
        }
    }

    private void addSparks(double x, double y, int count, int rgb, double speed) {
        long now = Util.getMillis();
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
        int best = -1;
        for (int i = start; i <= end; i++) {
            double d = Math.hypot(mx - sampleX(strokeIndex, i), my - sampleY(strokeIndex, i));
            if (d <= FOLLOW_RADIUS) best = i;
        }
        if (best > start) {
            int before = start;
            progress = best * SAMPLE_STEP;
            for (int i = before + 1; i <= best; i += 2) {
                addSparks(sampleX(strokeIndex, i), sampleY(strokeIndex, i), 1, RunicGui.mix(color, 0xFFFFFF, 0.4), 0.9);
            }
            if (best >= n - 1) completeStroke();
            return;
        }
        double away = Math.hypot(mx - sampleX(strokeIndex, start), my - sampleY(strokeIndex, start));
        double nearest = Double.MAX_VALUE;
        for (int i = start; i <= end; i++) {
            nearest = Math.min(nearest, Math.hypot(mx - sampleX(strokeIndex, i), my - sampleY(strokeIndex, i)));
        }
        if (away > FALTER_RADIUS && nearest > FOLLOW_RADIUS * 1.6) falter(mx, my);
    }

    private void completeStroke() {
        addSparks(sampleX(strokeIndex, sampleCount(strokeIndex) - 1), sampleY(strokeIndex, sampleCount(strokeIndex) - 1),
                18, RunicGui.mix(color, 0xFFFFFF, 0.3), 1.6);
        strokeIndex++;
        progress = 0.0;
        tracing = false;
        if (finished()) {
            finishedAt = Util.getMillis();
            play(SoundEvents.AMETHYST_BLOCK_RESONATE, 1.1F, 1.0F);
            play(SoundEvents.ENCHANTMENT_TABLE_USE, 1.0F, 1.0F);
            for (int s = 0; s < strokes.size(); s++) {
                for (int i = 0; i < sampleCount(s); i += 4) addSparks(sampleX(s, i), sampleY(s, i), 2, color, 1.4);
            }
        } else {
            play(SoundEvents.AMETHYST_BLOCK_CHIME, 1.2F + strokeIndex * 0.1F, 0.8F);
        }
    }

    private void falter(double mx, double my) {
        tracing = false;
        falterAt = Util.getMillis();
        stability = Math.max(0.0F, stability - 0.25F);
        addSparks(mx, my, 16, 0xFF5040, 1.3);
        play(SoundEvents.AMETHYST_BLOCK_BREAK, 0.7F, 0.9F);
        if (stability <= 0.001F) {
            failedAt = Util.getMillis();
            play(SoundEvents.GLASS_BREAK, 0.8F, 0.8F);
        }
    }

    // ------------------------------------------------------------------ input

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != 0 || finished() || failedAt > 0) return super.mouseClicked(event, doubleClick);
        int idx = progressIndex();
        double d = Math.hypot(event.x() - sampleX(strokeIndex, idx), event.y() - sampleY(strokeIndex, idx));
        if (d <= GRAB_RADIUS) {
            tracing = true;
            play(SoundEvents.AMETHYST_BLOCK_HIT, 1.4F, 0.6F);
            addSparks(event.x(), event.y(), 8, color, 1.0);
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (event.button() == 0 && tracing) {
            follow(event.x(), event.y());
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
