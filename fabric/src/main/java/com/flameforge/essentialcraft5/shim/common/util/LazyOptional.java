package com.flameforge.essentialcraft5.shim.common.util;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

public final class LazyOptional<T> {
    private static final LazyOptional<?> EMPTY = new LazyOptional<>(null);
    private volatile boolean valid;
    private Supplier<? extends T> supplier;
    private T value;
    private List<Consumer<LazyOptional<T>>> listeners;

    private LazyOptional(Supplier<? extends T> supplier) {
        this.supplier = supplier;
        valid = supplier != null;
    }

    public static <T> LazyOptional<T> of(Supplier<? extends T> supplier) {
        return new LazyOptional<>(Objects.requireNonNull(supplier));
    }

    public static <T> LazyOptional<T> empty() {
        return EMPTY.cast();
    }

    @SuppressWarnings("unchecked")
    public <U> LazyOptional<U> cast() {
        return (LazyOptional<U>) this;
    }

    public boolean isPresent() {
        return valid;
    }

    private synchronized T get() {
        if (!valid) {
            return null;
        }
        if (supplier != null) {
            value = Objects.requireNonNull(supplier.get());
            supplier = null;
        }
        return value;
    }

    public Optional<T> resolve() {
        return Optional.ofNullable(get());
    }

    public <U> Optional<U> map(Function<? super T, ? extends U> mapper) {
        return resolve().map(mapper);
    }

    public void ifPresent(Consumer<? super T> action) {
        T instance = get();
        if (instance != null) {
            action.accept(instance);
        }
    }

    public T orElse(T fallback) {
        T instance = get();
        return instance == null ? fallback : instance;
    }

    public <X extends Throwable> T orElseThrow(Supplier<? extends X> failure) throws X {
        T instance = get();
        if (instance == null) {
            throw failure.get();
        }
        return instance;
    }

    public void addListener(Consumer<LazyOptional<T>> listener) {
        synchronized (this) {
            if (valid) {
                if (listeners == null) {
                    listeners = new ArrayList<>();
                }
                listeners.add(listener);
                return;
            }
        }
        listener.accept(this);
    }

    public void invalidate() {
        List<Consumer<LazyOptional<T>>> notify;
        synchronized (this) {
            if (!valid) {
                return;
            }
            valid = false;
            value = null;
            supplier = null;
            notify = listeners;
            listeners = null;
        }
        if (notify != null) {
            notify.forEach(listener -> listener.accept(this));
        }
    }
}
