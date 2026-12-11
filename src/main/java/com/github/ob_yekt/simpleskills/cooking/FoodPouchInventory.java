package com.github.ob_yekt.simpleskills.cooking;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

/**
 * 27-slot food storage backed directly by a Food Pouch's {@link DataComponents#CONTAINER}.
 * Automatically compacts and sorts stored foods from best to worst on every change.
 */
public final class FoodPouchInventory implements Container {
    public static final int SLOT_COUNT = 27;

    private final Player player;
    private final int pouchInventorySlot;
    private final NonNullList<ItemStack> items = NonNullList.withSize(SLOT_COUNT, ItemStack.EMPTY);
    private boolean sorting;
    private int sortVersion;

    public FoodPouchInventory(Player player, int pouchInventorySlot) {
        this.player = player;
        this.pouchInventorySlot = pouchInventorySlot;
        loadFromPouch();
    }

    public int getPouchInventorySlot() {
        return pouchInventorySlot;
    }

    public int getSortVersion() {
        return sortVersion;
    }

    public ItemStack getLivePouchStack() {
        Inventory inv = player.getInventory();
        if (pouchInventorySlot < 0 || pouchInventorySlot >= inv.getContainerSize()) return ItemStack.EMPTY;
        ItemStack stack = inv.getItem(pouchInventorySlot);
        return stack.is(FryingPanContent.FOOD_POUCH) ? stack : ItemStack.EMPTY;
    }

    private void loadFromPouch() {
        ItemStack pouch = getLivePouchStack();
        for (int i = 0; i < SLOT_COUNT; i++) items.set(i, ItemStack.EMPTY);
        if (pouch.isEmpty()) return;

        ItemContainerContents contents = pouch.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
        contents.copyInto(items);
        // Ensure stored order is always clean upon opening
        List<ItemStack> sorted = FoodPriorityEvaluator.compactAndSort(items, SLOT_COUNT);
        for (int i = 0; i < SLOT_COUNT; i++) {
            items.set(i, i < sorted.size() ? sorted.get(i) : ItemStack.EMPTY);
        }
    }

    private void saveToPouch() {
        ItemStack pouch = getLivePouchStack();
        if (pouch.isEmpty()) return;
        pouch.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(items));
    }

    @Override
    public int getContainerSize() {
        return SLOT_COUNT;
    }

    @Override
    public boolean isEmpty() {
        for (ItemStack stack : items) {
            if (!stack.isEmpty()) return false;
        }
        return true;
    }

    @Override
    public ItemStack getItem(int slot) {
        return slot >= 0 && slot < SLOT_COUNT ? items.get(slot) : ItemStack.EMPTY;
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        ItemStack removed = ContainerHelper.removeItem(items, slot, amount);
        if (!removed.isEmpty()) setChanged();
        return removed;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        ItemStack removed = ContainerHelper.takeItem(items, slot);
        if (!removed.isEmpty()) saveToPouch();
        return removed;
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        if (slot < 0 || slot >= SLOT_COUNT) return;
        if (!stack.isEmpty() && !FoodPriorityEvaluator.isStoreableFood(stack)) return;
        items.set(slot, stack);
        if (!stack.isEmpty() && stack.getCount() > getMaxStackSize(stack)) {
            stack.setCount(getMaxStackSize(stack));
        }
        setChanged();
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return FoodPriorityEvaluator.isStoreableFood(stack);
    }

    @Override
    public void setChanged() {
        if (sorting) return;
        sorting = true;
        try {
            List<ItemStack> snapshot = new ArrayList<>(SLOT_COUNT);
            for (int i = 0; i < SLOT_COUNT; i++) snapshot.add(items.get(i).copy());

            List<ItemStack> sorted = FoodPriorityEvaluator.compactAndSort(items, SLOT_COUNT);
            boolean orderChanged = false;
            for (int i = 0; i < SLOT_COUNT; i++) {
                ItemStack next = i < sorted.size() ? sorted.get(i) : ItemStack.EMPTY;
                ItemStack prev = snapshot.get(i);
                if (!ItemStack.isSameItemSameComponents(prev, next) || prev.getCount() != next.getCount()) {
                    // Only flag order change when items moved positions rather than simple empty->insert at same slot
                    if (!prev.isEmpty() && !next.isEmpty() && !ItemStack.isSameItemSameComponents(prev, next)) {
                        orderChanged = true;
                    }
                }
                items.set(i, next);
            }
            if (orderChanged) {
                sortVersion++;
            }
            saveToPouch();
        } finally {
            sorting = false;
        }
    }

    @Override
    public boolean stillValid(Player player) {
        return player.isAlive() && !getLivePouchStack().isEmpty();
    }

    @Override
    public void clearContent() {
        for (int i = 0; i < SLOT_COUNT; i++) items.set(i, ItemStack.EMPTY);
        saveToPouch();
    }
}
