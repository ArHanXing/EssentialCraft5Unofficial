package com.flameforge.essentialcraft5.datagen;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.item.BoundGemItem;
import com.flameforge.essentialcraft5.registry.ECItems;
import net.minecraft.data.PackOutput;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.client.model.generators.ItemModelBuilder;
import net.neoforged.neoforge.client.model.generators.ItemModelProvider;
import net.neoforged.neoforge.common.data.ExistingFileHelper;
import net.minecraft.core.registries.BuiltInRegistries;

// 方块物品的模型在 ECBlockStateProvider 里出，这里不出
public class ECItemModelProvider extends ItemModelProvider {

    public ECItemModelProvider(PackOutput output, ExistingFileHelper files) {
        super(output, EssentialCraft5.MODID, files);
    }

    @Override
    protected void registerModels() {
        for (ECItems.Entry entry : ECItems.entries()) {
            entry.spec().model().generate(this, entry.item().get());
        }
    }

    public String name(Item item) {
        return BuiltInRegistries.ITEM.getKey(item).getPath();
    }

    public ResourceLocation tex(String texture) {
        return texture.contains(":") ? ResourceLocation.parse(texture) : modLoc(texture);
    }

    public ItemModelBuilder generated(Item item, String texture) {
        return generated(name(item), texture);
    }

    public ItemModelBuilder generated(String name, String texture) {
        return withExistingParent(name, mcLoc("item/generated")).texture("layer0", tex(texture));
    }

    public ItemModelBuilder handheld(Item item, String texture) {
        return withExistingParent(name(item), mcLoc("item/handheld")).texture("layer0", tex(texture));
    }

    /** 原作 bound_gem 的 active=false/true 两个变体 → 物品属性 essentialcraft5:bound 切换 */
    public void boundGem(Item item) {
        ItemModelBuilder active = generated("bound_gem_active", "item/gem_bound_active");
        generated(item, "item/gem_bound").override().predicate(BoundGemItem.BOUND_PREDICATE, 1F).model(active).end();
    }
}
