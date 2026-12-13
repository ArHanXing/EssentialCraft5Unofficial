package com.flameforge.essentialcraft5.shim.client.model.generators.loaders;

import com.flameforge.essentialcraft5.shim.client.model.generators.CustomLoaderBuilder;
import com.flameforge.essentialcraft5.shim.client.model.generators.ModelBuilder;
import com.flameforge.essentialcraft5.shim.common.data.ExistingFileHelper;
import net.minecraft.resources.ResourceLocation;

import static com.flameforge.essentialcraft5.shim.common.data.ExistingFileHelper.unsupported;

public final class ObjModelBuilder<T extends ModelBuilder<T>> extends CustomLoaderBuilder<T> {
    public static <T extends ModelBuilder<T>> ObjModelBuilder<T> begin(T parent, ExistingFileHelper files) {
        throw unsupported();
    }

    public ObjModelBuilder<T> modelLocation(ResourceLocation model) {
        throw unsupported();
    }

    public ObjModelBuilder<T> flipV(boolean flip) {
        throw unsupported();
    }

    public ObjModelBuilder<T> overrideMaterialLibrary(ResourceLocation library) {
        throw unsupported();
    }

    private ObjModelBuilder(ResourceLocation loader, T parent, ExistingFileHelper files) {
        super(loader, parent, files, false);
    }
}
