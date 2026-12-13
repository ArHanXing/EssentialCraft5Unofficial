package com.flameforge.essentialcraft5.datagen;

import com.flameforge.essentialcraft5.shim.client.model.generators.ItemModelBuilder;
import com.flameforge.essentialcraft5.shim.client.model.generators.ItemModelProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

import static com.flameforge.essentialcraft5.shim.common.data.ExistingFileHelper.unsupported;

public abstract class ECItemModelProvider extends ItemModelProvider {
    public String name(Item item) {
        throw unsupported();
    }

    public ResourceLocation tex(String texture) {
        throw unsupported();
    }

    public ItemModelBuilder generated(Item item, String texture) {
        throw unsupported();
    }

    public ItemModelBuilder generated(String name, String texture) {
        throw unsupported();
    }

    public ItemModelBuilder handheld(Item item, String texture) {
        throw unsupported();
    }

    public void boundGem(Item item) {
        throw unsupported();
    }
}
