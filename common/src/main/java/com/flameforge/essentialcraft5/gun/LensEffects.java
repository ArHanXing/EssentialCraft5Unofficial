package com.flameforge.essentialcraft5.gun;

import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.matrix.MatrixResonance;
import com.flameforge.essentialcraft5.registry.ECEffects;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.common.ForgeConfigSpec;
import org.jetbrains.annotations.Nullable;

// 只在伤害打实以后加：攻击没被 PvP、队伍、领地拦下，LivingDamageEvent 到了且没被取消，LivingHurtEvent 最终没被取消、伤害没被改成 0。
// 最后一条是给混合端的：别的模组在 LivingHurtEvent 里取消原伤害时，混合端照样发 LivingDamageEvent(0)，光看 landed() 会当成打实了。
// 射线伤害没有位置，盾挡不住，不用另查举盾。原作研究书写的是暗影伤害，代码是空的（ShadeUtils），这里补成吸取。
// 透镜同型时多出来的那部分对玩家再乘 pvp_effect_scale，透镜原有的强度对玩家不变；驱散一下只剥一个，不乘。
public final class LensEffects {

    public static final int CHAOS = 1;
    public static final int FROZEN = 2;
    public static final int MAGIC = 3;
    public static final int SHADE = 4;

    // 冻满以后还能撑两秒多（原版每刻退 2），连射时不会一直往上堆
    public static final int FREEZE_OVERFLOW = 40;

    public enum Applied {
        NONE, CORROSION, FREEZE, DISPEL, DRAIN
    }

    private LensEffects() {
    }

    // GunConfig.define 在 push 之后调 define；GameTest 用 setTestOverrides，同一段同步代码里设、测、置回 null
    public static final class Config {

        public static final int DEFAULT_CORROSION_TICKS = 60;
        // 受击无敌 10 刻，同一目标每 10 刻最多打实一下，冰冻刻原版每刻退 2、10 刻退 20，每下只加 15 永远攒不起来；
        // 40 时连着打实 6 下（约 3 秒）冻僵
        public static final int DEFAULT_FREEZE_PER_HIT = 40;
        public static final boolean DEFAULT_DISPEL = true;
        /** 加特林一秒能对同一个目标打实两下（受击无敌 10 刻），恶魔材料每下 26，默认 5% 约每秒回 2.6 */
        public static final double DEFAULT_DRAIN_PERCENT = 5D;

        private static ForgeConfigSpec.IntValue corrosionTicks;
        private static ForgeConfigSpec.IntValue freezePerHit;
        private static ForgeConfigSpec.BooleanValue dispel;
        private static ForgeConfigSpec.DoubleValue drainPercent;

        @Nullable
        private static volatile Integer testCorrosionTicks;
        @Nullable
        private static volatile Integer testFreezePerHit;
        @Nullable
        private static volatile Boolean testDispel;
        @Nullable
        private static volatile Double testDrainPercent;

        private Config() {
        }

        public static void define(ForgeConfigSpec.Builder builder) {
            corrosionTicks = builder.comment("Chaos lens: each hit that lands gives the target Corrosion (cannot heal) for this many ticks (20 = 1 second). 0 = off.",
                            "混沌透镜：每次打实给目标多少刻的腐蚀（回不了血，20 刻 = 1 秒）；0 = 关")
                    .defineInRange("lens_corrosion_ticks", DEFAULT_CORROSION_TICKS, 0, 1200);
            freezePerHit = builder.comment("Frozen lens: freeze ticks added per hit that lands; at 140 the target is frozen solid like in powder snow. "
                                    + "Freeze ticks wear off by 2 per tick and a target can take at most one hit every 10 ticks, so values of 20 or less never build up. 0 = off.",
                            "冰冻透镜：每次打实加多少冰冻刻；到 140 就像陷在细雪里一样冻僵。冰冻刻每刻退 2，同一个目标每 10 刻最多打实一下，填 20 以下永远攒不起来；0 = 关")
                    .defineInRange("lens_freeze_per_hit", DEFAULT_FREEZE_PER_HIT, 0, 200);
            dispel = builder.comment("Magic lens: each hit that lands removes one beneficial status effect from the target (infinite ones first, then the longest).",
                            "魔力透镜：每次打实剥掉目标一个有益的状态效果（无限时长的先剥，其余剥剩余时间最长的）")
                    .define("lens_dispel", DEFAULT_DISPEL);
            drainPercent = builder.comment("Shade lens: each hit that lands heals the shooter by this percent of the damage actually dealt. 0 = off.",
                            "暗影透镜：每次打实，把实际造成伤害的这个百分比回给射手；0 = 关")
                    .defineInRange("lens_drain_percent", DEFAULT_DRAIN_PERCENT, 0D, 100D);
        }

        public static int corrosionTicks() {
            Integer test = testCorrosionTicks;
            if (test != null) {
                return test;
            }
            return corrosionTicks == null ? DEFAULT_CORROSION_TICKS : ECConfig.get(corrosionTicks);
        }

