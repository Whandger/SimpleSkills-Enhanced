package com.github.ob_yekt.simpleskills.mixin.FURNACES;

import com.github.ob_yekt.simpleskills.cooking.FryingPanBlockEntity;
import com.github.ob_yekt.simpleskills.cooking.FryingPanQuality;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Allows a furnace/smoker/blast furnace directly beneath a Frying Pan to ignite
 * and consume its fuel whenever the pan holds unburnt food, even if the furnace's
 * own smelting input slot is empty.
 */
@Mixin(AbstractFurnaceBlockEntity.class)
public abstract class FryingPanFurnaceFuelMixin {
    @Shadow protected NonNullList<ItemStack> items;
    @Shadow private int litTimeRemaining;
    @Shadow private int litTotalTime;

    @Shadow
    protected abstract int getBurnDuration(ServerLevel level, ItemStack fuelItem);

    @Inject(method = "serverTick", at = @At("TAIL"))
    private static void simpleskills$igniteFuelForFryingPan(ServerLevel level, BlockPos pos, BlockState state,
                                                            AbstractFurnaceBlockEntity entity, CallbackInfo ci) {
        FryingPanFurnaceFuelMixin self = (FryingPanFurnaceFuelMixin) (Object) entity;
        if (self.litTimeRemaining > 0) return;

        ItemStack fuel = self.items.get(1);
        if (fuel.isEmpty()) return;

        if (!(level.getBlockEntity(pos.above()) instanceof FryingPanBlockEntity pan)) return;
        if (!pan.hasFood() || pan.getQuality() == FryingPanQuality.BURNT) return;

        int burnTime = self.getBurnDuration(level, fuel);
        if (burnTime <= 0) return;

        self.litTimeRemaining = burnTime;
        self.litTotalTime = burnTime;

        // Consume one fuel item while preserving crafting remainders (e.g. Lava Bucket -> Bucket)
        ItemStackTemplate remainder = fuel.getItem().getCraftingRemainder();
        ItemStack updatedFuel = fuel;
        fuel.shrink(1);
        if (remainder != null) {
            if (fuel.isEmpty()) {
                updatedFuel = remainder.create();
            } else {
                Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), remainder.create());
            }
        }
        self.items.set(1, updatedFuel);

        BlockState currentState = level.getBlockState(pos);
        if (currentState.hasProperty(AbstractFurnaceBlock.LIT) && !currentState.getValue(AbstractFurnaceBlock.LIT)) {
            BlockState litState = currentState.setValue(AbstractFurnaceBlock.LIT, true);
            level.setBlockAndUpdate(pos, litState);
            entity.setChanged();
        } else {
            entity.setChanged();
        }
    }
}
