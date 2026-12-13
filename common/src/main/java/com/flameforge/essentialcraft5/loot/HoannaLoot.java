package com.flameforge.essentialcraft5.loot;

import com.flameforge.essentialcraft5.EssentialCraft5;
import net.minecraft.resources.ResourceLocation;

// 结构拼件只引用这两个常量，不自己拼字符串。表由 tools/gen/hoanna_loot.py 生成，照原作 24 条、总权重 343、抽 6~17。
// 表里只能写已注册的物品：未知物品 id 会让整张表加载失败，箱子开出来是空的。
public final class HoannaLoot {

    public static final ResourceLocation TOWN_TOWER = EssentialCraft5.id("chests/town_tower");
    public static final ResourceLocation CATACOMBS = EssentialCraft5.id("chests/catacombs");

    private HoannaLoot() {
    }
}
