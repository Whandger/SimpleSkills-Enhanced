package com.github.ob_yekt.simpleskills.imbuement;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Rune Imbuement interface opened by a Rune Scroll: pick a sword, a slot and a rune, then confirm.
 * Replacing an engraved rune asks for confirmation first. The server validates and performs the engraving.
 */
public final class RunicImbuementScreen extends Screen {
    private static final int WIDTH = 380;
    private static final int HEIGHT = 250;
    private static final int ROW = 20;
    private static final int VISIBLE_ROWS = 7;
    private static final int MAIN_SLOTS = 36;

    private static final int GOLD = 0xFFE9CF7A;
    private static final int GOLD_DARK = 0xFF80612A;
    private static final int TEXT = 0xFFF3E8D2;
    private static final int MUTED = 0xFFB7A88D;
    private static final int DIM = 0xFF6F6454;
    private static final int GREEN = 0xFF67D68B;
    private static final int RED = 0xFFE45A4A;

    private int left;
    private int top;
    private int swordSlot = -1;
    private int runeSlot = -1;
    private int runeInvSlot = -1;
    private int swordScroll;
    private int runeScroll;
    private boolean confirming;
    private int status;

    public RunicImbuementScreen(int status) {
        super(Component.translatable("gui.simpleskills.runic.title"));
        this.status = status;
    }

