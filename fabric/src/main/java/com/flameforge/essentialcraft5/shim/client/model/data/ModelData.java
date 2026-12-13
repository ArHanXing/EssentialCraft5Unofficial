package com.flameforge.essentialcraft5.shim.client.model.data;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

public final class ModelData {
    public static final ModelData EMPTY = new ModelData(Map.of());

    private final Map<ModelProperty<?>, Object> values;

    private ModelData(Map<ModelProperty<?>, Object> values) {
        this.values = values;
    }

    @SuppressWarnings("unchecked")
    public <T> T get(ModelProperty<T> property) {
        return (T) values.get(property);
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private final Map<ModelProperty<?>, Object> values = new HashMap<>();

        public <T> Builder with(ModelProperty<T> property, T value) {
            values.put(Objects.requireNonNull(property), Objects.requireNonNull(value));
            return this;
        }

        public ModelData build() {
            return values.isEmpty() ? EMPTY : new ModelData(Map.copyOf(values));
        }
    }
}
