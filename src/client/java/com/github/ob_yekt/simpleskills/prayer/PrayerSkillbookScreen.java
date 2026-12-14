package com.github.ob_yekt.simpleskills.prayer;

import com.github.ob_yekt.simpleskills.abyss.CrimsonCrystalItems;
import com.github.ob_yekt.simpleskills.aetherial.AetherialMobs;
import com.github.ob_yekt.simpleskills.prayer.grimoire.GrimoireRunes;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Magic Skillbook: as quatro escolas em abas (Divina, Profana, Elementalista, Invocador), os 10 espaços da
 * roda e a lista de magias da aba. À direita: navegação (livro em cima, summons embaixo) e as runas do Grimório.
 */
public final class PrayerSkillbookScreen extends Screen {
    private static PrayerSkillbookScreen active;
    private PrayerMenuDataPayload state;
    private int left, top, abilityScroll;
    private static final int WIDTH = 480, HEIGHT = 320;
    /** Coluna à direita do livro (navegação + runas com o texto do bônus). */
    private static final int SIDE = 104;
    /** Abas: quatro escolas lado a lado. */
    private static final int TAB_Y = 43, TAB_H = 25, TAB_GAP = 4;
    /** Espaços da roda: 10 caixas numa linha. */
    private static final int SLOT_Y = 73, SLOT_H = 19, SLOT_STEP = 46, SLOT_W = 44, SLOT_X = 11;
    /** Lista de magias: 7 linhas de 22px a cada 26px, até o rodapé (sem vão embaixo). */
    private static final int ROWS = 7, ROW_STEP = 26, ROW_HEIGHT = 22, LIST_TOP = 97, ROW_TOP = 103, LIST_BOTTOM = 285;
    private static final int GOLD = 0xFFFFD978, TEXT = 0xFFF3E8D2, MUTED = 0xFFB7A88D;

    public PrayerSkillbookScreen(PrayerMenuDataPayload state) {
        super(PrayerText.text("gui.simpleskills.prayer.title"));
        this.state = state;
    }

    public void update(PrayerMenuDataPayload state) { this.state = state; }

    public static void showOrUpdate(PrayerMenuDataPayload payload) {
        // Só atualiza se o livro ainda é a tela aberta. Se a tela saiu (ex.: tela de morte),
        // a referência está presa e um novo livro precisa ser aberto.
        if (isShowing()) {
            active.update(payload);
            return;
        }
        active = new PrayerSkillbookScreen(payload);
        net.minecraft.client.Minecraft.getInstance().gui.setScreen(active);
    }

    public static void clearActive() { active = null; }
    private static boolean isShowing() {
        return active != null && net.minecraft.client.Minecraft.getInstance().gui.screen() == active;
    }

    public static void updateIfOpen(PrayerMenuDataPayload payload) { if (isShowing()) active.update(payload); }

    @Override public void onClose() { active = null; super.onClose(); }

    /** Tela trocada (ex.: morte com o livro aberto): solta a referência para o próximo abrir funcionar. */
    @Override public void removed() {
        if (active == this) active = null;
        super.removed();
    }

    @Override public boolean isPauseScreen() { return false; }

    private void layout() {
        // Centraliza o livro; em telas estreitas empurra para a esquerda para a coluna da direita caber.
        left = Math.max(4, Math.min((width - WIDTH) / 2, width - WIDTH - SIDE - 4));
        top = Math.max(4, (height - HEIGHT) / 2);
    }

    private int tabWidth() { return (WIDTH - 16 - TAB_GAP * 3) / 4; }

