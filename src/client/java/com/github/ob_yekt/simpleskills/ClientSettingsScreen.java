package com.github.ob_yekt.simpleskills;

import com.github.ob_yekt.simpleskills.managers.ModdedEquipment;
import com.github.ob_yekt.simpleskills.prayer.fx.PrayerVfxStyles;
import com.google.gson.JsonObject;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;

/**
 * SimpleSkills settings opened with O. Client preferences remain local, while the Game and Level
 * Woodcutting, Defense, Level and Game tabs edit server-owned progression settings (operators only).
 */
public final class ClientSettingsScreen extends Screen {
    private static final int PANEL_WIDTH = 620;
    private static final int PANEL_HEIGHT = 320;

    private static final int SIDE = 14;
    private static final int CLOSE_SIZE = 18;
    private static final int CLOSE_Y = 5;

    private static final int TAB_Y = 30;
    private static final int TAB_H = 18;
    private static final int TAB_GAP = 3;

    private static final int BUTTON_W = 96;
    private static final int BUTTON_H = 18;
    private static final int BUTTON_X = PANEL_WIDTH - SIDE - BUTTON_W;
    private static final int BUTTON_Y = 60;
    private static final int HUD_ROW2_Y = 106;
    private static final int PRAYER_ROW2_Y = 132;
    private static final int PRAYER_ROW3_Y = 184;
    private static final int HUD_ROW3_Y = 152;
    private static final int WORLD_DANGER_Y = 222;
    /** Rows of the equipment debuff steppers on the Game tab (kept clear of the World Danger toggle). */
    private static final int[] GAME_ROWS = {110, 136, 162, 188};

    private static final int STEP_W = 20;
    private static final int STEP_H = 16;
    private static final int LEVEL_PLUS_X = PANEL_WIDTH - SIDE - STEP_W;
    private static final int LEVEL_VALUE_X = LEVEL_PLUS_X - 44;
    private static final int LEVEL_MINUS_X = LEVEL_VALUE_X - 24;
    private static final int LEVEL_VALUE_W = 38;

    private static final int GAME_MODE_X = PANEL_WIDTH - SIDE - 132;
    private static final int GAME_MODE_Y = 49;
    private static final int GAME_MODE_W = 132;
    private static final int GAME_MODE_H = 20;
    private static final int GAME_MINUS_X = PANEL_WIDTH - SIDE - STEP_W * 2 - 48;
    private static final int GAME_VALUE_X = GAME_MINUS_X + STEP_W + 4;
    private static final int GAME_VALUE_W = 44;
    private static final int GAME_PLUS_X = GAME_VALUE_X + GAME_VALUE_W + 4;

    // Level > Other mods: the equipment of other mods the server found.
    private static final int MODDED_BAR_Y = 92;
    private static final int MODDED_LIST_Y = 114;
    private static final int MODDED_ROW_H = 20;
    private static final int MODDED_ROWS = 8;
    private static final int MODDED_TOGGLE_X = SIDE;
    private static final int MODDED_TOGGLE_W = 150;
    private static final int MODDED_MOD_X = MODDED_TOGGLE_X + MODDED_TOGGLE_W + 6;
    private static final int MODDED_MOD_W = 170;
    private static final int MODDED_TYPE_X = MODDED_MOD_X + MODDED_MOD_W + 6;
    private static final int MODDED_TYPE_W = 120;
    private static final int MODDED_META_X = 300;
    /** "auto": a plain label while an item follows its suggested level, a button back to it otherwise. */
    private static final int MODDED_RESET_W = 30;
    private static final int MODDED_RESET_X = LEVEL_MINUS_X - MODDED_RESET_W - 4;

    // Palette aligned with CraftingRevealScreen.
    private static final int GOLD = 0xFFE9CF7A;
    private static final int GOLD_BRIGHT = 0xFFFFE79E;
    private static final int GOLD_DARK = 0xFF7D5F28;
    private static final int IRON_LIGHT = 0xFF3A4459;
    private static final int PANEL_BG = 0xF5111520;
    private static final int PANEL_INNER = 0xFF171D2B;
    private static final int TEXT = 0xFFF5F1E8;
    private static final int MUTED = 0xFFAAB6C8;
    private static final int DIM = 0xFF5D687A;
    private static final int ON_GREEN = 0xFF7CE89E;
    private static final int OFF_RED = 0xFFFF7A86;
    private static final int WARN = 0xFFFFC857;
    private static final int DISABLED = 0xFF586171;

    enum Tab {
        PRAYER("skill.simpleskills.name.prayer"),
        CRAFTING("gui.simpleskills.settings.tab.crafting"),
        FISHING("skill.simpleskills.name.fishing"),
        ENCHANTING("skill.simpleskills.name.enchanting"),
        WOODCUTTING("gui.simpleskills.settings.tab.woodcutting"),
        DEFENSE("gui.simpleskills.settings.tab.defense"),
        SUMMONS("gui.simpleskills.settings.tab.summons"),
        HUD("gui.simpleskills.settings.tab.hud"),
        LEVEL("gui.simpleskills.settings.tab.level"),
        GAME("gui.simpleskills.settings.tab.game");

        final String key;

        Tab(String key) {
            this.key = key;
        }
    }

    private enum LevelCategory {
        TOOLS("tools", "gui.simpleskills.settings.level.category.tools",
                new String[]{"wood", "gold", "stone", "copper", "iron", "diamond", "netherite", "crimson_crystal"}),
        ARMOR("armor", "gui.simpleskills.settings.level.category.armor",
                new String[]{"leather", "gold", "copper", "chainmail", "turtle", "iron", "diamond", "netherite", "crimson_crystal"}),
        WEAPONS("weapons", "gui.simpleskills.settings.level.category.weapons",
                new String[]{"wood", "gold", "stone", "copper", "iron", "diamond", "netherite", "crimson_crystal"}),
        SPECIAL_WEAPONS("special_weapons", "gui.simpleskills.settings.level.category.special_weapons",
                new String[]{"bow", "crossbow", "trident", "abyssal_bow", "katana_ultimo_juramento",
                        "abyssal_king_sword", "seraphic_blade"}),
        SPECIAL_ARMOR("special_armor", "gui.simpleskills.settings.level.category.special_armor",
                new String[]{"elytra"}),
        SHIELDS("shields", "gui.simpleskills.settings.level.category.shields",
                new String[]{"vanilla", "glowstone", "diamond_glowstone", "netherite_glowstone"}),
        /** Equipment of other mods, listed item by item (see {@link ModdedEquipment}). */
        MODDED("modded_equipment", "gui.simpleskills.settings.level.category.modded", new String[0]);

        final String jsonKey;
        final String titleKey;
        final String[] materials;

        LevelCategory(String jsonKey, String titleKey, String[] materials) {
            this.jsonKey = jsonKey;
            this.titleKey = titleKey;
            this.materials = materials;
        }
    }

    private Tab activeTab = Tab.PRAYER;
    private LevelCategory activeLevelCategory = LevelCategory.TOOLS;
    /** First row shown in the Other mods list. */
    private int moddedScroll;
    /** 0 = every mod, otherwise the position of the mod in the sorted list of mods, from 1. */
    private int moddedModFilter;
    /** 0 = every type, otherwise {@link ModdedEquipment.Group} ordinal + 1. */
    private int moddedGroupFilter;
    private final Map<String, ItemStack> moddedStacks = new HashMap<>();
    private int mouseScreenX;
    private int mouseScreenY;
    private float uiScale = 1.0F;
    private int panelLeft;
    private int panelTop;

    /** Screen to return to on close (the K menu or the Chronicle it was opened from). */
    private final net.minecraft.client.gui.screens.Screen parent;

