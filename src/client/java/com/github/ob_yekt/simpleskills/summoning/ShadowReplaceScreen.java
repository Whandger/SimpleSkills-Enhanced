package com.github.ob_yekt.simpleskills.summoning;

import com.github.ob_yekt.simpleskills.prayer.PrayerAbility;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;

/**
 * Asked after extracting a creature the player already owns: the stored shadow's creature on the left, the new
 * one on the right, with what changes (level, rarity, stats, powers). The duplicate's rank is already counted;
 * the player only chooses which creature the shadow keeps. Closing the screen keeps the current one.
 */
public final class ShadowReplaceScreen extends Screen {
    private static final int W = 320;
    private static final int H = 222;
    private static final int COL_W = 142;
    private static final int LEFT_COL = 12;
    private static final int RIGHT_COL = W - 12 - COL_W;
    private static final int COL_TOP = 40;
    private static final int COL_H = 140;
    private static final int BUTTON_Y = 188;
    private static final int BUTTON_H = 18;
    private static final int ICON = 12;
    private static final int ICON_GAP = 3;

    private record Specimen(ShadowTier tier, int mobLevel, int shadowLevel, double health, double attack,
                            double armor, double power, int powers, int spell) {
        static Specimen of(JsonObject o) {
            return new Specimen(ShadowTier.byId(ShadowUi.str(o, "tier", "common")), ShadowUi.i(o, "mob_level", 1),
                    ShadowUi.i(o, "shadow_level", 1), ShadowUi.d(o, "health", 1), ShadowUi.d(o, "attack", 0),
                    ShadowUi.d(o, "armor", 0), ShadowUi.d(o, "power", 0), ShadowUi.i(o, "powers", 0),
                    ShadowUi.i(o, "spell", -1));
        }
    }

    private final String mobId;
    private final int rank;
    private final Specimen current;
    private final Specimen incoming;
    private final List<Component> tooltip = new ArrayList<>();
    private boolean answered;
    private float scale = 1.0F;
    private int left;
    private int top;

    private ShadowReplaceScreen(JsonObject json) {
        super(Component.translatable("summoning.simpleskills.replace.title"));
        this.mobId = ShadowUi.str(json, "mob", "minecraft:pig");
        this.rank = ShadowUi.i(json, "rank", 0);
        this.current = Specimen.of(json.getAsJsonObject("current"));
        this.incoming = Specimen.of(json.getAsJsonObject("incoming"));
    }

    static void open(String json) {
        try {
            Minecraft.getInstance().gui.setScreen(new ShadowReplaceScreen(JsonParser.parseString(json).getAsJsonObject()));
        } catch (RuntimeException ignored) {
            // A malformed offer simply does not open; the shadow keeps its creature.
        }
    }

    @Override
    protected void init() {
        scale = Math.min(1.0F, Math.min((width - 8) / (float) W, (height - 8) / (float) H));
        left = Math.round((width - W * scale) / 2.0F);
        top = Math.round((height - H * scale) / 2.0F);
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

        g.pose().pushMatrix();
        g.pose().translate(left, top);
        g.pose().scale(scale, scale);
        ShadowUi.frame(g, 0, 0, W, H);

        ShadowUi.outlinedCentered(g, font, Component.translatable("summoning.simpleskills.replace.title")
                .withStyle(ChatFormatting.BOLD), W / 2.0F, 11, 1.3F, ShadowUi.TITLE, 0xFF1A0E2C);
        ShadowUi.centeredFit(g, font, Component.translatable("summoning.simpleskills.replace.subtitle",
                ShadowUi.mobName(mobId), rank), W / 2.0F, 26, W - 30, 0.8F, ShadowUi.LABEL, true);

        drawColumn(g, mx, my, LEFT_COL, current, null,
                Component.translatable("summoning.simpleskills.replace.current"));
        drawColumn(g, mx, my, RIGHT_COL, incoming, current,
                Component.translatable("summoning.simpleskills.replace.incoming"));
        // Arrow between the columns.
        ShadowUi.centered(g, font, Component.literal("➤"), W / 2.0F, COL_TOP + 60, 1.4F, ShadowUi.GOLD, true);

        boolean keepHover = ShadowUi.inside(mx, my, LEFT_COL, BUTTON_Y, COL_W, BUTTON_H);
        boolean swapHover = ShadowUi.inside(mx, my, RIGHT_COL, BUTTON_Y, COL_W, BUTTON_H);
        ShadowUi.button(g, font, Component.translatable("summoning.simpleskills.replace.keep"),
                LEFT_COL, BUTTON_Y, COL_W, BUTTON_H, keepHover, true, ShadowUi.VIOLET);
        ShadowUi.button(g, font, Component.translatable("summoning.simpleskills.replace.swap"),
                RIGHT_COL, BUTTON_Y, COL_W, BUTTON_H, swapHover, true, ShadowUi.GOOD);
        ShadowUi.centeredFit(g, font, Component.translatable("summoning.simpleskills.replace.hint"),
                W / 2.0F, H - 13, W - 24, 0.62F, ShadowUi.MUTED, false);
        g.pose().popMatrix();

        if (!tooltip.isEmpty()) g.setTooltipForNextFrame(font, tooltip, Optional.empty(), mouseX, mouseY);
    }

