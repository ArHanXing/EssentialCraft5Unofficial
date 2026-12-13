package com.flameforge.essentialcraft5.shim.core.bus;

import com.flameforge.essentialcraft5.shim.bus.api.ICancellableEvent;
import com.flameforge.essentialcraft5.shim.bus.api.Event;
import com.flameforge.essentialcraft5.shim.bus.api.EventPriority;
import com.flameforge.essentialcraft5.shim.bus.api.GenericEvent;
import com.flameforge.essentialcraft5.shim.bus.api.SubscribeEvent;

import java.util.ArrayList;
import java.util.List;

public final class GenericEventTest {
    private static final class Attachment<T> extends GenericEvent<T> implements ICancellableEvent {
        private final T value;
        private final List<String> calls = new ArrayList<>();

        private Attachment(Class<T> type, T value) {
            super(type);
            this.value = value;
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    private static void first(Attachment<String> event) {
        event.calls.add(event.value.toUpperCase(java.util.Locale.ROOT));
        event.setCanceled(true);
    }

    @SubscribeEvent
    private void second(Attachment<Integer> event) {
        event.calls.add(Integer.toString(event.value + 1));
    }

    @SubscribeEvent
    private void third(Attachment<Boolean> event) {
        event.calls.add(Boolean.toString(!event.value));
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    private static void wildcard(Attachment<?> event) {
        event.calls.add("all");
    }

    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    private static void parent(Event event) {
        ((Attachment<?>) event).calls.add("parent");
    }

    private static void check(ShimEventBus bus, Attachment<?> event, boolean canceled, String... expected) {
        if (bus.post(event) != event || event.isCanceled() != canceled || !event.calls.equals(List.of(expected))) {
            throw new AssertionError(event.getGenericType() + " " + event.calls);
        }
    }

    public static void main(String[] args) {
        ShimEventBus bus = new ShimEventBus("test");
        GenericEventTest target = new GenericEventTest();
        bus.register(GenericEventTest.class);
        bus.register(target);
        check(bus, new Attachment<>(String.class, "value"), true, "VALUE", "parent");
        check(bus, new Attachment<>(Integer.class, 4), false, "5", "all", "parent");
        check(bus, new Attachment<>(Boolean.class, true), false, "false", "all", "parent");
        bus.unregister(target);
        check(bus, new Attachment<>(Integer.class, 4), false, "all", "parent");
        bus.register(target);
        check(bus, new Attachment<>(Boolean.class, false), false, "true", "all", "parent");
        bus.unregister(GenericEventTest.class);
        check(bus, new Attachment<>(String.class, "value"), false);
    }
}