    private List<PrayerAbility> abilities() {
        return Arrays.stream(state.abilityIds().split(",")).map(PrayerSkillbookScreen::findAbility)
                .filter(java.util.Objects::nonNull).toList();
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(g, mouseX, mouseY, partialTick);
        layout();
        int cx = left + WIDTH / 2;
        g.fill(left - 3, top - 3, left + WIDTH + 3, top + HEIGHT + 3, 0xFF80612A);
        g.fill(left, top, left + WIDTH, top + HEIGHT, 0xF217120E);
        g.fill(left + 5, top + 5, left + WIDTH - 5, top + HEIGHT - 5, 0xFF292018);
        g.centeredText(font, PrayerText.text("gui.simpleskills.prayer.title"), cx, top + 10, GOLD);
        PrayerSpecialization current = PrayerSpecialization.fromId(state.specialization());
        Component subtitle = current == PrayerSpecialization.SUMMONER
                ? PrayerText.text("gui.simpleskills.prayer.subtitle_summoner", state.summoningLevel())
                : PrayerText.text("gui.simpleskills.prayer.subtitle", state.level());
        g.centeredText(font, subtitle, cx, top + 25, MUTED);

        PrayerSpecialization[] specs = PrayerSpecialization.values();
        int tabWidth = tabWidth();
        for (int i = 0; i < specs.length; i++) {
            int x = left + 8 + i * (tabWidth + TAB_GAP), y = top + TAB_Y;
            boolean selected = specs[i] == current;
            boolean hovered = mouseX >= x && mouseX < x + tabWidth && mouseY >= y && mouseY < y + TAB_H;
            g.fill(x, y, x + tabWidth, y + TAB_H, selected ? 0xFF49371F : hovered ? 0xFF2C2218 : 0xFF211A13);
            if (selected) g.fill(x, y, x + 2, y + TAB_H, specs[i].color());
            // Draw the full 256x256 source image into the compact tab icon.
            g.blit(RenderPipelines.GUI_TEXTURED, specs[i].icon(), x + 4, y + 2,
                    0, 0, 21, 21, 256, 256, 256, 256);
            Component name = PrayerText.text("gui.simpleskills.prayer.spec." + specs[i].id());
            String fitted = font.plainSubstrByWidth(name.getString(), tabWidth - 30);
            g.centeredText(font, Component.literal(fitted), x + 27 + (tabWidth - 27) / 2, y + 8,
                    selected ? specs[i].color() : MUTED);
        }

        List<String> placed = loadout();
        for (int slot = 0; slot < PrayerLoadout.SLOTS; slot++) {
            int x = left + SLOT_X + slot * SLOT_STEP;
            boolean selected = slot == state.activeSlot();
            PrayerAbility inSlot = findAbility(placed.get(slot));
            g.fill(x, top + SLOT_Y, x + SLOT_W, top + SLOT_Y + SLOT_H, selected ? 0xFF80612A : 0xFF120F0C);
            if (inSlot != null) {
                // Mostra o que está no espaço: assim fica claro o que seria substituído ao colocar outra magia.
                g.blit(RenderPipelines.GUI_TEXTURED, inSlot.icon(), x + 2, top + SLOT_Y + 2, 0, 0, 15, 15, 128, 128, 128, 128);
                g.text(font, Component.literal("S" + (slot + 1)), x + 19, top + SLOT_Y + 6, selected ? GOLD : MUTED, false);
            } else {
                g.centeredText(font, Component.literal("S" + (slot + 1)), x + SLOT_W / 2, top + SLOT_Y + 6,
                        selected ? GOLD : MUTED);
            }
        }

        g.fill(left + 10, top + LIST_TOP, left + WIDTH - 10, top + LIST_BOTTOM, 0xFF120F0C);
        List<PrayerAbility> abilities = abilities();
        abilityScroll = Math.min(abilityScroll, Math.max(0, abilities.size() - ROWS));
        int rows = Math.min(ROWS, abilities.size() - abilityScroll);
        if (rows == 0) g.centeredText(font, PrayerText.text("gui.simpleskills.prayer.empty"), cx, top + 140, MUTED);
        for (int i = 0; i < rows; i++) {
            PrayerAbility ability = abilities.get(i + abilityScroll);
            String id = ability.id();
            int y = top + ROW_TOP + i * ROW_STEP;
            boolean unlocked = ability.isUnlocked(state.levelFor(ability), state.angelicUnlocked(), state.seraphimUnlocked());
            boolean equipped = id.equals(state.equipped());
            int assignedSlot = assignedSlot(id);
            g.fill(left + 15, y, left + WIDTH - 15, y + ROW_HEIGHT, equipped ? 0xFF49371F : unlocked ? 0xFF211A13 : 0xFF181512);
            // Scale the complete ability icon into its 17px row slot.
            g.blit(RenderPipelines.GUI_TEXTURED, ability.icon(), left + 19, y + 3,
                    0, 0, 17, 17, 128, 128, 128, 128);
            g.text(font, PrayerText.text(ability.translationKey()), left + 41, y + 7,
                    equipped ? GOLD : unlocked ? TEXT : 0xFF756B5E, false);
            Component detail = equipped ? PrayerText.text("gui.simpleskills.prayer.equipped")
                    : assignedSlot >= 0 ? PrayerText.text("gui.simpleskills.prayer.assigned_slot", assignedSlot + 1)
                    : unlocked ? PrayerText.text("gui.simpleskills.prayer.equip")
                    : lockMessage(ability);
            g.text(font, detail, left + WIDTH - 150, y + 7,
                    equipped ? 0xFF67D68B : unlocked ? MUTED : 0xFF8A665D, false);
        }
        PrayerAbility target = findAbility(placed.get(state.activeSlot()));
        Component targetLine = target == null
                ? PrayerText.text("gui.simpleskills.prayer.target_empty", state.activeSlot() + 1)
                : PrayerText.text("gui.simpleskills.prayer.target_full", state.activeSlot() + 1,
                        PrayerText.text(target.translationKey()));
        g.centeredText(font, targetLine, cx, top + LIST_BOTTOM + 8, GOLD);
        g.centeredText(font, PrayerText.text("gui.simpleskills.prayer.cast_hint",
                PrayerText.text("key.simpleskills.prayer_cast")), cx,
                top + LIST_BOTTOM + 21, MUTED);
        drawSidePanel(g, mouseX, mouseY);
    }

