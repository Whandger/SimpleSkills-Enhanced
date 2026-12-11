package com.github.ob_yekt.simpleskills.cooking;

import com.github.ob_yekt.simpleskills.Simpleskills;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Vanilla-styled Minecraft inventory screen for the 27-slot Food Pouch.
 * Features a large leather Food Pouch emblem, storage capacity counter, next-bite preview,
 * golden highlights for Perfect Cooking foods, and subtle auto-sort feedback.
 */
public final class FoodPouchScreen extends AbstractContainerScreen<FoodPouchMenu> {
    private static final Identifier POUCH_EMBLEM = Identifier.fromNamespaceAndPath(
            Simpleskills.MOD_ID, "textures/gui/cooking/food_pouch_emblem.png");

    // Classic vanilla-inspired warm parchment/stone & saddle-leather palette
    private static final int BORDER_DARK = 0xFF2B1B11;
    private static final int LEATHER_TRIM = 0xFF7A4522;
    private static final int LEATHER_LIGHT = 0xFFA66436;
    private static final int PANEL_BG = 0xFFC6C6C6;
    private static final int PANEL_LIGHT = 0xFFFFFFFF;
    private static final int PANEL_SHADOW = 0xFF555555;
    private static final int SIDEBAR_BG = 0xFFB5A999;
    private static final int SIDEBAR_DARK = 0xFF6B5A48;
    private static final int SLOT_DARK = 0xFF373737;
    private static final int SLOT_LIGHT = 0xFFFFFFFF;
    private static final int SLOT_FILL = 0xFF8B8B8B;
    private static final int PERFECT_GOLD = 0xFFD9A326;
    private static final int PERFECT_FILL = 0xFF9C8E68;
    private static final int TOP_SLOT_RING = 0xFFE8B944;

    private final long openedNanos = System.nanoTime();
    private int lastSortVersion;
    private long lastSortFeedbackNanos;

