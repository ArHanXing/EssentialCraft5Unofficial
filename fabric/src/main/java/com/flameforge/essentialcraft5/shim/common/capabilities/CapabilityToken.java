package com.flameforge.essentialcraft5.shim.common.capabilities;

import java.lang.reflect.ParameterizedType;

public abstract class CapabilityToken<T> {
    @SuppressWarnings("unchecked")
    final Class<T> type() {
        ParameterizedType token = (ParameterizedType) getClass().getGenericSuperclass();
        return (Class<T>) token.getActualTypeArguments()[0];
    }
}
