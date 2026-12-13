package com.flameforge.essentialcraft5.item.module;

import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;

// 实现它的必须是 ArmorItem：模块按这件的部位配。
// 模块只在盔甲穿在自己的部位上时才算（ModuleCache 只看四个盔甲槽）。
// 槽数按这一件算（同调阶记在物品上），所以参数是物品不是部位；别处一律经 ArmorModules.slots 读，那里夹到 0 ~ MAX_SLOTS。
public interface IModularArmor {

    int moduleSlots(ItemStack stack);
}
