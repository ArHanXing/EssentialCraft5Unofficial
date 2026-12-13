package com.flameforge.essentialcraft5.gametest.bridge;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

import com.flameforge.essentialcraft5.shim.event.entity.EntityEvent;
import com.flameforge.essentialcraft5.shim.eventbus.api.Event;
import com.flameforge.essentialcraft5.shim.eventbus.api.EventPriority;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.Entity;

import static com.flameforge.essentialcraft5.shim.core.ShimLoading.GAME_BUS;

final class LivingListeners implements AutoCloseable {
    private final List<Consumer<?>> listeners = new ArrayList<>();
    private final List<Class<?>> received = new ArrayList<>();

    <E extends EntityEvent> void on(Entity entity, Class<E> type, Consumer<E> action) {
        on(type, event -> event.getEntity() == entity, action);
    }

    <E extends Event> void on(Class<E> type, Predicate<E> matches, Consumer<E> action) {
        Consumer<E> listener = event -> {
            if (matches.test(event)) {
                received.add(event.getClass());
                action.accept(event);
            }
        };
        GAME_BUS.addListener(EventPriority.HIGHEST, true, type, listener);
        listeners.add(listener);
    }

    void expect(GameTestHelper helper, Class<?>... types) {
        helper.assertTrue(received.equals(List.of(types)), "预期收到 " + List.of(types) + "，实际收到 " + received);
        received.clear();
    }

    @Override
    public void close() {
        listeners.forEach(GAME_BUS::unregister);
    }
}
