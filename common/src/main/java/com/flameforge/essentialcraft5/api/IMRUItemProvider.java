package com.flameforge.essentialcraft5.api;

import net.minecraft.world.item.ItemStack;

/** 每次查询现建一个视图；数据都在物品组件里，视图本身不存东西。 */
public interface IMRUItemProvider {

    IMRUHandlerItem createMRUHandler(ItemStack stack);
}
