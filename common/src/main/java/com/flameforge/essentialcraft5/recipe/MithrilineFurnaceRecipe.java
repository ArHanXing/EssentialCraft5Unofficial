package com.flameforge.essentialcraft5.recipe;

import com.flameforge.essentialcraft5.registry.ECMithriline;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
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

// matches 只看是不是这种原料（原作 getRecipeByInput 同样只比原料），数量由熔炉另外判断：
// 数量不够时熔炉告诉玩家「原料不够」，而不是当作没有配方
public class MithrilineFurnaceRecipe implements Recipe<ContainerInput> {

    private final Ingredient input;
    private final int count;
    private final ItemStack result;
    private final double espe;

    public MithrilineFurnaceRecipe(Ingredient input, int count, ItemStack result, double espe) {
        this.input = input;
        this.count = count;
        this.result = result;
        this.espe = espe;
    }

    public Ingredient getInput() {
        return input;
    }

    public int getCount() {
        return count;
    }

    public double getEspe() {
        return espe;
    }

    public ItemStack getResult() {
        return result;
    }

    public boolean matches(Container container, Level level) {
        return container.getContainerSize() > 0 && input.test(container.getItem(0));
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
        return width * height >= 1;
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return result;
    }

    @Override
    public NonNullList<Ingredient> getIngredients() {
        return NonNullList.of(Ingredient.EMPTY, input);
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ECMithriline.MITHRILINE_FURNACE_SERIALIZER.get();
    }

    @Override
    public RecipeType<?> getType() {
        return ECMithriline.MITHRILINE_FURNACE_TYPE.get();
    }

    @Override
    public boolean isSpecial() {
        return true;
    }

    public static class Serializer implements RecipeSerializer<MithrilineFurnaceRecipe> {

        // NaN、无穷、负数写进来，熔炉会永远做不完或一 tick 做无数次
        static final Codec<Double> ESPE = Codec.DOUBLE.validate(espe -> Double.isFinite(espe) && espe >= 0
                ? DataResult.success(espe) : DataResult.error(() -> "espe 必须是非负的有限数，实际 " + espe));

        public static final MapCodec<MithrilineFurnaceRecipe> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Ingredient.CODEC_NONEMPTY.fieldOf("ingredient").forGetter(MithrilineFurnaceRecipe::getInput),
                Codec.intRange(1, 64).optionalFieldOf("count", 1).forGetter(MithrilineFurnaceRecipe::getCount),
                ItemStack.STRICT_CODEC.fieldOf("result").forGetter(MithrilineFurnaceRecipe::getResult),
                ESPE.fieldOf("espe").forGetter(MithrilineFurnaceRecipe::getEspe)
        ).apply(i, MithrilineFurnaceRecipe::new));

        public static final StreamCodec<RegistryFriendlyByteBuf, MithrilineFurnaceRecipe> STREAM_CODEC = StreamCodec.composite(
                Ingredient.CONTENTS_STREAM_CODEC, MithrilineFurnaceRecipe::getInput,
                ByteBufCodecs.VAR_INT, MithrilineFurnaceRecipe::getCount,
                ItemStack.STREAM_CODEC, MithrilineFurnaceRecipe::getResult,
                ByteBufCodecs.DOUBLE, MithrilineFurnaceRecipe::getEspe,
                MithrilineFurnaceRecipe::new);

        @Override
        public MapCodec<MithrilineFurnaceRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, MithrilineFurnaceRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    }
}
