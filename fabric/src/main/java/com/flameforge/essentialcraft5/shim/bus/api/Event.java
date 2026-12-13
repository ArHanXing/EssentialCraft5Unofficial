package com.flameforge.essentialcraft5.shim.bus.api;

public abstract class Event {
    // 只有实现 ICancellableEvent 的事件读写它
    boolean isCanceled;

    protected Event() {
    }
}
