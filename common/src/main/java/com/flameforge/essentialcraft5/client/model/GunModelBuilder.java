package com.flameforge.essentialcraft5.client.model;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.datagen.ECItemModelProvider;
import com.flameforge.essentialcraft5.gun.GunType;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.client.model.generators.CustomLoaderBuilder;
import net.neoforged.neoforge.client.model.generators.ItemModelBuilder;
import net.neoforged.neoforge.client.model.generators.ModelFile;
import net.neoforged.neoforge.common.data.ExistingFileHelper;

// 父模型不能用 item/handheld：它的根是 builtin/generated，原版烘焙时见到这个根就直接走 ItemModelGenerator，自定义 loader 整个被跳过；
// neoforge:item/default-tool 是同一套手持变换、根不是它。只在 datagen 里用到，专用服不会加载本类。
public final class GunModelBuilder extends CustomLoaderBuilder<ItemModelBuilder> {

    public static final ResourceLocation DEFAULT_TOOL = ResourceLocation.fromNamespaceAndPath("neoforge", "item/default-tool");

    private final GunType type;

    private GunModelBuilder(ItemModelBuilder parent, ExistingFileHelper helper, GunType type) {
        super(EssentialCraft5.id(GunModel.LOADER_NAME), parent, helper, false);
        this.type = type;
    }

    public static void gunItem(ECItemModelProvider provider, Item item, GunType type) {
        provider.getBuilder(provider.name(item))
                .parent(new ModelFile.UncheckedModelFile(DEFAULT_TOOL))
                .texture("layer0", provider.modLoc(GunModel.genericTexture(type)))
                .customLoader((parent, helper) -> new GunModelBuilder(parent, helper, type))
                .end();
    }

    @Override
    public JsonObject toJson(JsonObject json) {
        json = super.toJson(json);
        json.addProperty(GunModel.TYPE_KEY, type.id());
        return json;
    }
}
