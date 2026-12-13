package com.flameforge.essentialcraft5.effect;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.compat.CuriosCompat;
import com.flameforge.essentialcraft5.hoanna.HoannaHazardsConfig;
import com.flameforge.essentialcraft5.registry.ECBaubles;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.EffectCure;
import net.neoforged.neoforge.common.EffectCures;
import org.jetbrains.annotations.Nullable;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Set;

// 效果不再挂到玩家身上：原作的无限时长效果能被不死图腾、/effect clear、净化饰品去掉，免疫负面效果的模组还能直接拦下；
// 现在由 Radiation#pulse 每 tick 按剂量直接判。效果仍注册着，旧存档读档不报错，HUD 也借它的图标和名字。
// 每级压低最大生命的一个比例（默认 5%），不照原作压 1 点：整合包里生命常是几百上千，1 点等于没压；20 点生命时 5% 正好 1 点。
// 戴 δ 指环时判中用原放大值、压的级数减半，同原作先判后减半；setHealth 类机制，照原作不走伤害流程，护甲和抗性提升挡不住。
public class RadiationEffect extends MobEffect {

    public static final int COLOR = 0x660066;
    public static final String DESC_KEY = "effect." + EssentialCraft5.MODID + ".radiation.desc";
    public static final String DOSE_KEY = "effect." + EssentialCraft5.MODID + ".radiation.dose";
    public static final String CAP_KEY = "effect." + EssentialCraft5.MODID + ".radiation.cap";
    public static final String FOOTER_KEY = "effect." + EssentialCraft5.MODID + ".radiation.footer";
    /** 原作 performEffect：{@code rand.nextInt(16) < amplifier} */
    public static final int HIT_BOUND = 16;

    public RadiationEffect() {
        super(MobEffectCategory.HARMFUL, COLOR);
    }

    // 压上限由 Radiation#pulse 按剂量判，这里再判就判两遍了
    @Override
    public boolean shouldApplyEffectTickThisTick(int duration, int amplifier) {
        return false;
    }

    public static boolean hits(RandomSource random, int amplifier) {
        return amplifier > 0 && random.nextInt(HIT_BOUND) < amplifier;
    }

    public static void capHealth(LivingEntity entity, int amplifier) {
        boolean halved = entity instanceof Player && CuriosCompat.has(entity, ECBaubles.HALVES_RADIATION);
        float cap = healthCap(entity.getMaxHealth(), amplifier, halved);
        if (entity.getHealth() > cap) {
            entity.setHealth(cap);
        }
    }

    // 戴 δ 指环时是 放大值 / 2 + 1，不能先算 放大值 / 2 再判 0 级：放大值 1 时 1 / 2 = 0，仍要压 1 级（判中用的是原放大值）
    public static int capLevels(int amplifier, boolean halved) {
        if (amplifier <= 0) {
            return 0;
        }
        return (halved ? amplifier / 2 : amplifier) + 1;
    }

    public static double capLossFraction(int amplifier, boolean halved) {
        return capLossFraction(capLevels(amplifier, halved), HoannaHazardsConfig.capLossPerLevel(), HoannaHazardsConfig.maxCapLoss());
    }

    public static double capLossFraction(int levels, double perLevel, double max) {
        if (levels <= 0 || !(perLevel > 0D) || !(max > 0D)) {
            return 0D;
        }
        return Math.min(Math.min(1D, max), Math.min(1D, perLevel * levels));
    }

    public static float healthCap(float maxHealth, int amplifier, boolean halved) {
        return healthCapByFraction(maxHealth, capLossFraction(amplifier, halved));
    }

    // 不和 healthCap 同名，免得 healthCap(最大生命, 放大值) 被当成比例调到这里
    public static float healthCapByFraction(float maxHealth, double lossFraction) {
        double loss = Math.max(0D, Math.min(1D, lossFraction));
        return (float) Math.max(1D, maxHealth * (1D - loss));
    }

    @Nullable
    public static String capLossPercentText(int amplifier, boolean halved) {
        double percent = capLossFraction(amplifier, halved) * 100D;
        if (!(percent > 0D)) {
            return null;
        }
        return BigDecimal.valueOf(percent).setScale(1, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    @Override
    public void fillEffectCures(Set<EffectCure> cures, MobEffectInstance instance) {
        cures.add(EffectCures.PROTECTED_BY_TOTEM);
    }
}
