package com.flameforge.essentialcraft5.client.model;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.datagen.ECItemModelProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.client.model.generators.CustomLoaderBuilder;
import net.neoforged.neoforge.client.model.generators.ItemModelBuilder;
import net.neoforged.neoforge.client.model.generators.ModelFile;
import net.neoforged.neoforge.common.data.ExistingFileHelper;

// 父模型用 neoforge:item/default-tool，不能用 item/handheld：它的根是 builtin/generated，
// 原版见到这个根直接走 ItemModelGenerator，自定义 loader 整个被跳过。只在 datagen 里用到，专用服不会加载本类。
public final class ForgedSwordModelBuilder extends CustomLoaderBuilder<ItemModelBuilder> {

    public static final ResourceLocation DEFAULT_TOOL = ResourceLocation.fromNamespaceAndPath("neoforge", "item/default-tool");

    private ForgedSwordModelBuilder(ItemModelBuilder parent, ExistingFileHelper helper) {
        super(EssentialCraft5.id(ForgedSwordModel.LOADER_NAME), parent, helper, false);
    }

    public static void swordItem(ECItemModelProvider provider, Item item) {
        provider.getBuilder(provider.name(item))
                .parent(new ModelFile.UncheckedModelFile(DEFAULT_TOOL))
                .texture("layer0", provider.modLoc(ForgedSwordModel.WHOLE_SWORD))
                .customLoader(ForgedSwordModelBuilder::new)
                .end();
    }
}
