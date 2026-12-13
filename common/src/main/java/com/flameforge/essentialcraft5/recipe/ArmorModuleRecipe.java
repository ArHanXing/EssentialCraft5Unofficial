package com.flameforge.essentialcraft5.recipe;

import com.flameforge.essentialcraft5.item.module.ArmorModuleItem;
import com.flameforge.essentialcraft5.item.module.ArmorModules;
import com.flameforge.essentialcraft5.item.module.IModularArmor;
import com.flameforge.essentialcraft5.item.module.ModuleType;
import com.flameforge.essentialcraft5.registry.ECModules;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

// 写法照原版染皮甲的 ArmorDyeRecipe。被 general.computer_modules.disabled 停用的模块不出产物：装上去只会白占一格，产物格预览读的是同步过来的服务端配置。
// 特殊配方，配方书里不显示，手册「终端与模块」一章写怎么装；拆模块不走配方，走宅男终端
public class ArmorModuleRecipe extends CustomRecipe {

    public ArmorModuleRecipe(ResourceLocation id, CraftingBookCategory category) {
        super(id, category);
    }

    @Override
    public boolean matches(CraftingContainer container, Level level) {
        Pair pair = find(container);
        return pair != null && ArmorModules.check(pair.armor, pair.module) == ArmorModules.InstallCheck.OK;
    }

    @Override
    public ItemStack assemble(CraftingContainer container, RegistryAccess access) {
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

    private static Pair find(CraftingContainer container) {
        ItemStack armor = ItemStack.EMPTY;
        ItemStack module = ItemStack.EMPTY;
        for (int i = 0; i < container.getContainerSize(); i++) {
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
