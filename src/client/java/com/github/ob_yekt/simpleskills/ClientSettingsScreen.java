package com.github.ob_yekt.simpleskills;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

/**
 * Tela de configurações do cliente (tecla O), dividida em abas.
 * Ordem: Criação, Pesca, Encantamento, HUD.
 *
 * Para adicionar uma aba: inclua uma constante em {@link Tab}, desenhe o conteúdo em
 * {@link #drawActiveTab} e trate o clique em {@link #clickActiveTab}.
 */
public final class ClientSettingsScreen extends Screen {
    private static final int PANEL_WIDTH = 360;
    private static final int PANEL_HEIGHT = 170;

    private static final int SIDE = 14;
    private static final int CLOSE_SIZE = 18;
    private static final int CLOSE_Y = 5;

    private static final int TAB_Y = 30;
    private static final int TAB_H = 18;
    private static final int TAB_GAP = 4;

    private static final int BUTTON_W = 96;
    private static final int BUTTON_H = 18;
    private static final int BUTTON_X = PANEL_WIDTH - SIDE - BUTTON_W;
    private static final int BUTTON_Y = 60;
    private static final int HUD_ROW2_Y = 106;

    // Paleta alinhada à CraftingRevealScreen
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

    /** Ordem de exibição das abas. A primeira é a de Criação. */
    enum Tab {
        CRAFTING("gui.simpleskills.settings.tab.crafting"),
        FISHING("skill.simpleskills.name.fishing"),
        ENCHANTING("skill.simpleskills.name.enchanting"),
        HUD("gui.simpleskills.settings.tab.hud");

        final String key;

        Tab(String key) {
            this.key = key;
        }
    }

    private Tab activeTab = Tab.CRAFTING;
    private float uiScale = 1.0F;
    private int panelLeft;
    private int panelTop;

    public ClientSettingsScreen() {
        super(Component.translatable("gui.simpleskills.settings.title"));
    }

    @Override
    protected void init() {
        float fit = Math.min((this.width - 20.0F) / PANEL_WIDTH, (this.height - 20.0F) / PANEL_HEIGHT);
        this.uiScale = Math.max(0.1F, Math.min(1.0F, fit));
        this.panelLeft = Math.round((this.width - PANEL_WIDTH * this.uiScale) / 2.0F);
        this.panelTop = Math.round((this.height - PANEL_HEIGHT * this.uiScale) / 2.0F);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(graphics, mouseX, mouseY, partialTick);
        graphics.fill(0, 0, this.width, this.height, 0xB005070C);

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
        centered(graphics, Component.translatable("gui.simpleskills.settings.hint"), PANEL_HEIGHT - 20, MUTED);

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
        graphics.fill(x, CLOSE_Y, x + CLOSE_SIZE, CLOSE_Y + CLOSE_SIZE, hover ? 0xFF3B1822 : 0xFF141924);
        outline(graphics, x, CLOSE_Y, CLOSE_SIZE, CLOSE_SIZE, hover ? 0xFFFF6B7A : GOLD_DARK);
        centeredIn(graphics, Component.literal("×"), x, CLOSE_Y + 5, CLOSE_SIZE, hover ? 0xFFFFD6DA : GOLD_BRIGHT);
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
                graphics.fill(x + 2, TAB_Y + TAB_H - 2, x + tabWidth - 2, TAB_Y + TAB_H - 1, GOLD_BRIGHT);
            }
            centeredIn(graphics, Component.translatable(tab.key), x, TAB_Y + 5, tabWidth, text);
        }
    }

    private void drawActiveTab(GuiGraphicsExtractor graphics, double localX, double localY) {
        switch (activeTab) {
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
        }
    }

    /** Uma linha de título, duas linhas de descrição e um botão ATIVADA/DESATIVADA. */
    private void drawToggleTab(GuiGraphicsExtractor graphics, double localX, double localY,
                               String titleKey, String descKey, String offKey, boolean on) {
        graphics.text(this.font, Component.translatable(titleKey), SIDE + 2, BUTTON_Y + 5, TEXT, true);
        graphics.text(this.font, Component.translatable(descKey), SIDE + 2, 86, MUTED, false);
        graphics.text(this.font, Component.translatable(offKey), SIDE + 2, 98, DIM, false);

        boolean hover = inside(localX, localY, BUTTON_X, BUTTON_Y, BUTTON_W, BUTTON_H);
        int border = on ? (hover ? GOLD_BRIGHT : ON_GREEN) : (hover ? 0xFFFF9AA4 : OFF_RED);
        drawButton(graphics, BUTTON_Y, border, hover);
        Component label = Component.translatable(
                on ? "gui.simpleskills.settings.state_on" : "gui.simpleskills.settings.state_off");
        centeredIn(graphics, label, BUTTON_X, BUTTON_Y + 5, BUTTON_W, border);
    }

    /** Aviso em destaque (âmbar), quebrado em linhas para caber no painel em qualquer idioma. */
    private void drawWarning(GuiGraphicsExtractor graphics, String key, int y) {
        int maxWidth = PANEL_WIDTH - (SIDE + 2) * 2;
        String[] words = Component.translatable(key).getString().split(" ");
        StringBuilder line = new StringBuilder();
        int lineY = y;
        for (String word : words) {
            String candidate = line.length() == 0 ? word : line + " " + word;
            if (line.length() > 0 && this.font.width(candidate) > maxWidth) {
                graphics.text(this.font, Component.literal(line.toString()), SIDE + 2, lineY, WARN, false);
                lineY += 10;
                line = new StringBuilder(word);
            } else {
                line = new StringBuilder(candidate);
            }
        }
        if (line.length() > 0) {
            graphics.text(this.font, Component.literal(line.toString()), SIDE + 2, lineY, WARN, false);
        }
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

        // Segunda linha: mostrar / esconder a HUD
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
    }

    private void drawButton(GuiGraphicsExtractor graphics, int y, int border, boolean hover) {
        graphics.fill(BUTTON_X, y, BUTTON_X + BUTTON_W, y + BUTTON_H,
                hover ? 0xFF221B2B : 0xFF0D1018);
        outline(graphics, BUTTON_X, y, BUTTON_W, BUTTON_H, border);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        // Minecraft 26.3 usa valores SDL3 para botões: esquerdo = 1 (igual à CraftingRevealScreen).
        if (event.button() != 1) {
            return super.mouseClicked(event, doubleClick);
        }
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

    /** Trata cliques no conteúdo da aba ativa. Retorna true se o clique foi consumido. */
    private boolean clickActiveTab(double localX, double localY) {
        if (activeTab == Tab.HUD && inside(localX, localY, BUTTON_X, HUD_ROW2_Y, BUTTON_W, BUTTON_H)) {
            ClientConfig.setHudEnabled(!ClientConfig.isHudEnabled());
            SkillHudRenderer.refreshCache();
            return true;
        }
        if (!inside(localX, localY, BUTTON_X, BUTTON_Y, BUTTON_W, BUTTON_H)) {
            return false;
        }
        switch (activeTab) {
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
        }
        return true;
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
