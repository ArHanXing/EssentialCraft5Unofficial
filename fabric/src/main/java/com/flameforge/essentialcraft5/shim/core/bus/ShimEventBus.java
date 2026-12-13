package com.flameforge.essentialcraft5.shim.core.bus;

import java.io.Serializable;
import java.lang.invoke.CallSite;
import java.lang.invoke.LambdaMetafactory;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.invoke.SerializedLambda;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.WildcardType;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

import com.flameforge.essentialcraft5.shim.bus.api.Event;
import com.flameforge.essentialcraft5.shim.bus.api.EventPriority;
import com.flameforge.essentialcraft5.shim.bus.api.GenericEvent;
import com.flameforge.essentialcraft5.shim.bus.api.ICancellableEvent;
import com.flameforge.essentialcraft5.shim.bus.api.IEventBus;
import com.flameforge.essentialcraft5.shim.bus.api.SubscribeEvent;

public final class ShimEventBus implements IEventBus {
    private record Listener(Class<?> type, Class<?> argument, EventPriority priority, boolean receiveCanceled,
                            long order, Object owner, Consumer<Event> call) {
    }

    // 登记和发事件可能在不同线程：每次登记换一份新的快照，发事件只读快照，不加锁
    private record Snapshot(Listener[] all, Map<Class<?>, Listener[]> byType) {
    }

    private static final Comparator<Listener> ORDER = Comparator.comparing(Listener::priority)
            .thenComparingLong(Listener::order);

    private final String name;
    private volatile Snapshot snapshot = new Snapshot(new Listener[0], new ConcurrentHashMap<>());
    private long nextOrder;

    public ShimEventBus(String name) {
        this.name = name;
    }

    @Override
    public void register(Object target) {
        List<Listener> found = new ArrayList<>();
        if (target instanceof Class<?> owner) {
            for (Method m : owner.getDeclaredMethods()) {
                if (Modifier.isStatic(m.getModifiers()) && m.isAnnotationPresent(SubscribeEvent.class)) {
                    found.add(fromMethod(owner, null, m, target));
                }
            }
        } else {
            for (Class<?> c = target.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
                for (Method m : c.getDeclaredMethods()) {
                    if (!Modifier.isStatic(m.getModifiers()) && m.isAnnotationPresent(SubscribeEvent.class)) {
                        found.add(fromMethod(c, target, m, target));
                    }
                }
            }
        }
        if (!found.isEmpty()) {
            add(found);
        }
    }

    @Override
    public <T extends Event> void addListener(Consumer<T> consumer) {
        addListener(EventPriority.NORMAL, false, consumer);
    }

    @Override
    public <T extends Event> void addListener(ListenerLambda<T> consumer) {
        addListener(EventPriority.NORMAL, false, consumer);
    }

    @Override
    public <T extends Event> void addListener(Class<T> eventType, Consumer<T> consumer) {
        addListener(EventPriority.NORMAL, false, eventType, consumer);
    }

    @Override
    public <T extends Event> void addListener(EventPriority priority, Consumer<T> consumer) {
        addListener(priority, false, consumer);
    }

    @Override
    public <T extends Event> void addListener(EventPriority priority, ListenerLambda<T> consumer) {
        addListener(priority, false, consumer);
    }

    @Override
    public <T extends Event> void addListener(EventPriority priority, Class<T> eventType, Consumer<T> consumer) {
        addListener(priority, false, eventType, consumer);
    }

    @Override
    public <T extends Event> void addListener(boolean receiveCanceled, Consumer<T> consumer) {
        addListener(EventPriority.NORMAL, receiveCanceled, consumer);
    }

    @Override
    public <T extends Event> void addListener(boolean receiveCanceled, ListenerLambda<T> consumer) {
        addListener(EventPriority.NORMAL, receiveCanceled, consumer);
    }

    @Override
    public <T extends Event> void addListener(boolean receiveCanceled, Class<T> eventType, Consumer<T> consumer) {
        addListener(EventPriority.NORMAL, receiveCanceled, eventType, consumer);
    }

    @Override
    public <T extends Event> void addListener(EventPriority priority, boolean receiveCanceled, Consumer<T> consumer) {
        addListener(priority, receiveCanceled, eventTypeOf(consumer), consumer);
    }

