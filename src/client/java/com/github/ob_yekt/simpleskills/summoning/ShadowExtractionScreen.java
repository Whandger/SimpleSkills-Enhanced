package com.github.ob_yekt.simpleskills.summoning;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

/**
 * The extraction ritual, laid out like the concept art: chance and attempts on the left, the creature's shadow
 * on a rune pedestal in the middle, target data and the chance modifiers (on a parchment scroll) on the right.
 * Everything shown comes from the server snapshot: the chance displayed is the exact value the server rolls
 * against. The client only sends "attempt" / "cancel" requests. Designed at 544 x 306 GUI pixels and scaled
 * down to fit smaller windows.
 */
public final class ShadowExtractionScreen extends Screen {
    static final int W = 544;
    static final int H = 306;

    // Layout (mirrors tools/build_summoning_gui.py: EXT)
    private static final int LEFT_CX = 93, LEFT_X0 = 24, LEFT_X1 = 162;
    private static final int BAR_X = 29, BAR_Y = 80, BAR_W = 128, BAR_H = 6;
    private static final int ORB_Y = 106, ORB_SIZE = 24;
    private static final int[] ORB_X = {43, 81, 119};
    private static final int CENTER_CX = 272;
    private static final int STAGE_X0 = 186, STAGE_Y0 = 46, STAGE_X1 = 358, STAGE_Y1 = 196;
    private static final int FEET_Y = 170;
    private static final int INFO_Y = 206;
    private static final int RIGHT_X0 = 384, RIGHT_X1 = 518, RIGHT_CX = 451;
    private static final int PAPER_X0 = 390, PAPER_X1 = 514, PAPER_Y0 = 160, PAPER_Y1 = 270;
    private static final int EXTRACT_X = 182, EXTRACT_Y = 232, EXTRACT_W = 180, EXTRACT_H = 24;
    private static final int CANCEL_X = 212, CANCEL_Y = 262, CANCEL_W = 120, CANCEL_H = 14;

    private float scale = 1.0F;
    private int left;
    private int top;
    private final List<Component> tooltip = new ArrayList<>();

    private int entityId;
    private String mobId = "";
    private ShadowTier tier = ShadowTier.COMMON;
    private int level;
    private int mobLevel = 1;
    private double chance;
    private int attemptsUsed;
    private int maxAttempts = 3;
    private double health;
    private double attack;
    private double power;
    private double difficulty;
    private int shadowLevel = 1;
    private boolean boss;
    private boolean elite;
    private int xp;
    private boolean owned;
    private boolean replacesOwned;
    private int ownedMobLevel;
    private double failureBonus;
    private int lifeTicks;
    private final List<Modifier> modifiers = new ArrayList<>();

    private boolean pending;
    private boolean dissipated;
    private int closeIn = -1;
    private int feedbackTicks;
    private Component feedback = Component.empty();
    private int feedbackColor = ShadowUi.TEXT;
    private int failTicks;
    private int openTicks;

    private record Modifier(String key, double value) {}

    private ShadowExtractionScreen() {
        super(Component.translatable("summoning.simpleskills.extraction.title"));
    }

    // ---------------------------------------------------------------- server events

    public static void handle(int kind, String json) {
        Minecraft mc = Minecraft.getInstance();
        if (kind == SummoningScreenPayload.EXTRACTION_CLOSE) {
            if (mc.gui.screen() instanceof ShadowExtractionScreen) mc.gui.setScreen(null);
            return;
        }
        JsonObject data;
        try {
            data = JsonParser.parseString(json).getAsJsonObject();
        } catch (RuntimeException e) {
            return;
        }
        ShadowExtractionScreen screen = mc.gui.screen() instanceof ShadowExtractionScreen open ? open : null;
        String event = ShadowUi.str(data, "event", "open");
        if (screen == null || screen.entityId != ShadowUi.i(data, "entity", -1)) {
            if (!"open".equals(event)) return; // a stale update for a screen the player already closed
            screen = new ShadowExtractionScreen();
            screen.apply(data);
            mc.gui.setScreen(screen);
            return;
        }
        screen.apply(data);
        screen.pending = false;
        if ("failed".equals(event)) {
            screen.failTicks = 20;
            screen.setFeedback(Component.translatable("summoning.simpleskills.extraction.failed",
                    screen.maxAttempts - screen.attemptsUsed), ShadowUi.BAD);
        } else if ("dissipated".equals(event)) {
            screen.failTicks = 30;
            screen.dissipated = true;
            screen.closeIn = 50;
            screen.setFeedback(Component.translatable("summoning.simpleskills.extraction.dissipated"), ShadowUi.BAD);
        }
    }

