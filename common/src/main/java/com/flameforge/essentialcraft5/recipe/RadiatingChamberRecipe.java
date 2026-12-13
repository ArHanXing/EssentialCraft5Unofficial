package com.flameforge.essentialcraft5.recipe;

import com.flameforge.essentialcraft5.registry.ECRecipes;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

/**
 * 辐射室配方。对应原作 RadiatingChamberRecipe：2 个按位置对应的原料、产物、所需 MRU（其实是进度 tick 数）、
 * 平衡值区间（机器里 MRU 的平衡值要落在 [下限, 上限] 内才能做）、耗能倍率（每 tick 消耗 = 机器基础耗能 × 倍率）。
 * <pre>
 * { "type": "essentialcraft5:radiating_chamber",
 *   "ingredients": [ 上, 下 ]（空位写 null）,
 *   "result": { "id": "..." },
 *   "mru": 1000, "balance_min": 0.0, "balance_max": 2.0, "cost_modifier": 1.0 }
 * </pre>
 * {@link #matches} 只比原料；平衡值由机器用 {@link #acceptsBalance} 另外判断（Recipe 接口拿不到机器的平衡值）。
 */
public class RadiatingChamberRecipe implements Recipe<ContainerInput> {

    public static final int INPUTS = 2;

    private final NonNullList<Ingredient> inputs;
    private final ItemStack result;
    private final int mru;
    private final float balanceMin;
    private final float balanceMax;
    private final float costModifier;

    public RadiatingChamberRecipe(NonNullList<Ingredient> inputs, ItemStack result, int mru,
                                  float balanceA, float balanceB, float costModifier) {
        this.inputs = inputs;
        this.result = result;
        this.mru = mru;
        // 原作构造时就取 min/max，两个平衡点写反也没关系
        this.balanceMin = Math.min(balanceA, balanceB);
        this.balanceMax = Math.max(balanceA, balanceB);
        this.costModifier = costModifier;
    }

    public int getMRU() {
        return mru;
    }

    public float getBalanceMin() {
        return balanceMin;
    }

    public float getBalanceMax() {
        return balanceMax;
    }

    public float getCostModifier() {
        return costModifier;
    }

    public ItemStack getResult() {
        return result;
    }

    public boolean acceptsBalance(float balance) {
        return balance >= balanceMin && balance <= balanceMax;
    }

    public boolean matches(Container container, Level level) {
        if (container.getContainerSize() < INPUTS) {
            return false;
        }
        for (int i = 0; i < INPUTS; i++) {
            if (!inputs.get(i).test(container.getItem(i))) {
                return false;
            }
        }
        return true;
    }

    public ItemStack assemble(Container container, HolderLookup.Provider registries) {
        return result.copy();
    }

    @Override
    public boolean matches(ContainerInput input, Level level) {
        return matches(input.container(), level);
    }

    @Override
    public ItemStack assemble(ContainerInput input, HolderLookup.Provider registries) {
        return assemble(input.container(), registries);
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= INPUTS;
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return result;
    }

    @Override
    public NonNullList<Ingredient> getIngredients() {
        return inputs;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ECRecipes.RADIATING_CHAMBER_SERIALIZER.get();
    }

    @Override
    public RecipeType<?> getType() {
        return ECRecipes.RADIATING_CHAMBER.get();
    }

    @Override
    public boolean isSpecial() {
        return true;
    }

    public static class Serializer implements RecipeSerializer<RadiatingChamberRecipe> {

        public static final MapCodec<RadiatingChamberRecipe> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                RecipeJson.positional(INPUTS).fieldOf("ingredients").forGetter(RadiatingChamberRecipe::getIngredients),
                ItemStack.STRICT_CODEC.fieldOf("result").forGetter(RadiatingChamberRecipe::getResult),
                Codec.INT.fieldOf("mru").forGetter(RadiatingChamberRecipe::getMRU),
                Codec.FLOAT.optionalFieldOf("balance_min", 0F).forGetter(RadiatingChamberRecipe::getBalanceMin),
                Codec.FLOAT.optionalFieldOf("balance_max", 2F).forGetter(RadiatingChamberRecipe::getBalanceMax),
                Codec.FLOAT.optionalFieldOf("cost_modifier", 1F).forGetter(RadiatingChamberRecipe::getCostModifier)
        ).apply(i, RadiatingChamberRecipe::new));

        public static final StreamCodec<RegistryFriendlyByteBuf, RadiatingChamberRecipe> STREAM_CODEC = StreamCodec.composite(
                RecipeJson.INGREDIENTS_STREAM_CODEC, RadiatingChamberRecipe::getIngredients,
                ItemStack.STREAM_CODEC, RadiatingChamberRecipe::getResult,
                ByteBufCodecs.VAR_INT, RadiatingChamberRecipe::getMRU,
                ByteBufCodecs.FLOAT, RadiatingChamberRecipe::getBalanceMin,
                ByteBufCodecs.FLOAT, RadiatingChamberRecipe::getBalanceMax,
                ByteBufCodecs.FLOAT, RadiatingChamberRecipe::getCostModifier,
                RadiatingChamberRecipe::new);

        @Override
        public MapCodec<RadiatingChamberRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, RadiatingChamberRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    }
}
