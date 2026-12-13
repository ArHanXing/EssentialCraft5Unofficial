package com.flameforge.essentialcraft5.config;

import com.flameforge.essentialcraft5.EssentialCraft5;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

// 怪物 tick、技能判定每刻都读整组配置，每次新建记录、逐项 ConfigValue.get 是没必要的分配。
// 配置事件可能在文件监视线程上发，那里只把版本号 +1，下一次读时在调用方的线程上重建；lambda 别捕获局部变量，命中缓存时不分配。
public final class CachedServerValues<T> {

    private static final AtomicInteger REVISION = new AtomicInteger();

    /** 版本号和那一版的值放在同一个对象里，读到的永远是成对的 */
    private record Snapshot<T>(int revision, T value) {
    }

    @Nullable
    private volatile Snapshot<T> snapshot;

    public T get(Supplier<T> build) {
        int now = REVISION.get();
        Snapshot<T> current = snapshot;
        if (current == null || current.revision() != now) {
            // 先读版本号再建：建的途中又重载了，版本号已经变了，下一次读会再建
            current = new Snapshot<>(now, build.get());
            snapshot = current;
        }
        return current.value();
    }

    public static int revision() {
        return REVISION.get();
    }

    public static void bumpForTest() {
        REVISION.incrementAndGet();
    }

    @Mod.EventBusSubscriber(modid = EssentialCraft5.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Revision {

        private Revision() {
        }

        private static void bump(ModConfigEvent event) {
            if (ECConfig.spec() != null && event.getConfig().getSpec() == ECConfig.spec()) {
                REVISION.incrementAndGet();
            }
        }

        @SubscribeEvent
        public static void cachedServerValuesLoading(ModConfigEvent.Loading event) {
            bump(event);
        }

        @SubscribeEvent
        public static void cachedServerValuesReloading(ModConfigEvent.Reloading event) {
            bump(event);
        }

        @SubscribeEvent
        public static void cachedServerValuesUnloading(ModConfigEvent.Unloading event) {
            bump(event);
        }
    }
}