    private void apply(JsonObject data) {
        entityId = ShadowUi.i(data, "entity", entityId);
        mobId = ShadowUi.str(data, "mob", mobId);
        tier = ShadowTier.byId(ShadowUi.str(data, "tier", tier.id()));
        level = ShadowUi.i(data, "level", level);
        mobLevel = ShadowUi.i(data, "mob_level", mobLevel);
        chance = ShadowUi.d(data, "chance", chance);
        attemptsUsed = ShadowUi.i(data, "attempts_used", attemptsUsed);
        maxAttempts = ShadowUi.i(data, "max_attempts", maxAttempts);
        health = ShadowUi.d(data, "health", health);
        attack = ShadowUi.d(data, "attack", attack);
        power = ShadowUi.d(data, "power", power);
        difficulty = ShadowUi.d(data, "difficulty", difficulty);
        shadowLevel = ShadowUi.i(data, "shadow_level", shadowLevel);
        boss = ShadowUi.b(data, "boss");
        elite = ShadowUi.b(data, "elite");
        xp = ShadowUi.i(data, "xp", xp);
        owned = ShadowUi.b(data, "owned");
        replacesOwned = ShadowUi.b(data, "replaces_owned");
        ownedMobLevel = (int) ShadowUi.d(data, "owned_mob_level", 1.0D);
        failureBonus = ShadowUi.d(data, "failure_penalty", failureBonus);
        lifeTicks = ShadowUi.i(data, "life", lifeTicks);
        modifiers.clear();
        if (data.get("modifiers") instanceof JsonArray array) {
            for (JsonElement e : array) {
                JsonObject m = e.getAsJsonObject();
                modifiers.add(new Modifier(ShadowUi.str(m, "key", ""), ShadowUi.d(m, "value", 0.0D)));
            }
        }
    }

    private void setFeedback(Component text, int color) {
        feedback = text;
        feedbackColor = color;
        feedbackTicks = 80;
    }

    // ---------------------------------------------------------------- lifecycle

    @Override
    protected void init() {
        scale = Math.min(1.0F, Math.min((width - 8) / (float) W, (height - 8) / (float) H));
        left = Math.round((width - W * scale) / 2.0F);
        top = Math.round((height - H * scale) / 2.0F);
    }

    @Override
    public void tick() {
        openTicks++;
        if (lifeTicks > 0) lifeTicks--;
        if (failTicks > 0) failTicks--;
        if (feedbackTicks > 0) feedbackTicks--;
        if (closeIn > 0 && --closeIn == 0) onClose();
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.level.getEntity(entityId) == null && closeIn < 0) {
            // The aura is gone (expired, unloaded or taken by the cinematic).
            closeIn = 1;
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private double localX(double screenX) { return (screenX - left) / scale; }
    private double localY(double screenY) { return (screenY - top) / scale; }

    // ---------------------------------------------------------------- rendering

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(g, mouseX, mouseY, partialTick);
        tooltip.clear();
        double mx = localX(mouseX);
        double my = localY(mouseY);
        float t = openTicks + partialTick;
        float shake = failTicks > 0 ? Mth.sin((failTicks + partialTick) * 2.4F) * failTicks * 0.15F : 0.0F;
        float originX = left + shake * scale;

        g.pose().pushMatrix();
        g.pose().translate(originX, top);
        g.pose().scale(scale, scale);
        ShadowUi.background(g, ShadowUi.EXTRACTION_BG, W, H);

        // Plaque
        ShadowUi.outlinedCentered(g, font, Component.translatable("summoning.simpleskills.extraction.title").withStyle(ChatFormatting.BOLD),
                W / 2.0F, 7, 1.5F, ShadowUi.TITLE, 0xFF1A0E2C);
        ShadowUi.centered(g, font, Component.translatable("summoning.simpleskills.extraction.subtitle"), W / 2.0F, 21, 0.72F,
                ShadowUi.HEADER, true);

        drawChancePanel(g, mx, my);
        drawStage(g, originX, t);
        drawTargetPanel(g, mx, my);
        drawButtons(g, mx, my);
        g.pose().popMatrix();

        if (!tooltip.isEmpty()) g.setTooltipForNextFrame(font, tooltip, Optional.empty(), mouseX, mouseY);
    }