        public static int freezePerHit() {
            Integer test = testFreezePerHit;
            if (test != null) {
                return test;
            }
            return freezePerHit == null ? DEFAULT_FREEZE_PER_HIT : ECConfig.get(freezePerHit);
        }

        public static boolean dispel() {
            Boolean test = testDispel;
            if (test != null) {
                return test;
            }
            return dispel == null ? DEFAULT_DISPEL : ECConfig.get(dispel);
        }

        public static double drainPercent() {
            Double test = testDrainPercent;
            if (test != null) {
                return test;
            }
            return drainPercent == null ? DEFAULT_DRAIN_PERCENT : ECConfig.get(drainPercent);
        }

        public static void setTestOverrides(@Nullable Integer corrosionTicks, @Nullable Integer freezePerHit, @Nullable Boolean dispel) {
            setTestOverrides(corrosionTicks, freezePerHit, dispel, null);
        }

        public static void setTestOverrides(@Nullable Integer corrosionTicks, @Nullable Integer freezePerHit, @Nullable Boolean dispel,
                                            @Nullable Double drainPercent) {
            testCorrosionTicks = corrosionTicks;
            testFreezePerHit = freezePerHit;
            testDispel = dispel;
            testDrainPercent = drainPercent;
        }
    }

    // 没有效果的透镜射线照旧直接 hurt，不用观察
    public static boolean active(int balance) {
        return switch (balance) {
            case CHAOS -> Config.corrosionTicks() > 0;
            case FROZEN -> Config.freezePerHit() > 0;
            case MAGIC -> Config.dispel();
            case SHADE -> Config.drainPercent() > 0D;
            default -> false;
        };
    }

    // 只在 hurt 返回以后看
    public static boolean landed(RayHitGate.Watch watch) {
        return watch.landed() && !watch.hurtZeroed();
    }

    public static Applied afterHit(LivingEntity shooter, LivingEntity target, int balance, RayHitGate.Watch watch) {
        if (!active(balance) || !landed(watch)) {
            return Applied.NONE;
        }
        double boost = MatrixResonance.lensMultiplier(shooter, target, balance);
        if (balance == SHADE) {
            return drain(shooter, watch.dealt(), Config.drainPercent() * boost) ? Applied.DRAIN : Applied.NONE;
        }
        if (!target.isAlive()) {
            return Applied.NONE;
        }
        return switch (balance) {
            case CHAOS -> corrode(target, shooter, boosted(Config.corrosionTicks(), boost)) ? Applied.CORROSION : Applied.NONE;
            case FROZEN -> freeze(target, boosted(Config.freezePerHit(), boost)) ? Applied.FREEZE : Applied.NONE;
            case MAGIC -> dispelOne(target) != null ? Applied.DISPEL : Applied.NONE;
            default -> Applied.NONE;
        };
    }

    private static int boosted(int ticks, double boost) {
        return boost == 1D || ticks <= 0 ? ticks : (int) Math.min(Integer.MAX_VALUE, Math.round(ticks * boost));
    }

    public static boolean drain(LivingEntity shooter, float dealt, double percent) {
        if (!shooter.isAlive() || !(dealt > 0F) || !(percent > 0D)) {
            return false;
        }
        float amount = (float) (dealt * percent / 100D);
        if (!(amount > 0F)) {
            return false;
        }
        float before = shooter.getHealth();
        shooter.heal(amount);
        return shooter.getHealth() > before;
    }

    public static boolean corrode(LivingEntity target, @Nullable LivingEntity source, int ticks) {
        if (ticks <= 0 || !ECEffects.CORROSION.isPresent()) {
            return false;
        }
        return target.addEffect(new MobEffectInstance(ECEffects.CORROSION.get(), ticks, 0), source);
    }

    public static boolean freeze(LivingEntity target, int perHit) {
        if (perHit <= 0 || !target.canFreeze()) {
            return false;
        }
        int cap = target.getTicksRequiredToFreeze() + FREEZE_OVERFLOW;
        int before = target.getTicksFrozen();
        int after = Math.min(cap, before + perHit);
        if (after <= before) {
            return false;
        }
        target.setTicksFrozen(after);
        return true;
    }

    @Nullable
    public static MobEffect dispelOne(LivingEntity target) {
        MobEffectInstance pick = null;
        for (MobEffectInstance instance : target.getActiveEffects()) {
            if (instance.getEffect().getCategory() != MobEffectCategory.BENEFICIAL) {
                continue;
            }
            if (pick == null || outranks(instance, pick)) {
                pick = instance;
            }
        }
        if (pick == null) {
            return null;
        }
        MobEffect effect = pick.getEffect();
        return target.removeEffect(effect) ? effect : null;
    }

    private static boolean outranks(MobEffectInstance a, MobEffectInstance b) {
        if (a.isInfiniteDuration() != b.isInfiniteDuration()) {
            return a.isInfiniteDuration();
        }
        return !a.isInfiniteDuration() && a.getDuration() > b.getDuration();
    }
}
