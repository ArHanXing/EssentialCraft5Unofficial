package com.flameforge.essentialcraft5.client.guide;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.config.GuideConfigSnapshot;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.config.ModConfigEvent;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

// 版本号由配置事件驱动、不轮询；配置事件可能在文件监视线程上发，所以只动计数，快照在主线程按需重算
// 展示厅的覆盖不动真配置：SERVER 配置别用 ConfigValue.set，自动存盘后文件监视器会在后台重读、冲掉设的值
@OnlyIn(Dist.CLIENT)
public final class GuideClientConfig {

    private static volatile int revision;

    @Nullable
    private static Map<String, String> cached;
    private static int cachedRevision = -1;

    @Nullable
    private static volatile Map<String, String> override;

    private GuideClientConfig() {}

    public static int revision() {
        return revision;
    }

    public static boolean isSynced() {
        return com.flameforge.essentialcraft5.config.ECConfig.spec() != null
                && com.flameforge.essentialcraft5.config.ECConfig.spec().isLoaded();
    }

    // 只在主线程调
    @Nonnull
    public static synchronized Map<String, String> snapshot() {
        int now = revision;
        if (cached == null || cachedRevision != now) {
            Map<String, String> values = GuideConfigSnapshot.capture();
            Map<String, String> extra = override;
            if (extra != null) {
                values.putAll(extra);
            }
            cached = Collections.unmodifiableMap(new LinkedHashMap<>(values));
            cachedRevision = now;
        }
        return cached;
    }

    public static void setOverride(@Nullable Map<String, String> values) {
        override = values == null ? null : Map.copyOf(values);
        revision++;
    }

    private static boolean ours(ModConfig config) {
        return EssentialCraft5.MODID.equals(config.getModId()) && config.getType() == ModConfig.Type.SERVER;
    }

    // 类名带前缀：同一个包里别的类也有监听配置事件的内部类，撞名会有一个静默失效
    @Mod.EventBusSubscriber(modid = EssentialCraft5.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class GuideConfigRevisionEvents {

        private GuideConfigRevisionEvents() {
        }

        @SubscribeEvent
        public static void onGuideConfigLoading(ModConfigEvent.Loading event) {
            if (ours(event.getConfig())) {
                revision++;
            }
        }

        @SubscribeEvent
        public static void onGuideConfigReloading(ModConfigEvent.Reloading event) {
            if (ours(event.getConfig())) {
                revision++;
            }
        }

        @SubscribeEvent
        public static void onGuideConfigUnloading(ModConfigEvent.Unloading event) {
            if (ours(event.getConfig())) {
                revision++;
            }
        }
    }

    /**
     * 退出世界（Forge 总线）：上一个服务器的值不能带进下一个存档 / 服务器
     */
    @Mod.EventBusSubscriber(modid = EssentialCraft5.MODID, value = Dist.CLIENT)
    public static final class GuideConfigLogoutEvents {

        private GuideConfigLogoutEvents() {
        }

        @SubscribeEvent
        public static void onGuideClientLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
            revision++;
        }
    }
}
