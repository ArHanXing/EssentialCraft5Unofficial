package com.flameforge.essentialcraft5.shim.client.model.generators;

import com.flameforge.essentialcraft5.shim.common.data.ExistingFileHelper;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;

import static com.flameforge.essentialcraft5.shim.common.data.ExistingFileHelper.unsupported;

public abstract class CustomLoaderBuilder<T extends ModelBuilder<T>> {
    protected CustomLoaderBuilder(ResourceLocation loader, T parent, ExistingFileHelper files, boolean allowInlineElements) {
        throw unsupported();
    }

    public CustomLoaderBuilder<T> visibility(String part, boolean show) {
        throw unsupported();
    }

    public T end() {
        throw unsupported();
    }

    public JsonObject toJson(JsonObject json) {
        throw unsupported();
    }
}