    private void drawChancePanel(GuiGraphicsExtractor g, double mx, double my) {
        Component levelText = Component.translatable("summoning.simpleskills.extraction.level", level).withStyle(ChatFormatting.BOLD);
        ShadowUi.centeredFit(g, font, levelText, LEFT_CX, 45, LEFT_X1 - LEFT_X0, 1.0F, ShadowUi.HEADER, true);

        Component chanceLabel = Component.translatable("summoning.simpleskills.extraction.current_chance").withStyle(ChatFormatting.BOLD);
        ShadowUi.centeredFit(g, font, chanceLabel, LEFT_CX, 57, LEFT_X1 - LEFT_X0, 0.8F, ShadowUi.LABEL, true);
        ShadowUi.outlinedCentered(g, font, Component.literal(ShadowUi.percent(chance)).withStyle(ChatFormatting.BOLD),
                LEFT_CX, 65.5F, 1.25F, chanceColor(), 0xFF100818);
        ShadowUi.spriteBar(g, chance >= 0.5D ? "bar_green" : chance >= 0.2D ? "bar_gold" : "bar_red", BAR_X, BAR_Y, BAR_W, BAR_H, chance);
        if (ShadowUi.inside(mx, my, BAR_X - 3, BAR_Y - 4, BAR_W + 6, BAR_H + 8)) {
            tooltip.add(Component.translatable("summoning.simpleskills.extraction.chance_hint"));
        }

        Component attempts = Component.translatable("summoning.simpleskills.extraction.attempts",
                Math.min(maxAttempts, attemptsUsed + 1), maxAttempts).withStyle(ChatFormatting.BOLD);
        ShadowUi.centered(g, font, attempts, LEFT_CX, 94, 1.0F, ShadowUi.VALUE, true);
        int shown = Math.min(maxAttempts, ORB_X.length);
        for (int i = 0; i < shown; i++) {
            boolean spent = i < attemptsUsed;
            boolean current = i == attemptsUsed && !dissipated;
            String sprite = spent ? "orb_spent" : current ? "orb_current" : "orb_empty";
            int x = ORB_X[i];
            if (current) {
                float pulse = 0.5F + 0.5F * Mth.sin(openTicks * 0.2F);
                int glow = ((int) (40 + 60 * pulse) << 24) | 0xA070FF;
                g.fill(x + 3, ORB_Y + 3, x + ORB_SIZE - 3, ORB_Y + ORB_SIZE - 3, glow);
            }
            ShadowUi.sprite(g, sprite, x, ORB_Y, ORB_SIZE, ORB_SIZE);
            if (current) {
                ShadowUi.centered(g, font, Component.translatable("summoning.simpleskills.extraction.current"), x + ORB_SIZE / 2.0F,
                        ORB_Y + ORB_SIZE + 2, 0.7F, ShadowUi.VIOLET_BRIGHT, true);
            }
        }

        int y = 143;
        if (failureBonus > 0) {
            Component bonus = Component.translatable("summoning.simpleskills.extraction.failure_penalty", ShadowUi.percent(failureBonus));
            int lines = ShadowUi.wrapped(g, font, bonus, LEFT_X0 + 2, y, LEFT_X1 - LEFT_X0 - 4, 0.8F, ShadowUi.LABEL, true, 3);
            y += lines * 8 + 6;
        }
        g.fill(LEFT_X0 + 6, y, LEFT_X1 - 6, y + 1, 0x60705A9A);
        y += 7;
        y = leftRow(g, y, "summoning.simpleskills.extraction.reward", "+" + ShadowUi.grouped(xp) + " XP", ShadowUi.GOLD);
        Component status = !owned ? Component.translatable("summoning.simpleskills.extraction.new")
                : Component.translatable(replacesOwned ? "summoning.simpleskills.extraction.owned_replace"
                        : "summoning.simpleskills.extraction.owned", ownedMobLevel);
        int lines = ShadowUi.wrapped(g, font, status, LEFT_X0 + 2, y, LEFT_X1 - LEFT_X0 - 4, 0.8F,
                owned && !replacesOwned ? ShadowUi.MUTED : ShadowUi.GOOD, true, 3);
        y += lines * 8 + 6;
        if (boss || elite) {
            Component note = Component.translatable(boss ? "summoning.simpleskills.extraction.boss_note"
                    : "summoning.simpleskills.extraction.elite_note");
            lines = ShadowUi.wrapped(g, font, note, LEFT_X0 + 2, y, LEFT_X1 - LEFT_X0 - 4, 0.8F,
                    boss ? 0xFFFF8A5C : 0xFFC58BFF, true, 3);
            y += lines * 8 + 6;
        }
        if (lifeTicks > 0) {
            Component fades = Component.translatable("summoning.simpleskills.extraction.fades", (lifeTicks + 19) / 20);
            ShadowUi.centered(g, font, fades, LEFT_CX, 272, 0.8F, lifeTicks < 200 ? ShadowUi.BAD : ShadowUi.MUTED, true);
        }
    }

