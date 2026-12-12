package com.github.ob_yekt.simpleskills.mixin;

import com.github.ob_yekt.simpleskills.crafting.CraftingEquipmentManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ContainerUser;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Chest loot can carry a Mythic/Transcendent tier marker (simpleskills_abyss_loot_rarity) that only
 * becomes real stats once a player receives it. Abyssal chests did that on open; plain chests (the
 * Aetherial Temple) did not, so their gear sat in the chest without stats. The loot table is already
 * unpacked when the menu opens, so the markers are finalized here for the player opening it.
 * Items without a marker are untouched.
 */
@Mixin(ChestBlockEntity.class)
public abstract class LootRarityChestMixin {
    @Inject(method = "startOpen", at = @At("TAIL"))
    private void simpleskills$materializeLootRarity(ContainerUser user, CallbackInfo ci) {
        if (!(user instanceof ServerPlayer player)) return;
        ChestBlockEntity chest = (ChestBlockEntity) (Object) this;
        boolean changed = false;
        for (int slot = 0; slot < chest.getContainerSize(); slot++) {
            if (CraftingEquipmentManager.applyAbyssalLootRarity(chest.getItem(slot), player)) {
                changed = true;
            }
        }
        if (changed) chest.setChanged();
    }
}
