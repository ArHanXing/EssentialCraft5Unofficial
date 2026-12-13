package com.flameforge.essentialcraft5.shim.common.crafting;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.item.crafting.Ingredient;

public record SizedIngredient(Ingredient ingredient, int count) {
    private static final MapCodec<Integer> AMOUNT = Codec.intRange(1, Integer.MAX_VALUE).optionalFieldOf("count", 1);
    public static final Codec<SizedIngredient> NESTED_CODEC = codec(Ingredient.CODEC_NONEMPTY.fieldOf("ingredient"));
    public static final Codec<SizedIngredient> FLAT_CODEC = codec(MapCodec.assumeMapUnsafe(Ingredient.CODEC_NONEMPTY));

    private static Codec<SizedIngredient> codec(MapCodec<Ingredient> ingredient) {
        return RecordCodecBuilder.create(instance -> instance.group(
                ingredient.forGetter(SizedIngredient::ingredient),
                AMOUNT.forGetter(SizedIngredient::count)
        ).apply(instance, SizedIngredient::new));
    }
}