    private int leftRow(GuiGraphicsExtractor g, int y, String key, String value, int valueColor) {
        ShadowUi.text(g, font, Component.translatable(key), LEFT_X0 + 2, y, 0.8F, ShadowUi.LABEL, true);
        ShadowUi.right(g, font, Component.literal(value), LEFT_X1 - 2, y, 0.8F, valueColor, true);
        return y + 11;
    }

    private void drawStage(GuiGraphicsExtractor g, float originX, float t) {
        // Pulsing light column over the rune pedestal.
        float pulse = 0.5F + 0.5F * Mth.sin(t * 0.12F);
        int alpha = (int) (50 + 50 * pulse);
        g.fillGradient(CENTER_CX - 40, STAGE_Y0 + 10, CENTER_CX + 40, FEET_Y - 4, 0x00000000, (alpha << 24) | 0x7A48D8);

        float flash = failTicks > 0 ? failTicks / 30.0F : 0.0F;
        float fade = dissipated ? Math.max(0.0F, closeIn / 50.0F) : 0.92F;
        int x0 = Math.round(originX + STAGE_X0 * scale);
        int x1 = Math.round(originX + STAGE_X1 * scale);
        int y0 = Math.round(top + STAGE_Y0 * scale);
        int y1 = Math.round(top + STAGE_Y1 * scale);
        boolean drawn = ShadowPreview.draw(g, mobId, ShadowAppearance.VOID, x0, y0, x1, y1, t * 1.2F, t, fade, flash * 0.6F,
                (STAGE_Y1 - FEET_Y) * scale);
        if (!drawn) ShadowUi.centered(g, font, Component.literal("?"), CENTER_CX, 110, 2.0F, ShadowUi.VIOLET_BRIGHT, true);

        // Feedback (failure / dissipation) or the channeling line, across the top of the frame.
        if (feedbackTicks > 0) {
            int a = Math.min(255, feedbackTicks * 12);
            ShadowUi.outlinedCentered(g, font, feedback.copy().withStyle(ChatFormatting.BOLD), CENTER_CX, 52, 1.0F,
                    (a << 24) | (feedbackColor & 0xFFFFFF), (a << 24) | 0x12060C);
        } else if (pending) {
            ShadowUi.outlinedCentered(g, font, Component.translatable("summoning.simpleskills.extraction.channeling"), CENTER_CX, 52,
                    1.0F, ShadowUi.VIOLET_BRIGHT, 0xFF100818);
        }

        Component creature = Component.translatable("summoning.simpleskills.extraction.creature",
                Component.translatable("summoning.simpleskills.shadow_name", ShadowUi.mobName(mobId)),
                Component.translatable(tier.translationKey()).withColor(tier.color() & 0xFFFFFF));
        ShadowUi.centeredFit(g, font, creature, CENTER_CX, INFO_Y, 184, 1.0F, ShadowUi.VALUE, true);
        Component powerText = Component.translatable("summoning.simpleskills.extraction.power_score", ShadowUi.grouped(Math.round(power)));
        ShadowUi.centeredFit(g, font, powerText, CENTER_CX, INFO_Y + 11, 184, 0.85F, ShadowUi.LABEL, true);
    }

