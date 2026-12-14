package com.github.ob_yekt.simpleskills.summoning;

import com.github.ob_yekt.simpleskills.Keybinds;
import com.github.ob_yekt.simpleskills.prayer.MagicNav;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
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
 * Shadow Grimoire, laid out like the concept art: a stone-and-rune frame (baked texture) with the level plaque,
 * the XP bar, three tabs over a 3-column card grid (owned shadows, then "???" cards for undiscovered creatures)
 * and, on the right, the selected shadow: 3D preview on a magic circle, stat line, summon / equip buttons and
 * the five appearance styles. Designed at 576 x 324 GUI pixels and scaled down to fit smaller windows.
 * Every change is a request; the server answers with a fresh snapshot.
 */
public final class ShadowGrimoireScreen extends Screen {
    static final int W = 576;
    static final int H = 324;

    // Layout (mirrors tools/build_summoning_gui.py: GRIM)
    private static final int XP_X0 = 30, XP_Y0 = 30, XP_X1 = 546, XP_Y1 = 40;
    private static final int TAB_Y = 47, TAB_W = 92, TAB_H = 16;
    private static final int[] TAB_X = {20, 114, 208};
    private static final int GRID_X = 22, GRID_Y = 70, CARD_W = 88, CARD_H = 104, GAP_X = 2, GAP_Y = 4;
    private static final int COLS = 3, ROWS = 2;
    private static final int LIST_X0 = 22, LIST_Y0 = 70, LIST_X1 = 292, LIST_Y1 = 282;
    private static final int TRACK_X = 295, TRACK_Y0 = 72, TRACK_Y1 = 280;
    private static final int FOOTER_CX = 161, FOOTER_Y = 293;
    private static final int RP_CX = 434;
    private static final int PV_X0 = 318, PV_Y0 = 78, PV_X1 = 550, PV_Y1 = 146;
    private static final int CIRCLE_X = 378, CIRCLE_Y = 113, CIRCLE_W = 112, CIRCLE_H = 30;
    private static final int FEET_Y = 128;
    private static final int ARROW_L_X = 322, ARROW_R_X = 538, ARROW_Y = 104;
    private static final int ROTATE_X = 537, ROTATE_Y = 81;
    private static final int STATS_Y = 150;
    private static final int BTN_X = 334, BTN_W = 200, BTN_H = 16, SUMMON_Y = 163, EQUIP_Y = 181;
    private static final int STYLE_HEADER_Y = 200;
    private static final int STYLE_W = 114, STYLE_H = 29;
    private static final int[][] STYLE_POS = {{318, 210}, {436, 210}, {318, 241}, {436, 241}, {377, 272}};
    private static final int CLOSE_X = 539, CLOSE_Y = 15, EXPAND_X = 26, EXPAND_Y = 15, ICON = 11;
    private static final int MILESTONE_ROW = 26;

    private static final int TAB_COLLECTION = 0;
    private static final int TAB_UPGRADES = 1;
    private static final int TAB_STATS = 2;

    private static boolean expanded;
    private float scale = 1.0F;
    private int maxRank = 10;
    private int left;
    private int top;
    private int tab = TAB_COLLECTION;
    private int scroll;
    private int milestoneScroll;
    private int ticks;
    private boolean waiting;
    private boolean autoRotate = true;
    private float yawOffset;
    private boolean dragging;
    private final List<Component> tooltip = new ArrayList<>();

    private int level = 1;
    private long xp;
    private long xpLevel;
    private long xpNext = -1;
    private String equipped = "";
    private String active = "";
    private int totalCollectable;
    private int cooldownSeconds;
    private double statScale = 1.0D;
    private final List<Shadow> shadows = new ArrayList<>();
    private final List<Integer> locked = new ArrayList<>();
    private final List<int[]> appearanceUnlocks = new ArrayList<>();
    private final List<Milestone> milestones = new ArrayList<>();
    private String selectedMob = "";

    private record Shadow(String mob, ShadowAppearance appearance, ShadowTier tier, double power, double health,
                          double attack, int kills, int rank, int mobLevel, int capturedLevel, boolean available,
                          double hp, double dmg, double spd, int level, int powers, int spell, String movement) {}

    private record Milestone(int level, String key) {}

    private ShadowGrimoireScreen() {
        super(Component.translatable("summoning.simpleskills.grimoire.title"));
    }

    // ---------------------------------------------------------------- server data

