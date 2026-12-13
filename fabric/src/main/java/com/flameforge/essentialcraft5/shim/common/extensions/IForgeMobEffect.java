package com.flameforge.essentialcraft5.shim.common.extensions;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public interface IForgeMobEffect {
    default List<ItemStack> getCurativeItems() {
        return new ArrayList<>(List.of(new ItemStack(Items.MILK_BUCKET)));
    }
}
