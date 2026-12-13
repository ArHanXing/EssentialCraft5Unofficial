package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.client.boss.BossFxClientConfig;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.entity.boss.BossRoster;
import com.flameforge.essentialcraft5.util.ECFlight;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.jetbrains.annotations.Nullable;

import java.util.List;

// entity/boss 下的首领通用件本身不注册东西，都在这里登记。
// 首领名单挂到 ECFlight 的飞行压制器上：参战者不能用本模组给的飞行
public final class ECBossFramework {

    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_PULL = ECSounds.register("sound.mob.boss.pull");
    public static final DeferredHolder<SoundEvent, SoundEvent> SOUND_DISSIPATE = ECSounds.register("sound.mob.boss.dissipate");

    private ECBossFramework() {
    }

    public static void init() {
        ECConfig.general(Config::define);
        ECConfig.client(BossFxClientConfig::define);
        ECFlight.registerSuppressor(BossRoster::isEngaged);
    }

    public static final class Config {

        public record Values(double nonMeleeMultiplier, double lootShare, double pullDamage, int abandonTicks) {
        }

        // 拉回扣 5 点，同全息投影
        public static final Values DEFAULTS = new Values(0.5D, 0.10D, 5D, 600);

        private static ModConfigSpec.DoubleValue nonMeleeMultiplier;
        private static ModConfigSpec.DoubleValue lootShare;
        private static ModConfigSpec.DoubleValue pullDamage;
        private static ModConfigSpec.IntValue abandonTicks;
        @Nullable
        private static volatile Values testOverride;

        private Config() {
        }

        public static void define(ModConfigSpec.Builder builder) {
            builder.comment("Rules shared by every boss and mini-boss of this mod.", "本模组所有首领共用的规矩")
                    .push(List.of(ECMobFramework.CONFIG_SECTION, "boss"));
            nonMeleeMultiplier = builder.comment("Bosses (not mini-bosses) take this much of any damage that isn't melee: arrows, rays, magic, explosions.",
                            "Boss（不含小 Boss）挨的不是近战的伤害（箭、射线、魔法、爆炸）乘多少")
                    .defineInRange("non_melee_multiplier", DEFAULTS.nonMeleeMultiplier(), 0D, 1D);
            lootShare = builder.comment("A fighter needs to deal at least this share of the boss's max health to get loot and count a first kill.",
                            "Every such fighter gets their own roll, straight into the inventory.",
                            "参战者打出不少于首领最大生命这个比例的有效伤害，才分得到掉落、算首杀；每人各掷一份，直接进背包")
                    .defineInRange("loot_share", DEFAULTS.lootShare(), 0D, 1D);
            pullDamage = builder.comment("Damage dealt to a fighter dragged back into the arena (0 = none).",
                            "参战者跑远被拽回战场时扣几点（0 = 不扣）")
                    .defineInRange("pull_damage", DEFAULTS.pullDamage(), 0D, 100D);
            abandonTicks = builder.comment("Ticks with nobody on the roster before a summoned boss fades away.",
                            "名单空了多少刻后，召唤出来的首领散去")
                    .defineInRange("abandon_ticks", DEFAULTS.abandonTicks(), 100, 72_000);
            builder.pop(2);
        }

        public static Values values() {
            Values override = testOverride;
            if (override != null) {
                return override;
            }
            if (nonMeleeMultiplier == null) {
                return DEFAULTS;
            }
            return new Values(ECConfig.get(nonMeleeMultiplier), ECConfig.get(lootShare), ECConfig.get(pullDamage), ECConfig.get(abandonTicks));
        }

        // 只给 GameTest：在同一段同步代码里设、测、置回 null；别用 ConfigValue.set，文件监视器会冲掉
        public static void setTestOverrides(@Nullable Values values) {
            testOverride = values;
        }
    }
}
