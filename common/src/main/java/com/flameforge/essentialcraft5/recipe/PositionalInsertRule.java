package com.flameforge.essentialcraft5.recipe;

import net.minecraft.core.NonNullList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

// 原作这类机器的原料格对自动化什么都收，漏斗按槽号塞进不该放的位置，配方对不上就卡死；这里按配方表判断每一格要不要这件，五格全空时第一件也能放对位置。
// 好几格都要时只让数量最少的那格收，轮流补，不会全堆进第一格、等其它角吃空了停机；平手先照机器上一次出产物用的配方，再比用这个位置的配方多少，最后槽号小的先。
// 配方实现 SlotTest 时按它判断一格收不收；四角要好几个的照样一件件补到够，材料都能叠到 64。
// automatable 为假的格子漏斗一律不放：同调转移的新旧两件配不配得成对，逐格问不出来，漏斗会把攒了点的胸甲塞进左上格卡住工作台
public final class PositionalInsertRule {

    private PositionalInsertRule() {
    }

    // 配方对某一格的要求比 getIngredients() 里的原料更细时实现，漏斗判断时用它代替原料的 test
    public interface SlotTest {
        // index 和 getIngredients 的下标一致；空格要求照样返回 stack.isEmpty()
        boolean acceptsAt(int index, ItemStack stack);

        // 只许手放的格子返回 false；格子里已经有的东西照样按 acceptsAt 对
        default boolean automatable(int index) {
            return true;
        }
    }

    private static boolean test(Recipe<?> recipe, NonNullList<Ingredient> ingredients, int index, ItemStack stack) {
        if (recipe instanceof SlotTest slots) {
            return slots.acceptsAt(index, stack);
        }
        return ingredients.get(index).test(stack);
    }

    private static boolean testInsert(Recipe<?> recipe, NonNullList<Ingredient> ingredients, int index, ItemStack stack) {
        if (recipe instanceof SlotTest slots && !slots.automatable(index)) {
            return false;
        }
        return test(recipe, ingredients, index, stack);
    }

    public static boolean accepts(List<? extends RecipeHolder<?>> recipes, ItemStack[] grid, int index, ItemStack stack) {
        return accepts(recipes, grid, index, stack, null);
    }

    // holders 的原料按位置排，和 grid 一一对应；lastRecipe 不在 holders 里（数据包删了）时当没有
    public static boolean accepts(List<? extends RecipeHolder<?>> holders, ItemStack[] grid, int index, ItemStack stack,
                                  @Nullable ResourceLocation lastRecipe) {
        List<Recipe<?>> recipes = new ArrayList<>(holders.size());
        Recipe<?> hint = null;
        for (RecipeHolder<?> holder : holders) {
            recipes.add(holder.value());
            if (holder.id().equals(lastRecipe)) {
                hint = holder.value();
            }
        }
        if (stack.isEmpty() || !wants(recipes, grid, index, stack)) {
            return false;
        }
        int count = grid[index].getCount();
        for (int j = 0; j < grid.length; j++) {
            if (j == index) {
                continue;
            }
            int other = grid[j].getCount();
            if (other > count || !wants(recipes, grid, j, stack)) {
                continue;
            }
            if (other < count || prefers(recipes, hint, grid, stack, j, index)) {
                return false;
            }
        }
        return true;
    }

    // 两格都有东西时它们是同种物品，hint 对两格的判断总是一样，实际只影响几个空格之间的取舍
    private static boolean prefers(List<? extends Recipe<?>> recipes, @Nullable Recipe<?> hint, ItemStack[] grid, ItemStack stack,
                                   int j, int index) {
        if (hint != null) {
            boolean hintJ = fitsAt(hint, grid, j, stack);
            boolean hintIndex = fitsAt(hint, grid, index, stack);
            if (hintJ != hintIndex) {
                return hintJ;
            }
        }
        int a = usesAt(recipes, j, stack);
        int b = usesAt(recipes, index, stack);
        return a != b ? a > b : j < index;
    }

    private static int usesAt(List<? extends Recipe<?>> recipes, int index, ItemStack stack) {
        int n = 0;
        for (Recipe<?> recipe : recipes) {
            NonNullList<Ingredient> ingredients = recipe.getIngredients();
            if (index < ingredients.size() && testInsert(recipe, ingredients, index, stack)) {
                n++;
            }
        }
        return n;
    }

    private static boolean wants(List<? extends Recipe<?>> recipes, ItemStack[] grid, int index, ItemStack stack) {
        ItemStack current = grid[index];
        if (!current.isEmpty()) {
            return current.getCount() < current.getMaxStackSize() && ItemStack.isSameItemSameComponents(current, stack);
        }
        for (Recipe<?> recipe : recipes) {
            if (fitsAt(recipe, grid, index, stack)) {
                return true;
            }
        }
        return false;
    }

    private static boolean fitsAt(Recipe<?> recipe, ItemStack[] grid, int index, ItemStack stack) {
        NonNullList<Ingredient> ingredients = recipe.getIngredients();
        if (ingredients.size() != grid.length || !testInsert(recipe, ingredients, index, stack)) {
            return false;
        }
        for (int j = 0; j < grid.length; j++) {
            if (j != index && !grid[j].isEmpty() && !test(recipe, ingredients, j, grid[j])) {
                return false;
            }
        }
        return true;
    }
}
