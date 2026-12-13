package com.flameforge.essentialcraft5.recipe;

import com.flameforge.essentialcraft5.registry.ECRecipes;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import org.jetbrains.annotations.Nullable;

// 原作换模式、升级过滤器的产物都不带 NBT，魔杖里的 MRU、两个点、记下的方块全丢，过滤器样本全丢。
// 继承原版 ShapedRecipe / ShapelessRecipe，类型仍是 minecraft:crafting、isSpecial() 仍是 false，配方书、研究手册、魔力合成器的反查都照常认
public final class KeepNbtRecipes {

    public static final String NBT_SOURCE = "nbt_source";

    private KeepNbtRecipes() {
    }

    public static ItemStack carryNbt(ItemStack result, CraftingContainer container, Ingredient source) {
        if (result.isEmpty()) {
            return result;
        }
        for (int i = 0; i < container.getContainerSize(); i++) {
            ItemStack stack = container.getItem(i);
            if (stack.isEmpty() || !source.test(stack)) {
                continue;
            }
            CompoundTag tag = stack.getTag();
            if (tag != null && !tag.isEmpty()) {
                CompoundTag merged = tag.copy();
                CompoundTag own = ownTag(result, merged);
                if (own != null) {
                    merged.merge(own);
                }
                result.setTag(merged);
            }
            break;
        }
        return result;
    }

    // 有耐久的物品一 new ItemStack 就带 Damage:0（1.20.1 的构造器和 setTag 都会补），不去掉的话原料的耐久每次都被它清零；
    // 配方 JSON 里写了和默认不一样的值照样以配方为准
    @Nullable
    private static CompoundTag ownTag(ItemStack result, CompoundTag copied) {
        CompoundTag own = result.getTag();
        if (own == null || own.isEmpty()) {
            return null;
        }
        CompoundTag defaults = new ItemStack(result.getItem()).getTag();
        if (defaults == null || defaults.isEmpty()) {
            return own;
        }
        CompoundTag explicit = own.copy();
        for (String key : defaults.getAllKeys()) {
            Tag value = explicit.get(key);
            if (value != null && value.equals(defaults.get(key)) && copied.contains(key)) {
                explicit.remove(key);
            }
        }
        return explicit;
    }

    private static Ingredient readSource(JsonObject json) {
        if (!json.has(NBT_SOURCE)) {
            throw new JsonParseException("保留 NBT 的配方缺少 \"" + NBT_SOURCE + "\"");
        }
        return Ingredient.fromJson(json.get(NBT_SOURCE), false);
    }

    public static class ShapelessKeepNbt extends ShapelessRecipe {

        private final Ingredient nbtSource;

        public ShapelessKeepNbt(ShapelessRecipe base, Ingredient nbtSource) {
            super(base.getId(), base.getGroup(), base.category(), base.getResultItem(RegistryAccess.EMPTY), base.getIngredients());
            this.nbtSource = nbtSource;
        }

        public Ingredient nbtSource() {
            return nbtSource;
        }

        @Override
        public ItemStack assemble(CraftingContainer container, RegistryAccess access) {
            return carryNbt(super.assemble(container, access), container, nbtSource);
        }

        @Override
        public RecipeSerializer<?> getSerializer() {
            return ECRecipes.CRAFTING_SHAPELESS_KEEP_NBT.get();
        }
    }

    public static class ShapelessSerializer implements RecipeSerializer<ShapelessKeepNbt> {

        @Override
        public ShapelessKeepNbt fromJson(ResourceLocation id, JsonObject json) {
            return new ShapelessKeepNbt(RecipeSerializer.SHAPELESS_RECIPE.fromJson(id, json), readSource(json));
        }

        @Override
        public ShapelessKeepNbt fromNetwork(ResourceLocation id, FriendlyByteBuf buf) {
            ShapelessRecipe base = RecipeSerializer.SHAPELESS_RECIPE.fromNetwork(id, buf);
            return new ShapelessKeepNbt(base, Ingredient.fromNetwork(buf));
        }

        @Override
        public void toNetwork(FriendlyByteBuf buf, ShapelessKeepNbt recipe) {
            RecipeSerializer.SHAPELESS_RECIPE.toNetwork(buf, recipe);
            recipe.nbtSource.toNetwork(buf);
        }
    }

    public static class ShapedKeepNbt extends ShapedRecipe {

        private final Ingredient nbtSource;

        public ShapedKeepNbt(ShapedRecipe base, Ingredient nbtSource) {
            super(base.getId(), base.getGroup(), base.category(), base.getWidth(), base.getHeight(), base.getIngredients(),
                    base.getResultItem(RegistryAccess.EMPTY), base.showNotification());
            this.nbtSource = nbtSource;
        }

        public Ingredient nbtSource() {
            return nbtSource;
        }

        @Override
        public ItemStack assemble(CraftingContainer container, RegistryAccess access) {
            return carryNbt(super.assemble(container, access), container, nbtSource);
        }

        @Override
        public RecipeSerializer<?> getSerializer() {
            return ECRecipes.CRAFTING_SHAPED_KEEP_NBT.get();
        }
    }

    public static class ShapedSerializer implements RecipeSerializer<ShapedKeepNbt> {

        @Override
        public ShapedKeepNbt fromJson(ResourceLocation id, JsonObject json) {
            return new ShapedKeepNbt(RecipeSerializer.SHAPED_RECIPE.fromJson(id, json), readSource(json));
        }

        @Override
        public ShapedKeepNbt fromNetwork(ResourceLocation id, FriendlyByteBuf buf) {
            ShapedRecipe base = RecipeSerializer.SHAPED_RECIPE.fromNetwork(id, buf);
            return new ShapedKeepNbt(base, Ingredient.fromNetwork(buf));
        }

        @Override
        public void toNetwork(FriendlyByteBuf buf, ShapedKeepNbt recipe) {
            RecipeSerializer.SHAPED_RECIPE.toNetwork(buf, recipe);
            recipe.nbtSource.toNetwork(buf);
        }
    }
}
