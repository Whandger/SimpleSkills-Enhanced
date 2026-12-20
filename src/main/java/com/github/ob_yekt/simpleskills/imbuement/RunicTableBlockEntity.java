package com.github.ob_yekt.simpleskills.imbuement;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jetbrains.annotations.Nullable;

/**
 * Holds the sword resting on the Rune Table. A player puts it there with a right click, engraves it in the
 * table screen and takes it back with Shift + right click; breaking the table drops it. The sword is saved
 * with the block and sent to nearby clients so everyone sees it lying on the table.
 */
public final class RunicTableBlockEntity extends BlockEntity {
    private final NonNullList<ItemStack> items = NonNullList.withSize(1, ItemStack.EMPTY);

    /** Client only: the sword the renderer saw last and when it appeared, for the settle animation. */
    public ItemStack renderedSword = ItemStack.EMPTY;
    public long renderedSince;

    public RunicTableBlockEntity(BlockPos pos, BlockState state) {
        super(RunicTableContent.BLOCK_ENTITY_TYPE, pos, state);
    }

    public ItemStack sword() {
        return items.get(0);
    }

    public boolean hasSword() {
        return !items.get(0).isEmpty();
    }

    /** Puts a sword on the table and tells nearby clients. */
    public void setSword(ItemStack sword) {
        items.set(0, sword == null ? ItemStack.EMPTY : sword);
        changed();
    }

    /** Removes the sword and returns it. */
    public ItemStack takeSword() {
        ItemStack sword = items.get(0);
        items.set(0, ItemStack.EMPTY);
        changed();
        return sword;
    }

    /** Saves and re-sends the table after its sword changed (placed, taken or engraved). */
    public void changed() {
        setChanged();
        if (level != null && !level.isClientSide()) {
            BlockState state = getBlockState();
            level.sendBlockUpdated(worldPosition, state, state, 3);
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        items.set(0, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(input, items);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        ContainerHelper.saveAllItems(output, items);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }

    @Override
    public @Nullable Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        super.preRemoveSideEffects(pos, state);
        if (level == null || level.isClientSide() || !hasSword()) return;
        Block.popResource(level, pos, items.get(0).copy());
        items.set(0, ItemStack.EMPTY);
    }
}
