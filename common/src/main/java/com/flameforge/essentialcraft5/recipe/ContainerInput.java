package com.flameforge.essentialcraft5.recipe;

import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeInput;

// 第 i 格就是容器第 i 格，按位置对应的原料靠这个；配方类自己的 matches(Container, Level) 照旧能直接拿容器调
public record ContainerInput(Container container) implements RecipeInput {

    public static ContainerInput of(Container container) {
        return new ContainerInput(container);
    }

    @Override
    public ItemStack getItem(int index) {
        return container.getItem(index);
    }

    @Override
    public int size() {
        return container.getContainerSize();
    }
}