    public ClientSettingsScreen(net.minecraft.client.gui.screens.Screen parent) {
        super(Component.translatable("gui.simpleskills.settings.title"));
        this.parent = parent;
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    @Override
    protected void init() {
        float fit = Math.min((this.width - 20.0F) / PANEL_WIDTH, (this.height - 20.0F) / PANEL_HEIGHT);
        this.uiScale = Math.max(0.1F, Math.min(1.0F, fit));
        this.panelLeft = Math.round((this.width - PANEL_WIDTH * this.uiScale) / 2.0F);
        this.panelTop = Math.round((this.height - PANEL_HEIGHT * this.uiScale) / 2.0F);
        EquipmentSettingsClientState.request();
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(graphics, mouseX, mouseY, partialTick);
        graphics.fill(0, 0, this.width, this.height, 0xB005070C);
        this.mouseScreenX = mouseX;
        this.mouseScreenY = mouseY;

        double localX = (mouseX - panelLeft) / uiScale;
        double localY = (mouseY - panelTop) / uiScale;

        graphics.pose().pushMatrix();
        graphics.pose().translate(panelLeft, panelTop);
        graphics.pose().scale(uiScale, uiScale);

        drawFrame(graphics);
        centered(graphics, Component.translatable("gui.simpleskills.settings.title"), 11, GOLD_BRIGHT);
        graphics.fill(SIDE, 24, PANEL_WIDTH - SIDE, 25, GOLD_DARK);
        drawCloseButton(graphics, localX, localY);
        drawTabs(graphics, localX, localY);
        drawActiveTab(graphics, localX, localY);
        centered(graphics, Component.translatable("gui.simpleskills.settings.hint"), PANEL_HEIGHT - 17, MUTED);

        graphics.pose().popMatrix();
    }

    private void drawFrame(GuiGraphicsExtractor graphics) {
        graphics.fill(-2, -2, PANEL_WIDTH + 2, PANEL_HEIGHT + 2, GOLD_DARK);
        graphics.fill(-1, -1, PANEL_WIDTH + 1, PANEL_HEIGHT + 1, GOLD);
        graphics.fill(0, 0, PANEL_WIDTH, PANEL_HEIGHT, PANEL_BG);
        graphics.fill(6, 6, PANEL_WIDTH - 6, PANEL_HEIGHT - 6, PANEL_INNER);
        outline(graphics, 6, 6, PANEL_WIDTH - 12, PANEL_HEIGHT - 12, IRON_LIGHT);
    }

    private void drawCloseButton(GuiGraphicsExtractor graphics, double localX, double localY) {
        int x = closeX();
        boolean hover = inside(localX, localY, x, CLOSE_Y, CLOSE_SIZE, CLOSE_SIZE);
        graphics.fill(x, CLOSE_Y, x + CLOSE_SIZE, CLOSE_Y + CLOSE_SIZE,
                hover ? 0xFF3B1822 : 0xFF141924);
        outline(graphics, x, CLOSE_Y, CLOSE_SIZE, CLOSE_SIZE,
                hover ? 0xFFFF6B7A : GOLD_DARK);
        centeredIn(graphics, Component.literal("×"), x, CLOSE_Y + 5, CLOSE_SIZE,
                hover ? 0xFFFFD6DA : GOLD_BRIGHT);
    }

    private void drawTabs(GuiGraphicsExtractor graphics, double localX, double localY) {
        Tab[] tabs = Tab.values();
        int tabWidth = tabWidth();
        for (int i = 0; i < tabs.length; i++) {
            Tab tab = tabs[i];
            int x = tabX(i);
            boolean active = tab == activeTab;
            boolean hover = inside(localX, localY, x, TAB_Y, tabWidth, TAB_H);
            int bg = active ? 0xFF2B2316 : (hover ? 0xFF1C2130 : 0xFF151A26);
            int border = active ? GOLD_BRIGHT : (hover ? GOLD_DARK : IRON_LIGHT);
            int text = active ? GOLD_BRIGHT : (hover ? TEXT : MUTED);

            graphics.fill(x, TAB_Y, x + tabWidth, TAB_Y + TAB_H, bg);
            outline(graphics, x, TAB_Y, tabWidth, TAB_H, border);
            if (active) {
                graphics.fill(x + 2, TAB_Y + TAB_H - 2, x + tabWidth - 2,
                        TAB_Y + TAB_H - 1, GOLD_BRIGHT);
            }
            centeredFitted(graphics, Component.translatable(tab.key), x, TAB_Y + 5, tabWidth, text);
        }
    }

    private void drawActiveTab(GuiGraphicsExtractor graphics, double localX, double localY) {
        switch (activeTab) {
            case PRAYER -> drawPrayerTab(graphics, localX, localY);
            case CRAFTING -> drawToggleTab(graphics, localX, localY,
                    "gui.simpleskills.settings.crafting.reveal",
                    "gui.simpleskills.settings.crafting.reveal_desc",
                    "gui.simpleskills.settings.crafting.reveal_off",
                    ClientConfig.isCraftingRevealEnabled());
            case FISHING -> {
                drawToggleTab(graphics, localX, localY,
                        "gui.simpleskills.settings.fishing.minigame",
                        "gui.simpleskills.settings.fishing.minigame_desc",
                        "gui.simpleskills.settings.fishing.minigame_off",
                        ClientConfig.isFishingMinigameEnabled());
                drawWarning(graphics, "gui.simpleskills.settings.fishing.minigame_warning", 116);
            }
            case ENCHANTING -> drawToggleTab(graphics, localX, localY,
                    "gui.simpleskills.settings.enchanting.minigame",
                    "gui.simpleskills.settings.enchanting.minigame_desc",
                    "gui.simpleskills.settings.enchanting.minigame_off",
                    ClientConfig.isEnchantingMinigameEnabled());
            case HUD -> drawHudTab(graphics, localX, localY);
            case SUMMONS -> drawSummonsTab(graphics, localX, localY);
            case WOODCUTTING -> drawWoodcuttingTab(graphics, localX, localY);
            case LEVEL -> drawLevelTab(graphics, localX, localY);
            case GAME -> drawGameTab(graphics, localX, localY);
            case DEFENSE -> drawDefenseTab(graphics, localX, localY);
        }
    }

    private void drawToggleTab(GuiGraphicsExtractor graphics, double localX, double localY,
                               String titleKey, String descKey, String offKey, boolean on) {
        drawToggleRow(graphics, localX, localY, BUTTON_Y, titleKey, descKey, offKey, on);
    }

    private void drawToggleRow(GuiGraphicsExtractor graphics, double localX, double localY, int rowY,
                               String titleKey, String descKey, String offKey, boolean on) {
        graphics.text(this.font, Component.translatable(titleKey), SIDE + 2, rowY + 5, TEXT, true);
        graphics.text(this.font, Component.translatable(descKey), SIDE + 2, rowY + 26, MUTED, false);
        graphics.text(this.font, Component.translatable(offKey), SIDE + 2, rowY + 38, DIM, false);

        boolean hover = inside(localX, localY, BUTTON_X, rowY, BUTTON_W, BUTTON_H);
        int border = on ? (hover ? GOLD_BRIGHT : ON_GREEN) : (hover ? 0xFFFF9AA4 : OFF_RED);
        drawButton(graphics, rowY, border, hover);
        Component label = Component.translatable(
                on ? "gui.simpleskills.settings.state_on" : "gui.simpleskills.settings.state_off");
        centeredIn(graphics, label, BUTTON_X, rowY + 5, BUTTON_W, border);
    }

    private void drawPrayerTab(GuiGraphicsExtractor graphics, double localX, double localY) {
        drawToggleTab(graphics, localX, localY,
                "gui.simpleskills.settings.prayer.aimbot",
                "gui.simpleskills.settings.prayer.aimbot_desc",
                "gui.simpleskills.settings.prayer.aimbot_off",
                ClientConfig.isPrayerAimbotEnabled());

        PrayerVfxStyles style = PrayerVfxStyles.active();
        graphics.text(this.font, Component.translatable("gui.simpleskills.settings.prayer.vfx"),
                SIDE + 2, PRAYER_ROW2_Y + 5, TEXT, true);
        graphics.text(this.font, Component.translatable("gui.simpleskills.settings.prayer.vfx_desc"),
                SIDE + 2, PRAYER_ROW2_Y + 26, MUTED, false);
        graphics.text(this.font, Component.translatable(style.descriptionKey()),
                SIDE + 2, PRAYER_ROW2_Y + 38, DIM, false);
        boolean hover = inside(localX, localY, BUTTON_X, PRAYER_ROW2_Y, BUTTON_W, BUTTON_H);
        int border = hover ? GOLD_BRIGHT : GOLD_DARK;
        drawButton(graphics, PRAYER_ROW2_Y, border, hover);
        centeredIn(graphics, Component.translatable(style.displayNameKey()), BUTTON_X, PRAYER_ROW2_Y + 5, BUTTON_W,
                GOLD_BRIGHT);

        drawToggleRow(graphics, localX, localY, PRAYER_ROW3_Y,
                "gui.simpleskills.settings.prayer.friendly_fire",
                "gui.simpleskills.settings.prayer.friendly_fire_desc",
                "gui.simpleskills.settings.prayer.friendly_fire_off",
                ClientConfig.isPrayerFriendlyFireEnabled());
    }

    private void drawWarning(GuiGraphicsExtractor graphics, String key, int y) {
        drawWrapped(graphics, Component.translatable(key), SIDE + 2, y,
                PANEL_WIDTH - (SIDE + 2) * 2, WARN, 10);
    }

    private void drawHudTab(GuiGraphicsExtractor graphics, double localX, double localY) {
        graphics.text(this.font, Component.translatable("gui.simpleskills.settings.hud.position"),
                SIDE + 2, BUTTON_Y + 5, TEXT, true);
        graphics.text(this.font, Component.translatable("gui.simpleskills.settings.hud.desc"),
                SIDE + 2, 86, MUTED, false);

        boolean hover = inside(localX, localY, BUTTON_X, BUTTON_Y, BUTTON_W, BUTTON_H);
        int border = hover ? GOLD_BRIGHT : GOLD_DARK;
        drawButton(graphics, BUTTON_Y, border, hover);
        centeredIn(graphics, Component.literal(ClientConfig.getHudPosition().name()),
                BUTTON_X, BUTTON_Y + 5, BUTTON_W, GOLD_BRIGHT);

        boolean on = ClientConfig.isHudEnabled();
        graphics.text(this.font, Component.translatable("gui.simpleskills.settings.hud.visible"),
                SIDE + 2, HUD_ROW2_Y + 5, TEXT, true);
        graphics.text(this.font, Component.translatable("gui.simpleskills.settings.hud.visible_desc"),
                SIDE + 2, HUD_ROW2_Y + 32, MUTED, false);
        boolean hover2 = inside(localX, localY, BUTTON_X, HUD_ROW2_Y, BUTTON_W, BUTTON_H);
        int border2 = on ? (hover2 ? GOLD_BRIGHT : ON_GREEN) : (hover2 ? 0xFFFF9AA4 : OFF_RED);
        drawButton(graphics, HUD_ROW2_Y, border2, hover2);
        Component label2 = Component.translatable(
                on ? "gui.simpleskills.settings.state_on" : "gui.simpleskills.settings.state_off");
        centeredIn(graphics, label2, BUTTON_X, HUD_ROW2_Y + 5, BUTTON_W, border2);

        drawToggleRow(graphics, localX, localY, HUD_ROW3_Y,
                "gui.simpleskills.settings.hud.world_danger",
                "gui.simpleskills.settings.hud.world_danger_desc",
                "gui.simpleskills.settings.hud.world_danger_off",
                ClientConfig.isWorldDangerHudEnabled());
    }

    /** Server-wide Summoning switch (operators only), stored in config.json like the Woodcutting option. */
    private void drawSummonsTab(GuiGraphicsExtractor graphics, double localX, double localY) {
        JsonObject snapshot = EquipmentSettingsClientState.getSnapshot();
        if (snapshot == null || !snapshot.has("summons") || !snapshot.get("summons").isJsonObject()) {
            drawSettingsUnavailable(graphics);
            return;
        }
        boolean enabled = getBoolean(snapshot.getAsJsonObject("summons"), "enabled", true);
        boolean editable = EquipmentSettingsClientState.canEdit();
        graphics.text(this.font, Component.translatable("gui.simpleskills.settings.summons.enabled"),
                SIDE + 2, BUTTON_Y + 5, TEXT, true);
        drawWrapped(graphics, Component.translatable("gui.simpleskills.settings.summons.enabled_desc"),
                SIDE + 2, 80, PANEL_WIDTH - (SIDE + 2) * 2, MUTED, 11);
        drawServerToggle(graphics, localX, localY, BUTTON_Y, enabled, editable);
        graphics.text(this.font, Component.translatable(enabled
                        ? "gui.simpleskills.settings.summons.enabled_hint"
                        : "gui.simpleskills.settings.summons.disabled_hint"),
                SIDE + 2, 124, enabled ? MUTED : WARN, false);
        graphics.text(this.font, Component.translatable(editable
                        ? "gui.simpleskills.settings.server.changes_save"
                        : "gui.simpleskills.settings.server.read_only"),
                SIDE + 2, 270, editable ? MUTED : WARN, false);
    }

    private void drawServerToggle(GuiGraphicsExtractor graphics, double localX, double localY, int rowY,
                                  boolean enabled, boolean editable) {
        boolean hover = inside(localX, localY, BUTTON_X, rowY, BUTTON_W, BUTTON_H);
        int border = !editable ? DISABLED
                : enabled ? (hover ? GOLD_BRIGHT : ON_GREEN) : (hover ? 0xFFFF9AA4 : OFF_RED);
        drawButton(graphics, rowY, border, hover && editable);
        Component label = Component.translatable(enabled
                ? "gui.simpleskills.settings.state_on" : "gui.simpleskills.settings.state_off");
        centeredIn(graphics, label, BUTTON_X, rowY + 5, BUTTON_W, editable ? border : MUTED);
    }

    private void drawWoodcuttingTab(GuiGraphicsExtractor graphics, double localX, double localY) {
        JsonObject snapshot = EquipmentSettingsClientState.getSnapshot();
        if (snapshot == null || !snapshot.has("woodcutting")
                || !snapshot.get("woodcutting").isJsonObject()) {
            drawSettingsUnavailable(graphics);
            return;
        }

        JsonObject woodcutting = snapshot.getAsJsonObject("woodcutting");
        boolean enabled = !woodcutting.has("count_all_tree_blocks")
                || getBoolean(woodcutting, "count_all_tree_blocks", true);
        boolean editable = EquipmentSettingsClientState.canEdit();

        graphics.text(this.font, Component.translatable("gui.simpleskills.settings.woodcutting.count_all_blocks"),
                SIDE + 2, BUTTON_Y + 5, TEXT, true);
        drawWrapped(graphics, Component.translatable("gui.simpleskills.settings.woodcutting.count_all_blocks_desc"),
                SIDE + 2, 80, PANEL_WIDTH - (SIDE + 2) * 2, MUTED, 11);

        boolean hover = inside(localX, localY, BUTTON_X, BUTTON_Y, BUTTON_W, BUTTON_H);
        int border = !editable ? DISABLED
                : enabled ? (hover ? GOLD_BRIGHT : ON_GREEN) : (hover ? 0xFFFF9AA4 : OFF_RED);
        drawButton(graphics, BUTTON_Y, border, hover && editable);
        Component label = Component.translatable(enabled
                ? "gui.simpleskills.settings.state_on" : "gui.simpleskills.settings.state_off");
        centeredIn(graphics, label, BUTTON_X, BUTTON_Y + 5, BUTTON_W, editable ? border : MUTED);

        graphics.text(this.font, Component.translatable(enabled
                        ? "gui.simpleskills.settings.woodcutting.enabled_hint"
                        : "gui.simpleskills.settings.woodcutting.disabled_hint"),
                SIDE + 2, 112, enabled ? MUTED : WARN, false);
        graphics.text(this.font, Component.translatable(editable
                        ? "gui.simpleskills.settings.server.changes_save"
                        : "gui.simpleskills.settings.server.read_only"),
                SIDE + 2, 270, editable ? MUTED : WARN, false);
    }

    private void drawDefenseTab(GuiGraphicsExtractor graphics, double localX, double localY) {
        JsonObject snapshot = EquipmentSettingsClientState.getSnapshot();
        if (snapshot == null || !snapshot.has("defense") || !snapshot.get("defense").isJsonObject()) {
            drawSettingsUnavailable(graphics);
            return;
        }

        JsonObject defense = snapshot.getAsJsonObject("defense");
        boolean editable = EquipmentSettingsClientState.canEdit();
        float xp = getFloat(defense, "walking_xp_per_100_blocks_per_armor_piece", 50.0F);

        graphics.text(this.font, Component.translatable("gui.simpleskills.settings.defense.walking_xp"),
                SIDE + 2, 76, TEXT, true);
        drawWrapped(graphics, Component.translatable("gui.simpleskills.settings.defense.walking_xp_desc"),
                SIDE + 2, 94, PANEL_WIDTH - (SIDE + 2) * 2, MUTED, 11);
        drawGameSetting(graphics, localX, localY, 144,
                "gui.simpleskills.settings.defense.xp_per_piece",
                String.format(Locale.ROOT, "%.0f XP", xp), editable);

        graphics.text(this.font, Component.translatable("gui.simpleskills.settings.defense.full_set_preview",
                        String.format(Locale.ROOT, "%.0f", xp * 4.0F)),
                SIDE + 2, 184, GOLD_BRIGHT, false);
        graphics.text(this.font, Component.translatable(editable
                        ? "gui.simpleskills.settings.server.changes_save"
                        : "gui.simpleskills.settings.server.read_only"),
                SIDE + 2, 270, editable ? MUTED : WARN, false);
    }

    private void drawGameTab(GuiGraphicsExtractor graphics, double localX, double localY) {
        JsonObject snapshot = EquipmentSettingsClientState.getSnapshot();
        if (snapshot == null || !snapshot.has("game") || !snapshot.get("game").isJsonObject()) {
            drawSettingsUnavailable(graphics);
            return;
        }

        JsonObject game = snapshot.getAsJsonObject("game");
        String mode = game.has("equipment_level_mode")
                ? game.get("equipment_level_mode").getAsString() : "RESTRICT";
        boolean debuff = "DEBUFF".equalsIgnoreCase(mode);
        boolean editable = EquipmentSettingsClientState.canEdit();

        graphics.text(this.font, Component.translatable("gui.simpleskills.settings.game.mode"),
                SIDE + 2, GAME_MODE_Y + 6, TEXT, true);
        boolean hoverMode = inside(localX, localY, GAME_MODE_X, GAME_MODE_Y, GAME_MODE_W, GAME_MODE_H);
        int modeColor = debuff ? OFF_RED : ON_GREEN;
        drawCustomButton(graphics, GAME_MODE_X, GAME_MODE_Y, GAME_MODE_W, GAME_MODE_H,
                editable ? (hoverMode ? GOLD_BRIGHT : modeColor) : DISABLED, hoverMode && editable);
        centeredIn(graphics, Component.literal(mode), GAME_MODE_X, GAME_MODE_Y + 6,
                GAME_MODE_W, editable ? modeColor : MUTED);

        drawWrapped(graphics, Component.translatable(debuff
                        ? "gui.simpleskills.settings.game.debuff_desc"
                        : "gui.simpleskills.settings.game.restrict_desc"),
                SIDE + 2, 76, PANEL_WIDTH - (SIDE + 2) * 2, MUTED, 10);

        float perLevel = getFloat(game, "debuff_per_missing_level_percent", 1.5F);
        float maxPenalty = getFloat(game, "maximum_equipment_debuff_percent", 60.0F);
        int slownessGap = getInt(game, "armor_slowness_level_gap", 10);
        int maxSlowness = getInt(game, "armor_slowness_max_amplifier", 2);

        drawGameSetting(graphics, localX, localY, GAME_ROWS[0],
                "gui.simpleskills.settings.game.per_level",
                String.format(Locale.ROOT, "%.1f%%", perLevel), debuff && editable);
        drawGameSetting(graphics, localX, localY, GAME_ROWS[1],
                "gui.simpleskills.settings.game.max_penalty",
                String.format(Locale.ROOT, "%.0f%%", maxPenalty), debuff && editable);
        drawGameSetting(graphics, localX, localY, GAME_ROWS[2],
                "gui.simpleskills.settings.game.slowness_gap",
                slownessGap + " " + Component.translatable("gui.simpleskills.settings.game.levels_suffix").getString(), debuff && editable);
        drawGameSetting(graphics, localX, localY, GAME_ROWS[3],
                "gui.simpleskills.settings.game.max_slowness",
                roman(maxSlowness + 1), debuff && editable);

        JsonObject danger = snapshot.has("world_danger") && snapshot.get("world_danger").isJsonObject()
                ? snapshot.getAsJsonObject("world_danger") : new JsonObject();
        boolean dangerOn = getBoolean(danger, "enabled", true);
        graphics.fill(SIDE + 2, WORLD_DANGER_Y - 4, PANEL_WIDTH - SIDE - 2, WORLD_DANGER_Y - 3, IRON_LIGHT);
        graphics.text(this.font, Component.translatable("gui.simpleskills.settings.game.world_danger"),
                SIDE + 2, WORLD_DANGER_Y + 1, TEXT, true);
        graphics.text(this.font, Component.translatable(dangerOn
                        ? "gui.simpleskills.settings.game.world_danger_desc"
                        : "gui.simpleskills.settings.game.world_danger_off"),
                SIDE + 2, WORLD_DANGER_Y + 13, dangerOn ? MUTED : WARN, false);
        drawServerToggle(graphics, localX, localY, WORLD_DANGER_Y, dangerOn, editable);

        if (!editable) {
            graphics.text(this.font, Component.translatable("gui.simpleskills.settings.server.read_only"),
                    SIDE + 2, 270, WARN, false);
        } else if (!debuff) {
            graphics.text(this.font, Component.translatable("gui.simpleskills.settings.game.debuff_options_inactive"),
                    SIDE + 2, 270, DIM, false);
        } else {
            graphics.text(this.font, Component.translatable("gui.simpleskills.settings.server.changes_save"),
                    SIDE + 2, 270, MUTED, false);
        }
    }

    private void drawGameSetting(GuiGraphicsExtractor graphics, double localX, double localY, int y,
                                 String labelKey, String value, boolean enabled) {
        graphics.text(this.font, Component.translatable(labelKey), SIDE + 2, y + 5,
                enabled ? TEXT : MUTED, false);
        boolean minusHover = inside(localX, localY, GAME_MINUS_X, y, STEP_W, STEP_H);
        boolean plusHover = inside(localX, localY, GAME_PLUS_X, y, STEP_W, STEP_H);
        drawStepButton(graphics, GAME_MINUS_X, y, "−", enabled, minusHover);
        drawCustomButton(graphics, GAME_VALUE_X, y, GAME_VALUE_W, STEP_H,
                enabled ? GOLD_DARK : IRON_LIGHT, false);
        centeredIn(graphics, Component.literal(value), GAME_VALUE_X, y + 4, GAME_VALUE_W,
                enabled ? GOLD_BRIGHT : DIM);
        drawStepButton(graphics, GAME_PLUS_X, y, "+", enabled, plusHover);
    }

    private void drawLevelTab(GuiGraphicsExtractor graphics, double localX, double localY) {
        JsonObject snapshot = EquipmentSettingsClientState.getSnapshot();
        if (snapshot == null || !snapshot.has("level") || !snapshot.get("level").isJsonObject()) {
            drawSettingsUnavailable(graphics);
            return;
        }

        JsonObject level = snapshot.getAsJsonObject("level");
        boolean editable = EquipmentSettingsClientState.canEdit();
        drawLevelCategories(graphics, localX, localY);
        if (activeLevelCategory == LevelCategory.MODDED) {
            drawModdedList(graphics, localX, localY);
            return;
        }
        graphics.text(this.font, Component.translatable("gui.simpleskills.settings.level.description"),
                SIDE + 2, 77, MUTED, false);

        JsonObject category = level.has(activeLevelCategory.jsonKey)
                && level.get(activeLevelCategory.jsonKey).isJsonObject()
                ? level.getAsJsonObject(activeLevelCategory.jsonKey) : new JsonObject();
        int startY = 96;
        int rowHeight = 20;
        for (int i = 0; i < activeLevelCategory.materials.length; i++) {
            String material = activeLevelCategory.materials[i];
            int value = getInt(category, material, 0);
            int y = startY + i * rowHeight;
            boolean hovered = inside(localX, localY, SIDE, y, PANEL_WIDTH - SIDE * 2, rowHeight - 1);
            graphics.fill(SIDE, y, PANEL_WIDTH - SIDE, y + rowHeight - 1,
                    hovered ? 0xFF202838 : (i % 2 == 0 ? 0xFF151C29 : 0xFF192130));
            graphics.text(this.font, Component.translatable(
                    "gui.simpleskills.settings.level.material." + material),
                    SIDE + 7, y + 5, TEXT, false);

            boolean minusHover = inside(localX, localY, LEVEL_MINUS_X, y + 1, STEP_W, STEP_H);
            boolean plusHover = inside(localX, localY, LEVEL_PLUS_X, y + 1, STEP_W, STEP_H);
            drawStepButton(graphics, LEVEL_MINUS_X, y + 1, "−", editable, minusHover);
            drawCustomButton(graphics, LEVEL_VALUE_X, y + 1, LEVEL_VALUE_W, STEP_H,
                    editable ? GOLD_DARK : IRON_LIGHT, false);
            centeredIn(graphics, Component.literal("Lv " + value), LEVEL_VALUE_X, y + 5,
                    LEVEL_VALUE_W, editable ? GOLD_BRIGHT : DIM);
            drawStepButton(graphics, LEVEL_PLUS_X, y + 1, "+", editable, plusHover);
        }

        if (!editable) {
            graphics.text(this.font, Component.translatable("gui.simpleskills.settings.server.read_only"),
                    SIDE + 2, 284, WARN, false);
        } else {
            graphics.text(this.font, Component.translatable("gui.simpleskills.settings.server.changes_save"),
                    SIDE + 2, 284, MUTED, false);
        }
    }

    private void drawLevelCategories(GuiGraphicsExtractor graphics, double localX, double localY) {
        int width = 72;
        int gap = 3;
        for (int i = 0; i < LevelCategory.values().length; i++) {
            LevelCategory category = LevelCategory.values()[i];
            int x = SIDE + i * (width + gap);
            boolean active = category == activeLevelCategory;
            boolean hover = inside(localX, localY, x, 51, width, 18);
            int border = active ? GOLD_BRIGHT : (hover ? GOLD_DARK : IRON_LIGHT);
            drawCustomButton(graphics, x, 51, width, 18, border, hover);
            centeredIn(graphics, Component.translatable(category.titleKey), x, 56,
                    width, active ? GOLD_BRIGHT : MUTED);
        }
    }

    private void drawSettingsUnavailable(GuiGraphicsExtractor graphics) {
        String key = EquipmentSettingsClientState.isLoading()
                ? "gui.simpleskills.settings.server.loading"
                : "gui.simpleskills.settings.server.not_connected";
        drawWrapped(graphics, Component.translatable(key), SIDE + 2, 78,
                PANEL_WIDTH - (SIDE + 2) * 2, MUTED, 12);
    }

    private void drawStepButton(GuiGraphicsExtractor graphics, int x, int y, String label,
                                boolean enabled, boolean hover) {
        int border = !enabled ? DISABLED : (hover ? GOLD_BRIGHT : GOLD_DARK);
        drawCustomButton(graphics, x, y, STEP_W, STEP_H, border, enabled && hover);
        centeredIn(graphics, Component.literal(label), x, y + 3, STEP_W,
                enabled ? (hover ? GOLD_BRIGHT : TEXT) : DIM);
    }

    private void drawButton(GuiGraphicsExtractor graphics, int y, int border, boolean hover) {
        drawCustomButton(graphics, BUTTON_X, y, BUTTON_W, BUTTON_H, border, hover);
    }

    private void drawCustomButton(GuiGraphicsExtractor graphics, int x, int y, int width, int height,
                                  int border, boolean hover) {
        graphics.fill(x, y, x + width, y + height, hover ? 0xFF221B2B : 0xFF0D1018);
        outline(graphics, x, y, width, height, border);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        // Minecraft 26.3 uses SDL3 button values: left = 1.
        if (event.button() != 1) return super.mouseClicked(event, doubleClick);

        double localX = (event.x() - panelLeft) / uiScale;
        double localY = (event.y() - panelTop) / uiScale;

        if (inside(localX, localY, closeX(), CLOSE_Y, CLOSE_SIZE, CLOSE_SIZE)) {
            playUiClick();
            onClose();
            return true;
        }

        Tab[] tabs = Tab.values();
        for (int i = 0; i < tabs.length; i++) {
            if (inside(localX, localY, tabX(i), TAB_Y, tabWidth(), TAB_H)) {
                if (activeTab != tabs[i]) {
                    activeTab = tabs[i];
                    if (activeTab == Tab.WOODCUTTING || activeTab == Tab.LEVEL
                            || activeTab == Tab.GAME || activeTab == Tab.DEFENSE || activeTab == Tab.SUMMONS) {
                        EquipmentSettingsClientState.request();
                    }
                    playUiClick();
                }
                return true;
            }
        }

        if (clickActiveTab(localX, localY)) {
            playUiClick();
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    private boolean clickActiveTab(double localX, double localY) {
        if (activeTab == Tab.WOODCUTTING) return clickWoodcuttingTab(localX, localY);
        if (activeTab == Tab.GAME) return clickGameTab(localX, localY);
        if (activeTab == Tab.LEVEL) return clickLevelTab(localX, localY);
        if (activeTab == Tab.DEFENSE) return clickDefenseTab(localX, localY);
        if (activeTab == Tab.SUMMONS) return clickSummonsTab(localX, localY);

        if (activeTab == Tab.PRAYER && inside(localX, localY, BUTTON_X, PRAYER_ROW3_Y, BUTTON_W, BUTTON_H)) {
            ClientConfig.setPrayerFriendlyFireEnabled(!ClientConfig.isPrayerFriendlyFireEnabled());
            MinigameSettingsSync.push();
            return true;
        }
        if (activeTab == Tab.PRAYER && inside(localX, localY, BUTTON_X, PRAYER_ROW2_Y, BUTTON_W, BUTTON_H)) {
            ClientConfig.setPrayerVfxStyle(PrayerVfxStyles.active().next().name());
            return true;
        }
        if (activeTab == Tab.HUD && inside(localX, localY, BUTTON_X, HUD_ROW3_Y, BUTTON_W, BUTTON_H)) {
            ClientConfig.setWorldDangerHudEnabled(!ClientConfig.isWorldDangerHudEnabled());
            return true;
        }
        if (activeTab == Tab.HUD && inside(localX, localY, BUTTON_X, HUD_ROW2_Y, BUTTON_W, BUTTON_H)) {
            ClientConfig.setHudEnabled(!ClientConfig.isHudEnabled());
            SkillHudRenderer.refreshCache();
            return true;
        }
        if (!inside(localX, localY, BUTTON_X, BUTTON_Y, BUTTON_W, BUTTON_H)) return false;

        switch (activeTab) {
            case PRAYER -> {
                ClientConfig.setPrayerAimbotEnabled(!ClientConfig.isPrayerAimbotEnabled());
                MinigameSettingsSync.push();
            }
            case CRAFTING -> ClientConfig.setCraftingRevealEnabled(!ClientConfig.isCraftingRevealEnabled());
            case FISHING -> {
                ClientConfig.setFishingMinigameEnabled(!ClientConfig.isFishingMinigameEnabled());
                MinigameSettingsSync.push();
            }
            case ENCHANTING -> {
                ClientConfig.setEnchantingMinigameEnabled(!ClientConfig.isEnchantingMinigameEnabled());
                MinigameSettingsSync.push();
            }
            case HUD -> ClientConfig.cycleHudPosition();
            default -> { return false; }
        }
        return true;
    }

    private boolean clickSummonsTab(double mouseX, double mouseY) {
        JsonObject snapshot = EquipmentSettingsClientState.getSnapshot();
        if (snapshot == null || !EquipmentSettingsClientState.canEdit()
                || !inside(mouseX, mouseY, BUTTON_X, BUTTON_Y, BUTTON_W, BUTTON_H)) return false;
        if (!snapshot.has("summons") || !snapshot.get("summons").isJsonObject()) snapshot.add("summons", new JsonObject());
        JsonObject summons = snapshot.getAsJsonObject("summons");
        summons.addProperty("enabled", !getBoolean(summons, "enabled", true));
        EquipmentSettingsClientState.submit(snapshot);
        return true;
    }

    private boolean clickWoodcuttingTab(double mouseX, double mouseY) {
        JsonObject snapshot = EquipmentSettingsClientState.getSnapshot();
        if (snapshot == null || !EquipmentSettingsClientState.canEdit()
                || !inside(mouseX, mouseY, BUTTON_X, BUTTON_Y, BUTTON_W, BUTTON_H)) return false;

        JsonObject woodcutting = snapshot.getAsJsonObject("woodcutting");
        boolean current = getBoolean(woodcutting, "count_all_tree_blocks", true);
        woodcutting.addProperty("count_all_tree_blocks", !current);
        EquipmentSettingsClientState.submit(snapshot);
        return true;
    }

    private boolean clickDefenseTab(double mouseX, double mouseY) {
        JsonObject snapshot = EquipmentSettingsClientState.getSnapshot();
        if (snapshot == null || !EquipmentSettingsClientState.canEdit()) return false;
        JsonObject defense = snapshot.getAsJsonObject("defense");
        int y = 144;
        int delta = inside(mouseX, mouseY, GAME_MINUS_X, y, STEP_W, STEP_H) ? -5
                : inside(mouseX, mouseY, GAME_PLUS_X, y, STEP_W, STEP_H) ? 5 : 0;
        if (delta == 0) return false;

        float value = getFloat(defense, "walking_xp_per_100_blocks_per_armor_piece", 50.0F);
        float updated = Math.max(0.0F, Math.min(5000.0F, value + delta));
        defense.addProperty("walking_xp_per_100_blocks_per_armor_piece", updated);
        EquipmentSettingsClientState.submit(snapshot);
        return true;
    }

    private boolean clickGameTab(double mouseX, double mouseY) {
        JsonObject snapshot = EquipmentSettingsClientState.getSnapshot();
        if (snapshot == null || !EquipmentSettingsClientState.canEdit()) return false;
        JsonObject game = snapshot.getAsJsonObject("game");

        if (inside(mouseX, mouseY, BUTTON_X, WORLD_DANGER_Y, BUTTON_W, BUTTON_H)) {
            if (!snapshot.has("world_danger") || !snapshot.get("world_danger").isJsonObject()) {
                snapshot.add("world_danger", new JsonObject());
            }
            JsonObject danger = snapshot.getAsJsonObject("world_danger");
            danger.addProperty("enabled", !getBoolean(danger, "enabled", true));
            EquipmentSettingsClientState.submit(snapshot);
            return true;
        }

        if (inside(mouseX, mouseY, GAME_MODE_X, GAME_MODE_Y, GAME_MODE_W, GAME_MODE_H)) {
            String mode = getString(game, "equipment_level_mode", "RESTRICT");
            game.addProperty("equipment_level_mode", "DEBUFF".equalsIgnoreCase(mode) ? "RESTRICT" : "DEBUFF");
            EquipmentSettingsClientState.submit(snapshot);
            return true;
        }

        if (!"DEBUFF".equalsIgnoreCase(getString(game, "equipment_level_mode", "RESTRICT"))) return false;
        int[] rows = GAME_ROWS;
        for (int index = 0; index < rows.length; index++) {
            int y = rows[index];
            int delta = inside(mouseX, mouseY, GAME_MINUS_X, y, STEP_W, STEP_H) ? -1
                    : inside(mouseX, mouseY, GAME_PLUS_X, y, STEP_W, STEP_H) ? 1 : 0;
            if (delta == 0) continue;

            switch (index) {
                case 0 -> {
                    float value = getFloat(game, "debuff_per_missing_level_percent", 1.5F);
                    float updated = Math.max(0.1F, Math.min(10.0F, Math.round((value + delta * 0.1F) * 10.0F) / 10.0F));
                    game.addProperty("debuff_per_missing_level_percent", updated);
                }
                case 1 -> {
                    float value = getFloat(game, "maximum_equipment_debuff_percent", 60.0F);
                    game.addProperty("maximum_equipment_debuff_percent", Math.max(0.0F, Math.min(100.0F, value + delta)));
                }
                case 2 -> {
                    int value = getInt(game, "armor_slowness_level_gap", 10);
                    game.addProperty("armor_slowness_level_gap", Math.max(1, Math.min(99, value + delta)));
                }
                case 3 -> {
                    int value = getInt(game, "armor_slowness_max_amplifier", 2);
                    game.addProperty("armor_slowness_max_amplifier", Math.max(0, Math.min(2, value + delta)));
                }
            }
            EquipmentSettingsClientState.submit(snapshot);
            return true;
        }
        return false;
    }

    private boolean clickLevelTab(double mouseX, double mouseY) {
        JsonObject snapshot = EquipmentSettingsClientState.getSnapshot();
        if (snapshot == null) return false;

        int categoryWidth = 72;
        int categoryGap = 3;
        for (int i = 0; i < LevelCategory.values().length; i++) {
            int x = SIDE + i * (categoryWidth + categoryGap);
            if (inside(mouseX, mouseY, x, 51, categoryWidth, 18)) {
                activeLevelCategory = LevelCategory.values()[i];
                return true;
            }
        }

        if (activeLevelCategory == LevelCategory.MODDED) return clickModdedList(mouseX, mouseY);
        if (!EquipmentSettingsClientState.canEdit()) return false;
        JsonObject level = snapshot.getAsJsonObject("level");
        JsonObject category = level.getAsJsonObject(activeLevelCategory.jsonKey);
        int startY = 96;
        int rowHeight = 20;
        for (int i = 0; i < activeLevelCategory.materials.length; i++) {
            String material = activeLevelCategory.materials[i];
            int y = startY + i * rowHeight + 1;
            int delta = inside(mouseX, mouseY, LEVEL_MINUS_X, y, STEP_W, STEP_H) ? -1
                    : inside(mouseX, mouseY, LEVEL_PLUS_X, y, STEP_W, STEP_H) ? 1 : 0;
            if (delta == 0) continue;

            int current = getInt(category, material, 0);
            int updated = Math.max(0, Math.min(99, current + delta));
            if (updated != current) {
                category.addProperty(material, updated);
                EquipmentSettingsClientState.submit(snapshot);
            }
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ Level > Other mods

    private void drawModdedList(GuiGraphicsExtractor graphics, double localX, double localY) {
        boolean editable = ModdedEquipmentClientState.canEdit();
        boolean on = ModdedEquipmentClientState.isEnabled();
        graphics.text(this.font, Component.translatable("gui.simpleskills.settings.level.modded.description"),
                SIDE + 2, 77, MUTED, false);

        boolean toggleHover = editable && inside(localX, localY, MODDED_TOGGLE_X, MODDED_BAR_Y, MODDED_TOGGLE_W, 18);
        drawCustomButton(graphics, MODDED_TOGGLE_X, MODDED_BAR_Y, MODDED_TOGGLE_W, 18,
                !editable ? DISABLED : (toggleHover ? GOLD_BRIGHT : GOLD_DARK), toggleHover);
        centeredFitted(graphics, Component.translatable(on
                        ? "gui.simpleskills.settings.level.modded.enabled"
                        : "gui.simpleskills.settings.level.modded.disabled"),
                MODDED_TOGGLE_X, MODDED_BAR_Y + 5, MODDED_TOGGLE_W, on ? ON_GREEN : OFF_RED);

        List<ModdedEquipment.Entry> all = ModdedEquipmentClientState.entries();
        List<String> mods = moddedNamespaces(all);
        if (moddedModFilter > mods.size()) moddedModFilter = 0;
        boolean modHover = inside(localX, localY, MODDED_MOD_X, MODDED_BAR_Y, MODDED_MOD_W, 18);
        drawCustomButton(graphics, MODDED_MOD_X, MODDED_BAR_Y, MODDED_MOD_W, 18, modHover ? GOLD_BRIGHT : GOLD_DARK, modHover);
        Component modLabel = moddedModFilter == 0
                ? Component.translatable("gui.simpleskills.settings.level.modded.filter.all_mods")
                : Component.literal(modName(mods.get(moddedModFilter - 1)));
        centeredFitted(graphics, modLabel, MODDED_MOD_X, MODDED_BAR_Y + 5, MODDED_MOD_W, TEXT);

        boolean typeHover = inside(localX, localY, MODDED_TYPE_X, MODDED_BAR_Y, MODDED_TYPE_W, 18);
        drawCustomButton(graphics, MODDED_TYPE_X, MODDED_BAR_Y, MODDED_TYPE_W, 18, typeHover ? GOLD_BRIGHT : GOLD_DARK, typeHover);
        String typeKey = moddedGroupFilter == 0 ? "all"
                : ModdedEquipment.Group.values()[moddedGroupFilter - 1].name().toLowerCase(Locale.ROOT);
        centeredFitted(graphics, Component.translatable("gui.simpleskills.settings.level.modded.filter." + typeKey),
                MODDED_TYPE_X, MODDED_BAR_Y + 5, MODDED_TYPE_W, TEXT);

        List<ModdedEquipment.Entry> list = visibleModded();
        int maxScroll = Math.max(0, list.size() - MODDED_ROWS);
        moddedScroll = Math.max(0, Math.min(maxScroll, moddedScroll));
        if (!list.isEmpty()) {
            String range = (moddedScroll + 1) + "–" + Math.min(list.size(), moddedScroll + MODDED_ROWS) + " / " + list.size();
            graphics.text(this.font, range, PANEL_WIDTH - SIDE - this.font.width(range), MODDED_BAR_Y + 5, MUTED, false);
        }

        if (!ModdedEquipmentClientState.hasReceived()) {
            drawWrapped(graphics, Component.translatable("gui.simpleskills.settings.server.loading"),
                    SIDE + 2, MODDED_LIST_Y + 8, PANEL_WIDTH - (SIDE + 2) * 2, MUTED, 12);
        } else if (all.isEmpty()) {
            drawWrapped(graphics, Component.translatable("gui.simpleskills.settings.level.modded.empty"),
                    SIDE + 2, MODDED_LIST_Y + 8, PANEL_WIDTH - (SIDE + 2) * 2, MUTED, 12);
        } else if (list.isEmpty()) {
            drawWrapped(graphics, Component.translatable("gui.simpleskills.settings.level.modded.none_here"),
                    SIDE + 2, MODDED_LIST_Y + 8, PANEL_WIDTH - (SIDE + 2) * 2, MUTED, 12);
        }

        List<Component> tooltip = null;
        for (int row = 0; row < MODDED_ROWS; row++) {
            int index = moddedScroll + row;
            if (index >= list.size()) break;
            ModdedEquipment.Entry entry = list.get(index);
            int y = MODDED_LIST_Y + row * MODDED_ROW_H;
            boolean hovered = inside(localX, localY, SIDE, y, PANEL_WIDTH - SIDE * 2, MODDED_ROW_H - 1);
            graphics.fill(SIDE, y, PANEL_WIDTH - SIDE, y + MODDED_ROW_H - 1,
                    hovered ? 0xFF202838 : (row % 2 == 0 ? 0xFF151C29 : 0xFF192130));

            ItemStack stack = stackFor(entry.id());
            if (!stack.isEmpty()) graphics.item(stack, SIDE + 4, y + 1);
            String name = stack.isEmpty() ? entry.id() : stack.getHoverName().getString();
            graphics.text(this.font, fit(name, MODDED_META_X - SIDE - 32), SIDE + 25, y + 6, on ? TEXT : DIM, false);

            String meta = Component.translatable("gui.simpleskills.settings.level.modded.kind." + entry.kind().key).getString()
                    + " · " + Component.translatable("skill.simpleskills.name."
                    + entry.kind().skill.name().toLowerCase(Locale.ROOT)).getString();
            graphics.text(this.font, fit(meta, MODDED_RESET_X - MODDED_META_X - 8), MODDED_META_X, y + 6, MUTED, false);

            Component auto = Component.translatable("gui.simpleskills.settings.level.modded.auto");
            if (entry.custom()) {
                boolean resetHover = inside(localX, localY, MODDED_RESET_X, y + 1, MODDED_RESET_W, STEP_H);
                drawCustomButton(graphics, MODDED_RESET_X, y + 1, MODDED_RESET_W, STEP_H,
                        !editable ? DISABLED : (resetHover ? GOLD_BRIGHT : GOLD_DARK), editable && resetHover);
                centeredFitted(graphics, auto, MODDED_RESET_X, y + 5, MODDED_RESET_W,
                        !editable ? DIM : (resetHover ? GOLD_BRIGHT : TEXT));
                if (resetHover) {
                    tooltip = List.of(Component.translatable("gui.simpleskills.settings.level.modded.reset", entry.suggested()));
                }
            } else {
                centeredFitted(graphics, auto, MODDED_RESET_X, y + 5, MODDED_RESET_W, DIM);
            }

            boolean minusHover = inside(localX, localY, LEVEL_MINUS_X, y + 1, STEP_W, STEP_H);
            boolean plusHover = inside(localX, localY, LEVEL_PLUS_X, y + 1, STEP_W, STEP_H);
            drawStepButton(graphics, LEVEL_MINUS_X, y + 1, "−", editable, minusHover);
            drawCustomButton(graphics, LEVEL_VALUE_X, y + 1, LEVEL_VALUE_W, STEP_H,
                    editable ? GOLD_DARK : IRON_LIGHT, false);
            centeredIn(graphics, Component.literal("Lv " + entry.level()), LEVEL_VALUE_X, y + 5,
                    LEVEL_VALUE_W, !on ? DIM : (entry.custom() ? GOLD_BRIGHT : TEXT));
            drawStepButton(graphics, LEVEL_PLUS_X, y + 1, "+", editable, plusHover);

            if (inside(localX, localY, SIDE, y, MODDED_RESET_X - SIDE - 4, MODDED_ROW_H - 1)) {
                List<Component> lines = new ArrayList<>();
                lines.add(Component.literal(name));
                lines.add(Component.literal(modName(namespaceOf(entry.id()))).withColor(0x7FB0FF));
                lines.add(Component.literal(entry.id()).withColor(DIM & 0xFFFFFF));
                lines.add(Component.translatable("gui.simpleskills.settings.level.modded.suggested", entry.suggested())
                        .withColor(MUTED & 0xFFFFFF));
                tooltip = lines;
            }
        }

        if (list.size() > MODDED_ROWS) {
            int trackX = PANEL_WIDTH - SIDE + 4;
            int trackH = MODDED_ROWS * MODDED_ROW_H - 1;
            graphics.fill(trackX, MODDED_LIST_Y, trackX + 3, MODDED_LIST_Y + trackH, 0xFF0D1018);
            int thumbH = Math.max(12, trackH * MODDED_ROWS / list.size());
            int thumbY = MODDED_LIST_Y + (trackH - thumbH) * moddedScroll / Math.max(1, maxScroll);
            graphics.fill(trackX, thumbY, trackX + 3, thumbY + thumbH, GOLD_DARK);
        }

        graphics.text(this.font, Component.translatable(editable
                        ? "gui.simpleskills.settings.server.changes_save"
                        : "gui.simpleskills.settings.server.read_only"),
                SIDE + 2, 284, editable ? MUTED : WARN, false);
        if (tooltip != null) {
            graphics.setTooltipForNextFrame(this.font, tooltip, Optional.empty(), mouseScreenX, mouseScreenY);
        }
    }

    private boolean clickModdedList(double mouseX, double mouseY) {
        List<String> mods = moddedNamespaces(ModdedEquipmentClientState.entries());
        if (inside(mouseX, mouseY, MODDED_MOD_X, MODDED_BAR_Y, MODDED_MOD_W, 18)) {
            moddedModFilter = (moddedModFilter + 1) % (mods.size() + 1);
            moddedScroll = 0;
            return true;
        }
        if (inside(mouseX, mouseY, MODDED_TYPE_X, MODDED_BAR_Y, MODDED_TYPE_W, 18)) {
            moddedGroupFilter = (moddedGroupFilter + 1) % (ModdedEquipment.Group.values().length + 1);
            moddedScroll = 0;
            return true;
        }
        if (!ModdedEquipmentClientState.canEdit()) return false;
        if (inside(mouseX, mouseY, MODDED_TOGGLE_X, MODDED_BAR_Y, MODDED_TOGGLE_W, 18)) {
            ModdedEquipmentClientState.setEnabled(!ModdedEquipmentClientState.isEnabled());
            return true;
        }
        List<ModdedEquipment.Entry> list = visibleModded();
        for (int row = 0; row < MODDED_ROWS; row++) {
            int index = moddedScroll + row;
            if (index >= list.size()) break;
            ModdedEquipment.Entry entry = list.get(index);
            int y = MODDED_LIST_Y + row * MODDED_ROW_H + 1;
            if (entry.custom() && inside(mouseX, mouseY, MODDED_RESET_X, y, MODDED_RESET_W, STEP_H)) {
                ModdedEquipmentClientState.reset(entry.id());
                return true;
            }
            int delta = inside(mouseX, mouseY, LEVEL_MINUS_X, y, STEP_W, STEP_H) ? -1
                    : inside(mouseX, mouseY, LEVEL_PLUS_X, y, STEP_W, STEP_H) ? 1 : 0;
            if (delta == 0) continue;
            int updated = Math.max(0, Math.min(99, entry.level() + delta));
            if (updated != entry.level()) ModdedEquipmentClientState.setLevel(entry.id(), updated);
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (activeTab == Tab.LEVEL && activeLevelCategory == LevelCategory.MODDED && scrollY != 0.0) {
            int maxScroll = Math.max(0, visibleModded().size() - MODDED_ROWS);
            moddedScroll = Math.max(0, Math.min(maxScroll, moddedScroll - (int) Math.signum(scrollY)));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    /** The listed items that match the mod and type filters. */
    private List<ModdedEquipment.Entry> visibleModded() {
        List<ModdedEquipment.Entry> all = ModdedEquipmentClientState.entries();
        List<String> mods = moddedNamespaces(all);
        String mod = moddedModFilter > 0 && moddedModFilter <= mods.size() ? mods.get(moddedModFilter - 1) : null;
        ModdedEquipment.Group group = moddedGroupFilter > 0 ? ModdedEquipment.Group.values()[moddedGroupFilter - 1] : null;
        if (mod == null && group == null) return all;
        List<ModdedEquipment.Entry> list = new ArrayList<>();
        for (ModdedEquipment.Entry entry : all) {
            if (mod != null && !namespaceOf(entry.id()).equals(mod)) continue;
            if (group != null && entry.kind().group != group) continue;
            list.add(entry);
        }
        return list;
    }

    private static List<String> moddedNamespaces(List<ModdedEquipment.Entry> entries) {
        TreeSet<String> set = new TreeSet<>();
        for (ModdedEquipment.Entry entry : entries) set.add(namespaceOf(entry.id()));
        return new ArrayList<>(set);
    }

    private static String namespaceOf(String id) {
        int colon = id.indexOf(':');
        return colon > 0 ? id.substring(0, colon) : id;
    }

    /** The mod's own name when it is installed on this client, else its id. */
    private static String modName(String namespace) {
        return FabricLoader.getInstance().getModContainer(namespace)
                .map(container -> container.getMetadata().getName())
                .orElse(namespace);
    }

    private ItemStack stackFor(String id) {
        return moddedStacks.computeIfAbsent(id, key -> {
            Identifier identifier = Identifier.tryParse(key);
            if (identifier == null || !BuiltInRegistries.ITEM.containsKey(identifier)) return ItemStack.EMPTY;
            return new ItemStack(BuiltInRegistries.ITEM.getValue(identifier));
        });
    }

    /** Cuts a label to a width, ending it with an ellipsis. */
    private String fit(String text, int width) {
        if (this.font.width(text) <= width) return text;
        return this.font.plainSubstrByWidth(text, Math.max(0, width - this.font.width("…"))) + "…";
    }

    private static int getInt(JsonObject object, String key, int fallback) {
        try { return object != null && object.has(key) ? object.get(key).getAsInt() : fallback; }
        catch (RuntimeException ignored) { return fallback; }
    }

    private static boolean getBoolean(JsonObject object, String key, boolean fallback) {
        try { return object != null && object.has(key) ? object.get(key).getAsBoolean() : fallback; }
        catch (RuntimeException ignored) { return fallback; }
    }

    private static float getFloat(JsonObject object, String key, float fallback) {
        try { return object != null && object.has(key) ? object.get(key).getAsFloat() : fallback; }
        catch (RuntimeException ignored) { return fallback; }
    }

    private static String getString(JsonObject object, String key, String fallback) {
        try { return object != null && object.has(key) ? object.get(key).getAsString() : fallback; }
        catch (RuntimeException ignored) { return fallback; }
    }

    private void drawWrapped(GuiGraphicsExtractor graphics, Component component, int x, int y,
                             int maxWidth, int color, int lineHeight) {
        String[] words = component.getString().split(" ");
        StringBuilder line = new StringBuilder();
        int lineY = y;
        for (String word : words) {
            String candidate = line.length() == 0 ? word : line + " " + word;
            if (line.length() > 0 && this.font.width(candidate) > maxWidth) {
                graphics.text(this.font, Component.literal(line.toString()), x, lineY, color, false);
                lineY += lineHeight;
                line = new StringBuilder(word);
            } else {
                line = new StringBuilder(candidate);
            }
        }
        if (line.length() > 0) graphics.text(this.font, Component.literal(line.toString()), x, lineY, color, false);
    }

    private static String roman(int level) {
        return switch (level) {
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            default -> Integer.toString(level);
        };
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.isEscape()) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return true;
    }

    private static int tabWidth() {
        return (PANEL_WIDTH - 2 * SIDE - TAB_GAP * (Tab.values().length - 1)) / Tab.values().length;
    }

    private static int tabX(int index) {
        return SIDE + index * (tabWidth() + TAB_GAP);
    }

    private static int closeX() {
        return PANEL_WIDTH - SIDE - CLOSE_SIZE;
    }

    private void centered(GuiGraphicsExtractor graphics, Component text, int y, int color) {
        graphics.text(this.font, text, PANEL_WIDTH / 2 - this.font.width(text) / 2, y, color, true);
    }

    /** Like centeredIn, but shrinks a label that is wider than its box (ten tabs share the panel width). */
    private void centeredFitted(GuiGraphicsExtractor graphics, Component text, int x, int y, int width, int color) {
        int textWidth = this.font.width(text);
        if (textWidth <= width - 4) {
            centeredIn(graphics, text, x, y, width, color);
            return;
        }
        float scale = (width - 4) / (float) textWidth;
        graphics.pose().pushMatrix();
        graphics.pose().translate(x + width / 2.0F, y + 4.5F * (1.0F - scale));
        graphics.pose().scale(scale, scale);
        graphics.text(this.font, text, -textWidth / 2, 0, color, true);
        graphics.pose().popMatrix();
    }

    private void centeredIn(GuiGraphicsExtractor graphics, Component text, int x, int y, int width, int color) {
        graphics.text(this.font, text, x + width / 2 - this.font.width(text) / 2, y, color, true);
    }

    private static void outline(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int color) {
        graphics.fill(x, y, x + w, y + 1, color);
        graphics.fill(x, y + h - 1, x + w, y + h, color);
        graphics.fill(x, y + 1, x + 1, y + h - 1, color);
        graphics.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
    }

    private static boolean inside(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    private static void playUiClick() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }
}
