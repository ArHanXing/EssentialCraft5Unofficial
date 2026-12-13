package com.flameforge.essentialcraft5.recipe;

import com.flameforge.essentialcraft5.item.BuilderMode;
import com.flameforge.essentialcraft5.item.BuilderModuleItem;
import com.flameforge.essentialcraft5.item.BuilderModules;
import com.flameforge.essentialcraft5.registry.ECBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

// 写法照 ArmorModuleRecipe。原料照常各扣一件，模块装进 NBT 后只存在这一份；魔力合成器没装框架时按配方表匹配，也能装。
// 特殊配方，配方书、合成框架的反查都不列它，模块物品的提示写怎么装；拆不走配方，走魔杖的操作包
public class BuilderModuleRecipe extends CustomRecipe {

    public BuilderModuleRecipe(CraftingBookCategory category) {
        super(category);
    }

    @Override
    public boolean matches(CraftingInput container, Level level) {
        Pair pair = find(container);
        return pair != null && BuilderModules.check(pair.wand, pair.kind) == BuilderModules.Check.OK;
    }

    @Override
    public ItemStack assemble(CraftingInput container, HolderLookup.Provider access) {
        Pair pair = find(container);
        return pair == null ? ItemStack.EMPTY : BuilderModules.install(pair.wand, pair.kind);
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ECBuilder.BUILDER_MODULE_INSTALL.get();
    }

    private record Pair(ItemStack wand, BuilderModules.Kind kind) {
    }

    private static Pair find(CraftingInput container) {
        ItemStack wand = ItemStack.EMPTY;
        BuilderModules.Kind kind = null;
        for (int i = 0; i < container.size(); i++) {
            ItemStack stack = container.getItem(i);
            if (stack.isEmpty()) {
                continue;
            }
            BuilderModules.Kind found = BuilderModuleItem.kindOf(stack);
            if (found != null) {
                if (kind != null) {
                    return null;
                }
                kind = found;
            } else if (BuilderMode.of(stack) != null) {
                if (!wand.isEmpty()) {
                    return null;
                }
                wand = stack;
            } else {
                return null;
            }
        }
        return wand.isEmpty() || kind == null ? null : new Pair(wand, kind);
    }
}
