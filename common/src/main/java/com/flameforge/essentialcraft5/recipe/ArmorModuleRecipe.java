package com.flameforge.essentialcraft5.recipe;

import com.flameforge.essentialcraft5.item.module.ArmorModuleItem;
import com.flameforge.essentialcraft5.item.module.ArmorModules;
import com.flameforge.essentialcraft5.item.module.IModularArmor;
import com.flameforge.essentialcraft5.item.module.ModuleType;
import com.flameforge.essentialcraft5.registry.ECModules;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

// 写法照原版染皮甲的 ArmorDyeRecipe。被 general.computer_modules.disabled 停用的模块不出产物：装上去只会白占一格，产物格预览读的是同步过来的服务端配置。
public class ArmorModuleRecipe extends CustomRecipe {

    public ArmorModuleRecipe(CraftingBookCategory category) {
        super(category);
    }

    @Override
    public boolean matches(CraftingInput container, Level level) {
        Pair pair = find(container);
        return pair != null && ArmorModules.check(pair.armor, pair.module) == ArmorModules.InstallCheck.OK;
    }

    @Override
    public ItemStack assemble(CraftingInput container, HolderLookup.Provider access) {
        Pair pair = find(container);
        ModuleType type = pair == null ? null : ArmorModules.moduleOf(pair.module);
        return type == null ? ItemStack.EMPTY : ArmorModules.install(pair.armor, type);
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ECModules.ARMOR_MODULE_INSTALL.get();
    }

    private record Pair(ItemStack armor, ItemStack module) {
    }

    private static Pair find(CraftingInput container) {
        ItemStack armor = ItemStack.EMPTY;
        ItemStack module = ItemStack.EMPTY;
        for (int i = 0; i < container.size(); i++) {
            ItemStack stack = container.getItem(i);
            if (stack.isEmpty()) {
                continue;
            }
            if (ArmorModules.moduleOf(stack) != null) {
                if (!module.isEmpty()) {
                    return null;
                }
                module = stack;
            } else if (stack.getItem() instanceof IModularArmor) {
                if (!armor.isEmpty()) {
                    return null;
                }
                armor = stack;
            } else {
                return null;
            }
        }
        return armor.isEmpty() || module.isEmpty() ? null : new Pair(armor, module);
    }
}
