package com.flameforge.essentialcraft5.shim.core;

import java.lang.reflect.Constructor;
import java.util.List;

import com.flameforge.essentialcraft5.shim.api.distmarker.Dist;
import com.flameforge.essentialcraft5.shim.bus.api.IEventBus;
import com.flameforge.essentialcraft5.shim.core.bus.ShimEventBus;
import com.flameforge.essentialcraft5.shim.core.scan.ModScan;
import com.flameforge.essentialcraft5.shim.fml.ModContainer;
import com.flameforge.essentialcraft5.shim.fml.loading.FMLEnvironment;
import com.flameforge.essentialcraft5.shim.gametest.GameTestHolder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class ShimLoading {
    public static final String MOD_ID = "essentialcraft5";
    public static final IEventBus GAME_BUS = new ShimEventBus("game");
    public static final IEventBus MOD_BUS = new ShimEventBus("mod");
    public static final ModContainer CONTAINER = new ModContainer(MOD_ID, MOD_BUS);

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

    // 先构造模组主类，再登记订阅类，和 NeoForge 的顺序一样
    static void construct() {
        ModScan found = scan();
        List<ModScan.ModClass> mains = found.mods().stream()
                .filter(m -> MOD_ID.equals(m.modId()) && m.dists().contains(FMLEnvironment.dist))
                .toList();
        if (mains.isEmpty()) {
            throw new IllegalStateException("没找到带 @Mod(\"" + MOD_ID + "\") 的类");
        }
        for (ModScan.ModClass main : mains) {
            Object instance = newMod(main.className());
            if (modInstance == null) {
                modInstance = instance;
            }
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

    // NeoForge 要求主类只有一个 public 构造器，参数按类型给：模组总线、模组容器、当前端
    private static Object newMod(String className) {
        try {
            Class<?> type = Class.forName(className, true, ShimLoading.class.getClassLoader());
            Constructor<?>[] ctors = type.getConstructors();
            if (ctors.length != 1) {
                throw new IllegalStateException(className + " 应该恰好有一个 public 构造器，实际 " + ctors.length + " 个");
            }
            Class<?>[] params = ctors[0].getParameterTypes();
            Object[] args = new Object[params.length];
            for (int i = 0; i < params.length; i++) {
                if (params[i] == IEventBus.class) {
                    args[i] = MOD_BUS;
                } else if (params[i] == ModContainer.class) {
                    args[i] = CONTAINER;
                } else if (params[i] == Dist.class) {
                    args[i] = FMLEnvironment.dist;
                } else {
                    throw new IllegalStateException(className + " 的构造器参数不认识：" + params[i].getName());
                }
            }
            return ctors[0].newInstance(args);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("构造 " + className + " 失败", e.getCause() != null ? e.getCause() : e);
        }
    }
}
