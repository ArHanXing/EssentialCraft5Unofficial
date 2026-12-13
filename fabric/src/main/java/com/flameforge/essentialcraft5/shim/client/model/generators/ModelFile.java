package com.flameforge.essentialcraft5.shim.client.model.generators;

import net.minecraft.resources.ResourceLocation;

import static com.flameforge.essentialcraft5.shim.common.data.ExistingFileHelper.unsupported;

public abstract class ModelFile {
    public static final class UncheckedModelFile extends ModelFile {
        public UncheckedModelFile(String name) {
            throw unsupported();
        }

        public UncheckedModelFile(ResourceLocation id) {
            throw unsupported();
        }
    }
}
