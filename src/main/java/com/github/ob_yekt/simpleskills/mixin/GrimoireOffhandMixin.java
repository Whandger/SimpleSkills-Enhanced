package com.github.ob_yekt.simpleskills.mixin;

import com.github.ob_yekt.simpleskills.prayer.grimoire.GrimoireRunes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * O Grimório e o Cajado das Sombras só funcionam na mão principal: colocá-lo no espaço da mão secundária (clicar, arrastar,
 * shift-clique) é recusado e, no servidor, ele volta para o inventário (ou cai, se estiver cheio).
 */
@Mixin(Inventory.class)
public abstract class GrimoireOffhandMixin {
    @Inject(method = "setItem", at = @At("HEAD"), cancellable = true)
    private void simpleskills$noGrimoireInOffhand(int slot, ItemStack stack, CallbackInfo ci) {
        if (slot != Inventory.SLOT_OFFHAND || !GrimoireRunes.isGrimoire(stack)
                && !com.github.ob_yekt.simpleskills.summoning.ShadowStaffItem.isStaff(stack)) return;
        ci.cancel();
        Inventory inventory = (Inventory) (Object) this;
        if (inventory.player instanceof ServerPlayer player) GrimoireRunes.returnToInventory(player, stack.copy());
    }
}
