package com.github.ob_yekt.simpleskills.cooking;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * 27-slot Food Pouch container menu with automatic sorting, food-only slot validation,
 * and strict locking of the active pouch slot to prevent duplication exploits.
 */
public final class FoodPouchMenu extends AbstractContainerMenu {
    public static final int POUCH_ROWS = 3;
    public static final int POUCH_COLS = 9;
    public static final int POUCH_SLOTS = FoodPouchInventory.SLOT_COUNT;
    public static final int IMAGE_WIDTH = 228;
    public static final int IMAGE_HEIGHT = 186;
    public static final int POUCH_GRID_X = 58;
    public static final int POUCH_GRID_Y = 26;
    public static final int PLAYER_INV_X = 58;
    public static final int PLAYER_INV_Y = 98;

    private final Container pouchContainer;
    @Nullable private final FoodPouchInventory liveInventory;
    private final int lockedInventorySlot;
    private int clientSortVersion;

    /** Client constructor registered with MenuType. */
    public FoodPouchMenu(int containerId, Inventory playerInventory) {
        this(containerId, playerInventory, new SimpleContainer(POUCH_SLOTS), null, -1);
    }

    /** Server constructor backed by the player's live Food Pouch ItemStack. */
    public FoodPouchMenu(int containerId, Inventory playerInventory, FoodPouchInventory liveInventory) {
        this(containerId, playerInventory, liveInventory, liveInventory, liveInventory.getPouchInventorySlot());
    }

    private FoodPouchMenu(int containerId, Inventory playerInventory, Container pouchContainer,
                          @Nullable FoodPouchInventory liveInventory, int lockedInventorySlot) {
        super(FryingPanContent.FOOD_POUCH_MENU_TYPE, containerId);
        this.pouchContainer = pouchContainer;
        this.liveInventory = liveInventory;
        this.lockedInventorySlot = lockedInventorySlot;
        checkContainerSize(pouchContainer, POUCH_SLOTS);
        pouchContainer.startOpen(playerInventory.player);

        // 27 Food Pouch slots (3 x 9)
        for (int row = 0; row < POUCH_ROWS; row++) {
            for (int col = 0; col < POUCH_COLS; col++) {
                int idx = row * POUCH_COLS + col;
                addSlot(new FoodSlot(pouchContainer, idx,
                        POUCH_GRID_X + col * 18,
                        POUCH_GRID_Y + row * 18));
            }
        }

        // Player main inventory (3 x 9)
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                int invIndex = col + row * 9 + 9;
                addSlot(createPlayerSlot(playerInventory, invIndex,
                        PLAYER_INV_X + col * 18,
                        PLAYER_INV_Y + row * 18));
            }
        }

        // Player hotbar (1 x 9)
        for (int col = 0; col < 9; col++) {
            addSlot(createPlayerSlot(playerInventory, col,
                    PLAYER_INV_X + col * 18,
                    PLAYER_INV_Y + 58));
        }

        // Sync sort counter to the client screen so it can display a subtle auto-sort indicator
        addDataSlot(new DataSlot() {
            @Override
            public int get() {
                return liveInventory != null ? liveInventory.getSortVersion() : clientSortVersion;
            }

            @Override
            public void set(int value) {
                clientSortVersion = value;
            }
        });
    }

    private Slot createPlayerSlot(Inventory inventory, int index, int x, int y) {
        boolean locked = index == lockedInventorySlot;
        return new Slot(inventory, index, x, y) {
            @Override
            public boolean mayPickup(Player player) {
                return !locked && super.mayPickup(player);
            }

            @Override
            public boolean mayPlace(ItemStack stack) {
                return !locked && super.mayPlace(stack);
            }
        };
    }

    public int getSortVersion() {
        return liveInventory != null ? liveInventory.getSortVersion() : clientSortVersion;
    }

    public int getUsedSlotCount() {
        int used = 0;
        for (int i = 0; i < POUCH_SLOTS; i++) {
            if (!getSlot(i).getItem().isEmpty()) used++;
        }
        return used;
    }

    public int getTotalFoodCount() {
        int total = 0;
        for (int i = 0; i < POUCH_SLOTS; i++) {
            ItemStack stack = getSlot(i).getItem();
            if (!stack.isEmpty()) total += stack.getCount();
        }
        return total;
    }

    public ItemStack getTopFoodStack() {
        return getSlot(0).getItem();
    }

    @Override
    public void clicked(int slotId, int buttonNum, ContainerInput containerInput, Player player) {
        // Prevent hotbar number-key swapping the currently open Food Pouch
        if (containerInput == ContainerInput.SWAP && buttonNum == lockedInventorySlot) {
            return;
        }
        if (slotId >= 0 && slotId < slots.size()) {
            Slot target = slots.get(slotId);
            if (target.container == player.getInventory() && target.getContainerSlot() == lockedInventorySlot) {
                return;
            }
        }
        super.clicked(slotId, buttonNum, containerInput, player);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        if (slot.container == player.getInventory() && slot.getContainerSlot() == lockedInventorySlot) {
            return ItemStack.EMPTY;
        }

        ItemStack source = slot.getItem();
        ItemStack copy = source.copy();

        if (index < POUCH_SLOTS) {
            // Move from Food Pouch -> Player Inventory
            if (!moveItemStackTo(source, POUCH_SLOTS, slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else {
            // Move from Player Inventory -> Food Pouch (foods only)
            if (!FoodPriorityEvaluator.isStoreableFood(source)) {
                return ItemStack.EMPTY;
            }
            if (!moveItemStackTo(source, 0, POUCH_SLOTS, false)) {
                return ItemStack.EMPTY;
            }
        }

        if (source.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        pouchContainer.setChanged();
        return copy;
    }

    @Override
    public boolean stillValid(Player player) {
        return pouchContainer.stillValid(player);
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        pouchContainer.stopOpen(player);
        if (!player.level().isClientSide()) {
            player.level().playSound(null, player.blockPosition(),
                    SoundEvents.BUNDLE_DROP_CONTENTS, SoundSource.PLAYERS, 0.45F, 1.2F);
        }
    }

    private static final class FoodSlot extends Slot {
        FoodSlot(Container container, int slot, int x, int y) {
            super(container, slot, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return FoodPriorityEvaluator.isStoreableFood(stack);
        }
    }
}