    private Component lockMessage(PrayerAbility ability) {
        if (ability.requiresSeraphimBoss() && !state.seraphimUnlocked())
            return PrayerText.text("gui.simpleskills.prayer.locked_seraphim");
        if (ability.requiresAngelicRune() && !state.angelicUnlocked())
            return PrayerText.text("gui.simpleskills.prayer.locked_angelic");
        if (ability.usesSummoningLevel())
            return PrayerText.text("gui.simpleskills.prayer.locked_summoning", ability.requiredLevel());
        return PrayerText.text("gui.simpleskills.prayer.locked", ability.requiredLevel());
    }

    // ------------------------------------------------------------ coluna da direita

    /** Coluna à direita do livro: os dois botões de navegação empilhados em cima, runas do Grimório embaixo. */
    private int sideX() { return left + WIDTH + 8; }
    private int navY(MagicNav.Page page) { return top + TAB_Y + (page == MagicNav.Page.SUMMONS ? MagicNav.SIZE + 6 : 0); }
    private int runeY(int socket) { return top + 124 + socket * 40; }

    private static ItemStack runeIcon(int socket) {
        var item = socket == GrimoireRunes.CRIMSON ? CrimsonCrystalItems.CRIMSON_RUNE : AetherialMobs.ANGELIC_RUNE;
        return item == null ? ItemStack.EMPTY : new ItemStack(item);
    }

