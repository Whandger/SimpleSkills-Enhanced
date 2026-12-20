package com.github.ob_yekt.simpleskills.imbuement;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Rune Table interface for the sword resting on the table: pick a rune, choose one of the five places on
 * the blade, then trace the rune with magic in the minigame. Replacing an engraved rune asks for
 * confirmation first. The server validates and performs the engraving.
 */
public final class RunicImbuementScreen extends Screen {
    private static final int WIDTH = 404;
    private static final int HEIGHT = 262;
    private static final int ROW = 20;
    private static final int VISIBLE_ROWS = 8;
    private static final int MAIN_SLOTS = 36;
    private static final int LIST_W = 128;
    /** Client-only status for a failed minigame. */
    static final int STATUS_TRACE_FAILED = 100;

    private static final int GOLD = 0xFFE9CF7A;
    private static final int GOLD_DARK = 0xFF80612A;
    private static final int TEXT = 0xFFF3E8D2;
    private static final int MUTED = 0xFFB7A88D;
    private static final int DIM = 0xFF6F6454;
    private static final int GREEN = 0xFF67D68B;
    private static final int RED = 0xFFE45A4A;
    private static final int PANEL = 0xFF26221C;

    private int left;
    private int top;
    /** Below 1 when the screen is too small for the whole table: everything is drawn smaller around the centre. */
    private float fit = 1.0F;
    private BlockPos tablePos;
    private int position = -1;
    private int runeInvSlot = -1;
    private int runeScroll;
    private boolean confirming;
    /** Asking before a rune is shattered for good. */
    private boolean confirmingShatter;
    private int status;
    /** Quality and Smithing XP of the last engraving, shown with its status. */
    private EngravingQuality lastQuality;
    private int lastXp;
    /** Last selection sent to the server for the sword shown on the table. */
    private String lastShown = "";

    public RunicImbuementScreen(int status, BlockPos tablePos) {
        super(Component.translatable("gui.simpleskills.runic.title"));
        this.status = status;
        this.tablePos = tablePos;
    }

