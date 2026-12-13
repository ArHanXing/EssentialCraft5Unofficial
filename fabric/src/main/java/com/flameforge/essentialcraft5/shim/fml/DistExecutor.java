package com.flameforge.essentialcraft5.shim.fml;

import java.util.concurrent.Callable;
import java.util.function.Supplier;

import com.flameforge.essentialcraft5.shim.api.distmarker.Dist;
import com.flameforge.essentialcraft5.shim.fml.loading.FMLEnvironment;

public final class DistExecutor {
    private DistExecutor() {
    }

    // 外面套一层 Supplier 是为了另一端不加载里面引用的类，所以只有端对上了才 get()
    public static void unsafeRunWhenOn(Dist dist, Supplier<Runnable> toRun) {
        if (FMLEnvironment.dist == dist) {
            toRun.get().run();
        }
    }

    public static <T> T unsafeCallWhenOn(Dist dist, Supplier<Callable<T>> toCall) {
        if (FMLEnvironment.dist != dist) {
            return null;
        }
        try {
            return toCall.get().call();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