    private static boolean inInventory(Player player, int socket) {
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            if (GrimoireRunes.fits(socket, inventory.getItem(i))) return true;
        }
        return false;
    }

    private void drawSidePanel(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        List<Component> tooltip = new ArrayList<>();
        int x = sideX();
        MagicNav.draw(g, MagicNav.Page.SKILLBOOK, MagicNav.Page.SKILLBOOK, x, navY(MagicNav.Page.SKILLBOOK), mouseX, mouseY, tooltip);
        MagicNav.draw(g, MagicNav.Page.SUMMONS, MagicNav.Page.SKILLBOOK, x, navY(MagicNav.Page.SUMMONS), mouseX, mouseY, tooltip);

        Player player = net.minecraft.client.Minecraft.getInstance().player;
        if (player != null) {
            ItemStack grimoire = GrimoireRunes.heldGrimoire(player);
            g.centeredText(font, Component.literal("✦"), x + 14, top + 112, GOLD);
            for (int socket = 0; socket < 2; socket++) {
                int y = runeY(socket);
                boolean hovered = mouseX >= x && mouseX < x + 28 && mouseY >= y && mouseY < y + 32;
                boolean socketed = !grimoire.isEmpty() && GrimoireRunes.has(grimoire, socket);
                boolean available = !grimoire.isEmpty() && (socketed || inInventory(player, socket));
                int accent = socket == GrimoireRunes.CRIMSON ? 0xFFE0453A : 0xFF8CC8FF;
                g.fill(x - 1, y - 1, x + 29, y + 33, socketed ? accent : 0xFF80612A);
                g.fill(x, y, x + 28, y + 32, socketed ? 0xFF49371F : hovered && available ? 0xFF3A2C1C : 0xFF211A13);
                ItemStack icon = runeIcon(socket);
                if (!icon.isEmpty()) g.item(icon, x + 6, y + 8);
                if (!socketed) g.fill(x, y, x + 28, y + 32, available ? 0x55000000 : 0xAA000000);
                if (socketed) g.fill(x + 2, y + 28, x + 26, y + 30, accent);
                // o que a runa adiciona ao grimório
                int bonus = Math.round(GrimoireRunes.RUNE_BONUS * 100);
                g.text(font, Component.literal("+" + bonus + "%"), x + 33, y + 6, socketed ? accent : MUTED, false);
                g.text(font, PrayerText.text("gui.simpleskills.grimoire.bonus_label"), x + 33, y + 18,
                        socketed ? TEXT : 0xFF756B5E, false);
                if (hovered) {
                    tooltip.add(PrayerText.text("gui.simpleskills.grimoire.sockets"));
                    tooltip.add(PrayerText.text("gui.simpleskills.grimoire.socket."
                            + (socket == GrimoireRunes.CRIMSON ? "crimson" : "celestial")));
                    tooltip.add(PrayerText.text("gui.simpleskills.grimoire.socket.bonus", bonus));
                    String state = grimoire.isEmpty() ? "hold" : socketed ? "remove" : available ? "equip" : "missing";
                    tooltip.add(PrayerText.text("gui.simpleskills.grimoire.socket." + state));
                }
            }
            int total = 0;
            for (int socket = 0; socket < 2; socket++) {
                if (!grimoire.isEmpty() && GrimoireRunes.has(grimoire, socket)) total += Math.round(GrimoireRunes.RUNE_BONUS * 100);
            }
            g.text(font, PrayerText.text("gui.simpleskills.grimoire.bonus_total", total), x, runeY(1) + 40,
                    total > 0 ? GOLD : MUTED, false);
        }
        if (!tooltip.isEmpty()) g.setTooltipForNextFrame(font, tooltip, Optional.empty(), mouseX, mouseY);
    }

    /** Navegação ou caixa de runa (o servidor encaixa a runa do inventário ou devolve a encaixada). */
    private boolean clickSidePanel(double mouseX, double mouseY) {
        int x = sideX();
        for (MagicNav.Page page : MagicNav.Page.values()) {
            if (MagicNav.click(page, MagicNav.Page.SKILLBOOK, x, navY(page), mouseX, mouseY)) return true;
        }
        for (int socket = 0; socket < 2; socket++) {
            int y = runeY(socket);
            if (mouseX < x || mouseX >= x + 28 || mouseY < y || mouseY >= y + 32) continue;
            Player player = net.minecraft.client.Minecraft.getInstance().player;
            if (player == null) return true;
            if (GrimoireRunes.heldGrimoire(player).isEmpty()) {
                player.sendOverlayMessage(PrayerText.text("gui.simpleskills.grimoire.hold"));
                return true;
            }
            send(PrayerActionPayload.GRIMOIRE_RUNE, Integer.toString(socket));
            return true;
        }
        return false;
    }

    private boolean send(int action, String value) {
        if (ClientPlayNetworking.canSend(PrayerActionPayload.TYPE)) {
            ClientPlayNetworking.send(new PrayerActionPayload(action, value));
            return true;
        }
        if (net.minecraft.client.Minecraft.getInstance().player != null)
            net.minecraft.client.Minecraft.getInstance().player.sendSystemMessage(
                    PrayerText.text("gui.simpleskills.prayer.connection_required"));
        return false;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        if (clickSidePanel(event.x(), event.y())) return true;
        int tabWidth = tabWidth();
        if (event.y() >= top + TAB_Y && event.y() < top + TAB_Y + TAB_H) {
            int relativeX = (int) event.x() - left - 8;
            if (relativeX < 0) return false;
            int index = relativeX / (tabWidth + TAB_GAP);
            if (index < PrayerSpecialization.values().length && relativeX % (tabWidth + TAB_GAP) < tabWidth) {
                String specialization = PrayerSpecialization.values()[index].id();
                abilityScroll = 0;
                if (send(PrayerActionPayload.SELECT_SPECIALIZATION, specialization))
                    PrayerClientState.optimisticSelectSpecialization(specialization);
                return true;
            }
        }
        if (event.y() >= top + SLOT_Y && event.y() < top + SLOT_Y + SLOT_H && event.x() >= left + SLOT_X) {
            int slot = (int) ((event.x() - left - SLOT_X) / SLOT_STEP);
            if (slot < PrayerLoadout.SLOTS) {
                if (send(PrayerActionPayload.SELECT_SLOT, Integer.toString(slot)))
                    PrayerClientState.optimisticSelectSlot(slot);
                return true;
            }
        }
        List<PrayerAbility> abilities = abilities();
        int visible = Math.min(ROWS, Math.max(0, abilities.size() - abilityScroll));
        if (event.x() >= left + 15 && event.x() < left + WIDTH - 15 && event.y() >= top + ROW_TOP
                && event.y() < top + ROW_TOP + visible * ROW_STEP) {
            int index = (int) ((event.y() - top - ROW_TOP) / ROW_STEP) + abilityScroll;
            if (index >= 0 && index < abilities.size()) {
                PrayerAbility ability = abilities.get(index);
                if (!ability.isUnlocked(state.levelFor(ability), state.angelicUnlocked(), state.seraphimUnlocked())) {
                    net.minecraft.client.Minecraft.getInstance().player.sendSystemMessage(lockMessage(ability));
                } else if (send(PrayerActionPayload.EQUIP, ability.id())) {
                    PrayerClientState.optimisticEquip(ability.id());
                }
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (mouseX >= left + 10 && mouseX < left + WIDTH - 10 && mouseY >= top + LIST_TOP && mouseY < top + LIST_BOTTOM) {
            abilityScroll = Math.max(0, Math.min(Math.max(0, abilities().size() - ROWS), abilityScroll - (int) Math.signum(scrollY)));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    private static PrayerAbility findAbility(String id) {
        for (PrayerAbility ability : PrayerAbility.values()) if (ability.id().equals(id)) return ability;
        return null;
    }

    /** Magias nos 10 espaços, na ordem dos espaços ("" = vazio). */
    private List<String> loadout() {
        List<String> values = new java.util.ArrayList<>();
        try {
            var array = com.google.gson.JsonParser.parseString(state.loadoutJson()).getAsJsonArray();
            for (int i = 0; i < PrayerLoadout.SLOTS; i++) values.add(i < array.size() ? array.get(i).getAsString() : "");
        } catch (RuntimeException ignored) {
            for (int i = 0; i < PrayerLoadout.SLOTS; i++) values.add("");
        }
        return values;
    }

    private int assignedSlot(String abilityId) {
        try {
            var loadout = com.google.gson.JsonParser.parseString(state.loadoutJson()).getAsJsonArray();
            for (int i = 0; i < loadout.size(); i++)
                if (abilityId.equals(loadout.get(i).getAsString())) return i;
        } catch (RuntimeException ignored) { }
        return -1;
    }
}
