package com.flameforge.essentialcraft5.api;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * 穿在盔甲四格或戴在饰品槽里时改变风之好感系数，{@link WindAffinity#coefficient} 把返回值加进系数。
 * 只在服务端调；按 float 返回、按 float 累加，取整结果和原作一致。
 */
public interface IWindAffinityItem {

    /** 这件物品给风之好感系数加多少（可以为负） */
    float getWindAffinity(ItemStack stack, Player player);
}
