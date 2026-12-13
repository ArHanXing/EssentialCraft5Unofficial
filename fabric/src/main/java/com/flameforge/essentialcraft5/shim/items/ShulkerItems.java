package com.flameforge.essentialcraft5.shim.items;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;

public final class ShulkerItems extends ItemStackHandler {
    private final ItemStack box;

    public ShulkerItems(ItemStack box) {
        super(27);
        this.box = box;
        CompoundTag data = BlockItem.getBlockEntityData(box);
        if (data != null) {
            ContainerHelper.loadAllItems(data, stacks);
        }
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
    }
}