    /** One creature; {@code compare} (the current one) turns the values of the new creature into differences. */
    private void drawColumn(GuiGraphicsExtractor g, double mx, double my, int x, Specimen s, Specimen compare,
                            Component heading) {
        ShadowUi.panel(g, x, COL_TOP, COL_W, COL_H, compare != null);
        int cx = x + COL_W / 2;
        ShadowUi.centered(g, font, heading.copy().withStyle(ChatFormatting.BOLD), cx, COL_TOP + 5, 0.85F,
                ShadowUi.HEADER, true);

        // Rarity badge in the plate colour.
        int rarity = MobHealthBarRenderer.rarityColor(s.tier());
        Component tierName = Component.translatable("summoning.simpleskills.tier." + s.tier().name().toLowerCase(Locale.ROOT));
        int badgeW = (int) (font.width(tierName) * 0.75F) + 14;
        g.fill(cx - badgeW / 2 - 1, COL_TOP + 16, cx + badgeW / 2 + 1, COL_TOP + 27, ShadowUi.darken(rarity));
        g.fill(cx - badgeW / 2, COL_TOP + 17, cx + badgeW / 2, COL_TOP + 26, ShadowUi.CARD_BG);
        g.fill(cx - badgeW / 2, COL_TOP + 17, cx + badgeW / 2, COL_TOP + 18, rarity);
        ShadowUi.centered(g, font, Component.literal(tierName.getString().toUpperCase(Locale.ROOT)),
                cx, COL_TOP + 18.5F, 0.75F, rarity, true);
        if (compare != null && s.tier() != compare.tier()) {
            boolean up = s.tier().ordinal() > compare.tier().ordinal();
            ShadowUi.text(g, font, Component.literal(up ? "▲" : "▼"), cx + badgeW / 2 + 3, COL_TOP + 18,
                    0.75F, up ? ShadowUi.GOOD : ShadowUi.BAD, true);
        }

        int y = COL_TOP + 33;
        y = row(g, x, y, "summoning.simpleskills.replace.mob_level", "Lv " + s.mobLevel(),
                compare == null ? 0 : s.mobLevel() - compare.mobLevel(), false);
        y = row(g, x, y, "summoning.simpleskills.replace.shadow_level", "Lv " + s.shadowLevel(),
                compare == null ? 0 : s.shadowLevel() - compare.shadowLevel(), false);
        y = row(g, x, y, "summoning.simpleskills.replace.health", ShadowUi.fmt(round1(s.health())),
                compare == null ? 0 : round1(s.health()) - round1(compare.health()), true);
        y = row(g, x, y, "summoning.simpleskills.replace.attack", ShadowUi.fmt(round1(s.attack())),
                compare == null ? 0 : round1(s.attack()) - round1(compare.attack()), true);
        y = row(g, x, y, "summoning.simpleskills.replace.armor", ShadowUi.fmt(round1(s.armor())),
                compare == null ? 0 : round1(s.armor()) - round1(compare.armor()), true);
        y = row(g, x, y, "summoning.simpleskills.replace.power", ShadowUi.fmt(Math.round(s.power())),
                compare == null ? 0 : Math.round(s.power()) - Math.round(compare.power()), false);

        ShadowUi.divider(g, x + 6, x + COL_W - 6, y + 1);
        ShadowUi.text(g, font, Component.translatable("summoning.simpleskills.replace.powers"), x + 7, y + 5, 0.75F,
                ShadowUi.LABEL, false);
        drawPowers(g, mx, my, x + 7, y + 14, s, compare == null ? incoming : current, compare == null);
        if (WildMobPower.MAGIC.in(s.powers())) {
            PrayerAbility[] all = PrayerAbility.values();
            if (s.spell() >= 0 && s.spell() < all.length) {
                Component spell = Component.translatable("summoning.simpleskills.replace.spell",
                        Component.translatable(all[s.spell()].translationKey()));
                ShadowUi.text(g, font, spell, x + 7, COL_TOP + COL_H - 10, 0.7F, ShadowUi.VIOLET_BRIGHT, false);
            }
        }
    }

