package com.flameforge.essentialcraft5.shim.client.model.generators;

import net.minecraft.resources.ResourceLocation;

import static com.flameforge.essentialcraft5.shim.common.data.ExistingFileHelper.unsupported;

public abstract class BlockModelProvider extends ModelProvider<BlockModelBuilder> {
    public BlockModelBuilder cubeAll(String name, ResourceLocation texture) {
        throw unsupported();
    }

    public BlockModelBuilder cubeTop(String name, ResourceLocation side, ResourceLocation top) {
        throw unsupported();
    }

    public BlockModelBuilder cubeBottomTop(String name, ResourceLocation side, ResourceLocation bottom, ResourceLocation top) {
        throw unsupported();
    }

    public BlockModelBuilder cross(String name, ResourceLocation texture) {
        throw unsupported();
    }

    public BlockModelBuilder slab(String name, ResourceLocation side, ResourceLocation bottom, ResourceLocation top) {
        throw unsupported();
    }

    public BlockModelBuilder orientable(String name, ResourceLocation side, ResourceLocation front, ResourceLocation top) {
        throw unsupported();
    }

    public BlockModelBuilder orientableWithBottom(String name, ResourceLocation side, ResourceLocation front,
                                                  ResourceLocation bottom, ResourceLocation top) {
        throw unsupported();
    }
}
