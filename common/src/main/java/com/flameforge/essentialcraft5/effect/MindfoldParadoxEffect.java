package com.flameforge.essentialcraft5.effect;

import com.flameforge.essentialcraft5.EssentialCraft5;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

// 心智悖论现在是矩阵后遗症，做成药水效果的话牛奶一喝就没了；这个效果只为存档兼容还注册着，身上挂着的下一 tick 折算成后遗症并去掉。
// 特效全在客户端 CorruptionClient。
public class MindfoldParadoxEffect extends MobEffect {

    public static final int COLOR = 0xFFFFFF;
    // 后遗症的提示框拿它代替剩余时间
    public static final String SUBTITLE_KEY = "effect." + EssentialCraft5.MODID + ".mindfold_paradox.subtitle";

    public MindfoldParadoxEffect() {
        super(MobEffectCategory.HARMFUL, COLOR);
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
        return false;
    }
}
