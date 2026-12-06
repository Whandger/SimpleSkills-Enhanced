package com.github.ob_yekt.simpleskills.mixin.DEFENSE;

import com.github.ob_yekt.simpleskills.managers.EquipmentArmorEnforcement;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Revalidates equipped armor when a player closes an inventory/container screen. */
@Mixin(AbstractContainerMenu.class)
public abstract class InventoryCheckMixin {

    @Inject(method = "removed", at = @At("HEAD"))
    private void validateArmorRequirementsOnInventoryClose(Player player, CallbackInfo ci) {
        if (player instanceof ServerPlayer serverPlayer) {
            EquipmentArmorEnforcement.scheduleValidation(serverPlayer);
        }
    }
}
