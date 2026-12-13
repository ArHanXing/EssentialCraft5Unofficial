package com.flameforge.essentialcraft5.api;

import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * 饰品对击杀所得 UBMRU 的修正：饰品栏里实现了本接口的物品依次修正，每次向下取整，只在所得大于 0 时调。
 * 从玩家身上夺来的 UBMRU 不经过这里，原作经过，×2 饰品互杀会无限翻倍。
 */
public interface IUBMRUGainModifyHandler {

    /**
     * @param original 修正前的 UBMRU
     * @param stack    实现本接口的饰品
     * @return 修正后的 UBMRU（调用方向下取整）
     */
    float getModifiedValue(float original, ItemStack stack, RandomSource random, Player player);
}