    @Override
    public <T extends Event> void addListener(EventPriority priority, boolean receiveCanceled, ListenerLambda<T> consumer) {
        addListener(priority, receiveCanceled, eventTypeOf(consumer), consumer);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends Event> void addListener(EventPriority priority, boolean receiveCanceled, Class<T> eventType,
                                              Consumer<T> consumer) {
        Consumer<Event> call = (Consumer<Event>) consumer;
        add(List.of(new Listener(eventType, null, priority, receiveCanceled, 0, consumer, call)));
    }

    @Override
    public synchronized void unregister(Object object) {
        Listener[] kept = Arrays.stream(snapshot.all).filter(l -> l.owner != object).toArray(Listener[]::new);
        if (kept.length != snapshot.all.length) {
            snapshot = new Snapshot(kept, new ConcurrentHashMap<>());
        }
    }

    @Override
    public <T extends Event> T post(T event) {
        Snapshot s = snapshot;
        Listener[] list = s.byType.computeIfAbsent(event.getClass(), type -> Arrays.stream(s.all)
                .filter(l -> l.type.isAssignableFrom(type))
                .sorted(ORDER)
                .toArray(Listener[]::new));
        ICancellableEvent cancellable = event instanceof ICancellableEvent c ? c : null;
        Class<?> argument = event instanceof GenericEvent<?> generic ? generic.getGenericType() : null;
        for (Listener l : list) {
            if ((l.argument == null || l.argument == argument)
                    && (l.receiveCanceled || cancellable == null || !cancellable.isCanceled())) {
                l.call.accept(event);
            }
        }
        return event;
    }

    private synchronized void add(List<Listener> added) {
        Listener[] all = Arrays.copyOf(snapshot.all, snapshot.all.length + added.size());
        int i = snapshot.all.length;
        for (Listener l : added) {
            all[i++] = new Listener(l.type, l.argument, l.priority, l.receiveCanceled, nextOrder++, l.owner, l.call);
        }
        snapshot = new Snapshot(all, new ConcurrentHashMap<>());
    }

    private Listener fromMethod(Class<?> owner, Object instance, Method m, Object key) {
        Class<?>[] params = m.getParameterTypes();
        if (params.length != 1 || !Event.class.isAssignableFrom(params[0])) {
            throw new IllegalArgumentException(name + " 总线：" + owner.getName() + "." + m.getName()
                    + " 要恰好一个参数，类型是事件");
        }
        SubscribeEvent sub = m.getAnnotation(SubscribeEvent.class);
        try {
            return new Listener(params[0], argumentOf(m), sub.priority(), sub.receiveCanceled(), 0, key,
                    bind(owner, instance, m));
        } catch (Throwable t) {
            throw new IllegalStateException(name + " 总线：绑定 " + owner.getName() + "." + m.getName() + " 失败", t);
        }
    }

    // 泛型擦除后，同一事件类的不同参数仍须分开发。
    private static Class<?> argumentOf(Method method) {
        if (!GenericEvent.class.isAssignableFrom(method.getParameterTypes()[0])
                || !(method.getGenericParameterTypes()[0] instanceof ParameterizedType parameter)) {
            return null;
        }
        Type argument = parameter.getActualTypeArguments()[0];
        if (argument instanceof Class<?> type) {
            return type;
        }
        if (argument instanceof ParameterizedType nested && nested.getRawType() instanceof Class<?> raw) {
            return raw;
        }
        if (argument instanceof WildcardType wildcard && wildcard.getLowerBounds().length == 0
                && wildcard.getUpperBounds()[0] == Object.class) {
            return null;
        }
        throw new IllegalArgumentException("无法确定监听的挂载类型：" + method);
    }

    // 绑成直接调用，不走反射；非 public 的类和方法也行
    @SuppressWarnings("unchecked")
    private static Consumer<Event> bind(Class<?> owner, Object instance, Method m) throws Throwable {
        MethodHandles.Lookup lookup = MethodHandles.privateLookupIn(owner, MethodHandles.lookup());
        MethodHandle target = lookup.unreflect(m);
        MethodType erased = MethodType.methodType(void.class, Object.class);
        if (instance == null) {
            CallSite site = LambdaMetafactory.metafactory(lookup, "accept", MethodType.methodType(Consumer.class),
                    erased, target, target.type());
            return (Consumer<Event>) site.getTarget().invoke();
        }
        CallSite site = LambdaMetafactory.metafactory(lookup, "accept", MethodType.methodType(Consumer.class, owner),
                erased, target, MethodType.methodType(void.class, m.getParameterTypes()[0]));
        return (Consumer<Event>) site.getTarget().invoke(instance);
    }

    @SuppressWarnings("unchecked")
    private <T extends Event> Class<T> eventTypeOf(Consumer<T> consumer) {
        if (consumer instanceof Serializable) {
            try {
                Method replace = consumer.getClass().getDeclaredMethod("writeReplace");
                replace.setAccessible(true);
                if (replace.invoke(consumer) instanceof SerializedLambda lambda) {
                    MethodType type = MethodType.fromMethodDescriptorString(lambda.getInstantiatedMethodType(),
                            consumer.getClass().getClassLoader());
                    Class<?> param = type.parameterType(0);
                    if (Event.class.isAssignableFrom(param) && param != Event.class) {
                        return (Class<T>) param;
                    }
                }
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                // 落到下面统一报错
            }
        }
        throw new IllegalArgumentException(name + " 总线：认不出 " + consumer
                + " 收的事件类型，改用 addListener(priority, receiveCanceled, 事件类, consumer)");
    }

    @Override
    public String toString() {
        return "ShimEventBus[" + name + "]";
    }
}