    public static void showOrUpdate(RunicScreenPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.gui.screen() instanceof RunicImbuementScreen screen) {
            screen.status = payload.status();
            screen.confirming = false;
            screen.runeInvSlot = -1;
            return;
        }
        mc.gui.setScreen(new RunicImbuementScreen(payload.status()));
    }

    @Override
    protected void init() {
        left = (width - WIDTH) / 2;
        top = (height - HEIGHT) / 2;
    }

    // ------------------------------------------------------------------ data

    private ItemStack stack(int slot) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || slot < 0 || slot >= MAIN_SLOTS) return ItemStack.EMPTY;
        return mc.player.getInventory().getItem(slot);
    }

    private List<Integer> swords() {
        List<Integer> list = new ArrayList<>();
        for (int i = 0; i < MAIN_SLOTS; i++) {
            ItemStack s = stack(i);
            if (SwordRunes.isEligibleSword(s) && SwordRunes.slotCount(s) > 0) list.add(i);
        }
        return list;
    }

    private List<Integer> runes() {
        List<Integer> list = new ArrayList<>();
        for (int i = 0; i < MAIN_SLOTS; i++) if (ImbuementItems.runeOf(stack(i)) != null) list.add(i);
        return list;
    }

    private int scrolls() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || ImbuementItems.RUNE_SCROLL == null) return 0;
        int total = 0;
        for (int i = 0; i < mc.player.getInventory().getContainerSize(); i++) {
            ItemStack s = mc.player.getInventory().getItem(i);
            if (s.is(ImbuementItems.RUNE_SCROLL)) total += s.getCount();
        }
        return total;
    }

    private boolean creative() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && mc.player.getAbilities().instabuild;
    }

    private void validateSelection() {
        if (swordSlot >= 0 && !swords().contains(swordSlot)) { swordSlot = -1; runeSlot = -1; }
        if (swordSlot < 0) runeSlot = -1;
        if (runeSlot >= SwordRunes.slotCount(stack(swordSlot))) runeSlot = -1;
        if (runeInvSlot >= 0 && ImbuementItems.runeOf(stack(runeInvSlot)) == null) runeInvSlot = -1;
    }

    private boolean canEngrave() {
        return swordSlot >= 0 && runeSlot >= 0 && runeInvSlot >= 0 && (creative() || scrolls() > 0);
    }

    // ------------------------------------------------------------------ drawing

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(g, mouseX, mouseY, partialTick);
        validateSelection();
        g.fill(left - 4, top - 4, left + WIDTH + 4, top + HEIGHT + 4, 0xCC080706);
        g.fill(left - 3, top - 3, left + WIDTH + 3, top + HEIGHT + 3, GOLD_DARK);
        g.fill(left - 2, top - 2, left + WIDTH + 2, top + HEIGHT + 2, GOLD);
        g.fill(left, top, left + WIDTH, top + HEIGHT, 0xF217120E);
        g.fill(left + 6, top + 6, left + WIDTH - 6, top + HEIGHT - 6, 0xFF292018);

        g.centeredText(font, Component.translatable("gui.simpleskills.runic.title"), width / 2, top + 10, GOLD);
        g.centeredText(font, Component.translatable("gui.simpleskills.runic.hint"), width / 2, top + 23, MUTED);

        drawList(g, mouseX, mouseY, left + 12, Component.translatable("gui.simpleskills.runic.swords"),
                swords(), swordSlot, swordScroll, false);
        drawList(g, mouseX, mouseY, left + WIDTH - 12 - 120, Component.translatable("gui.simpleskills.runic.runes"),
                runes(), runeInvSlot, runeScroll, true);
        drawSlots(g, mouseX, mouseY);
        drawFooter(g, mouseX, mouseY);
    }

    private void drawList(GuiGraphicsExtractor g, int mouseX, int mouseY, int x, Component title, List<Integer> slots,
                          int selected, int scroll, boolean showCount) {
        int y = top + 40;
        g.fill(x - 2, y - 2, x + 122, y + 14 + VISIBLE_ROWS * ROW + 2, 0xFF120F0C);
        g.text(font, title, x + 3, y + 2, GOLD, false);
        if (slots.isEmpty()) {
            g.text(font, Component.translatable(showCount ? "gui.simpleskills.runic.no_runes"
                    : "gui.simpleskills.runic.no_swords"), x + 3, y + 20, DIM, false);
            return;
        }
        for (int i = 0; i < VISIBLE_ROWS; i++) {
            int index = scroll + i;
            if (index >= slots.size()) break;
            int slot = slots.get(index);
            ItemStack s = stack(slot);
            int rowY = y + 14 + i * ROW;
            boolean isSelected = slot == selected;
            boolean hovered = mouseX >= x && mouseX < x + 120 && mouseY >= rowY && mouseY < rowY + ROW - 1;
            g.fill(x, rowY, x + 120, rowY + ROW - 1, isSelected ? 0xFF49371F : hovered ? 0xFF33281C : 0xFF211A13);
            if (isSelected) g.fill(x, rowY, x + 2, rowY + ROW - 1, GOLD);
            g.item(s, x + 3, rowY + 1);
            String name = s.getHoverName().getString();
            String shown = font.plainSubstrByWidth(name, showCount ? 76 : 92);
            if (shown.length() < name.length()) shown += "…";
            RuneType rune = ImbuementItems.runeOf(s);
            int color = rune != null ? 0xFF000000 | rune.family().color() : isSelected ? TEXT : MUTED;
            g.text(font, Component.literal(shown), x + 22, rowY + 6, color, false);
            if (showCount) {
                String count = "x" + s.getCount();
                g.text(font, Component.literal(count), x + 118 - font.width(count), rowY + 6, DIM, false);
            }
        }
    }

    private int slotBoxX(int index, int count) {
        int box = 26;
        int gap = 6;
        int total = count * box + (count - 1) * gap;
        return left + WIDTH / 2 - total / 2 + index * (box + gap);
    }

    private void drawSlots(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int centerX = left + WIDTH / 2;
        int y = top + 46;
        ItemStack sword = stack(swordSlot);
        if (swordSlot < 0 || sword.isEmpty()) {
            g.centeredText(font, Component.translatable("gui.simpleskills.runic.pick_sword"), centerX, y + 40, DIM);
            return;
        }
        g.item(sword, centerX - 8, y);
        g.centeredText(font, sword.getHoverName(), centerX, y + 20, TEXT);
        int count = SwordRunes.slotCount(sword);
        g.centeredText(font, Component.translatable("gui.simpleskills.runic.slot_count", count), centerX, y + 32, MUTED);
        List<RuneType> slots = SwordRunes.slots(sword);
        int boxY = y + 48;
        for (int i = 0; i < count; i++) {
            int bx = slotBoxX(i, count);
            boolean isSelected = i == runeSlot;
            boolean hovered = mouseX >= bx && mouseX < bx + 26 && mouseY >= boxY && mouseY < boxY + 26;
            RuneType type = slots.get(i);
            int border = isSelected ? GOLD : type != null ? 0xFF000000 | type.family().color() : GOLD_DARK;
            g.fill(bx - 1, boxY - 1, bx + 27, boxY + 27, border);
            g.fill(bx, boxY, bx + 26, boxY + 26, hovered ? 0xFF33281C : 0xFF17120E);
            if (type != null) {
                Item item = ImbuementItems.rune(type);
                if (item != null) g.item(new ItemStack(item), bx + 5, boxY + 5);
            } else {
                g.centeredText(font, Component.literal("+"), bx + 13, boxY + 9, DIM);
            }
        }
        if (runeSlot >= 0) {
            RuneType current = slots.get(runeSlot);
            Component line = current == null ? Component.translatable("gui.simpleskills.runic.slot_empty")
                    : Component.translatable("gui.simpleskills.runic.slot_holds", Component.translatable(current.translationKey()));
            g.centeredText(font, line, centerX, boxY + 34, current == null ? MUTED : 0xFF000000 | current.family().color());
        }
    }

    private void drawFooter(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int y = top + HEIGHT - 44;
        int centerX = left + WIDTH / 2;
        Component scrollLine = creative() ? Component.translatable("gui.simpleskills.runic.scrolls_creative")
                : Component.translatable("gui.simpleskills.runic.scrolls", scrolls());
        g.text(font, scrollLine, left + 14, y + 28, scrolls() > 0 || creative() ? MUTED : RED, false);

        Component statusLine = statusText();
        if (statusLine != null) {
            g.centeredText(font, statusLine, centerX, top + 180,
                    status == RunicScreenPayload.STATUS_ENGRAVED || status == RunicScreenPayload.STATUS_REPLACED ? GREEN : RED);
        }

        if (confirming) {
            RuneType old = swordSlot >= 0 && runeSlot >= 0 ? SwordRunes.slots(stack(swordSlot)).get(runeSlot) : null;
            RuneType incoming = ImbuementItems.runeOf(stack(runeInvSlot));
            if (old != null && incoming != null) {
                g.centeredText(font, Component.translatable("gui.simpleskills.runic.replace_warning",
                        Component.translatable(old.translationKey()), Component.translatable(incoming.translationKey())),
                        centerX, y - 6, RED);
            }
            button(g, mouseX, mouseY, centerX - 100, y + 8, 94, Component.translatable("gui.simpleskills.runic.replace"), true);
            button(g, mouseX, mouseY, centerX + 6, y + 8, 94, Component.translatable("gui.simpleskills.runic.cancel"), true);
            return;
        }
        button(g, mouseX, mouseY, centerX - 60, y + 8, 120, Component.translatable("gui.simpleskills.runic.engrave"),
                canEngrave());
        button(g, mouseX, mouseY, left + WIDTH - 86, y + 22, 72, Component.translatable("gui.simpleskills.runic.close"), true);
    }

    private Component statusText() {
        return switch (status) {
            case RunicScreenPayload.STATUS_ENGRAVED -> Component.translatable("gui.simpleskills.runic.status.engraved");
            case RunicScreenPayload.STATUS_REPLACED -> Component.translatable("gui.simpleskills.runic.status.replaced");
            case RunicScreenPayload.STATUS_INVALID -> Component.translatable("gui.simpleskills.runic.status.invalid");
            case RunicScreenPayload.STATUS_NO_SCROLL -> Component.translatable("gui.simpleskills.runic.status.no_scroll");
            case RunicScreenPayload.STATUS_SLOT_LOCKED -> Component.translatable("gui.simpleskills.runic.status.slot_locked");
            default -> null;
        };
    }

    private void button(GuiGraphicsExtractor g, int mouseX, int mouseY, int x, int y, int w, Component label, boolean active) {
        boolean hovered = active && mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + 18;
        g.fill(x - 1, y - 1, x + w + 1, y + 19, active ? GOLD_DARK : 0xFF342D24);
        g.fill(x, y, x + w, y + 18, hovered ? 0xFF49371F : 0xFF241C14);
        g.centeredText(font, label, x + w / 2, y + 5, active ? hovered ? GOLD : TEXT : DIM);
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    // ------------------------------------------------------------------ input

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        double mx = event.x();
        double my = event.y();
        int footerY = top + HEIGHT - 44;
        int centerX = left + WIDTH / 2;

        if (confirming) {
            if (inside(mx, my, centerX - 100, footerY + 8, 94, 18)) {
                send();
                confirming = false;
                return true;
            }
            if (inside(mx, my, centerX + 6, footerY + 8, 94, 18)) {
                confirming = false;
                return true;
            }
            return true;
        }

        int listY = top + 54;
        if (clickList(mx, my, left + 12, listY, swords(), swordScroll, true)) return true;
        if (clickList(mx, my, left + WIDTH - 12 - 120, listY, runes(), runeScroll, false)) return true;

        ItemStack sword = stack(swordSlot);
        int count = SwordRunes.slotCount(sword);
        int boxY = top + 46 + 48;
        for (int i = 0; i < count; i++) {
            if (inside(mx, my, slotBoxX(i, count), boxY, 26, 26)) {
                runeSlot = i;
                status = RunicScreenPayload.STATUS_NONE;
                return true;
            }
        }

        if (inside(mx, my, centerX - 60, footerY + 8, 120, 18) && canEngrave()) {
            RuneType old = SwordRunes.slots(sword).get(runeSlot);
            if (old != null) {
                confirming = true;
            } else {
                send();
            }
            return true;
        }
        if (inside(mx, my, left + WIDTH - 86, footerY + 22, 72, 18)) {
            onClose();
            return true;
        }
        return false;
    }

    private boolean clickList(double mx, double my, int x, int y, List<Integer> slots, int scroll, boolean swordsList) {
        if (!inside(mx, my, x, y, 120, VISIBLE_ROWS * ROW)) return false;
        int index = scroll + (int) ((my - y) / ROW);
        if (index < 0 || index >= slots.size()) return true;
        int slot = slots.get(index);
        if (swordsList) {
            if (swordSlot != slot) runeSlot = -1;
            swordSlot = slot;
        } else {
            runeInvSlot = slot;
        }
        status = RunicScreenPayload.STATUS_NONE;
        return true;
    }

    private void send() {
        if (!canEngrave() || !ClientPlayNetworking.canSend(RunicActionPayload.TYPE)) return;
        ClientPlayNetworking.send(new RunicActionPayload(RunicActionPayload.ENGRAVE, swordSlot, runeSlot, runeInvSlot));
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int step = (int) -Math.signum(scrollY);
        if (inside(mouseX, mouseY, left + 12, top + 40, 120, VISIBLE_ROWS * ROW + 14)) {
            swordScroll = Math.max(0, Math.min(Math.max(0, swords().size() - VISIBLE_ROWS), swordScroll + step));
            return true;
        }
        if (inside(mouseX, mouseY, left + WIDTH - 132, top + 40, 120, VISIBLE_ROWS * ROW + 14)) {
            runeScroll = Math.max(0, Math.min(Math.max(0, runes().size() - VISIBLE_ROWS), runeScroll + step));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
