package com.github.ob_yekt.simpleskills.imbuement;

import com.github.ob_yekt.simpleskills.ClientConfig;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Rune tiles for the engraved sword in the main hand, left of the hotbar, styled like the Dash tile. */
public final class RunicHud implements HudElement {
    private static final Identifier ID = Identifier.fromNamespaceAndPath("simpleskills", "runic_imbuement");
    private static final int BORDER = 0xFF05070A;
    private static final int TILE = 0xD9161C24;
    private static final int GOLD = 0xFFE9CF7A;
    private static final int BAR_BG = 0xFF303841;

    private RunicHud() {}

    public static void register() {
        HudElementRegistry.attachElementAfter(VanillaHudElements.CROSSHAIR, ID, new RunicHud());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || !ClientConfig.isRuneHudEnabled()
                || !RunicClientState.enabled()) return;
        ItemStack sword = mc.player.getMainHandItem();
        List<Integer> filled = SwordRunes.filledSlots(sword);
        if (filled.isEmpty()) return;
        List<RuneType> slots = SwordRunes.slots(sword);
        int selected = RunicClientState.selectedSlot(sword);

        int size = ClientConfig.isRuneHudLargeIcons() ? 24 : 20;
        int gap = 3;
        int width = filled.size() * size + (filled.size() - 1) * gap;
        int x0 = g.guiWidth() / 2 - 91 - 34 - width + ClientConfig.getRuneHudOffsetX();
        int y = g.guiHeight() - 27 + (size - 20) / -2 + ClientConfig.getRuneHudOffsetY();

        RuneType selectedType = selected >= 0 ? slots.get(selected) : null;
        if (selectedType != null) {
            Component name = Component.translatable(selectedType.translationKey());
            int textX = x0 + width - mc.font.width(name);
            g.text(mc.font, name, Math.max(2, textX), y - 10, 0xFF000000 | selectedType.family().color(), true);
        }

        for (int i = 0; i < filled.size(); i++) {
            int slot = filled.get(i);
            RuneType type = slots.get(slot);
            if (type == null) continue;
            int x = x0 + i * (size + gap);
            boolean isSelected = slot == selected;
            g.fill(x - 1, y - 1, x + size + 1, y + size + 1, isSelected ? GOLD : BORDER);
            g.fill(x, y, x + size, y + size, TILE);
            Item item = ImbuementItems.rune(type);
            if (item != null) g.item(new ItemStack(item), x + (size - 16) / 2, y + (size - 16) / 2);

            long remaining = RunicClientState.remainingMs(sword, slot);
            long total = Math.max(1L, RunicClientState.totalMs(sword, slot));
            int barY = y + size + 2;
            g.fill(x, barY, x + size, barY + 2, BAR_BG);
            if (remaining > 0L) {
                int covered = (int) Math.ceil(size * (remaining / (double) total));
                g.fill(x, y + size - covered, x + size, y + size, 0xAA1A1F26);
                int filledBar = (int) Math.round(size * (1.0 - remaining / (double) total));
                if (filledBar > 0) g.fill(x, barY, x + filledBar, barY + 2, 0xFF77808A);
                if (ClientConfig.isRuneHudShowCooldown()) {
                    String seconds = Long.toString((remaining + 999L) / 1000L);
                    g.text(mc.font, seconds, x + size / 2 - mc.font.width(seconds) / 2, y + size / 2 - 4,
                            0xFFFFFFFF, true);
                }
            } else {
                g.fill(x, barY, x + size, barY + 2, 0xFF000000 | type.family().color());
            }
        }
    }
}
