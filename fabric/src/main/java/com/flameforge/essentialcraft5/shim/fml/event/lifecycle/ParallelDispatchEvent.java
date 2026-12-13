package com.flameforge.essentialcraft5.shim.fml.event.lifecycle;

import java.util.concurrent.CompletableFuture;

import com.flameforge.essentialcraft5.shim.eventbus.api.Event;

public abstract class ParallelDispatchEvent extends Event {
    public CompletableFuture<Void> enqueueWork(Runnable work) {
        // Fabric 的入口就在主线程，后面的初始化可以直接用这里登记的内容。
        work.run();
        return CompletableFuture.completedFuture(null);
    }
}
