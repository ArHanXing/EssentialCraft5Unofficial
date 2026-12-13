package com.flameforge.essentialcraft5.item.armor;

import net.minecraft.world.item.ArmorItem;

public final class ArmorParts {

    private ArmorParts() {
    }

    /**
     * 头、胸、腿、脚四件，下标和 ordinal 一致。1.21 起 {@code ArmorItem.Type.values()} 末尾多了马铠、狼铠用的 BODY，
     * 玩家身上没有这一格（{@code getItemBySlot} 永远是空），按「四件都穿着」遍历时不能把它算进去
     */
    public static ArmorItem.Type[] player() {
        return new ArmorItem.Type[]{ArmorItem.Type.HELMET, ArmorItem.Type.CHESTPLATE, ArmorItem.Type.LEGGINGS, ArmorItem.Type.BOOTS};
    }
}
