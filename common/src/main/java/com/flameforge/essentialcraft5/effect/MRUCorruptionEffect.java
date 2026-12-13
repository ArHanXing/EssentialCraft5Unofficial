package com.flameforge.essentialcraft5.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

// MRU 腐化现在是矩阵后遗症，做成药水效果的话牛奶一喝就没了。这个效果只为存档兼容还注册着，删了 Forge 读档会报缺注册项；
// 身上挂着的（旧存档、/effect、别的模组加的）下一 tick 就折算成后遗症并去掉。后遗症的 HUD 借它的图标。
public class MRUCorruptionEffect extends MobEffect {

    public static final int COLOR = 0xFF00FF;

    public MRUCorruptionEffect() {
        super(MobEffectCategory.HARMFUL, COLOR);
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
        return false;
    }
}
