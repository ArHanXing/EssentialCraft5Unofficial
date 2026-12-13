package com.flameforge.essentialcraft5.shim.core;

import java.lang.reflect.Constructor;

import com.flameforge.essentialcraft5.shim.core.bus.ShimEventBus;
import com.flameforge.essentialcraft5.shim.core.scan.ModScan;
import com.flameforge.essentialcraft5.shim.eventbus.api.IEventBus;
import com.flameforge.essentialcraft5.shim.fml.javafmlmod.FMLJavaModLoadingContext;
import com.flameforge.essentialcraft5.shim.fml.loading.FMLEnvironment;
import com.flameforge.essentialcraft5.shim.gametest.GameTestHolder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class ShimLoading {
    public static final String MOD_ID = "essentialcraft5";
    public static final IEventBus GAME_BUS = new ShimEventBus("game");
    public static final IEventBus MOD_BUS = new ShimEventBus("mod");

    private static final Logger LOGGER = LoggerFactory.getLogger("EssentialCraft5/shim");
    private static ModScan scan;
    private static Object modInstance;

    private ShimLoading() {
    }

    public static ModScan scan() {
        if (scan == null) {
            long start = System.nanoTime();
            scan = ModScan.run(MOD_ID, GameTestHolder.class);
            LOGGER.info("扫描订阅类 {} 个，用时 {} ms", scan.subscribers().size(), (System.nanoTime() - start) / 1_000_000);
        }
        return scan;
    }

    public static Object modInstance() {
        return modInstance;
    }

    // 先构造模组主类，再登记订阅类，和 Forge 的顺序一样
    static void construct() {
        ModScan found = scan();
        ModScan.ModClass main = found.mods().stream().filter(m -> m.modId().equals(MOD_ID)).findFirst()
                .orElseThrow(() -> new IllegalStateException("没找到带 @Mod(\"" + MOD_ID + "\") 的类"));
        FMLJavaModLoadingContext context = new FMLJavaModLoadingContext(MOD_ID, MOD_BUS);
        try {
            Class<?> type = Class.forName(main.className(), true, ShimLoading.class.getClassLoader());
            Constructor<?> ctor;
            try {
                ctor = type.getDeclaredConstructor(FMLJavaModLoadingContext.class);
                modInstance = ctor.newInstance(context);
            } catch (NoSuchMethodException e) {
                ctor = type.getDeclaredConstructor();
                modInstance = ctor.newInstance();
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("构造 " + main.className() + " 失败", e.getCause() != null ? e.getCause() : e);
        }

        for (ModScan.Subscriber s : found.subscribers()) {
            if (!s.dists().contains(FMLEnvironment.dist) || !(s.modId().isEmpty() || s.modId().equals(MOD_ID))) {
                continue;
            }
            Class<?> type;
            try {
                type = Class.forName(s.className(), true, ShimLoading.class.getClassLoader());
            } catch (ClassNotFoundException e) {
                throw new IllegalStateException("加载订阅类 " + s.className() + " 失败", e);
            }
            s.bus().bus().get().register(type);
        }
    }
}
