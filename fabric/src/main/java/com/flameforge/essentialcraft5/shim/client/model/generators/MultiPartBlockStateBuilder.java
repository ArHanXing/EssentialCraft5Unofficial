package com.flameforge.essentialcraft5.shim.client.model.generators;

import net.minecraft.world.level.block.state.properties.Property;

import static com.flameforge.essentialcraft5.shim.common.data.ExistingFileHelper.unsupported;

public final class MultiPartBlockStateBuilder {
    public ConfiguredModel.Builder<PartBuilder> part() {
        throw unsupported();
    }

    public final class PartBuilder {
        @SafeVarargs
        public final <T extends Comparable<T>> PartBuilder condition(Property<T> property, T... values) {
            throw unsupported();
        }

        public MultiPartBlockStateBuilder end() {
            throw unsupported();
        }
    }
}
