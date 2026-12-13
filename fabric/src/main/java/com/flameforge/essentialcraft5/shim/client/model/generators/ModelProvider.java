package com.flameforge.essentialcraft5.shim.client.model.generators;

import net.minecraft.resources.ResourceLocation;

import static com.flameforge.essentialcraft5.shim.common.data.ExistingFileHelper.unsupported;

public abstract class ModelProvider<T extends ModelBuilder<T>> {
    public ResourceLocation modLoc(String path) {
        throw unsupported();
    }

    public ResourceLocation mcLoc(String path) {
        throw unsupported();
    }

    public T getBuilder(String name) {
        throw unsupported();
    }

    public T withExistingParent(String name, ResourceLocation parent) {
        throw unsupported();
    }

    public ModelFile getExistingFile(ResourceLocation id) {
        throw unsupported();
    }
}