    public static void showOrUpdate(RunicScreenPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.gui.screen() instanceof RunicImbuementScreen screen) {
            screen.status = payload.status();
            screen.tablePos = payload.pos();
            screen.lastQuality = EngravingQuality.byCode(payload.quality());
            screen.lastXp = payload.xp();
            screen.confirming = false;
            screen.confirmingShatter = false;
            screen.runeInvSlot = -1;
            screen.lastShown = "";
            return;
        }
        if (mc.gui.screen() instanceof RuneTracingScreen tracing) {
            RunicImbuementScreen parent = tracing.parent();
            parent.status = payload.status();
            parent.lastQuality = EngravingQuality.byCode(payload.quality());
            parent.lastXp = payload.xp();
            parent.confirming = false;
            parent.confirmingShatter = false;
            parent.runeInvSlot = -1;
            parent.lastShown = "";
            return;
        }
        RunicImbuementScreen screen = new RunicImbuementScreen(payload.status(), payload.pos());
        screen.lastQuality = EngravingQuality.byCode(payload.quality());
        screen.lastXp = payload.xp();
        mc.gui.setScreen(screen);
    }

    @Override
    protected void init() {
        left = (width - WIDTH) / 2;
        top = (height - HEIGHT) / 2;
        fit = Math.min(1.0F, Math.min((height - 4) / (HEIGHT + 20.0F), (width - 4) / (WIDTH + 20.0F)));
        lastShown = "";
    }

    /** Keeps the sword on the table in the world in step with the selection here. */
    private void syncTable() {
        ItemStack sword = sword();
        String key = sword.isEmpty() + ":" + position + ":" + runeInvSlot + ":" + SwordRunes.engravedCount(sword);
        if (key.equals(lastShown) || !ClientPlayNetworking.canSend(RunicActionPayload.TYPE)) return;
        lastShown = key;
        if (sword.isEmpty()) {
            ClientPlayNetworking.send(new RunicActionPayload(RunicActionPayload.TABLE_HIDE, 0, 0, 0));
        } else {
            ClientPlayNetworking.send(new RunicActionPayload(RunicActionPayload.TABLE_SHOW, -1, position, runeInvSlot));
        }
    }

    @Override
    public void onClose() {
        if (ClientPlayNetworking.canSend(RunicActionPayload.TYPE)) {
            ClientPlayNetworking.send(new RunicActionPayload(RunicActionPayload.TABLE_HIDE, 0, 0, 0));
        }
        super.onClose();
    }

    void setStatus(int status) {
        this.status = status;
    }

    // ------------------------------------------------------------------ data

    private ItemStack stack(int slot) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || slot < 0 || slot >= MAIN_SLOTS) return ItemStack.EMPTY;
        return mc.player.getInventory().getItem(slot);
    }

    /** The sword resting on the table this screen belongs to (the client copy sent with the block). */
    ItemStack sword() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || tablePos == null) return ItemStack.EMPTY;
        return mc.level.getBlockEntity(tablePos) instanceof RunicTableBlockEntity table ? table.sword() : ItemStack.EMPTY;
    }

    private List<Integer> runes() {
        List<Integer> list = new ArrayList<>();
        for (int i = 0; i < MAIN_SLOTS; i++) if (ImbuementItems.runeOf(stack(i)) != null) list.add(i);
        return list;
    }

    private int lapis() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return 0;
        int total = 0;
        for (int i = 0; i < mc.player.getInventory().getContainerSize(); i++) {
            ItemStack s = mc.player.getInventory().getItem(i);
            if (s.is(Items.LAPIS_LAZULI)) total += s.getCount();
        }
        return total;
    }

    private int levels() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player == null ? 0 : mc.player.experienceLevel;
    }

    private boolean creative() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && mc.player.getAbilities().instabuild;
    }

    private boolean canPay() {
        return creative() || (lapis() >= RunicClientState.lapisCost() && levels() >= RunicClientState.xpLevelCost());
    }

    private void validateSelection() {
        if (sword().isEmpty()) position = -1;
        if (runeInvSlot >= 0 && ImbuementItems.runeOf(stack(runeInvSlot)) == null) runeInvSlot = -1;
    }

    private boolean canEngrave() {
        ItemStack sword = sword();
        return !sword.isEmpty() && position >= 0 && runeInvSlot >= 0 && canPay()
                && SwordRunes.canEngraveAt(sword, position);
    }

    // ------------------------------------------------------------------ geometry of the sword stage

    private int stageX0() { return left + 12 + LIST_W + 12; }
    private int stageY0() { return top + 38; }
    private int stageX1() { return left + WIDTH - 12; }
    private int stageY1() { return top + 38 + 150; }

    private static final float SWORD_SCALE = 9.0F;

    private int swordX() { return (stageX0() + stageX1()) / 2 - (int) (8 * SWORD_SCALE); }
    private int swordY() { return (stageY0() + stageY1()) / 2 - (int) (8 * SWORD_SCALE); }

    private double markerX(int index) {
        return swordX() + RunicGui.bladeX(SwordEngravingRenderer.positionAlong(index)) * SWORD_SCALE;
    }

    private double markerY(int index) {
        return swordY() + RunicGui.bladeY(SwordEngravingRenderer.positionAlong(index)) * SWORD_SCALE;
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
        drawTable(g, mouseX, mouseY);
        g.pose().popMatrix();
    }

    /** Screen position to table position (the table may be drawn smaller on small screens). */
    private double localX(double x) { return width / 2.0 + (x - width / 2.0) / fit; }
    private double localY(double y) { return height / 2.0 + (y - height / 2.0) / fit; }

    private void drawTable(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        validateSelection();
        syncTable();
        // Stone-brick frame with gold trim and rivets, as in the reference.
        g.fill(left - 9, top - 9, left + WIDTH + 9, top + HEIGHT + 9, 0xFF0A0908);
        RunicGui.stone(g, RunicGui.STONE, left - 8, top - 8, left + WIDTH + 8, top + HEIGHT + 8, 0x30000000);
        g.fill(left - 1, top - 1, left + WIDTH + 1, top + HEIGHT + 1, GOLD_DARK);
        g.fill(left, top, left + WIDTH, top + HEIGHT, GOLD);
        g.fill(left + 1, top + 1, left + WIDTH - 1, top + HEIGHT - 1, 0xFF0C0A08);
        g.fill(left + 2, top + 2, left + WIDTH - 2, top + HEIGHT - 2, 0xFF3B362F);
        RunicGui.rivet(g, left - 4, top - 4);
        RunicGui.rivet(g, left + WIDTH + 3, top - 4);
        RunicGui.rivet(g, left - 4, top + HEIGHT + 3);
        RunicGui.rivet(g, left + WIDTH + 3, top + HEIGHT + 3);
        RunicGui.rivet(g, left + WIDTH / 2, top - 4);
        RunicGui.rivet(g, left + WIDTH / 2, top + HEIGHT + 3);
        g.fill(left + 8, top + 31, left + WIDTH - 8, top + 32, GOLD_DARK);

        g.item(new ItemStack(RunicTableContent.RUNIC_TABLE_ITEM), left + 10, top + 8);
        g.text(font, Component.translatable("gui.simpleskills.runic.title"), left + 30, top + 9, GOLD, false);
        g.text(font, Component.translatable("gui.simpleskills.runic.hint"), left + 30, top + 21, MUTED, false);

        drawList(g, mouseX, mouseY, left + 12, top + 38,
                Component.translatable("gui.simpleskills.runic.runes"), runes(), runeInvSlot, runeScroll, true);
        // How to take the sword back, under the rune list.
        int lineY = top + 38 + 14 + VISIBLE_ROWS * ROW + 8;
        for (String line : wrap(Component.translatable("gui.simpleskills.runic.take_back").getString(), LIST_W, 3)) {
            g.text(font, Component.literal(line), left + 12, lineY, DIM, false);
            lineY += 10;
        }
        drawStage(g, mouseX, mouseY);
        drawFooter(g, mouseX, mouseY);
    }

    /** Splits text into lines that fit {@code width}, at most {@code maxLines}. */
    private List<String> wrap(String text, int width, int maxLines) {
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            String next = line.isEmpty() ? word : line + " " + word;
            if (font.width(next) <= width || line.isEmpty()) {
                line.setLength(0);
                line.append(next);
            } else {
                lines.add(line.toString());
                line.setLength(0);
                line.append(word);
            }
        }
        if (!line.isEmpty()) lines.add(line.toString());
        while (lines.size() > maxLines) lines.remove(lines.size() - 1);
        return lines;
    }

    private void drawList(GuiGraphicsExtractor g, int mouseX, int mouseY, int x, int y, Component title,
                          List<Integer> slots, int selected, int scroll, boolean showCount) {
        RunicGui.panel(g, x - 2, y - 2, x + LIST_W + 2, y + 14 + VISIBLE_ROWS * ROW + 2, PANEL);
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
            boolean hovered = mouseX >= x && mouseX < x + LIST_W && mouseY >= rowY && mouseY < rowY + ROW - 1;
            g.fill(x, rowY, x + LIST_W, rowY + ROW - 1, isSelected ? 0xFF3E3020 : hovered ? 0xFF332D24 : PANEL);
            if (isSelected) {
                RunicGui.frame(g, x - 1, rowY - 1, x + LIST_W + 1, rowY + ROW, GOLD);
                RunicGui.frame(g, x, rowY, x + LIST_W, rowY + ROW - 1, 0x80F2D27A);
            }
            g.item(s, x + 3, rowY + 1);
            String name = s.getHoverName().getString();
            String shown = font.plainSubstrByWidth(name, showCount ? 80 : 100);
            if (shown.length() < name.length()) shown += "…";
            RuneType rune = ImbuementItems.runeOf(s);
            int color = rune != null ? 0xFF000000 | rune.family().color() : isSelected ? TEXT : MUTED;
            g.text(font, Component.literal(shown), x + 22, rowY + 6, color, false);
            if (showCount) {
                String count = "x" + s.getCount();
                g.text(font, Component.literal(count), x + LIST_W - 2 - font.width(count), rowY + 6, DIM, false);
            }
        }
        if (slots.size() > VISIBLE_ROWS) {
            String more = (scroll + 1) + "-" + Math.min(slots.size(), scroll + VISIBLE_ROWS) + "/" + slots.size();
            g.text(font, Component.literal(more), x + LIST_W - font.width(more), y + 2, DIM, false);
        }
    }

    private void drawStage(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int x0 = stageX0(), y0 = stageY0(), x1 = stageX1(), y1 = stageY1();
        g.fill(x0 - 2, y0 - 2, x1 + 2, y1 + 2, 0xFF0A0908);
        g.fill(x0 - 1, y0 - 1, x1 + 1, y1 + 1, GOLD_DARK);
        RunicGui.stone(g, RunicGui.STAGE_STONE, x0, y0, x1, y1, 0xC0080706);
        RunicGui.brackets(g, x0 - 3, y0 - 3, x1 + 3, y1 + 3, 12, GOLD);
        double time = RunicTime.millis() / 1000.0;
        // Faint rotating circle behind the sword.
        int cx = (x0 + x1) / 2;
        int cy = (y0 + y1) / 2;
        for (int i = 0; i < 48; i++) {
            double a0 = i * Math.PI * 2 / 48 + time * 0.2;
            double a1 = (i + 1) * Math.PI * 2 / 48 + time * 0.2;
            RunicGui.line(g, cx + Math.cos(a0) * 66, cy + Math.sin(a0) * 66, cx + Math.cos(a1) * 66,
                    cy + Math.sin(a1) * 66, 1.0, 0x30E9CF7A);
        }

        ItemStack sword = sword();
        if (sword.isEmpty()) {
            g.centeredText(font, Component.translatable("gui.simpleskills.runic.pick_sword"), cx, cy - 4, DIM);
            return;
        }
        g.pose().pushMatrix();
        g.pose().translate(swordX(), swordY());
        g.pose().scale(SWORD_SCALE, SWORD_SCALE);
        g.item(sword, 0, 0);
        g.pose().popMatrix();

        double ax = RunicGui.BLADE_TIP_X - RunicGui.BLADE_START_X;
        double ay = RunicGui.BLADE_TIP_Y - RunicGui.BLADE_START_Y;
        double len = Math.sqrt(ax * ax + ay * ay);
        ax /= len;
        ay /= len;
        // Across the blade, pointing to the upper side.
        double bx = ay;
        double by = -ax;
        if (by > 0) { bx = -bx; by = -by; }
        // Letters lie along the blade as in the reference GIFs: top towards the tip, one after another.
        double upX = ax, upY = ay;
        ax = -upY; ay = upX;
        bx = upX; by = upY;

        List<RuneType> slots = SwordRunes.slots(sword);
        List<Integer> usable = SwordRunes.filledSlots(sword);
        RuneType incoming = ImbuementItems.runeOf(stack(runeInvSlot));
        for (int i = 0; i < SwordRunes.MAX_SLOTS; i++) {
            double mx = markerX(i);
            double my = markerY(i);
            RuneType type = slots.get(i);
            boolean selected = i == position;
            boolean hovered = Math.abs(mouseX - mx) < 8 && Math.abs(mouseY - my) < 8;
            if (type != null) {
                boolean active = usable.contains(i);
                float pulse = (float) (0.8 + 0.2 * Math.sin(time * 3.0 + i));
                if (active) RunicGui.elementLife(g, type.family(), mx, my, 8.0, time + i * 0.37);
                RunicGui.neonGlyph(g, type, mx, my, ax, ay, bx, by, 7.2, 7.8, 2.6, active, pulse);
                // Engraving quality as a small gem under the rune: yellow unstable, white stable, gold perfect.
                EngravingQuality grade = SwordRunes.quality(sword, i);
                int gem = grade == EngravingQuality.PERFECT ? 0xFFFFC83C : grade == EngravingQuality.UNSTABLE ? 0xFFE0D040 : 0xFFE8E8E8;
                g.fill((int) mx - 2, (int) my + 11, (int) mx + 3, (int) my + 14, 0xFF0A0908);
                g.fill((int) mx - 1, (int) my + 12, (int) mx + 2, (int) my + 13, gem);
            } else if (selected && incoming != null) {
                float pulse = (float) (0.35 + 0.25 * Math.sin(time * 5.0));
                RunicGui.glyph(g, incoming, mx, my, ax, ay, bx, by, 7.2, 7.8, 2.6 * RuneGlyphs.lineScale(incoming),
                        incoming.family().color(), pulse, false);
            } else {
                g.fill((int) mx - 1, (int) my - 1, (int) mx + 2, (int) my + 2, hovered ? 0xCCE9CF7A : 0x66E9CF7A);
            }
            if (selected) {
                RunicGui.brackets(g, (int) mx - 10, (int) my - 10, (int) mx + 11, (int) my + 11, 5, GOLD);
            } else if (hovered) {
                RunicGui.brackets(g, (int) mx - 9, (int) my - 9, (int) mx + 10, (int) my + 10, 4, 0x99E9CF7A);
            }
        }

        int used = SwordRunes.engravedCount(sword);
        int capacity = SwordRunes.slotCount(sword);
        Component capacityLine = Component.translatable("gui.simpleskills.runic.capacity", used, capacity);
        g.text(font, capacityLine, x0 + 5, y0 + 5, used >= capacity ? 0xFFFFB347 : MUTED, false);
        // The place line sits on the right of the capacity, cut so the two never overlap.
        int room = (x1 - 5) - (x0 + 5 + font.width(capacityLine) + 8);
        g.text(font, Component.literal(font.plainSubstrByWidth(sword.getHoverName().getString(), x1 - x0 - 10)),
                x0 + 5, y1 - 12, TEXT, false);
        if (position >= 0) {
            RuneType current = slots.get(position);
            EngravingQuality grade = SwordRunes.quality(sword, position);
            Component line = current == null
                    ? Component.translatable("gui.simpleskills.runic.position_empty", position + 1)
                    : Component.translatable("gui.simpleskills.runic.position_holds", position + 1,
                    Component.translatable(current.translationKey()))
                    .append(Component.literal(" (" + Component.translatable(
                            (grade == null ? EngravingQuality.STABLE : grade).translationKey()).getString() + ")"));
            String shown = fit(line.getString(), room);
            g.text(font, Component.literal(shown), x1 - 5 - font.width(shown), y0 + 5,
                    current == null ? MUTED : 0xFF000000 | current.family().color(), false);
        } else {
            String pick = fit(Component.translatable("gui.simpleskills.runic.pick_position").getString(), room);
            g.text(font, Component.literal(pick), x1 - 5 - font.width(pick), y0 + 5, DIM, false);
        }
    }

    private void drawFooter(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int y = stageY1() + 8;
        int x = stageX0();
        int lapisCost = RunicClientState.lapisCost();
        int levelCost = RunicClientState.xpLevelCost();
        boolean creative = creative();
        g.item(new ItemStack(Items.LAPIS_LAZULI), x, y);
        g.text(font, Component.literal("x" + lapisCost), x + 18, y + 5,
                creative || lapis() >= lapisCost ? TEXT : RED, false);
        g.item(new ItemStack(Items.EXPERIENCE_BOTTLE), x + 44, y);
        g.text(font, Component.translatable("gui.simpleskills.runic.levels", levelCost), x + 62, y + 5,
                creative || levels() >= levelCost ? 0xFF8CFF6A : RED, false);
        if (creative) g.text(font, Component.translatable("gui.simpleskills.runic.creative_free"), x + 120, y + 5, DIM, false);

        Component statusLine = statusText();
        if (statusLine != null) {
            boolean good = status == RunicScreenPayload.STATUS_ENGRAVED || status == RunicScreenPayload.STATUS_REPLACED;
            int statusColor = good ? GREEN : status == RunicScreenPayload.STATUS_SHATTERED ? MUTED : RED;
            g.text(font, statusLine, x, y + 22, statusColor, false);
        }

        int by = top + HEIGHT - 28;
        int bx = stageX1() - 236;
        if (confirmingShatter) {
            RuneType doomed = !sword().isEmpty() && position >= 0 ? SwordRunes.slots(sword()).get(position) : null;
            if (doomed != null) {
                Component warning = Component.translatable("gui.simpleskills.runic.shatter_warning",
                        Component.translatable(doomed.translationKey()));
                warningLines(g, warning.getString(), bx, by);
            }
            dangerButton(g, mouseX, mouseY, bx, by, 112, Component.translatable("gui.simpleskills.runic.shatter_confirm"));
            button(g, mouseX, mouseY, bx + 124, by, 112, Component.translatable("gui.simpleskills.runic.cancel"), true, false);
            return;
        }
        if (confirming) {
            RuneType old = !sword().isEmpty() && position >= 0 ? SwordRunes.slots(sword()).get(position) : null;
            RuneType incoming = ImbuementItems.runeOf(stack(runeInvSlot));
            if (old != null && incoming != null) {
                Component warning = Component.translatable("gui.simpleskills.runic.replace_warning",
                        Component.translatable(old.translationKey()), Component.translatable(incoming.translationKey()));
                warningLines(g, warning.getString(), bx, by);
            }
            button(g, mouseX, mouseY, bx, by, 112, Component.translatable("gui.simpleskills.runic.replace"), true, true);
            button(g, mouseX, mouseY, bx + 124, by, 112, Component.translatable("gui.simpleskills.runic.cancel"), true, false);
            return;
        }
        if (canShatter()) {
            // An occupied place: draw a new rune over it, shatter it, or close.
            button(g, mouseX, mouseY, bx, by, 110, Component.translatable("gui.simpleskills.runic.engrave"), canEngrave(), true);
            dangerButton(g, mouseX, mouseY, bx + 116, by, 72, Component.translatable("gui.simpleskills.runic.shatter"));
            button(g, mouseX, mouseY, bx + 194, by, 42, Component.translatable("gui.simpleskills.runic.close"), true, false);
            return;
        }
        button(g, mouseX, mouseY, bx, by, 150, Component.translatable("gui.simpleskills.runic.engrave"), canEngrave(), true);
        button(g, mouseX, mouseY, bx + 162, by, 74, Component.translatable("gui.simpleskills.runic.close"), true, false);
    }

    /** A warning above the buttons, on up to two lines. */
    private void warningLines(GuiGraphicsExtractor g, String text, int x, int buttonsY) {
        List<String> lines = wrap(text, 236, 2);
        for (int i = 0; i < lines.size(); i++) {
            g.text(font, Component.literal(lines.get(i)), x, buttonsY - 10 * (lines.size() - i) - 2, RED, false);
        }
    }

    /** The chosen place holds a rune that can be shattered. */
    private boolean canShatter() {
        ItemStack sword = sword();
        return !sword.isEmpty() && position >= 0 && SwordRunes.slots(sword).get(position) != null;
    }

    private void dangerButton(GuiGraphicsExtractor g, int mouseX, int mouseY, int x, int y, int w, Component label) {
        boolean hovered = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + 18;
        RunicGui.dangerButton(g, x, y, w, 18, hovered, true);
        g.centeredText(font, Component.literal(fit(label.getString(), w - 4)), x + w / 2, y + 5, 0xFFFFE8E0);
    }

    /** "Rune engraved: Perfect · +1,125 Smithing XP" (or replaced). */
    private Component engravedText() {
        Component base = Component.translatable(status == RunicScreenPayload.STATUS_REPLACED
                ? "gui.simpleskills.runic.status.replaced" : "gui.simpleskills.runic.status.engraved");
        if (lastQuality == null) return base;
        Component text = base.copy().append(Component.literal(" ")).append(RuneTooltips.quality(lastQuality));
        if (lastXp > 0) {
            text = text.copy().append(Component.literal(" \u00B7 ")).append(Component.translatable(
                    "gui.simpleskills.runic.status.xp", String.format(java.util.Locale.ROOT, "%,d", lastXp)));
        }
        return text;
    }

    private String fit(String text, int width) {
        if (font.width(text) <= width) return text;
        return font.plainSubstrByWidth(text, Math.max(0, width - font.width("…"))) + "…";
    }

    private Component statusText() {
        return switch (status) {
            case RunicScreenPayload.STATUS_ENGRAVED, RunicScreenPayload.STATUS_REPLACED -> engravedText();
            case RunicScreenPayload.STATUS_SHATTERED -> Component.translatable("gui.simpleskills.runic.status.shattered");
            case RunicScreenPayload.STATUS_INVALID -> Component.translatable("gui.simpleskills.runic.status.invalid");
            case RunicScreenPayload.STATUS_NO_COST -> Component.translatable("gui.simpleskills.runic.status.no_cost");
            case RunicScreenPayload.STATUS_FULL -> Component.translatable("gui.simpleskills.runic.status.full");
            case RunicScreenPayload.STATUS_NO_TABLE -> Component.translatable("gui.simpleskills.runic.status.no_table");
            case STATUS_TRACE_FAILED -> Component.translatable("gui.simpleskills.runic.status.trace_failed");
            default -> null;
        };
    }

    private void button(GuiGraphicsExtractor g, int mouseX, int mouseY, int x, int y, int w, Component label,
                        boolean active, boolean primary) {
        boolean hovered = active && mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + 18;
        RunicGui.button(g, x, y, w, 18, primary, hovered, active);
        int color = !active ? DIM : primary ? 0xFF2A1C08 : TEXT;
        g.centeredText(font, label, x + w / 2, y + 5, color);
    }

    private static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    // ------------------------------------------------------------------ input

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        double mx = localX(event.x());
        double my = localY(event.y());
        int by = top + HEIGHT - 28;
        int bx = stageX1() - 236;

        if (confirmingShatter) {
            if (inside(mx, my, bx, by, 112, 18)) {
                confirmingShatter = false;
                if (canShatter() && ClientPlayNetworking.canSend(RunicActionPayload.TYPE)) {
                    ClientPlayNetworking.send(new RunicActionPayload(RunicActionPayload.SHATTER, 0, position, 0));
                }
                return true;
            }
            if (inside(mx, my, bx + 124, by, 112, 18)) {
                confirmingShatter = false;
                return true;
            }
            return true;
        }
        if (confirming) {
            if (inside(mx, my, bx, by, 112, 18)) {
                confirming = false;
                startTracing();
                return true;
            }
            if (inside(mx, my, bx + 124, by, 112, 18)) {
                confirming = false;
                return true;
            }
            return true;
        }

        if (clickList(mx, my, left + 12, top + 38 + 14, runes(), runeScroll)) return true;

        ItemStack sword = sword();
        if (!sword.isEmpty()) {
            for (int i = 0; i < SwordRunes.MAX_SLOTS; i++) {
                if (Math.abs(mx - markerX(i)) < 8 && Math.abs(my - markerY(i)) < 8) {
                    position = i;
                    status = RunicScreenPayload.STATUS_NONE;
                    confirmingShatter = false;
                    return true;
                }
            }
        }

        boolean occupied = canShatter();
        if (occupied && inside(mx, my, bx + 116, by, 72, 18)) {
            confirmingShatter = true;
            status = RunicScreenPayload.STATUS_NONE;
            return true;
        }
        if (occupied && inside(mx, my, bx + 194, by, 42, 18)) {
            onClose();
            return true;
        }
        if (inside(mx, my, bx, by, occupied ? 110 : 150, 18)) {
            if (!canEngrave()) {
                if (!sword.isEmpty() && position >= 0 && !SwordRunes.canEngraveAt(sword, position)) {
                    status = RunicScreenPayload.STATUS_FULL;
                } else if (!canPay()) {
                    status = RunicScreenPayload.STATUS_NO_COST;
                }
                return true;
            }
            if (SwordRunes.slots(sword).get(position) != null) {
                confirming = true;
                status = RunicScreenPayload.STATUS_NONE;
            } else {
                startTracing();
            }
            return true;
        }
        if (!occupied && inside(mx, my, bx + 162, by, 74, 18)) {
            onClose();
            return true;
        }
        return false;
    }

    private boolean clickList(double mx, double my, int x, int y, List<Integer> slots, int scroll) {
        if (!inside(mx, my, x, y, LIST_W, VISIBLE_ROWS * ROW)) return false;
        int index = scroll + (int) ((my - y) / ROW);
        if (index < 0 || index >= slots.size()) return true;
        runeInvSlot = slots.get(index);
        status = RunicScreenPayload.STATUS_NONE;
        return true;
    }

    private void startTracing() {
        RuneType rune = ImbuementItems.runeOf(stack(runeInvSlot));
        if (!canEngrave() || rune == null) return;
        status = RunicScreenPayload.STATUS_NONE;
        Minecraft.getInstance().gui.setScreen(new RuneTracingScreen(this, sword().copy(), -1,
                position, runeInvSlot, rune));
    }

    @Override
    public boolean mouseScrolled(double screenX, double screenY, double scrollX, double scrollY) {
        double mouseX = localX(screenX);
        double mouseY = localY(screenY);
        int step = (int) -Math.signum(scrollY);
        int listH = VISIBLE_ROWS * ROW + 14;
        if (inside(mouseX, mouseY, left + 12, top + 38, LIST_W, listH)) {
            runeScroll = Math.max(0, Math.min(Math.max(0, runes().size() - VISIBLE_ROWS), runeScroll + step));
            return true;
        }
        return super.mouseScrolled(screenX, screenY, scrollX, scrollY);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
