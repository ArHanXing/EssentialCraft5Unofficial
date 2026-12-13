package com.flameforge.essentialcraft5.recipe;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

import java.util.List;

// 原作机器配方的原料按位置对应（魔术师台 5 格、辐射室 2 格），空位写 JSON null，表示这一格必须空着（Ingredient.EMPTY.test 只认空物品）
public final class RecipeJson {

    private RecipeJson() {
    }

    public static final Codec<Ingredient> OPTIONAL_INGREDIENT = new Codec<>() {
        @Override
        public <T> DataResult<Pair<Ingredient, T>> decode(DynamicOps<T> ops, T input) {
            // JsonOps 读数组时把 JsonNull 换成了 Java 的 null
            if (input == null || input.equals(ops.empty())) {
                return DataResult.success(Pair.of(Ingredient.EMPTY, input));
            }
            return Ingredient.CODEC.decode(ops, input);
        }

        @Override
        public <T> DataResult<T> encode(Ingredient input, DynamicOps<T> ops, T prefix) {
            return input.isEmpty() ? DataResult.success(ops.empty()) : Ingredient.CODEC.encode(input, ops, prefix);
        }
    };

    public static Codec<NonNullList<Ingredient>> positional(int size) {
        return OPTIONAL_INGREDIENT.listOf().comapFlatMap(list -> {
            if (list.size() > size) {
                return DataResult.error(() -> "最多 " + size + " 个原料，实际 " + list.size());
            }
            NonNullList<Ingredient> out = NonNullList.withSize(size, Ingredient.EMPTY);
            for (int i = 0; i < list.size(); i++) {
                out.set(i, list.get(i));
            }
            return DataResult.success(out);
        }, List::copyOf);
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, NonNullList<Ingredient>> INGREDIENTS_STREAM_CODEC = StreamCodec.of(
            RecipeJson::writeIngredients, RecipeJson::readIngredients);

    public static void writeIngredients(RegistryFriendlyByteBuf buf, NonNullList<Ingredient> ingredients) {
        buf.writeVarInt(ingredients.size());
        ingredients.forEach(ingredient -> Ingredient.CONTENTS_STREAM_CODEC.encode(buf, ingredient));
    }

    public static NonNullList<Ingredient> readIngredients(RegistryFriendlyByteBuf buf) {
        int size = buf.readVarInt();
        NonNullList<Ingredient> list = NonNullList.withSize(size, Ingredient.EMPTY);
        for (int i = 0; i < size; i++) {
            list.set(i, Ingredient.CONTENTS_STREAM_CODEC.decode(buf));
        }
        return list;
    }

    public static JsonArray writePositional(NonNullList<Ingredient> ingredients) {
        return positional(ingredients.size()).encodeStart(JsonOps.INSTANCE, ingredients).getOrThrow().getAsJsonArray();
    }

    public static JsonObject writeResult(ItemStack stack) {
        JsonElement json = ItemStack.STRICT_CODEC.encodeStart(JsonOps.INSTANCE, stack).getOrThrow();
        return json.getAsJsonObject();
    }
}
