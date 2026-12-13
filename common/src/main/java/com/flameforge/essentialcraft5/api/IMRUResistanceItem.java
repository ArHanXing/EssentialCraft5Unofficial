package com.flameforge.essentialcraft5.api;

import net.minecraft.world.item.ItemStack;

/**
 * 带 MRU 抗性的物品，由 Item 类实现；只在盔甲槽和饰品槽里生效，盔甲四件相加再除以 4，饰品不除。
 * 物品提示里的抗性行由 {@link MRUResistance} 自动加，物品自己不要再写。
 */
public interface IMRUResistanceItem {

    /**
     * @return 这件物品对 type 的抗性（0 = 没有）。盔甲每件 1、四件穿齐才完全免疫；饰品一件 1 就完全免疫。
     *         可以为负（加重）；非有限值（NaN、无穷）按 0 算。
     */
    float getResistance(ItemStack stack, MRUResistance.Type type);
}
