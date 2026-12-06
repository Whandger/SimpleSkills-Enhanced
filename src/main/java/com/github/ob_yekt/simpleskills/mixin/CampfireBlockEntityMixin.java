package com.github.ob_yekt.simpleskills.mixin;

import com.github.ob_yekt.simpleskills.utils.FurnaceCommon;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.UUID;

@Mixin(CampfireBlockEntity.class)
public abstract class CampfireBlockEntityMixin {
    @Unique
    private boolean[] simpleskills$emptySlotsBeforeInsert;

    @Inject(method = "placeFood", at = @At("HEAD"))
    private void simpleskills$captureCampfireSlots(
            ServerLevel serverLevel,
            LivingEntity sourceEntity,
            ItemStack placeItem,
            CallbackInfoReturnable<Boolean> cir
    ) {
        NonNullList<ItemStack> items = ((CampfireBlockEntity) (Object) this).getItems();
        simpleskills$emptySlotsBeforeInsert = new boolean[items.size()];
        for (int slot = 0; slot < items.size(); slot++) {
            simpleskills$emptySlotsBeforeInsert[slot] = items.get(slot).isEmpty();
        }
    }

    @Inject(method = "placeFood", at = @At("RETURN"))
    private void simpleskills$rememberCampfireCooker(
            ServerLevel serverLevel,
            LivingEntity sourceEntity,
            ItemStack placeItem,
            CallbackInfoReturnable<Boolean> cir
    ) {
        boolean[] emptyBefore = simpleskills$emptySlotsBeforeInsert;
        simpleskills$emptySlotsBeforeInsert = null;
        if (!cir.getReturnValue() || !(sourceEntity instanceof ServerPlayer player) || emptyBefore == null) {
            return;
        }

        CampfireBlockEntity campfire = (CampfireBlockEntity) (Object) this;
        NonNullList<ItemStack> items = campfire.getItems();
        int count = Math.min(emptyBefore.length, items.size());
        for (int slot = 0; slot < count; slot++) {
            if (emptyBefore[slot] && !items.get(slot).isEmpty()) {
                FurnaceCommon.recordCampfireCooker(campfire, slot, player);
                return;
            }
        }
    }

    @WrapOperation(
            method = "cookTick",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/Containers;dropItemStack(Lnet/minecraft/world/level/Level;DDDLnet/minecraft/world/item/ItemStack;)V"
            )
    )
    private static void simpleskills$grantCampfireCookingXp(
            Level level,
            double x,
            double y,
            double z,
            ItemStack cookedStack,
            Operation<Void> original,
            @Local(argsOnly = true) CampfireBlockEntity campfire
    ) {
        CampfireBlockEntityAccessor accessor = (CampfireBlockEntityAccessor) campfire;
        UUID ownerId = FurnaceCommon.consumeCompletedCampfireCooker(
                campfire,
                accessor.simpleskills$getCookingProgress(),
                accessor.simpleskills$getCookingTime()
        );

        if (ownerId != null && level instanceof ServerLevel serverLevel) {
            ServerPlayer owner = serverLevel.getServer().getPlayerList().getPlayer(ownerId);
            if (owner != null) {
                FurnaceCommon.grantCookingXP(owner, cookedStack);
            }
        }

        original.call(level, x, y, z, cookedStack);
    }
}
