package com.flameforge.essentialcraft5.shim.items;

import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;

public final class ShulkerItems extends ItemStackHandler {
    private final ItemStack box;
    private ListTag seen;

    public ShulkerItems(ItemStack box) {
        super(27);
        this.box = box;
        refresh();
    }

    // 处理器挂在物品上会一直复用，盒内数据可能被别的途径原地改过，不重读的话旧内容会整份写回去。
    private void refresh() {
        CompoundTag data = BlockItem.getBlockEntityData(box);
        ListTag items = data == null ? new ListTag() : data.getList("Items", Tag.TAG_COMPOUND);
        if (items.equals(seen)) {
            return;
        }
        NonNullList<ItemStack> loaded = NonNullList.withSize(27, ItemStack.EMPTY);
        if (data != null) {
            ContainerHelper.loadAllItems(data, loaded);
        }
        stacks = loaded;
        seen = items.copy();
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        if (box.isEmpty()) {
            return ItemStack.EMPTY;
        }
        refresh();
        return super.getStackInSlot(slot);
    }

    @Override
    public void setStackInSlot(int slot, ItemStack stack) {
        if (box.isEmpty()) {
            return;
        }
        refresh();
        super.setStackInSlot(slot, stack);
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        // 盒子被拆分拿走后原栈数量为 0，再往里放东西就丢了
        if (box.isEmpty()) {
            return stack;
        }
        refresh();
        return super.insertItem(slot, stack, simulate);
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        if (box.isEmpty()) {
            return ItemStack.EMPTY;
        }
        refresh();
        return super.extractItem(slot, amount, simulate);
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return stack.getItem().canFitInsideContainerItems();
    }

    @Override
    protected void onContentsChanged(int slot) {
        CompoundTag old = BlockItem.getBlockEntityData(box);
        CompoundTag data = old == null ? new CompoundTag() : old.copy();
        ContainerHelper.saveAllItems(data, stacks);
        BlockItem.setBlockEntityData(box, BlockEntityType.SHULKER_BOX, data);
        seen = data.getList("Items", Tag.TAG_COMPOUND).copy();
    }
}