    private void drawTargetPanel(GuiGraphicsExtractor g, double mx, double my) {
        g.text(font, Component.translatable("summoning.simpleskills.extraction.target").withStyle(ChatFormatting.BOLD),
                RIGHT_X0, 45, ShadowUi.HEADER, true);
        int y = 60;
        y = targetRow(g, y, Component.translatable("summoning.simpleskills.stat.health"), Component.literal(ShadowUi.fmt(health)), ShadowUi.VALUE);
        y = targetRow(g, y, Component.translatable("summoning.simpleskills.stat.attack"), Component.literal(ShadowUi.fmt(attack)), ShadowUi.VALUE);
        y = targetRow(g, y, Component.translatable("summoning.simpleskills.extraction.mob_level"), Component.literal(Integer.toString(mobLevel)), ShadowUi.VALUE);
        y = targetRow(g, y, Component.translatable("summoning.simpleskills.extraction.rarity"),
                Component.translatable(tier.translationKey()), tier.color());
        Component difficultyLabel = Component.translatable("summoning.simpleskills.extraction.difficulty");
        g.text(font, difficultyLabel, RIGHT_X0, y, ShadowUi.LABEL, true);
        y += 10;
        Component difficultyValue = Component.translatable(difficultyKey()).withStyle(ChatFormatting.BOLD);
        g.text(font, difficultyValue, RIGHT_X0 + 6, y, difficultyColor(), true);
        if (ShadowUi.inside(mx, my, RIGHT_X0, y - 10, RIGHT_X1 - RIGHT_X0, 20)) {
            tooltip.add(Component.translatable("summoning.simpleskills.extraction.difficulty_hint"));
        }

        // Chance modifiers on the parchment, in ink.
        ShadowUi.centered(g, font, Component.translatable("summoning.simpleskills.extraction.modifiers").withStyle(ChatFormatting.BOLD),
                (PAPER_X0 + PAPER_X1) / 2.0F, PAPER_Y0, 0.85F, ShadowUi.INK, false);
        g.fill(PAPER_X0 + 8, PAPER_Y0 + 9, PAPER_X1 - 8, PAPER_Y0 + 10, 0x703B2414);
        int ly = PAPER_Y0 + 15;
        double total = 0.0D;
        for (Modifier m : modifiers) {
            if (ly > PAPER_Y1 - 24) break;
            boolean base = m.key().endsWith(".base");
            String value = ShadowUi.signedPercent(m.value());
            int color = base ? ShadowUi.INK : m.value() >= 0 ? ShadowUi.INK_GOOD : ShadowUi.INK_BAD;
            Component label = Component.translatable(m.key());
            float labelScale = ShadowUi.fit(font, label, PAPER_X1 - PAPER_X0 - 42, 0.8F);
            ShadowUi.text(g, font, label, PAPER_X0, ly + (6.4F - 8.0F * labelScale) / 2.0F, labelScale, ShadowUi.INK, false);
            ShadowUi.right(g, font, Component.literal(value), PAPER_X1, ly, 0.8F, color, false);
            if (ShadowUi.inside(mx, my, PAPER_X0, ly - 1, PAPER_X1 - PAPER_X0, 10)) tooltip.add(label);
            total += m.value();
            ly += 10;
        }
        g.fill(PAPER_X0 + 8, ly + 1, PAPER_X1 - 8, ly + 2, 0x703B2414);
        ShadowUi.text(g, font, Component.translatable("summoning.simpleskills.extraction.final_chance").withStyle(ChatFormatting.BOLD),
                PAPER_X0, ly + 6, 0.8F, ShadowUi.INK, false);
        ShadowUi.right(g, font, Component.literal(ShadowUi.percent(chance)).withStyle(ChatFormatting.BOLD), PAPER_X1, ly + 6, 0.8F,
                ShadowUi.INK, false);
        if (Math.abs(total - chance) > 0.0015D) {
            // Clamped to the configured minimum / maximum: say so instead of showing a sum that does not add up.
            ShadowUi.right(g, font, Component.translatable("summoning.simpleskills.extraction.clamped"), PAPER_X1, ly + 15, 0.65F,
                    0xFF6B4A2A, false);
        }
    }

