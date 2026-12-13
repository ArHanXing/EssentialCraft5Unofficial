package com.flameforge.essentialcraft5.shim.core.recipe;

import com.flameforge.essentialcraft5.shim.common.crafting.CraftingHelper;
import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.google.gson.JsonObject;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;

public final class TaggedCrafting<R extends CraftingRecipe> implements RecipeSerializer<R> {
    private final RecipeSerializer<R> base;

    private TaggedCrafting(RecipeSerializer<R> base) {
        this.base = base;
    }

    public static void register() {
        Registry.register(BuiltInRegistries.RECIPE_SERIALIZER,
                new ResourceLocation(ShimLoading.MOD_ID, "crafting_shapeless_nbt"),
                new TaggedCrafting<>(RecipeSerializer.SHAPELESS_RECIPE));
    }

    public static <T extends CraftingRecipe> T withTag(T recipe, JsonObject json) {
        JsonObject result = json.getAsJsonObject("result");
        if (result != null && result.has("nbt")) {
            recipe.getResultItem(RegistryAccess.EMPTY).getOrCreateTag().merge(CraftingHelper.getNBT(result.get("nbt")));
        }
        return recipe;
    }

    @Override
    public R fromJson(ResourceLocation id, JsonObject json) {
        return withTag(base.fromJson(id, json), json);
    }

    @Override
    public R fromNetwork(ResourceLocation id, FriendlyByteBuf buffer) {
        return base.fromNetwork(id, buffer);
    }

    @Override
    public void toNetwork(FriendlyByteBuf buffer, R recipe) {
        base.toNetwork(buffer, recipe);
    }
}
