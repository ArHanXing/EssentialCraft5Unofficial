package com.flameforge.essentialcraft5.util;

import com.mojang.logging.LogUtils;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.io.IOException;
import java.io.InputStream;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.nio.charset.StandardCharsets;

/**
 * 有的服务端核心会让几个维度的 tick 同时在不同线程上跑。这里问一句「现在是不是在那一段里」，
 * 要碰别的维度或传送玩家的逻辑在那一段里挪到 {@code ServerTickEvent} 再做。
 * 原版、Forge 和不并行的核心上恒为 false，走原来的路径。
 */
public final class ECTickPhase {

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final MethodHandle PARALLEL = find();

    private ECTickPhase() {
    }

    public static boolean parallel() {
        if (PARALLEL == null) {
            return false;
        }
        try {
            return (boolean) PARALLEL.invokeExact();
        } catch (Throwable e) {
            return false;
        }
    }

    @Nullable
    private static MethodHandle find() {
        // 并行服务端可提供入口类名。普通服务端没有这个资源，照常在当前刻处理。
        try (InputStream input = ECTickPhase.class.getResourceAsStream("/META-INF/essentialcraft5/tick-owner")) {
            if (input == null) {
                return null;
            }
            String name = new String(input.readAllBytes(), StandardCharsets.UTF_8).strip();
            try {
                Class<?> owner = Class.forName(name, false, ECTickPhase.class.getClassLoader());
                return MethodHandles.publicLookup().findStatic(owner, "isParallelPhase", MethodType.methodType(boolean.class));
            } catch (ReflectiveOperationException | LinkageError e) {
                LOGGER.warn("Parallel tick phase entry {} not found ({}), using single-threaded handling", name, e.toString());
                return null;
            }
        } catch (IOException e) {
            LOGGER.warn("Could not read the parallel tick phase entry, using single-threaded handling", e);
            return null;
        }
    }
}
