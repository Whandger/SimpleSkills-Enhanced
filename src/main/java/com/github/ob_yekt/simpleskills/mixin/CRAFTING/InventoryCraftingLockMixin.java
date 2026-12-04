package com.github.ob_yekt.simpleskills.mixin.CRAFTING;

import com.github.ob_yekt.simpleskills.Skills;
import com.github.ob_yekt.simpleskills.crafting.CraftingInventoryGuard;
import com.github.ob_yekt.simpleskills.managers.ConfigManager;
import com.github.ob_yekt.simpleskills.managers.XPManager;
import com.github.ob_yekt.simpleskills.shields.CraftingLevelLock;
import com.github.ob_yekt.simpleskills.utils.CraftingCommon;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Arrays;

/**
 * Crafting 2x2 do inventário.
 *
 * - Bloqueia o shift-clique do escudo de glowstone abaixo do nível 15 (como no Crafting 3x3).
 * - Shift-clique com paridade ao Crafting 3x3: lore, escala de equipamento, XP e reembolso de materiais.
 *
 * Os ingredientes só são consumidos depois do HEAD, então o reembolso e o XP rodam no RETURN.
 * Cliques normais já são tratados por CraftingResultSlotMixin (ResultSlot.onTake).
 */
@Mixin(InventoryMenu.class)
public abstract class InventoryCraftingLockMixin {

    /** Slots 1..4 do crafting 2x2 do inventário, copiados antes de qualquer consumo. */
    @Unique
    private final ItemStack[] shiftOriginalInputs = new ItemStack[4];

    /** Cópia do resultado antes dos bônus: é o que quickMoveStack devolve, para o Shift-clique continuar empilhando. */
    @Unique
    private ItemStack shiftPreLoreOutput = ItemStack.EMPTY;

    /** Cópia do resultado já com lore e rolagem de raridade: usada para XP e reembolso. */
    @Unique
    private ItemStack shiftPostLoreOutput = ItemStack.EMPTY;

    @Unique
    private boolean shiftCraftPending;

    @Inject(method = "quickMoveStack", at = @At("HEAD"), cancellable = true)
    private void simpleskills$beforeQuickMove(Player player, int slotIndex, CallbackInfoReturnable<ItemStack> cir) {
        shiftCraftPending = false;
        if (slotIndex != 0) return;

        InventoryMenu menu = (InventoryMenu) (Object) this;
        ItemStack result = menu.getSlot(0).getItem();
        if (!CraftingInventoryGuard.canTakeResult(player, result)) {
            CraftingInventoryGuard.notifyInventoryFull(player);
            cir.setReturnValue(ItemStack.EMPTY);
            return;
        }
        if (!(player instanceof ServerPlayer serverPlayer)) return;
        if (CraftingLevelLock.isLocked(serverPlayer, result)) {
            CraftingLevelLock.deny(serverPlayer);
            cir.setReturnValue(ItemStack.EMPTY);
            return;
        }
        if (!CraftingCommon.isValidStack(result)) return;

        // Snapshot dos ingredientes antes de qualquer consumo.
        for (int i = 0; i < 4; i++) {
            shiftOriginalInputs[i] = menu.getSlot(i + 1).getItem().copy();
        }

        shiftPreLoreOutput = result.copy();
        if (CraftingCommon.isCraftableItem(result)) {
            CraftingCommon.applyCraftingLore(result, serverPlayer);
            CraftingCommon.applyCraftingScaling(result, serverPlayer, simpleskills$toRecipeLayout());
        } else if (CraftingCommon.isCookableFoodItem(result)) {
            CraftingCommon.applyCookingLore(result, serverPlayer);
            CraftingCommon.applyCookingScaling(result, serverPlayer);
        }
        shiftPostLoreOutput = result.copy();
        shiftCraftPending = true;
    }

    @Inject(method = "quickMoveStack", at = @At("RETURN"), cancellable = true)
    private void simpleskills$afterQuickMove(Player player, int slotIndex, CallbackInfoReturnable<ItemStack> cir) {
        if (!shiftCraftPending) return;
        shiftCraftPending = false;

        if (cir.getReturnValue().isEmpty() || !(player instanceof ServerPlayer serverPlayer)) return;

        // Devolve a cópia pré-bônus, igual ao Crafting 3x3, para o loop do Shift-clique comparar corretamente.
        cir.setReturnValue(shiftPreLoreOutput.copy());

        ItemStack crafted = shiftPostLoreOutput.copy();
        if (CraftingCommon.isCraftableItem(crafted)) {
            CraftingCommon.grantCraftingXP(serverPlayer, crafted);
        }
        if (CraftingCommon.isCookableFoodItem(crafted)) {
            CraftingCommon.grantCookingXP(serverPlayer, crafted);
        }

        simpleskills$applyMaterialRecovery(serverPlayer, crafted);
    }

    /**
     * Mapeia o grid 2x2 para as posições superior-esquerda de um grid 3x3 (0, 1, 3, 4),
     * para que a rolagem de equipamento, que lê o array no formato 3x3, veja os ingredientes nas posições certas.
     */
    @Unique
    private ItemStack[] simpleskills$toRecipeLayout() {
        ItemStack[] layout = new ItemStack[9];
        Arrays.fill(layout, ItemStack.EMPTY);
        layout[0] = shiftOriginalInputs[0];
        layout[1] = shiftOriginalInputs[1];
        layout[3] = shiftOriginalInputs[2];
        layout[4] = shiftOriginalInputs[3];
        return layout;
    }

    @Unique
    private void simpleskills$applyMaterialRecovery(ServerPlayer player, ItemStack outputStack) {
        String itemId = BuiltInRegistries.ITEM.getKey(outputStack.getItem()).toString();
        if (ConfigManager.isRecipeBlacklisted(itemId)) {
            return;
        }

        int level = XPManager.getSkillLevel(player.getStringUUID(), Skills.CRAFTING);
        float recoveryChance = ConfigManager.getCraftingRecoveryChance(level);
        if (recoveryChance <= 0) return;

        InventoryMenu menu = (InventoryMenu) (Object) this;
        for (int i = 0; i < 4; i++) {
            ItemStack original = shiftOriginalInputs[i];
            ItemStack current = menu.getSlot(i + 1).getItem();

            if (!original.isEmpty() && current.getCount() < original.getCount()
                    && !isUnsafeForRecovery(original)
                    && player.getRandom().nextFloat() < recoveryChance) {
                ItemStack recovered = original.copy();
                recovered.setCount(1);

                if (!player.getInventory().add(recovered)) {
                    player.drop(recovered, false, Prediction.SERVER_ONLY);
                }
            }
        }
    }

    /** Mesma regra do Crafting 3x3: itens com dados aninhados nunca são reembolsados. */
    @Unique
    private static boolean isUnsafeForRecovery(ItemStack stack) {
        if (stack.isEmpty()) return false;
        return stack.has(DataComponents.CONTAINER)
                || stack.has(DataComponents.BUNDLE_CONTENTS)
                || stack.has(DataComponents.BLOCK_ENTITY_DATA)
                || stack.has(DataComponents.CHARGED_PROJECTILES)
                || stack.has(DataComponents.WRITTEN_BOOK_CONTENT)
                || stack.has(DataComponents.WRITABLE_BOOK_CONTENT)
                || stack.has(DataComponents.CONTAINER_LOOT);
    }
}