    public FoodPouchScreen(FoodPouchMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, FoodPouchMenu.IMAGE_WIDTH, FoodPouchMenu.IMAGE_HEIGHT);
        this.titleLabelX = FoodPouchMenu.POUCH_GRID_X;
        this.titleLabelY = 10;
        this.inventoryLabelX = FoodPouchMenu.PLAYER_INV_X;
        this.inventoryLabelY = FoodPouchMenu.PLAYER_INV_Y - 12;
        this.lastSortVersion = menu.getSortVersion();
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        int currentSort = menu.getSortVersion();
        if (currentSort != lastSortVersion) {
            lastSortVersion = currentSort;
            lastSortFeedbackNanos = System.nanoTime();
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(graphics, mouseX, mouseY, partialTick);

        int x = leftPos;
        int y = topPos;
        int w = imageWidth;
        int h = imageHeight;

        // Outer medieval leather & vanilla-beveled frame
        graphics.fill(x - 2, y - 2, x + w + 2, y + h + 2, BORDER_DARK);
        graphics.fill(x - 1, y - 1, x + w + 1, y + h + 1, LEATHER_TRIM);
        graphics.fill(x, y, x + w, y + h, PANEL_BG);

        // Classic vanilla 3D bevel inside frame
        graphics.fill(x, y, x + w - 1, y + 2, PANEL_LIGHT);
        graphics.fill(x, y, x + 2, y + h - 1, PANEL_LIGHT);
        graphics.fill(x + 1, y + h - 2, x + w, y + h, PANEL_SHADOW);
        graphics.fill(x + w - 2, y + 1, x + w, y + h, PANEL_SHADOW);

        // Left decorative leather sidebar panel for the large Food Pouch visual + capacity + next food
        int sideX = x + 6;
        int sideY = y + 8;
        int sideW = 46;
        int sideH = h - 16;
        graphics.fill(sideX - 1, sideY - 1, sideX + sideW + 1, sideY + sideH + 1, SIDEBAR_DARK);
        graphics.fill(sideX, sideY, sideX + sideW, sideY + sideH, SIDEBAR_BG);
        graphics.fill(sideX, sideY, sideX + sideW, sideY + 2, LEATHER_LIGHT);

        // Subtle opening bounce for the large 32x32 pixel-art Food Pouch emblem
        float openSec = (System.nanoTime() - openedNanos) / 1_000_000_000.0F;
        int bounceY = openSec < 0.25F
                ? -Math.round(Mth.sin((openSec / 0.25F) * (float) Math.PI) * 3.0F)
                : 0;
        graphics.blit(RenderPipelines.GUI_TEXTURED, POUCH_EMBLEM,
                sideX + 7, sideY + 8 + bounceY, 0.0F, 0.0F, 32, 32, 32, 32);

        // Capacity readout beneath the pouch emblem
        int used = menu.getUsedSlotCount();
        int totalItems = menu.getTotalFoodCount();
        String capText = used + "/" + FoodPouchInventory.SLOT_COUNT;
        int capColor = used >= FoodPouchInventory.SLOT_COUNT ? 0xFF8C1D18 : 0xFF3F2A1A;
        int capW = font.width(capText);
        graphics.text(font, capText, sideX + (sideW - capW) / 2, sideY + 46, capColor, false);

        String countText = "x" + totalItems;
        int cntW = font.width(countText);
        graphics.text(font, countText, sideX + (sideW - cntW) / 2, sideY + 57, 0xFF5C4735, false);

        // Divider inside sidebar
        graphics.fill(sideX + 5, sideY + 72, sideX + sideW - 5, sideY + 73, SIDEBAR_DARK);

        // "Next" #1 bite preview slot in the sidebar
        Component nextLabel = Component.translatable("ui.simpleskills.food_pouch.next_label");
        int nextW = font.width(nextLabel);
        graphics.text(font, nextLabel, sideX + (sideW - nextW) / 2, sideY + 80, 0xFF4A331E, false);

        int previewX = sideX + (sideW - 18) / 2;
        int previewY = sideY + 93;
        drawVanillaSlot(graphics, previewX, previewY, true, false);
        ItemStack topFood = menu.getTopFoodStack();
        if (!topFood.isEmpty()) {
            graphics.item(topFood, previewX + 1, previewY + 1);
        }

        // 27 Food Pouch slots (3 x 9)
        for (int i = 0; i < FoodPouchMenu.POUCH_SLOTS; i++) {
            Slot slot = menu.getSlot(i);
            ItemStack stack = slot.getItem();
            boolean isTop = i == 0 && !stack.isEmpty();
            boolean isPerfect = !stack.isEmpty() && CookingQualityData.isPerfect(stack);
            drawVanillaSlot(graphics, x + slot.x - 1, y + slot.y - 1, isTop, isPerfect);
        }

        // Subtle divider between pouch storage and player inventory
        graphics.fill(x + FoodPouchMenu.POUCH_GRID_X, y + 83,
                x + FoodPouchMenu.POUCH_GRID_X + 162, y + 84, PANEL_SHADOW);
        graphics.fill(x + FoodPouchMenu.POUCH_GRID_X, y + 84,
                x + FoodPouchMenu.POUCH_GRID_X + 162, y + 85, PANEL_LIGHT);

        // Player inventory + hotbar slots
        for (int i = FoodPouchMenu.POUCH_SLOTS; i < menu.slots.size(); i++) {
            Slot slot = menu.getSlot(i);
            drawVanillaSlot(graphics, x + slot.x - 1, y + slot.y - 1, false, false);
        }
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        graphics.text(font, title, titleLabelX, titleLabelY, 0xFF3F2A1A, false);
        graphics.text(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 0xFF404040, false);

        // Subtle auto-sorted badge when sorting recently reordered the pouch
        float sinceSortSec = (System.nanoTime() - lastSortFeedbackNanos) / 1_000_000_000.0F;
        if (lastSortFeedbackNanos != 0L && sinceSortSec >= 0.0F && sinceSortSec < 1.35F) {
            float fade = sinceSortSec > 0.85F ? Mth.clamp(1.0F - (sinceSortSec - 0.85F) / 0.50F, 0.0F, 1.0F) : 1.0F;
            int alpha = Mth.clamp(Math.round(fade * 255.0F), 10, 255);
            Component sortedText = Component.translatable("ui.simpleskills.food_pouch.sorted");
            int sw = font.width(sortedText);
            graphics.text(font, sortedText,
                    FoodPouchMenu.POUCH_GRID_X + 162 - sw, titleLabelY,
                    (alpha << 24) | 0x2B7A3B, false);
        } else {
            Component hint = Component.translatable("ui.simpleskills.food_pouch.auto_sort_badge");
            int hw = font.width(hint);
            graphics.text(font, hint,
                    FoodPouchMenu.POUCH_GRID_X + 162 - hw, titleLabelY,
                    0xFF6E6254, false);
        }
    }

    @Override
    protected List<Component> getTooltipFromContainerItem(ItemStack itemStack) {
        List<Component> lines = new ArrayList<>(super.getTooltipFromContainerItem(itemStack));
        FoodProperties food = itemStack.get(DataComponents.FOOD);
        if (food != null) {
            String satFormatted = String.format(Locale.ROOT, "%.1f", food.saturation());
            lines.add(Component.translatable("tooltip.simpleskills.food_pouch.nutrition",
                            food.nutrition(), satFormatted)
                    .withStyle(ChatFormatting.YELLOW));
        }
        return lines;
    }

    private static void drawVanillaSlot(GuiGraphicsExtractor graphics, int x, int y,
                                        boolean isTopPriority, boolean isPerfect) {
        int outerDark = isPerfect ? PERFECT_GOLD : (isTopPriority ? TOP_SLOT_RING : SLOT_DARK);
        int fill = isPerfect ? PERFECT_FILL : SLOT_FILL;

        graphics.fill(x, y, x + 18, y + 18, SLOT_LIGHT);
        graphics.fill(x, y, x + 17, y + 17, outerDark);
        graphics.fill(x + 1, y + 1, x + 17, y + 17, fill);

        if (isPerfect) {
            // Subtle golden corner glint marking Perfect Cooking food
            graphics.fill(x + 1, y + 1, x + 4, y + 2, 0xFFFFE77A);
            graphics.fill(x + 1, y + 1, x + 2, y + 4, 0xFFFFE77A);
        }
    }
}