    private int targetRow(GuiGraphicsExtractor g, int y, Component label, Component value, int valueColor) {
        g.text(font, label, RIGHT_X0, y, ShadowUi.LABEL, true);
        ShadowUi.right(g, font, value, RIGHT_X1, y, 1.0F, valueColor, true);
        return y + 12;
    }

    private void drawButtons(GuiGraphicsExtractor g, double mx, double my) {
        boolean canExtract = canExtract();
        boolean extractHover = ShadowUi.inside(mx, my, EXTRACT_X, EXTRACT_Y, EXTRACT_W, EXTRACT_H);
        ShadowUi.sprite(g, !canExtract ? "button_large_disabled" : extractHover ? "button_large_hover" : "button_large",
                EXTRACT_X, EXTRACT_Y, EXTRACT_W, EXTRACT_H);
        ShadowUi.centeredFit(g, font, Component.translatable("summoning.simpleskills.extraction.extract").withStyle(ChatFormatting.BOLD),
                CENTER_CX, EXTRACT_Y + 8, EXTRACT_W - 56, 1.0F, canExtract ? ShadowUi.TITLE : 0xFF77707F, true);
        if (extractHover && canExtract) tooltip.add(Component.translatable("summoning.simpleskills.extraction.extract_hint"));

        boolean cancelHover = ShadowUi.inside(mx, my, CANCEL_X, CANCEL_Y, CANCEL_W, CANCEL_H);
        ShadowUi.sprite(g, cancelHover ? "button_small_hover" : "button_small", CANCEL_X, CANCEL_Y, CANCEL_W, CANCEL_H);
        ShadowUi.centeredFit(g, font, Component.translatable("summoning.simpleskills.extraction.cancel"), CENTER_CX, CANCEL_Y + 3,
                CANCEL_W - 16, 0.8F, cancelHover ? ShadowUi.VALUE : ShadowUi.LABEL, true);
    }

    private String difficultyKey() {
        if (boss) return "summoning.simpleskills.difficulty.extreme";
        if (difficulty < 0.25D) return "summoning.simpleskills.difficulty.easy";
        if (difficulty < 0.45D) return "summoning.simpleskills.difficulty.moderate";
        if (difficulty < 0.72D) return "summoning.simpleskills.difficulty.hard";
        if (difficulty < 0.85D) return "summoning.simpleskills.difficulty.very_hard";
        return "summoning.simpleskills.difficulty.extreme";
    }

    private int difficultyColor() {
        if (boss || difficulty >= 0.85D) return 0xFFFF5A3C;
        if (difficulty >= 0.72D) return 0xFFFF8A5C;
        if (difficulty >= 0.45D) return 0xFFFFB347;
        if (difficulty >= 0.25D) return 0xFFE3D36B;
        return ShadowUi.GOOD;
    }

    private int chanceColor() {
        if (chance >= 0.5D) return ShadowUi.GOOD;
        if (chance >= 0.2D) return ShadowUi.GOLD;
        return ShadowUi.BAD;
    }

    private boolean canExtract() {
        return !pending && !dissipated && failTicks == 0 && attemptsUsed < maxAttempts && closeIn < 0;
    }

    // ---------------------------------------------------------------- input

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = localX(event.x());
        double my = localY(event.y());
        if (ShadowUi.inside(mx, my, EXTRACT_X, EXTRACT_Y, EXTRACT_W, EXTRACT_H)) {
            attempt();
            return true;
        }
        if (ShadowUi.inside(mx, my, CANCEL_X, CANCEL_Y, CANCEL_W, CANCEL_H)) {
            onClose();
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_SPACE) {
            attempt();
            return true;
        }
        return super.keyPressed(event);
    }

    private void attempt() {
        if (!canExtract()) return;
        if (!ClientPlayNetworking.canSend(SummoningActionPayload.TYPE)) return;
        pending = true;
        ClientPlayNetworking.send(new SummoningActionPayload(SummoningActionPayload.EXTRACT_ATTEMPT, entityId, "", 0));
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_CHIME, 0.6F, 1.0F));
    }

    @Override
    public void onClose() {
        if (ClientPlayNetworking.canSend(SummoningActionPayload.TYPE) && !dissipated) {
            ClientPlayNetworking.send(new SummoningActionPayload(SummoningActionPayload.EXTRACT_CANCEL, entityId, "", 0));
        }
        super.onClose();
    }
}
