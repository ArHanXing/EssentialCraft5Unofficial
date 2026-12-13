package com.flameforge.essentialcraft5.shim.client.model.generators;

import net.minecraft.resources.ResourceLocation;

import static com.flameforge.essentialcraft5.shim.common.data.ExistingFileHelper.unsupported;

public abstract class ItemModelBuilder extends ModelBuilder<ItemModelBuilder> {
    public OverrideBuilder override() {
        throw unsupported();
    }

    public final class OverrideBuilder {
        public OverrideBuilder predicate(ResourceLocation property, float value) {
            throw unsupported();
        }

        public OverrideBuilder model(ModelFile model) {
            throw unsupported();
        }

        public ItemModelBuilder end() {
            throw unsupported();
        }
    }
}
