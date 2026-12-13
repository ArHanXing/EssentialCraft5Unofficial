package com.flameforge.essentialcraft5.recipe;

import com.flameforge.essentialcraft5.data.StackData;
import com.flameforge.essentialcraft5.menu.GhostSlots;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

// 修原作的：原料不满 9 格时下标越界、服务端抛异常；配方按行、框架按列又没转置，不对称的配方摆反；每格随机挑原料；每次点击扫全部配方。
// 每种产物的配方按 ID 排序（配方表的遍历顺序不固定）；按 RecipeManager 弱引用缓存，恶意客户端连点也不会每次扫全表
public final class CraftingRecipeIndex {

    private static final Map<RecipeManager, Map<Item, List<RecipeHolder<CraftingRecipe>>>> INDEX = Collections.synchronizedMap(new WeakHashMap<>());

    private CraftingRecipeIndex() {
    }

    // 产物本身带数据的配方要求数据组件也一样
    public static List<CraftingRecipe> recipesFor(Level level, ItemStack product) {
        return holdersFor(level, product).stream().map(RecipeHolder::value).toList();
    }

    public static List<RecipeHolder<CraftingRecipe>> holdersFor(Level level, ItemStack product) {
        if (product.isEmpty()) {
            return List.of();
        }
        RegistryAccess access = level.registryAccess();
        List<RecipeHolder<CraftingRecipe>> all = index(level.getRecipeManager(), access).getOrDefault(product.getItem(), List.of());
        List<RecipeHolder<CraftingRecipe>> out = new ArrayList<>(all.size());
        for (RecipeHolder<CraftingRecipe> holder : all) {
            ItemStack result = holder.value().getResultItem(access);
            if (!StackData.hasAny(result) || ItemStack.isSameItemSameComponents(result, product)) {
                out.add(holder);
            }
        }
        return out;
    }

    @Nullable
    public static Choice next(Level level, ItemStack product, @Nullable ResourceLocation current) {
        List<RecipeHolder<CraftingRecipe>> recipes = holdersFor(level, product);
        if (recipes.isEmpty()) {
            return null;
        }
        int start = 0;
        for (int i = 0; i < recipes.size(); i++) {
            if (recipes.get(i).id().equals(current)) {
                start = i + 1;
                break;
            }
        }
        for (int n = 0; n < recipes.size(); n++) {
            RecipeHolder<CraftingRecipe> holder = recipes.get((start + n) % recipes.size());
            ItemStack[] samples = layout(holder.value());
            if (samples == null) {
                continue;
            }
            try {
                if (holder.value().matches(new CrafterGrid(samples).asCraftInput(), level)) {
                    return new Choice(holder.id(), holder.value(), samples);
                }
            } catch (RuntimeException ignored) {
                // 别的模组的配方在这种摆法上抛异常：跳过这条
            }
        }
        return null;
    }

    public record Choice(ResourceLocation id, CraftingRecipe recipe, ItemStack[] samples) {
    }

    // 每格取可选物品里的第一个，结果是确定的；原作随机挑
    @Nullable
    public static ItemStack[] layout(CraftingRecipe recipe) {
        NonNullList<Ingredient> ingredients = recipe.getIngredients();
        ItemStack[] samples = CraftingPattern.emptySamples();
        if (recipe instanceof ShapedRecipe shaped) {
            int width = shaped.getWidth();
            int height = shaped.getHeight();
            if (width < 1 || height < 1 || width > CrafterGrid.WIDTH || height > CrafterGrid.HEIGHT || ingredients.size() != width * height) {
                return null;
            }
            for (int row = 0; row < height; row++) {
                for (int col = 0; col < width; col++) {
                    Ingredient ingredient = ingredients.get(col + row * width);
                    if (ingredient.isEmpty()) {
                        continue;
                    }
                    ItemStack sample = firstItem(ingredient);
                    if (sample.isEmpty()) {
                        return null;
                    }
                    samples[col + row * CrafterGrid.WIDTH] = sample;
                }
            }
            return samples;
        }
        List<Ingredient> nonEmpty = new ArrayList<>();
        for (Ingredient ingredient : ingredients) {
            if (!ingredient.isEmpty()) {
                nonEmpty.add(ingredient);
            }
        }
        if (nonEmpty.isEmpty() || nonEmpty.size() > CrafterGrid.SIZE) {
            return null;
        }
        for (int i = 0; i < nonEmpty.size(); i++) {
            ItemStack sample = firstItem(nonEmpty.get(i));
            if (sample.isEmpty()) {
                return null;
            }
            samples[i] = sample;
        }
        return samples;
    }

    private static ItemStack firstItem(Ingredient ingredient) {
        for (ItemStack option : ingredient.getItems()) {
            if (!option.isEmpty()) {
                return GhostSlots.sampleOf(option);
            }
        }
        return ItemStack.EMPTY;
    }

    private static Map<Item, List<RecipeHolder<CraftingRecipe>>> index(RecipeManager manager, RegistryAccess access) {
        Map<Item, List<RecipeHolder<CraftingRecipe>>> cached = INDEX.get(manager);
        if (cached != null) {
            return cached;
        }
        Map<Item, List<RecipeHolder<CraftingRecipe>>> built = new HashMap<>();
        for (RecipeHolder<CraftingRecipe> holder : manager.getAllRecipesFor(RecipeType.CRAFTING)) {
            CraftingRecipe recipe = holder.value();
            try {
                if (recipe.isSpecial() || recipe.isIncomplete()) {
                    continue;
                }
                ItemStack result = recipe.getResultItem(access);
                if (result == null || result.isEmpty()) {
                    continue;
                }
                built.computeIfAbsent(result.getItem(), item -> new ArrayList<>()).add(holder);
            } catch (RuntimeException ignored) {
                // 别的模组的配方取产物时抛异常：不进索引
            }
        }
        Comparator<RecipeHolder<CraftingRecipe>> byId = Comparator.comparing(holder -> holder.id().toString());
        built.replaceAll((item, list) -> {
            list.sort(byId);
            return List.copyOf(list);
        });
        Map<Item, List<RecipeHolder<CraftingRecipe>>> frozen = Map.copyOf(built);
        INDEX.put(manager, frozen);
        return frozen;
    }
}
