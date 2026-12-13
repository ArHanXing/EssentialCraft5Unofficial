package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.data.StackData;
import com.flameforge.essentialcraft5.recipe.OreSmeltingRecipe;
import com.flameforge.essentialcraft5.registry.ECMagmatic;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

// 创造栏按配方展开，配方表要客户端收到以后才知道：MagmaticClient 在 RecipesUpdatedEvent 里交给 setKnownRecipes。
// NBT 里存配方 ID，原作存矿辞名。
public class MagmaticAlloyItem extends Item implements CreativeVariants {

    public static final String TAG_RECIPE = "recipe";

    // 只在客户端有，服务端恒为空
    private static volatile List<RecipeHolder<OreSmeltingRecipe>> knownRecipes = List.of();

    public MagmaticAlloyItem(Properties properties) {
        super(properties);
    }

    public static ItemStack create(ResourceLocation recipe, int count) {
        ItemStack stack = new ItemStack(ECMagmatic.MAGMATIC_ALLOY.get(), count);
        StackData.edit(stack, d -> d.putString(TAG_RECIPE, recipe.toString()));
        return stack;
    }

    @Nullable
    public static ResourceLocation recipeId(ItemStack stack) {
        if (!stack.is(ECMagmatic.MAGMATIC_ALLOY.get())) {
            return null;
        }
        CompoundTag tag = StackData.peekOrNull(stack);
        if (tag == null || !tag.contains(TAG_RECIPE, Tag.TAG_STRING)) {
            return null;
        }
        return ResourceLocation.tryParse(tag.getString(TAG_RECIPE));
    }

    @Nullable
    public static OreSmeltingRecipe recipe(Level level, ItemStack stack) {
        RecipeHolder<OreSmeltingRecipe> holder = OreSmeltingRecipe.byId(level.getRecipeManager(), recipeId(stack));
        return holder == null ? null : holder.value();
    }

    // 不缓存的话每 tick 都要新建一个 ResourceLocation 再查表
    public static final class Cache {
        @Nullable
        private RecipeManager seenRecipes;
        private ItemStack seenStack = ItemStack.EMPTY;
        @Nullable
        private Object seenTag;
        @Nullable
        private OreSmeltingRecipe result;

        @Nullable
        public OreSmeltingRecipe get(Level level, ItemStack stack) {
            RecipeManager recipes = level.getRecipeManager();
            if (recipes != seenRecipes || stack != seenStack || StackData.identity(stack) != seenTag) {
                seenRecipes = recipes;
                seenStack = stack;
                seenTag = StackData.identity(stack);
                result = recipe(level, stack);
            }
            return result;
        }
    }

    public static void setKnownRecipes(List<RecipeHolder<OreSmeltingRecipe>> recipes) {
        knownRecipes = List.copyOf(recipes);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        Level level = context.level();
        if (level == null) {
            return;
        }
        OreSmeltingRecipe recipe = recipe(level, stack);
        if (recipe == null) {
            tooltip.add(Component.translatable("tooltip.essentialcraft5.magmatic_alloy.unknown").withStyle(ChatFormatting.RED));
            return;
        }
        ItemStack ore = firstReal(recipe.getOre().getItems());
        if (!ore.isEmpty()) {
            tooltip.add(Component.translatable("tooltip.essentialcraft5.magmatic_alloy.ore", ore.getHoverName()).withStyle(ChatFormatting.GRAY));
        }
        ItemStack product = recipe.product();
        if (!product.isEmpty()) {
            tooltip.add(Component.translatable("tooltip.essentialcraft5.magmatic_alloy.product",
                    OreSmeltingRecipe.PRODUCTS_PER_ALLOY, product.getHoverName()).withStyle(ChatFormatting.GRAY));
        }
    }

    /** 第一个真实物品（空标签在客户端会变成一个叫「Empty Tag」的屏障，跳过） */
    public static ItemStack firstReal(ItemStack[] stacks) {
        for (ItemStack stack : stacks) {
            if (!stack.isEmpty() && !stack.is(Items.BARRIER)) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    @Override
    public List<ItemStack> creativeVariants() {
        List<ItemStack> list = new ArrayList<>();
        for (RecipeHolder<OreSmeltingRecipe> recipe : knownRecipes) {
            if (!firstReal(recipe.value().getOre().getItems()).isEmpty()) {
                list.add(create(recipe.id(), 1));
            }
        }
        return list;
    }
}
