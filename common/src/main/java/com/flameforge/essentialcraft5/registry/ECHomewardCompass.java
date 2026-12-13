package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.item.HomewardCompassItem;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraftforge.client.model.generators.ItemModelBuilder;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.registries.RegistryObject;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

// 不加网络包、不加玩家能力字段：冷却记在 PlayerPersisted 下的一个 long 键里，同全息诱饵投影仪
public final class ECHomewardCompass {

    public static final RegistryObject<HomewardCompassItem> HOMEWARD_COMPASS = ECItems.register("homeward_compass",
            () -> new HomewardCompassItem(new Item.Properties().stacksTo(1)),
            ItemSpec.of((provider, item) -> {
                ItemModelBuilder bound = provider.withExistingParent("homeward_compass_bound", provider.mcLoc("item/generated"))
                        .texture("layer0", provider.tex("item/homeward_compass_bound"));
                provider.generated(item, "item/homeward_compass")
                        .override().predicate(HomewardCompassItem.BOUND_PREDICATE, 1F).model(bound).end();
            }));

    private ECHomewardCompass() {
    }

    public static void init() {
        ECConfig.general(Config::define);
    }

    // GameTest 用 setTestOverrides 整套换掉，不许用 ConfigValue.set：服务端配置自动存盘、文件监视器后台重读会冲掉刚设的值
    public static final class Config {

        public record Values(boolean enabled, int channelTicks, double moveTolerance, int combatLockTicks, int cooldownTicks,
                             int crossDimensionCooldownTicks, int baseMru, int mruPerBlock, int maxMruSameDimension, int crossDimensionMru,
                             boolean allowCrossDimension, List<String> deniedTargetDimensions) {
        }

        // 同维度 5000 + 10/格、封顶 5 万，和魔力传送器同维度封顶一样；
        // 跨维度 10 万，要鲜红灵魂物质一级的储存，是传送器一满罐的两倍，因为罗盘不用在两头各搭一台。
        // 海纳尔只能走门进去：门有风之真名这一道前置，还受 portal_enabled 管。
        public static final Values DEFAULTS = new Values(true, 100, 1.5D, 200, 6000, 12000, 5000, 10, 50000, 100000, true,
                List.of("essentialcraft5:hoanna"));

        private static ForgeConfigSpec.BooleanValue enabled;
        private static ForgeConfigSpec.IntValue channelTicks;
        private static ForgeConfigSpec.DoubleValue moveTolerance;
        private static ForgeConfigSpec.IntValue combatLockTicks;
        private static ForgeConfigSpec.IntValue cooldownTicks;
        private static ForgeConfigSpec.IntValue crossDimensionCooldownTicks;
        private static ForgeConfigSpec.IntValue baseMru;
        private static ForgeConfigSpec.IntValue mruPerBlock;
        private static ForgeConfigSpec.IntValue maxMruSameDimension;
        private static ForgeConfigSpec.IntValue crossDimensionMru;
        private static ForgeConfigSpec.BooleanValue allowCrossDimension;
        private static ForgeConfigSpec.ConfigValue<List<? extends String>> deniedTargetDimensions;
        @Nullable
        private static volatile Values testOverride;

        private Config() {
        }

        public static void define(ForgeConfigSpec.Builder builder) {
            builder.comment("Homeward Compass.", "归途罗盘").push("homeward_compass");
            enabled = builder.comment("If false, the compass can't start a trip home (binding still works).", "假：罗盘不能起手（绑定照样能绑）")
                    .define("enabled", DEFAULTS.enabled());
            channelTicks = builder.comment("How long you hold right-click before you're sent home, in ticks (20 = 1 second).",
                            "要按住右键引导多少刻才传走（20 = 1 秒）")
                    .defineInRange("channel_ticks", DEFAULTS.channelTicks(), 20, 600);
            moveTolerance = builder.comment("Moving farther than this many blocks from where you started (straight-line distance) breaks the channel.",
                            "引导中离起点超过多少格（直线距离）就打断")
                    .defineInRange("move_tolerance", DEFAULTS.moveTolerance(), 0.5D, 8D);
            combatLockTicks = builder.comment("After you're hit by any mob or player, you can't start a trip for this many ticks.",
                            "被任何生物（含玩家）打过以后多少刻内不能起手")
                    .defineInRange("combat_lock_ticks", DEFAULTS.combatLockTicks(), 0, 6000);
            cooldownTicks = builder.comment("Cooldown after a trip within the same dimension, in ticks. Kept across relogs, cleared on death.",
                            "同维度传送成功后的冷却（刻）；退出重进不清，死亡清掉")
                    .defineInRange("cooldown_ticks", DEFAULTS.cooldownTicks(), 0, 72000);
            crossDimensionCooldownTicks = builder.comment("Cooldown after a trip to another dimension, in ticks.", "跨维度传送成功后的冷却（刻）")
                    .defineInRange("cross_dimension_cooldown_ticks", DEFAULTS.crossDimensionCooldownTicks(), 0, 144000);
            baseMru = builder.comment("Base MRU for a trip within the same dimension. All MRU comes from storages you carry.",
                            "同维度传送的起价（MRU），全从身上的储存物品扣")
                    .defineInRange("base_mru", DEFAULTS.baseMru(), 0, 10_000_000);
            mruPerBlock = builder.comment("Extra MRU per block of horizontal distance (rounded up) within the same dimension.",
                            "同维度每格水平距离（向上取整）另加多少 MRU")
                    .defineInRange("mru_per_block", DEFAULTS.mruPerBlock(), 0, 10_000);
            maxMruSameDimension = builder.comment("Cap on the MRU for a trip within the same dimension.", "同维度传送最多花多少 MRU")
                    .defineInRange("max_mru_same_dimension", DEFAULTS.maxMruSameDimension(), 0, 100_000_000);
            crossDimensionMru = builder.comment("MRU for a trip to another dimension (flat price).", "跨维度传送花多少 MRU（一口价）")
                    .defineInRange("cross_dimension_mru", DEFAULTS.crossDimensionMru(), 0, 1_000_000_000);
            allowCrossDimension = builder.comment("If false, the compass only takes you home within the same dimension.", "假：只能回同一个维度里的归途点")
                    .define("allow_cross_dimension", DEFAULTS.allowCrossDimension());
            deniedTargetDimensions = builder.comment("Dimensions the compass can't take you into from another dimension. Trips within one of them still work.",
                            "不能从别的维度传进去的维度；已经在里面时，在里面传不受限")
                    .defineListAllowEmpty("denied_target_dimensions", DEFAULTS.deniedTargetDimensions(),
                            o -> o instanceof String s && ResourceLocation.tryParse(s) != null);
            builder.pop();
        }

        public static Values values() {
            Values override = testOverride;
            if (override != null) {
                return override;
            }
            if (enabled == null) {
                return DEFAULTS;
            }
            List<String> denied = new ArrayList<>(ECConfig.getValue(deniedTargetDimensions));
            return new Values(ECConfig.get(enabled), ECConfig.get(channelTicks), ECConfig.get(moveTolerance), ECConfig.get(combatLockTicks),
                    ECConfig.get(cooldownTicks), ECConfig.get(crossDimensionCooldownTicks), ECConfig.get(baseMru), ECConfig.get(mruPerBlock),
                    ECConfig.get(maxMruSameDimension), ECConfig.get(crossDimensionMru), ECConfig.get(allowCrossDimension), List.copyOf(denied));
        }

        /** GameTest 用：整套换成给定的数值，null = 回到配置。同一段同步代码里设、测、置回 */
        public static void setTestOverrides(@Nullable Values values) {
            testOverride = values;
        }
    }
}
