package com.flameforge.essentialcraft5.shim.attachment;

import net.minecraft.nbt.Tag;

import java.util.Objects;
import java.util.function.Supplier;

public record AttachmentType<T>(Supplier<T> factory, IAttachmentSerializer<? extends Tag, T> serializer) {
    public static <T> Builder<T> builder(Supplier<T> factory) {
        return new Builder<>(factory);
    }

    public static final class Builder<T> {
        private final Supplier<T> factory;
        private IAttachmentSerializer<? extends Tag, T> serializer;

        private Builder(Supplier<T> factory) {
            this.factory = Objects.requireNonNull(factory);
        }

        public Builder<T> serialize(IAttachmentSerializer<? extends Tag, T> serializer) {
            this.serializer = Objects.requireNonNull(serializer);
            return this;
        }

        public AttachmentType<T> build() {
            return new AttachmentType<>(factory, serializer);
        }
    }
}