    private int row(GuiGraphicsExtractor g, int x, int y, String labelKey, String value, double delta, boolean decimal) {
        ShadowUi.text(g, font, Component.translatable(labelKey), x + 7, y, 0.75F, ShadowUi.LABEL, false);
        float valueRight = x + COL_W - 7 - (delta != 0 ? 34 : 0);
        ShadowUi.right(g, font, Component.literal(value), valueRight, y, 0.8F, ShadowUi.VALUE, false);
        if (delta != 0) {
            String sign = delta > 0 ? "▲" : "▼";
            String amount = decimal ? ShadowUi.fmt(round1(Math.abs(delta))) : Long.toString(Math.round(Math.abs(delta)));
            ShadowUi.right(g, font, Component.literal(sign + amount), x + COL_W - 7, y, 0.72F,
                    delta > 0 ? ShadowUi.GOOD : ShadowUi.BAD, false);
        }
        return y + 11;
    }

    /**
     * Power icons; a power only one side has is framed (green on the new creature, red on the current one),
     * so what is gained and what is lost reads at a glance.
     */
    private void drawPowers(GuiGraphicsExtractor g, double mx, double my, int x, int y, Specimen s, Specimen other,
                            boolean isCurrent) {
        List<WildMobPower> powers = WildMobPower.fromMask(s.powers());
        if (powers.isEmpty()) {
            ShadowUi.text(g, font, Component.translatable("summoning.simpleskills.replace.no_powers"), x, y + 2, 0.7F,
                    ShadowUi.MUTED, false);
            return;
        }
        int perRow = (COL_W - 14 + ICON_GAP) / (ICON + ICON_GAP);
        for (int i = 0; i < powers.size(); i++) {
            WildMobPower power = powers.get(i);
            int ix = x + (i % perRow) * (ICON + ICON_GAP);
            int iy = y + (i / perRow) * (ICON + ICON_GAP);
            if (!power.in(other.powers())) {
                g.fill(ix - 1, iy - 1, ix + ICON + 1, iy + ICON + 1, isCurrent ? ShadowUi.BAD : ShadowUi.GOOD);
            }
            PowerIcons.draw(g, power, ix, iy, ICON);
            if (ShadowUi.inside(mx, my, ix, iy, ICON, ICON)) PowerIcons.tooltip(tooltip, font, power, s.spell());
        }
    }

    private static double round1(double v) {
        return Math.round(v * 10.0) / 10.0;
    }

    // ---------------------------------------------------------------- input

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = localX(event.x());
        double my = localY(event.y());
        if (ShadowUi.inside(mx, my, LEFT_COL, BUTTON_Y, COL_W, BUTTON_H)) {
            answer(SummoningActionPayload.REPLACE_KEEP);
            return true;
        }
        if (ShadowUi.inside(mx, my, RIGHT_COL, BUTTON_Y, COL_W, BUTTON_H)) {
            answer(SummoningActionPayload.REPLACE_ACCEPT);
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    private void answer(int action) {
        if (!answered && ClientPlayNetworking.canSend(SummoningActionPayload.TYPE)) {
            ClientPlayNetworking.send(new SummoningActionPayload(action, -1, mobId, 0));
        }
        answered = true;
        onClose();
    }

    @Override
    public void onClose() {
        // Leaving without choosing keeps the current creature.
        if (!answered) answer(SummoningActionPayload.REPLACE_KEEP);
        else super.onClose();
    }
}
