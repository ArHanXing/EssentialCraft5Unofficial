package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.client.hoanna.HoannaClientEvents;
import com.flameforge.essentialcraft5.network.ECNetwork;
import com.flameforge.essentialcraft5.network.S2CHoannaEventPacket;
import com.flameforge.essentialcraft5.network.S2CHoannaJoltPacket;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.registries.RegistryObject;

import javax.annotation.Nullable;
import java.util.List;

// 群系 JSON 是 tools/gen/hoanna_biomes.py 生成的，改脚本再重跑，别手改生成物；噪声是原版主世界的副本，地貌和主世界同坐标不重合。
// GameTest 服里有真的海纳尔，但种子每次随机，别依赖那里的地形；在测试结构里算海纳尔用 setTestHoannaOverride，用完必须清。
public final class ECHoanna {

    public static final ResourceLocation ID = EssentialCraft5.id("hoanna");
    public static final ResourceKey<Level> LEVEL = ResourceKey.create(Registries.DIMENSION, ID);
    public static final ResourceKey<LevelStem> LEVEL_STEM = ResourceKey.create(Registries.LEVEL_STEM, ID);
    public static final ResourceKey<DimensionType> DIMENSION_TYPE = ResourceKey.create(Registries.DIMENSION_TYPE, ID);
    public static final ResourceKey<NoiseGeneratorSettings> NOISE_SETTINGS = ResourceKey.create(Registries.NOISE_SETTINGS, ID);
    // 客户端 ECHoannaSky 按它注册维度效果，没注册时客户端退回主世界效果
    public static final ResourceLocation EFFECTS = ID;

    public static final ResourceKey<Biome> FROZEN_CORRUPTION = biome("frozen_corruption");
    public static final ResourceKey<Biome> MAGIC_CORRUPTION = biome("magic_corruption");
    public static final ResourceKey<Biome> CHAOS_CORRUPTION = biome("chaos_corruption");
    public static final ResourceKey<Biome> DREADLANDS = biome("dreadlands");
    public static final ResourceKey<Biome> HOANNA_DESERT = biome("hoanna_desert");
    public static final ResourceKey<Biome> SHADOW_CORRUPTION = biome("shadow_corruption");
    public static final ResourceKey<Biome> HOANNA_SEA = biome("hoanna_sea");
    // 顺序同维度 JSON 里 multi_noise 参数表（冷到热，暗影、海在后）
    public static final List<ResourceKey<Biome>> BIOMES = List.of(FROZEN_CORRUPTION, MAGIC_CORRUPTION, CHAOS_CORRUPTION, DREADLANDS,
            HOANNA_DESERT, SHADOW_CORRUPTION, HOANNA_SEA);

    // 不进任何 #minecraft:is_* / #forge:is_* 标签
    public static final TagKey<Biome> IS_HOANNA = TagKey.create(Registries.BIOME, EssentialCraft5.id("is_hoanna"));
    // 城镇废墟只在这些群系生成
    public static final TagKey<Biome> HOANNA_LAND = TagKey.create(Registries.BIOME, EssentialCraft5.id("hoanna_land"));

    // 没拷原作的 deep_noise.ogg：来源核实不了，原作也从没播过，46 秒的立体声也不适合每 6.7 秒一次的强震。
    // 定义指向原版 entity.generic.explode，乘音量 0.25、音高 0.5（event 引用的音量音高是相乘的），代码按 0.6 播；有了能用的录音换定义就行。
    public static final RegistryObject<SoundEvent> DEEP_NOISE = ECSounds.register("sound.deep_noise");

    // 只在服务端主线程读写
    @Nullable
    private static volatile ServerLevel testOverride;

    private ECHoanna() {
    }

    private static ResourceKey<Biome> biome(String name) {
        return ResourceKey.create(Registries.BIOME, EssentialCraft5.id(name));
    }

    public static void init() {
        // 处理器只在客户端调（registerS2C 已套 DistExecutor），lambda 体里的 HoannaClientEvents 到执行时才加载，专用服碰不到
        ECNetwork.registerS2C(S2CHoannaEventPacket.class, S2CHoannaEventPacket::encode, S2CHoannaEventPacket::decode,
                packet -> HoannaClientEvents.onEventPacket(packet));
        ECNetwork.registerS2C(S2CHoannaJoltPacket.class, S2CHoannaJoltPacket::encode, S2CHoannaJoltPacket::decode,
                packet -> HoannaClientEvents.onJoltPacket(packet));
        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, ServerStoppedEvent.class, event -> testOverride = null);
    }

    // GameTest 里 setTestHoannaOverride 设过的世界也算；天空画面另按 level.effects() 判断，这里只看维度
    public static boolean isHoanna(@Nullable Level level) {
        if (level == null) {
            return false;
        }
        ServerLevel override = testOverride;
        return level == override || LEVEL.equals(level.dimension());
    }

    // 不认测试覆盖，给拿不到 Level 的地方（包、存档数据）用
    public static boolean isHoanna(@Nullable ResourceKey<Level> dimension) {
        return LEVEL.equals(dimension);
    }

    // 服主用数据包删掉这个维度时是 null，调用方一律要判空
    @Nullable
    public static ServerLevel level(MinecraftServer server) {
        ServerLevel override = testOverride;
        if (override != null && override.getServer() == server) {
            return override;
        }
        return server.getLevel(LEVEL);
    }

    // 同一时间只有一个；用完必须 clearTestOverride（多刻的测试在最后一步、单刻的写 finally）。
    // GameTest 一批在同一个服里跑，忘了清会让后面所有测试的主世界都算海纳尔，辐射、事件都会跑起来；关服时也会清。
    public static void setTestHoannaOverride(ServerLevel level) {
        if (testOverride != null && testOverride != level) {
            EssentialCraft5.LOGGER.warn("[海纳尔] 测试覆盖被另一个世界顶掉了：上一个测试没清？ {} -> {}", testOverride.dimension().location(), level.dimension().location());
        }
        testOverride = level;
    }

    public static void clearTestOverride() {
        testOverride = null;
    }

    @Nullable
    public static ServerLevel testOverride() {
        return testOverride;
    }
}
