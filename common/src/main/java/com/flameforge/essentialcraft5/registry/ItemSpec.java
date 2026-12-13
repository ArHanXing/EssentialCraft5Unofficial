package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.datagen.ECItemModelProvider;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

// lambda 只在 datagen 时执行；方块物品不走这里，归 BlockSpec 管
public final class ItemSpec {

    @FunctionalInterface
    public interface ModelGen {
        void generate(ECItemModelProvider provider, Item item);
    }

    final ModelGen model;
    final List<TagKey<Item>> tags = new ArrayList<>();
    boolean creativeTab = true;
    boolean decoration = false;

    private ItemSpec(ModelGen model) {
        this.model = model;
    }

    public static ItemSpec of(ModelGen model) {
        return new ItemSpec(model);
    }

    public static ItemSpec generated(String texture) {
        return new ItemSpec((provider, item) -> provider.generated(item, texture));
    }

    public static ItemSpec handheld(String texture) {
        return new ItemSpec((provider, item) -> provider.handheld(item, texture));
    }

    @SafeVarargs
    public final ItemSpec tags(TagKey<Item>... tags) {
        Collections.addAll(this.tags, tags);
        return this;
    }

    public ItemSpec hidden() {
        this.creativeTab = false;
        return this;
    }

    public boolean inCreativeTab() {
        return creativeTab;
    }

    public ItemSpec decoration() {
        this.decoration = true;
        return this;
    }

    public boolean isDecoration() {
        return decoration;
    }

    public ModelGen model() {
        return model;
    }

    public List<TagKey<Item>> tagList() {
        return tags;
    }
}
