package com.flameforge.essentialcraft5.recipe;

import com.flameforge.essentialcraft5.registry.ECRecipes;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;

// 原作换模式、升级过滤器的产物都不带 NBT，魔杖里的 MRU、两个点、记下的方块全丢，过滤器样本全丢。
// 继承原版 ShapedRecipe / ShapelessRecipe，类型仍是 minecraft:crafting、isSpecial() 仍是 false，配方书、研究手册、魔力合成器的反查都照常认
public final class KeepNbtRecipes {

    public static final String NBT_SOURCE = "nbt_source";

    private KeepNbtRecipes() {
    }

    // 物品自带的默认值不在组件改动里，所以有耐久的产物不会把原料的耐久清零
    public static ItemStack carryNbt(ItemStack result, RecipeInput input, Ingredient source) {
        if (result.isEmpty()) {
            return result;
        }
        for (int i = 0; i < input.size(); i++) {
            ItemStack stack = input.getItem(i);
            if (stack.isEmpty() || !source.test(stack)) {
                continue;
            }
            DataComponentPatch copied = stack.getComponentsPatch();
            if (!copied.isEmpty()) {
                DataComponentPatch own = result.getComponentsPatch();
                CustomData ownData = result.get(DataComponents.CUSTOM_DATA);
                CustomData copiedData = stack.get(DataComponents.CUSTOM_DATA);
                result.applyComponents(copied);
                result.applyComponents(own);
                if (ownData != null && copiedData != null) {
                    CompoundTag merged = copiedData.copyTag();
                    merged.merge(ownData.copyTag());
                    result.set(DataComponents.CUSTOM_DATA, CustomData.of(merged));
                }
            }
            break;
        }
        return result;
    }

    public static class ShapelessKeepNbt extends ShapelessRecipe {

        private final Ingredient nbtSource;

        public ShapelessKeepNbt(ShapelessRecipe base, Ingredient nbtSource) {
            super(base.getGroup(), base.category(), base.getResultItem(null), base.getIngredients());
            this.nbtSource = nbtSource;
        }

        public Ingredient nbtSource() {
            return nbtSource;
        }

        @Override
        public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
            return carryNbt(super.assemble(input, registries), input, nbtSource);
        }

        @Override
        public RecipeSerializer<?> getSerializer() {
            return ECRecipes.CRAFTING_SHAPELESS_KEEP_NBT.get();
        }
    }

    public static class ShapelessSerializer implements RecipeSerializer<ShapelessKeepNbt> {

        public static final MapCodec<ShapelessKeepNbt> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                RecipeSerializer.SHAPELESS_RECIPE.codec().forGetter(recipe -> recipe),
                Ingredient.CODEC_NONEMPTY.fieldOf(NBT_SOURCE).forGetter(ShapelessKeepNbt::nbtSource)
        ).apply(i, ShapelessKeepNbt::new));

        public static final StreamCodec<RegistryFriendlyByteBuf, ShapelessKeepNbt> STREAM_CODEC = StreamCodec.composite(
                RecipeSerializer.SHAPELESS_RECIPE.streamCodec(), recipe -> recipe,
                Ingredient.CONTENTS_STREAM_CODEC, ShapelessKeepNbt::nbtSource,
                ShapelessKeepNbt::new);

        @Override
        public MapCodec<ShapelessKeepNbt> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, ShapelessKeepNbt> streamCodec() {
            return STREAM_CODEC;
        }
    }

    public static class ShapedKeepNbt extends ShapedRecipe {

        private final Ingredient nbtSource;

        public ShapedKeepNbt(ShapedRecipe base, Ingredient nbtSource) {
            super(base.getGroup(), base.category(), base.pattern, base.getResultItem(null), base.showNotification());
            this.nbtSource = nbtSource;
        }

        public Ingredient nbtSource() {
            return nbtSource;
        }

        @Override
        public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
            return carryNbt(super.assemble(input, registries), input, nbtSource);
        }

        @Override
        public RecipeSerializer<?> getSerializer() {
            return ECRecipes.CRAFTING_SHAPED_KEEP_NBT.get();
        }
    }

    public static class ShapedSerializer implements RecipeSerializer<ShapedKeepNbt> {

        public static final MapCodec<ShapedKeepNbt> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                RecipeSerializer.SHAPED_RECIPE.codec().forGetter(recipe -> recipe),
                Ingredient.CODEC_NONEMPTY.fieldOf(NBT_SOURCE).forGetter(ShapedKeepNbt::nbtSource)
        ).apply(i, ShapedKeepNbt::new));

        public static final StreamCodec<RegistryFriendlyByteBuf, ShapedKeepNbt> STREAM_CODEC = StreamCodec.composite(
                RecipeSerializer.SHAPED_RECIPE.streamCodec(), recipe -> recipe,
                Ingredient.CONTENTS_STREAM_CODEC, ShapedKeepNbt::nbtSource,
                ShapedKeepNbt::new);

        @Override
        public MapCodec<ShapedKeepNbt> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, ShapedKeepNbt> streamCodec() {
            return STREAM_CODEC;
        }
    }
}
