package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.client.ley.LeyScanClient;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.item.LeyDetectorItem;
import com.flameforge.essentialcraft5.network.ECNetwork;
import com.flameforge.essentialcraft5.network.S2CLeyScanPacket;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.registries.RegistryObject;
import org.jetbrains.annotations.Nullable;

// 服务端只扣费、上冷却、给本人发 S2CLeyScanPacket，扫描和描边全在客户端，服务器不扫一格方块。
// IGNORED 标签默认空，留给整合包作者。
public final class ECLeyDetector {

    public static final RegistryObject<LeyDetectorItem> LEY_DETECTOR = ECItems.register("ley_detector",
            () -> new LeyDetectorItem(new Item.Properties().stacksTo(1)), ItemSpec.generated("item/ley_detector"));

    public static final TagKey<Block> TARGETS = ECTags.modBlock("ley_detector/targets");
    public static final TagKey<Block> VALUABLE = ECTags.modBlock("ley_detector/valuable");
    public static final TagKey<Block> EC = ECTags.modBlock("ley_detector/ec");
    public static final TagKey<Block> IGNORED = ECTags.modBlock("ley_detector/ignored");

    private ECLeyDetector() {
    }

    public static void init() {
        ECConfig.general(Config::define);
        ECNetwork.registerS2C(S2CLeyScanPacket.class, S2CLeyScanPacket::encode, S2CLeyScanPacket::decode,
                packet -> LeyScanClient.handle(packet));
    }

    // GameTest 用 setTestOverrides 整套换掉，不许用 ConfigValue.set：服务端配置自动存盘、文件监视器后台重读会冲掉刚设的值
    public static final class Config {

        public record Values(boolean enabled, int maxMru, int mruPerScan, int cooldownTicks, int radius, int displayTicks, int maxHighlights) {
        }

        // 半径 16 盖住一段支线矿道，再大就成了全图透视，客户端开销也按立方涨；
        // 1500 MRU 便宜，限频率靠冷却；15 秒够看清走过去
        public static final Values DEFAULTS = new Values(true, 10000, 1500, 200, 16, 300, 256);

        private static ForgeConfigSpec.BooleanValue enabled;
        private static ForgeConfigSpec.IntValue maxMru;
        private static ForgeConfigSpec.IntValue mruPerScan;
        private static ForgeConfigSpec.IntValue cooldownTicks;
        private static ForgeConfigSpec.IntValue radius;
        private static ForgeConfigSpec.IntValue displayTicks;
        private static ForgeConfigSpec.IntValue maxHighlights;
        @Nullable
        private static volatile Values testOverride;

        private Config() {
        }

        public static void define(ForgeConfigSpec.Builder builder) {
            builder.comment("Ley Detector.", "地脉探测仪").push("ley_detector");
            enabled = builder.comment("If false, right-clicking the Ley Detector does nothing.", "假：右键地脉探测仪没有反应")
                    .define("enabled", DEFAULTS.enabled());
            maxMru = builder.comment("MRU the detector itself can hold (charge it in a Charging Chamber).",
                            "探测仪自己最多存多少 MRU（放进充能仓充）")
                    .defineInRange("max_mru", DEFAULTS.maxMru(), 1, 100_000_000);
            mruPerScan = builder.comment("MRU spent per scan (taken from MRU storages you carry first, then from the detector itself).",
                            "每扫一次花多少 MRU（先扣身上的储存物品，凑不够再扣探测仪自己存的）")
                    .defineInRange("mru_per_scan", DEFAULTS.mruPerScan(), 0, 1_000_000);
            cooldownTicks = builder.comment("Cooldown after each scan, in ticks (20 = 1 second).", "每扫一次的冷却（刻，20 = 1 秒）")
                    .defineInRange("cooldown_ticks", DEFAULTS.cooldownTicks(), 0, 72000);
            radius = builder.comment("Scan radius in blocks: a cube of side 2r+1 centered on the player. The scan runs on the user's own client, "
                                    + "over block data that client already has; the server does not scan anything.",
                            "扫描半径（格）：以玩家所在格为中心、边长 2r+1 的立方体。扫描在使用者自己的客户端上跑，只看客户端本来就有的方块数据，服务端不扫")
                    .defineInRange("radius", DEFAULTS.radius(), 4, 32);
            displayTicks = builder.comment("How long the outlines stay on screen, in ticks; they fade out over the last 60 ticks.",
                            "轮廓在屏幕上留多久（刻），最后 60 刻淡出")
                    .defineInRange("display_ticks", DEFAULTS.displayTicks(), 20, 6000);
            maxHighlights = builder.comment("At most this many ore blocks are outlined per scan (the nearest ones).", "每次最多描几格（留最近的）")
                    .defineInRange("max_highlights", DEFAULTS.maxHighlights(), 16, 1024);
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
            return new Values(ECConfig.get(enabled), ECConfig.get(maxMru), ECConfig.get(mruPerScan), ECConfig.get(cooldownTicks),
                    ECConfig.get(radius), ECConfig.get(displayTicks), ECConfig.get(maxHighlights));
        }

        /** GameTest 用：整套换成给定的数值，null = 回到配置。同一段同步代码里设、测、置回 */
        public static void setTestOverrides(@Nullable Values values) {
            testOverride = values;
        }
    }
}
