package com.flameforge.essentialcraft5.shim.client.model.generators;

import net.minecraft.resources.ResourceLocation;

import static com.flameforge.essentialcraft5.shim.common.data.ExistingFileHelper.unsupported;

public abstract class ItemModelProvider extends ModelProvider<ItemModelBuilder> {
    public ItemModelBuilder fenceInventory(String name, ResourceLocation texture) {
        throw unsupported();
    }
}
