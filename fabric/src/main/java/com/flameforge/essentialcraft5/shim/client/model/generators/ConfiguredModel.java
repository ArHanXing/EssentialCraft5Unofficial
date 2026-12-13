package com.flameforge.essentialcraft5.shim.client.model.generators;

import static com.flameforge.essentialcraft5.shim.common.data.ExistingFileHelper.unsupported;

public final class ConfiguredModel {
    public static Builder<?> builder() {
        throw unsupported();
    }

    public static final class Builder<T> {
        public Builder<T> modelFile(ModelFile model) {
            throw unsupported();
        }

        public Builder<T> rotationX(int degrees) {
            throw unsupported();
        }

        public Builder<T> rotationY(int degrees) {
            throw unsupported();
        }

        public Builder<T> uvLock(boolean locked) {
            throw unsupported();
        }

        public ConfiguredModel[] build() {
            throw unsupported();
        }

        public T addModel() {
            throw unsupported();
        }
    }
}
