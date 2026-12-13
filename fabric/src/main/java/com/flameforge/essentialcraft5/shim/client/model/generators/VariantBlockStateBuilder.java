package com.flameforge.essentialcraft5.shim.client.model.generators;

import java.util.function.Function;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

import static com.flameforge.essentialcraft5.shim.common.data.ExistingFileHelper.unsupported;

public final class VariantBlockStateBuilder {
    public VariantBlockStateBuilder forAllStates(Function<BlockState, ConfiguredModel[]> factory) {
        throw unsupported();
    }

    public VariantBlockStateBuilder forAllStatesExcept(Function<BlockState, ConfiguredModel[]> factory, Property<?>... ignored) {
        throw unsupported();
    }
}
