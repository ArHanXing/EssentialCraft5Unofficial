package com.flameforge.essentialcraft5.shim.common.capabilities;

public final class CapabilityManager {
    private static final ClassValue<Capability<?>> TYPES = new ClassValue<>() {
        @Override
        protected Capability<?> computeValue(Class<?> type) {
            return new Capability<>(type);
        }
    };

    private CapabilityManager() {
    }

    public static <T> Capability<T> get(CapabilityToken<T> token) {
        return get(token.type());
    }

    @SuppressWarnings("unchecked")
    static <T> Capability<T> get(Class<T> type) {
        return (Capability<T>) TYPES.get(type);
    }
}
