package com.flameforge.essentialcraft5.shim.eventbus.api;

import java.util.function.Consumer;

import com.flameforge.essentialcraft5.shim.core.bus.ListenerLambda;

public interface IEventBus {
    void register(Object target);

    <T extends Event> void addListener(Consumer<T> consumer);

    <T extends Event> void addListener(ListenerLambda<T> consumer);

    <T extends Event> void addListener(EventPriority priority, Consumer<T> consumer);

    <T extends Event> void addListener(EventPriority priority, ListenerLambda<T> consumer);

    <T extends Event> void addListener(EventPriority priority, boolean receiveCanceled, Consumer<T> consumer);

    <T extends Event> void addListener(EventPriority priority, boolean receiveCanceled, ListenerLambda<T> consumer);

    <T extends Event> void addListener(EventPriority priority, boolean receiveCanceled, Class<T> eventType, Consumer<T> consumer);

    void unregister(Object object);

    boolean post(Event event);
}
