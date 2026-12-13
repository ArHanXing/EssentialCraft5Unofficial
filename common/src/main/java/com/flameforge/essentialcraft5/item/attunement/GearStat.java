package com.flameforge.essentialcraft5.item.attunement;

import com.flameforge.essentialcraft5.EssentialCraft5;

import java.util.Locale;

// 词条的数都是比例（0.08 = 8%），语言键的参数是百分数里的数，键里自己写 %%
public enum GearStat {
    DAMAGE,
    LIFESTEAL,
    ARMOR_PEN,
    EXECUTE,
    COOLDOWN,
    MRU_DISCOUNT,
    DODGE,
    REDUCTION,
    MOVE_SPEED,
    ATTACK_SPEED;

    public String key() {
        return "tooltip." + EssentialCraft5.MODID + ".gear_stat." + name().toLowerCase(Locale.ROOT);
    }
}