    /** Opens the grimoire, or refreshes it when already open. */
    public static void handle(String json) {
        JsonObject data;
        try {
            data = JsonParser.parseString(json).getAsJsonObject();
        } catch (RuntimeException e) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.gui.screen() instanceof ShadowGrimoireScreen) && !openRequested) return; // closed meanwhile
        openRequested = false;
        ShadowGrimoireScreen screen = mc.gui.screen() instanceof ShadowGrimoireScreen open ? open : new ShadowGrimoireScreen();
        screen.apply(data);
        screen.waiting = false;
        if (mc.gui.screen() != screen) mc.gui.setScreen(screen);
    }

    private static boolean openRequested;

    public static void requestOpen() {
        if (ClientPlayNetworking.canSend(SummoningActionPayload.TYPE)) {
            openRequested = true;
            ClientPlayNetworking.send(new SummoningActionPayload(SummoningActionPayload.GRIMOIRE_OPEN, -1, "", 0));
        }
    }

    private void apply(JsonObject data) {
        level = ShadowUi.i(data, "level", 1);
        xp = (long) ShadowUi.d(data, "xp", 0);
        xpLevel = (long) ShadowUi.d(data, "xp_level", 0);
        xpNext = (long) ShadowUi.d(data, "xp_next", -1);
        equipped = ShadowUi.str(data, "equipped", "");
        active = ShadowUi.str(data, "active", "");
        totalCollectable = ShadowUi.i(data, "total_collectable", 0);
        cooldownSeconds = ShadowUi.i(data, "cooldown_seconds", 0);
        statScale = ShadowUi.d(data, "stat_scale", 1.0D);
        maxRank = ShadowUi.i(data, "max_rank", maxRank);
        shadows.clear();
        if (data.get("shadows") instanceof JsonArray array) {
            for (JsonElement e : array) {
                JsonObject s = e.getAsJsonObject();
                shadows.add(new Shadow(ShadowUi.str(s, "mob", ""),
                        ShadowAppearance.byId(ShadowUi.str(s, "appearance", "void")),
                        ShadowTier.byId(ShadowUi.str(s, "tier", "common")),
                        ShadowUi.d(s, "power", 0), ShadowUi.d(s, "health", 0), ShadowUi.d(s, "attack", 0),
                        ShadowUi.i(s, "kills", 0), ShadowUi.i(s, "rank", 1), ShadowUi.i(s, "mob_level", 1),
                        ShadowUi.i(s, "captured_level", 1),
                        ShadowUi.b(s, "available"), ShadowUi.d(s, "hp", 0), ShadowUi.d(s, "dmg", 0),
                        ShadowUi.d(s, "spd", 1.0), ShadowUi.i(s, "level", 1), ShadowUi.i(s, "powers", 0), ShadowUi.i(s, "spell", -1),
                        ShadowUi.str(s, "movement", "walk")));
            }
        }
        // Strongest first (Mob Power Score); ties by creature id so the order stays stable.
        shadows.sort((a, b) -> {
            int byPower = Double.compare(b.power(), a.power());
            return byPower != 0 ? byPower : a.mob().compareTo(b.mob());
        });
        locked.clear();
        if (data.get("locked") instanceof JsonArray array) {
            for (JsonElement e : array) locked.add(e.getAsInt());
        }
        appearanceUnlocks.clear();
        if (data.get("appearances") instanceof JsonArray array) {
            for (JsonElement e : array) {
                JsonObject a = e.getAsJsonObject();
                appearanceUnlocks.add(new int[]{ShadowAppearance.byId(ShadowUi.str(a, "id", "void")).ordinal(),
                        ShadowUi.i(a, "unlock", 1)});
            }
        }
        milestones.clear();
        if (data.get("milestones") instanceof JsonArray array) {
            for (JsonElement e : array) {
                JsonObject m = e.getAsJsonObject();
                milestones.add(new Milestone(ShadowUi.i(m, "level", 1), ShadowUi.str(m, "key", "")));
            }
        }
        if (selected() == null && !shadows.isEmpty()) {
            // abre na sombra equipada, se houver; senão na mais forte
            selectedMob = shadows.stream().anyMatch(s -> s.mob().equals(equipped)) ? equipped : shadows.getFirst().mob();
        }
        scroll = Mth.clamp(scroll, 0, maxScroll());
        milestoneScroll = Mth.clamp(milestoneScroll, 0, maxMilestoneScroll());
    }

    private Shadow selected() {
        for (Shadow s : shadows) {
            if (s.mob().equals(selectedMob)) return s;
        }
        return null;
    }

    // ---------------------------------------------------------------- lifecycle and layout

    @Override
    protected void init() {
        float fit = Math.min((width - 8) / (float) W, (height - 8) / (float) H);
        // Native size by default; the expand icon scales the book up to fill the window (art is 2x).
        scale = expanded ? Math.min(2.0F, fit) : Math.min(1.0F, fit);
        left = Math.round((width - W * scale) / 2.0F);
        top = Math.round((height - H * scale) / 2.0F);
    }

    @Override
    public void tick() {
        ticks++;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Botões de navegação (livro de magias / summons) à direita do grimório; -1 se não couberem. */
    private int navX() {
        int x = Math.round(left + W * scale) + 8;
        return x + MagicNav.SIZE + 2 <= width ? x : -1;
    }

    private int navY(MagicNav.Page page) {
        return top + Math.round(40 * scale) + (page == MagicNav.Page.SUMMONS ? MagicNav.SIZE + 8 : 0);
    }

    private double localX(double screenX) { return (screenX - left) / scale; }
    private double localY(double screenY) { return (screenY - top) / scale; }
    /** Local -> screen, for entity pictures (they ignore the GUI pose). */
    private int sx(float x) { return Math.round(left + x * scale); }
    private int sy(float y) { return Math.round(top + y * scale); }

    private int totalCards() { return shadows.size() + locked.size(); }
    private int maxScroll() { return Math.max(0, (totalCards() + COLS - 1) / COLS - ROWS); }
    private int milestoneRows() { return (LIST_Y1 - LIST_Y0) / MILESTONE_ROW; }
    private int maxMilestoneScroll() { return Math.max(0, milestones.size() - milestoneRows()); }

    private int cardX(int slot) { return GRID_X + (slot % COLS) * (CARD_W + GAP_X); }
    private int cardY(int slot) { return GRID_Y + (slot / COLS) * (CARD_H + GAP_Y); }

    private int unlockLevel(ShadowAppearance app) {
        for (int[] entry : appearanceUnlocks) {
            if (entry[0] == app.ordinal()) return entry[1];
        }
        return app.unlockLevel();
    }

    private float yaw(float t) {
        return (autoRotate && !dragging ? t * 1.2F : 0.0F) + yawOffset;
    }

    // ---------------------------------------------------------------- rendering

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(g, mouseX, mouseY, partialTick);
        tooltip.clear();
        double mx = localX(mouseX);
        double my = localY(mouseY);
        float t = ticks + partialTick;

        g.pose().pushMatrix();
        g.pose().translate(left, top);
        g.pose().scale(scale, scale);
        ShadowUi.background(g, ShadowUi.GRIMOIRE_BG, W, H);
        drawHeader(g, mx, my);
        drawTabs(g, mx, my);
        switch (tab) {
            case TAB_UPGRADES -> drawUpgrades(g, mx, my);
            case TAB_STATS -> drawStats(g, mx, my);
            default -> drawCollection(g, mx, my, t);
        }
        drawFooter(g);
        drawSelected(g, mx, my, t);
        g.pose().popMatrix();

        int navX = navX();
        if (navX >= 0) {
            MagicNav.draw(g, MagicNav.Page.SKILLBOOK, MagicNav.Page.SUMMONS, navX, navY(MagicNav.Page.SKILLBOOK), mouseX, mouseY, tooltip);
            MagicNav.draw(g, MagicNav.Page.SUMMONS, MagicNav.Page.SUMMONS, navX, navY(MagicNav.Page.SUMMONS), mouseX, mouseY, tooltip);
        }

        if (!tooltip.isEmpty()) g.setTooltipForNextFrame(font, tooltip, Optional.empty(), mouseX, mouseY);
    }

    private void drawHeader(GuiGraphicsExtractor g, double mx, double my) {
        Component plaque = Component.translatable("summoning.simpleskills.grimoire.plaque", level).withStyle(ChatFormatting.BOLD);
        ShadowUi.centeredFit(g, font, plaque, W / 2.0F, 9, 250, 1.0F, ShadowUi.TITLE, true);

        boolean expandHover = ShadowUi.inside(mx, my, EXPAND_X, EXPAND_Y, ICON, ICON);
        ShadowUi.sprite(g, "icon_expand", EXPAND_X, EXPAND_Y, ICON, ICON, expandHover || expanded ? 0xFFFFFFFF : 0xB0FFFFFF);
        if (expandHover) tooltip.add(Component.translatable(expanded ? "summoning.simpleskills.grimoire.shrink"
                : "summoning.simpleskills.grimoire.expand"));
        boolean closeHover = ShadowUi.inside(mx, my, CLOSE_X, CLOSE_Y, ICON, ICON);
        ShadowUi.sprite(g, closeHover ? "icon_close_hover" : "icon_close", CLOSE_X, CLOSE_Y, ICON, ICON);

        // XP bar: progress inside the current level, as in "XP: 14,850 / 22,000 [ LEVEL 34 ]"
        boolean max = xpNext < 0;
        double progress = max || xpNext <= xpLevel ? 1.0D : (xp - xpLevel) / (double) (xpNext - xpLevel);
        ShadowUi.spriteBar(g, "bar_purple", XP_X0, XP_Y0, XP_X1 - XP_X0, XP_Y1 - XP_Y0, progress);
        Component xpText = max
                ? Component.translatable("summoning.simpleskills.grimoire.xp_max", ShadowUi.grouped(xp))
                : Component.translatable("summoning.simpleskills.grimoire.xp", ShadowUi.grouped(xp - xpLevel),
                ShadowUi.grouped(xpNext - xpLevel));
        g.text(font, xpText, XP_X0 + 10, XP_Y0 + 1, ShadowUi.VALUE, true);
        Component levelTag = Component.translatable("summoning.simpleskills.grimoire.level_tag", level).withStyle(ChatFormatting.BOLD);
        ShadowUi.right(g, font, levelTag, XP_X1 - 8, XP_Y0 + 1, 1.0F, ShadowUi.GOLD, true);
        if (ShadowUi.inside(mx, my, XP_X0, XP_Y0, XP_X1 - XP_X0, XP_Y1 - XP_Y0) && !max) {
            tooltip.add(Component.translatable("summoning.simpleskills.grimoire.xp_total", ShadowUi.grouped(xp)));
            tooltip.add(Component.translatable("summoning.simpleskills.grimoire.xp_left", ShadowUi.grouped(xpNext - xp))
                    .withStyle(ChatFormatting.GRAY));
        }
    }

    private void drawTabs(GuiGraphicsExtractor g, double mx, double my) {
        String[] keys = {"summoning.simpleskills.grimoire.tab.collection", "summoning.simpleskills.grimoire.tab.upgrades",
                "summoning.simpleskills.grimoire.tab.stats"};
        String[] icons = {"icon_book", "icon_upgrade", "icon_stats"};
        for (int i = 0; i < keys.length; i++) {
            int x = TAB_X[i];
            boolean hover = ShadowUi.inside(mx, my, x, TAB_Y, TAB_W, TAB_H);
            ShadowUi.sprite(g, tab == i ? "tab_selected" : hover ? "tab_hover" : "tab", x, TAB_Y, TAB_W, TAB_H);
            ShadowUi.sprite(g, icons[i], x + 6, TAB_Y + 3, 10, 10);
            Component label = Component.translatable(keys[i]);
            float s = ShadowUi.fit(font, label, TAB_W - 24, 1.0F);
            ShadowUi.text(g, font, label, x + 19, TAB_Y + 4 + (8 - 8 * s) / 2.0F, s,
                    tab == i ? ShadowUi.TITLE : hover ? ShadowUi.VALUE : ShadowUi.LABEL, true);
        }
    }

    // ----- collection

    private void drawCollection(GuiGraphicsExtractor g, double mx, double my, float t) {
        int owned = shadows.size();
        if (totalCards() == 0) {
            ShadowUi.centered(g, font, Component.translatable("summoning.simpleskills.grimoire.empty"), 157, 160, 1.0F, ShadowUi.MUTED, true);
            return;
        }
        for (int slot = 0; slot < COLS * ROWS; slot++) {
            int index = scroll * COLS + slot;
            if (index >= totalCards()) break;
            int x = cardX(slot);
            int y = cardY(slot);
            boolean hover = ShadowUi.inside(mx, my, x, y, CARD_W, CARD_H);
            if (index < owned) {
                drawCard(g, shadows.get(index), x, y, hover, t);
            } else {
                drawLockedCard(g, locked.get(index - owned), x, y, hover);
            }
        }
        if (maxScroll() > 0) {
            int trackH = TRACK_Y1 - TRACK_Y0;
            int rows = (totalCards() + COLS - 1) / COLS;
            int thumbH = Math.max(16, trackH * ROWS / rows);
            int thumbY = TRACK_Y0 + (trackH - thumbH) * scroll / maxScroll();
            ShadowUi.sprite(g, "scroll_thumb", TRACK_X, thumbY, 4, thumbH);
        }
    }

    private void drawCard(GuiGraphicsExtractor g, Shadow s, int x, int y, boolean hover, float t) {
        boolean isEquipped = s.mob().equals(equipped);
        boolean isSelected = s.mob().equals(selectedMob);
        ShadowUi.sprite(g, isEquipped ? "card_equipped" : "card_" + s.tier().id(), x, y, CARD_W, CARD_H);

        ShadowUi.sprite(g, "icon_star", x + 4, y + 4, 9, 9);
        if (s.rank() > 0) {
            ShadowUi.text(g, font, Component.literal(Integer.toString(s.rank())), x + 14, y + 5.5F, 0.75F, ShadowUi.GOLD, true);
        }
        ShadowUi.right(g, font, Component.translatable("summoning.simpleskills.grimoire.lvl", s.level()), x + CARD_W - 5, y + 5.5F,
                0.75F, ShadowUi.VALUE, true);

        if (s.available()) {
            // Three-quarter view facing left, like the Grimoire concept; hovered/selected cards turn slowly.
            float yaw = hover || isSelected ? 40.0F + t * 2.0F : 40.0F;
            ShadowPreview.draw(g, s.mob(), s.appearance(), sx(x + 6), sy(y + 13), sx(x + CARD_W - 6), sy(y + 62),
                    yaw, t, 1.0F, 0.0F, 1.0F * scale);
        } else {
            ShadowUi.centered(g, font, Component.literal("?"), x + CARD_W / 2.0F, y + 36, 1.5F, ShadowUi.MUTED, true);
        }
        if (isEquipped) {
            ShadowUi.sprite(g, "badge_equipped", x + 18, y + 63, 52, 10);
            ShadowUi.sprite(g, "icon_check", x + 21, y + 64, 8, 8);
            ShadowUi.text(g, font, Component.translatable("summoning.simpleskills.grimoire.badge_equipped").withStyle(ChatFormatting.BOLD),
                    x + 31, y + 65.5F, 0.6F, 0xFFEFFFF0, false);
        }
        ShadowUi.centeredFit(g, font, Component.translatable("summoning.simpleskills.shadow_name", ShadowUi.mobName(s.mob())),
                x + CARD_W / 2.0F, y + 76, CARD_W - 8, 1.0F, ShadowUi.VALUE, true);
        Component tier = Component.literal("[").append(Component.translatable(s.tier().translationKey())).append("]");
        ShadowUi.centered(g, font, tier, x + CARD_W / 2.0F, y + 88, 0.85F, s.tier().color(), true);

        if (isSelected) ShadowUi.sprite(g, "card_selected", x, y, CARD_W, CARD_H);
        else if (hover) ShadowUi.sprite(g, "card_hover", x, y, CARD_W, CARD_H);
        if (hover) {
            tooltip.add(ShadowUi.mobName(s.mob()).copy().withStyle(ChatFormatting.BOLD));
            tooltip.add(Component.translatable(s.tier().translationKey()).withColor(s.tier().color() & 0xFFFFFF));
            tooltip.add(Component.translatable("summoning.simpleskills.grimoire.rank", s.rank()).withStyle(ChatFormatting.GRAY));
            tooltip.add(Component.translatable("summoning.simpleskills.grimoire.kills", s.kills()).withStyle(ChatFormatting.GRAY));
            if (!isEquipped) tooltip.add(Component.translatable("summoning.simpleskills.grimoire.double_click").withStyle(ChatFormatting.DARK_GRAY));
        }
    }

    private void drawLockedCard(GuiGraphicsExtractor g, int recommended, int x, int y, boolean hover) {
        ShadowUi.sprite(g, "card_locked", x, y, CARD_W, CARD_H);
        ShadowUi.sprite(g, "icon_lock", x + CARD_W / 2 - 7, y + 24, 14, 16);
        ShadowUi.centered(g, font, Component.literal("???").withStyle(ChatFormatting.BOLD), x + CARD_W / 2.0F, y + 52, 1.0F,
                0xFF8C8698, true);
        Component rec = Component.translatable("summoning.simpleskills.grimoire.recommended", recommended);
        ShadowUi.centeredFit(g, font, rec, x + CARD_W / 2.0F, y + 70, CARD_W - 8, 0.75F,
                recommended > level ? 0xFFE0524F : 0xFF8C8698, true);
        if (hover) {
            ShadowUi.sprite(g, "card_hover", x, y, CARD_W, CARD_H);
            tooltip.add(Component.translatable("summoning.simpleskills.grimoire.locked_title").withStyle(ChatFormatting.BOLD));
            tooltip.add(Component.translatable("summoning.simpleskills.grimoire.locked_hint").withStyle(ChatFormatting.GRAY));
        }
    }

    // ----- upgrades (milestones)

    private void drawUpgrades(GuiGraphicsExtractor g, double mx, double my) {
        int rows = milestoneRows();
        g.enableScissor(LIST_X0, LIST_Y0, LIST_X1, LIST_Y1);
        for (int r = 0; r < rows; r++) {
            int index = milestoneScroll + r;
            if (index >= milestones.size()) break;
            Milestone m = milestones.get(index);
            int y = LIST_Y0 + r * MILESTONE_ROW;
            boolean unlocked = level >= m.level();
            g.fill(LIST_X0, y + 1, LIST_X1, y + MILESTONE_ROW - 1, unlocked ? 0x40603AA8 : 0x30000000);
            g.fill(LIST_X0, y + MILESTONE_ROW - 1, LIST_X1, y + MILESTONE_ROW, 0x50705A9A);
            ShadowUi.sprite(g, unlocked ? "orb_current" : "orb_empty", LIST_X0 + 2, y + 2, 22, 22);
            ShadowUi.centered(g, font, Component.literal(Integer.toString(m.level())).withStyle(ChatFormatting.BOLD),
                    LIST_X0 + 13, y + 9, 0.85F, unlocked ? 0xFFFFFFFF : 0xFF8C8698, true);
            Component name = Component.translatable(m.key());
            g.text(font, name, LIST_X0 + 30, y + 4, unlocked ? ShadowUi.VALUE : ShadowUi.MUTED, true);
            Component state = Component.translatable(unlocked ? "summoning.simpleskills.grimoire.unlocked"
                    : "summoning.simpleskills.grimoire.unlocks_at", m.level());
            ShadowUi.right(g, font, state, LIST_X1 - 4, y + 5, 0.7F, unlocked ? ShadowUi.GOOD : 0xFFE0524F, true);
            ShadowUi.wrapped(g, font, Component.translatable(m.key() + ".desc"), LIST_X0 + 30, y + 15, LIST_X1 - LIST_X0 - 34,
                    0.7F, unlocked ? ShadowUi.VIOLET_BRIGHT : 0xFF6E6680, false, 1);
            if (ShadowUi.inside(mx, my, LIST_X0, y, LIST_X1 - LIST_X0, MILESTONE_ROW)) {
                tooltip.add(name.copy().withStyle(ChatFormatting.BOLD));
                tooltip.add(Component.translatable(m.key() + ".desc").withStyle(ChatFormatting.GRAY));
            }
        }
        g.disableScissor();
        if (maxMilestoneScroll() > 0) {
            int trackH = TRACK_Y1 - TRACK_Y0;
            int thumbH = Math.max(16, trackH * rows / milestones.size());
            int thumbY = TRACK_Y0 + (trackH - thumbH) * milestoneScroll / maxMilestoneScroll();
            ShadowUi.sprite(g, "scroll_thumb", TRACK_X, thumbY, 4, thumbH);
        }
    }

    // ----- summon stats

    private void drawStats(GuiGraphicsExtractor g, double mx, double my) {
        int x = LIST_X0 + 6;
        int w = LIST_X1 - LIST_X0 - 12;
        int y = LIST_Y0 + 4;
        g.text(font, Component.translatable("summoning.simpleskills.grimoire.stats.general").withStyle(ChatFormatting.BOLD),
                x, y, ShadowUi.HEADER, true);
        y += 13;
        int totalKills = 0;
        for (Shadow s : shadows) totalKills += s.kills();
        y = statRow(g, x, y, w, "summoning.simpleskills.grimoire.stats.level", Integer.toString(level));
        y = statRow(g, x, y, w, "summoning.simpleskills.grimoire.stats.scale", String.format(Locale.ROOT, "x%.2f", statScale));
        y = statRow(g, x, y, w, "summoning.simpleskills.grimoire.stats.cooldown", cooldownSeconds + "s");
        y = statRow(g, x, y, w, "summoning.simpleskills.grimoire.stats.count", shadows.size() + " / " + totalCollectable);
        y = statRow(g, x, y, w, "summoning.simpleskills.grimoire.stats.total_kills", ShadowUi.grouped(totalKills));
        y += 4;
        Shadow s = selected();
        if (s == null) return;
        g.text(font, Component.translatable("summoning.simpleskills.shadow_name", ShadowUi.mobName(s.mob())).withStyle(ChatFormatting.BOLD),
                x, y, ShadowUi.HEADER, true);
        y += 13;
        y = statRow(g, x, y, w, "summoning.simpleskills.stat.rank", s.rank() + " / " + maxRank);
        y = statRow(g, x, y, w, "summoning.simpleskills.grimoire.stats.mob_level", Integer.toString(s.mobLevel()));
        y = statRow(g, x, y, w, "summoning.simpleskills.stat.kills", ShadowUi.grouped(s.kills()));
        y = statRow(g, x, y, w, "summoning.simpleskills.stat.captured", Integer.toString(s.capturedLevel()));
        y = statRow(g, x, y, w, "summoning.simpleskills.stat.power", ShadowUi.fmt(Math.round(s.power())));
        y = statRow(g, x, y, w, "summoning.simpleskills.grimoire.stats.original",
                ShadowUi.fmt(s.health()) + " HP  /  " + ShadowUi.fmt(s.attack()) + " ATK");
        y = statRow(g, x, y, w, "summoning.simpleskills.grimoire.stats.shadow",
                Math.round(s.hp()) + " HP  /  " + ShadowUi.fmt(Math.round(s.dmg() * 10.0D) / 10.0D) + " DMG");
        y = drawPowers(g, mx, my, x, y, w, s);
        if (!"walk".equals(s.movement())) {
            Component trait = Component.translatable("summoning.simpleskills.grimoire.trait." + s.movement());
            g.text(font, Component.literal("• ").append(trait), x, y, ShadowUi.VIOLET_BRIGHT, true);
        }
    }

    /** The creature's wild powers, carried by its shadow: icons flowing right of the label, with tooltips. */
    private int drawPowers(GuiGraphicsExtractor g, double mx, double my, int x, int y, int w, Shadow s) {
        Component label = Component.translatable("summoning.simpleskills.replace.powers");
        g.text(font, label, x, y, ShadowUi.LABEL, true);
        List<WildMobPower> powers = WildMobPower.fromMask(s.powers());
        if (powers.isEmpty()) {
            ShadowUi.right(g, font, Component.translatable("summoning.simpleskills.replace.no_powers"), x + w, y, 1.0F,
                    ShadowUi.MUTED, true);
            g.fill(x, y + 10, x + w, y + 11, 0x30705A9A);
            return y + 13;
        }
        int icon = 10;
        int step = icon + 2;
        int startX = x + font.width(label) + 6;
        int perRow = Math.max(1, (x + w - startX + 2) / step);
        for (int i = 0; i < powers.size(); i++) {
            WildMobPower power = powers.get(i);
            int ix = startX + (i % perRow) * step;
            int iy = y - 1 + (i / perRow) * step;
            PowerIcons.draw(g, power, ix, iy, icon);
            if (ShadowUi.inside(mx, my, ix, iy, icon, icon)) PowerIcons.tooltip(tooltip, font, power, s.spell());
        }
        int rows = (powers.size() + perRow - 1) / perRow;
        int bottom = y - 1 + rows * step;
        g.fill(x, bottom, x + w, bottom + 1, 0x30705A9A);
        return bottom + 3;
    }

    private int statRow(GuiGraphicsExtractor g, int x, int y, int w, String key, String value) {
        g.text(font, Component.translatable(key), x, y, ShadowUi.LABEL, true);
        ShadowUi.right(g, font, Component.literal(value), x + w, y, 1.0F, ShadowUi.VALUE, true);
        g.fill(x, y + 10, x + w, y + 11, 0x30705A9A);
        return y + 13;
    }

    private void drawFooter(GuiGraphicsExtractor g) {
        Component activeName = active.isEmpty() ? Component.translatable("summoning.simpleskills.grimoire.none")
                : Component.translatable("summoning.simpleskills.shadow_name", ShadowUi.mobName(active));
        Component footer = Component.translatable("summoning.simpleskills.grimoire.footer", shadows.size(), totalCollectable, activeName);
        ShadowUi.centeredFit(g, font, footer, FOOTER_CX, FOOTER_Y, 280, 1.0F, ShadowUi.LABEL, true);
    }

    // ----- right panel: the selected shadow

    private void drawSelected(GuiGraphicsExtractor g, double mx, double my, float t) {
        Shadow s = selected();
        ShadowUi.magicCircle(g, CIRCLE_X, CIRCLE_Y, CIRCLE_W, CIRCLE_H, t, 0xFFFFFFFF);
        if (s == null) {
            Component none = Component.translatable("summoning.simpleskills.grimoire.no_shadow").withStyle(ChatFormatting.BOLD);
            ShadowUi.centeredFit(g, font, none, RP_CX, 53, 232, 1.5F, ShadowUi.HEADER, true);
            ShadowUi.wrapped(g, font, Component.translatable("summoning.simpleskills.grimoire.empty_hint"), PV_X0 + 6, PV_Y0 + 8,
                    PV_X1 - PV_X0 - 12, 1.0F, ShadowUi.LABEL, true, 4);
            drawButtons(g, mx, my, null);
            drawStyles(g, mx, my, null, t);
            return;
        }
        Component name = Component.translatable("summoning.simpleskills.shadow_name", ShadowUi.mobName(s.mob()));
        Component title = Component.literal(name.getString().toUpperCase(Locale.ROOT)).withStyle(ChatFormatting.BOLD);
        ShadowUi.centeredFit(g, font, title, RP_CX, 51, 232, 1.5F, ShadowUi.HEADER, true);
        Component tier = Component.literal("(").append(Component.translatable(s.tier().translationKey())).append(")");
        ShadowUi.centered(g, font, tier, RP_CX, 66, 1.0F, s.tier().color(), true);

        // 3D preview standing on the circle
        if (s.available()) {
            ShadowPreview.draw(g, s.mob(), s.appearance(), sx(PV_X0 + 16), sy(PV_Y0 + 3), sx(PV_X1 - 16), sy(PV_Y1 - 4),
                    yaw(t), t, 1.0F, 0.0F, (PV_Y1 - 4 - FEET_Y) * scale);
        } else {
            ShadowUi.centered(g, font, Component.translatable("summoning.simpleskills.grimoire.unavailable"), RP_CX, 104, 1.0F,
                    ShadowUi.MUTED, true);
        }
        boolean leftHover = ShadowUi.inside(mx, my, ARROW_L_X, ARROW_Y, 10, 16);
        boolean rightHover = ShadowUi.inside(mx, my, ARROW_R_X, ARROW_Y, 10, 16);
        if (shadows.size() > 1) {
            ShadowUi.sprite(g, leftHover ? "arrow_left_hover" : "arrow_left", ARROW_L_X, ARROW_Y, 10, 16);
            ShadowUi.sprite(g, rightHover ? "arrow_right_hover" : "arrow_right", ARROW_R_X, ARROW_Y, 10, 16);
        }
        boolean rotateHover = ShadowUi.inside(mx, my, ROTATE_X, ROTATE_Y, 10, 10);
        ShadowUi.sprite(g, "icon_rotate", ROTATE_X, ROTATE_Y, 10, 10, autoRotate || rotateHover ? 0xFFFFFFFF : 0x80FFFFFF);
        if (rotateHover) tooltip.add(Component.translatable("summoning.simpleskills.grimoire.rotate"));

        Component stats = Component.translatable("summoning.simpleskills.grimoire.statline", Math.round(s.hp()),
                ShadowUi.fmt(Math.round(s.dmg() * 10.0D) / 10.0D), String.format(Locale.ROOT, "%.2f", s.spd()));
        ShadowUi.centeredFit(g, font, stats, RP_CX, STATS_Y, 226, 1.0F, ShadowUi.VALUE, true);

        drawButtons(g, mx, my, s);
        drawStyles(g, mx, my, s, t);
    }

    private void drawButtons(GuiGraphicsExtractor g, double mx, double my, Shadow s) {
        boolean isEquipped = s != null && s.mob().equals(equipped);
        boolean isActive = isEquipped && s.mob().equals(active);
        boolean summonEnabled = !waiting && isEquipped && s.available();
        boolean summonHover = ShadowUi.inside(mx, my, BTN_X, SUMMON_Y, BTN_W, BTN_H);
        String summonSprite = !summonEnabled ? (isActive ? "button_active" : "button_disabled")
                : isActive ? "button_active" : summonHover ? "button_hover" : "button";
        ShadowUi.sprite(g, summonSprite, BTN_X, SUMMON_Y, BTN_W, BTN_H);
        Component summonLabel = Component.translatable(isActive ? "summoning.simpleskills.grimoire.summon_active"
                : "summoning.simpleskills.grimoire.summon").withStyle(ChatFormatting.BOLD);
        ShadowUi.centeredFit(g, font, summonLabel, RP_CX, SUMMON_Y + 4, BTN_W - 44, 1.0F,
                summonEnabled || isActive ? ShadowUi.TITLE : 0xFF77707F, true);
        if (summonHover) {
            if (isActive) tooltip.add(Component.translatable("summoning.simpleskills.grimoire.dismiss_hint"));
            else if (s != null && !isEquipped) tooltip.add(Component.translatable("summoning.simpleskills.grimoire.equip_first"));
        }

        boolean equipEnabled = !waiting && s != null && s.available();
        boolean equipHover = ShadowUi.inside(mx, my, BTN_X, EQUIP_Y, BTN_W, BTN_H);
        ShadowUi.sprite(g, !equipEnabled ? "button_disabled" : equipHover ? "button_hover" : "button", BTN_X, EQUIP_Y, BTN_W, BTN_H);
        Component equipLabel = Component.translatable(isEquipped ? "summoning.simpleskills.grimoire.unequip"
                : "summoning.simpleskills.grimoire.equip").withStyle(ChatFormatting.BOLD);
        ShadowUi.centeredFit(g, font, equipLabel, RP_CX, EQUIP_Y + 4, BTN_W - 44, 1.0F,
                equipEnabled ? ShadowUi.TITLE : 0xFF77707F, true);
    }

    private void drawStyles(GuiGraphicsExtractor g, double mx, double my, Shadow s, float t) {
        Component header = Component.translatable("summoning.simpleskills.grimoire.styles").withStyle(ChatFormatting.BOLD);
        int tw = font.width(header);
        ShadowUi.centered(g, font, header, RP_CX, STYLE_HEADER_Y, 1.0F, ShadowUi.HEADER, true);
        int lineY = STYLE_HEADER_Y + 4;
        g.fillGradient(PV_X0 + 2, lineY, RP_CX - tw / 2 - 6, lineY + 1, 0x008A5CD6, 0xFF8A5CD6);
        g.fill(PV_X0 + 2, lineY, RP_CX - tw / 2 - 6, lineY + 1, 0x808A5CD6);
        g.fill(RP_CX + tw / 2 + 6, lineY, PV_X1 - 2, lineY + 1, 0x808A5CD6);
        ShadowUi.orb(g, RP_CX - tw / 2 - 6, lineY, 2, ShadowUi.VIOLET_BRIGHT);
        ShadowUi.orb(g, RP_CX + tw / 2 + 6, lineY, 2, ShadowUi.VIOLET_BRIGHT);

        ShadowAppearance[] styles = ShadowAppearance.values();
        for (int i = 0; i < styles.length && i < STYLE_POS.length; i++) {
            ShadowAppearance app = styles[i];
            int bx = STYLE_POS[i][0];
            int by = STYLE_POS[i][1];
            int unlock = unlockLevel(app);
            boolean unlocked = level >= unlock;
            boolean current = s != null && s.appearance() == app;
            boolean hover = ShadowUi.inside(mx, my, bx, by, STYLE_W, STYLE_H);
            String sprite = !unlocked ? "style_locked" : current ? "style_selected" : hover && s != null ? "style_hover" : "style";
            ShadowUi.sprite(g, sprite, bx, by, STYLE_W, STYLE_H);
            if (s != null && s.available()) {
                ShadowPreview.draw(g, s.mob(), app, sx(bx + 2), sy(by + 2), sx(bx + 25), sy(by + STYLE_H - 2),
                        35.0F + (hover ? t * 3.0F : 0.0F), t, unlocked ? 1.0F : 0.35F, 0.0F, 1.0F * scale);
            }
            if (!unlocked) ShadowUi.sprite(g, "icon_lock", bx + 8, by + 8, 10, 12, 0xD0FFFFFF);
            int color = 0xFF000000 | app.primaryColor();
            Component label = Component.literal("[" + Component.translatable(app.translationKey()).getString()
                    .toUpperCase(Locale.ROOT) + "]").withStyle(ChatFormatting.BOLD);
            float ls = ShadowUi.fit(font, label, STYLE_W - 40, 1.0F);
            ShadowUi.text(g, font, label, bx + 28, by + 4, ls, unlocked ? color : 0xFF6E6680, true);
            if (current) ShadowUi.sprite(g, "icon_check", bx + STYLE_W - 11, by + 4, 8, 8);
            String descText = Component.translatable(app.translationKey() + ".desc").getString();
            Component desc = !unlocked ? Component.translatable("summoning.simpleskills.grimoire.unlocks_at", unlock)
                    : current ? Component.literal("(").append(Component.translatable("summoning.simpleskills.grimoire.style_active", descText)).append(")")
                    : Component.literal("(" + capitalize(descText) + ")");
            ShadowUi.wrapped(g, font, desc, bx + 28, by + 14, STYLE_W - 32, 0.72F,
                    unlocked ? (current ? ShadowUi.VALUE : ShadowUi.LABEL) : 0xFFE0524F, false, 2);
            if (hover) {
                tooltip.add(Component.translatable(app.translationKey()).withColor(app.primaryColor() & 0xFFFFFF));
                tooltip.add(Component.literal(capitalize(descText)).withStyle(ChatFormatting.GRAY));
                if (!unlocked) tooltip.add(Component.translatable("summoning.simpleskills.grimoire.unlocks_at", unlock)
                        .withStyle(ChatFormatting.RED));
            }
        }
    }

    private static String capitalize(String text) {
        return text.isEmpty() ? text : text.substring(0, 1).toUpperCase(Locale.ROOT) + text.substring(1);
    }

    // ---------------------------------------------------------------- input

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        int navX = navX();
        if (navX >= 0) {
            for (MagicNav.Page page : MagicNav.Page.values()) {
                if (MagicNav.click(page, MagicNav.Page.SUMMONS, navX, navY(page), event.x(), event.y())) return true;
            }
        }
        double mx = localX(event.x());
        double my = localY(event.y());
        if (ShadowUi.inside(mx, my, CLOSE_X, CLOSE_Y, ICON, ICON)) {
            onClose();
            return true;
        }
        if (ShadowUi.inside(mx, my, EXPAND_X, EXPAND_Y, ICON, ICON)) {
            expanded = !expanded;
            init();
            click();
            return true;
        }
        for (int i = 0; i < TAB_X.length; i++) {
            if (ShadowUi.inside(mx, my, TAB_X[i], TAB_Y, TAB_W, TAB_H)) {
                if (tab != i) click();
                tab = i;
                return true;
            }
        }
        if (tab == TAB_COLLECTION) {
            for (int slot = 0; slot < COLS * ROWS; slot++) {
                int index = scroll * COLS + slot;
                if (index >= shadows.size()) break;
                if (ShadowUi.inside(mx, my, cardX(slot), cardY(slot), CARD_W, CARD_H)) {
                    selectedMob = shadows.get(index).mob();
                    click();
                    if (doubleClick && !waiting && !selectedMob.equals(equipped)) send(SummoningActionPayload.EQUIP, selectedMob, 0);
                    return true;
                }
            }
        }
        if (shadows.size() > 1) {
            if (ShadowUi.inside(mx, my, ARROW_L_X, ARROW_Y, 10, 16)) {
                cycle(-1);
                return true;
            }
            if (ShadowUi.inside(mx, my, ARROW_R_X, ARROW_Y, 10, 16)) {
                cycle(1);
                return true;
            }
        }
        if (ShadowUi.inside(mx, my, ROTATE_X, ROTATE_Y, 10, 10)) {
            autoRotate = !autoRotate;
            click();
            return true;
        }
        Shadow s = selected();
        if (s != null && !waiting) {
            boolean isEquipped = s.mob().equals(equipped);
            if (ShadowUi.inside(mx, my, BTN_X, SUMMON_Y, BTN_W, BTN_H) && isEquipped && s.available()) {
                send(SummoningActionPayload.SUMMON_TOGGLE, s.mob(), 1);
                return true;
            }
            if (ShadowUi.inside(mx, my, BTN_X, EQUIP_Y, BTN_W, BTN_H) && s.available()) {
                send(isEquipped ? SummoningActionPayload.UNEQUIP : SummoningActionPayload.EQUIP, s.mob(), 0);
                return true;
            }
            ShadowAppearance[] styles = ShadowAppearance.values();
            for (int i = 0; i < styles.length && i < STYLE_POS.length; i++) {
                if (ShadowUi.inside(mx, my, STYLE_POS[i][0], STYLE_POS[i][1], STYLE_W, STYLE_H)) {
                    ShadowAppearance app = styles[i];
                    if (level >= unlockLevel(app) && app != s.appearance()) send(SummoningActionPayload.APPEARANCE, s.mob(), app.ordinal());
                    return true;
                }
            }
        }
        if (ShadowUi.inside(mx, my, PV_X0, PV_Y0, PV_X1 - PV_X0, PV_Y1 - PV_Y0)) {
            dragging = true;
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (dragging) {
            yawOffset += (float) (dx / scale) * 1.8F;
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (dragging) {
            dragging = false;
            if (autoRotate) yawOffset -= ticks * 1.2F;
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        double mx = localX(x);
        double my = localY(y);
        if (ShadowUi.inside(mx, my, LIST_X0, LIST_Y0, TRACK_X + 6 - LIST_X0, LIST_Y1 - LIST_Y0)) {
            int delta = -(int) Math.signum(scrollY);
            if (tab == TAB_COLLECTION) scroll = Mth.clamp(scroll + delta, 0, maxScroll());
            else if (tab == TAB_UPGRADES) milestoneScroll = Mth.clamp(milestoneScroll + delta, 0, maxMilestoneScroll());
            return true;
        }
        return super.mouseScrolled(x, y, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (Keybinds.OPEN_SHADOW_GRIMOIRE_KEY.matches(event)) {
            onClose();
            return true;
        }
        if (event.key() == InputConstants.KEY_LEFT) {
            cycle(-1);
            return true;
        }
        if (event.key() == InputConstants.KEY_RIGHT) {
            cycle(1);
            return true;
        }
        return super.keyPressed(event);
    }

    private void cycle(int direction) {
        if (shadows.isEmpty()) return;
        int index = 0;
        for (int i = 0; i < shadows.size(); i++) {
            if (shadows.get(i).mob().equals(selectedMob)) index = i;
        }
        index = Math.floorMod(index + direction, shadows.size());
        selectedMob = shadows.get(index).mob();
        int row = index / COLS;
        if (row < scroll) scroll = row;
        else if (row >= scroll + ROWS) scroll = row - ROWS + 1;
        click();
    }

    private void click() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.0F, 0.35F));
    }

    private void send(int action, String id, int value) {
        if (!ClientPlayNetworking.canSend(SummoningActionPayload.TYPE)) return;
        waiting = true;
        ClientPlayNetworking.send(new SummoningActionPayload(action, -1, id, value));
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_CHIME, 1.0F, 0.8F));
    }
}
