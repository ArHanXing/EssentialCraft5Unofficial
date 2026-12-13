package com.flameforge.essentialcraft5.recipe;

import com.flameforge.essentialcraft5.data.StackData;
import com.flameforge.essentialcraft5.registry.ECRecipes;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

// 普通的魔力工作台配方产物是固定的一份新物品，带不走 NBT，创世神之杖升格用这个。
// 中心那件已经带着 set_nbt 全部的键和值时不匹配，漏斗也不往中心格塞：只按原料判断的话升过的魔杖照样被送进去，配方不开工也不扣它，工作台就卡住了
public class MagicianTableKeepNbtRecipe extends MagicianTableRecipe implements PositionalInsertRule.SlotTest {

    private final CompoundTag setNbt;

    public MagicianTableKeepNbtRecipe(NonNullList<Ingredient> inputs, ItemStack display, int mru, CompoundTag setNbt) {
        super(inputs, applied(display, setNbt), mru);
        this.setNbt = setNbt.copy();
    }

    public CompoundTag setNbt() {
        return setNbt.copy();
    }

    public static ItemStack applied(ItemStack stack, CompoundTag tag) {
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack out = stack.copyWithCount(1);
        StackData.edit(out, data -> data.merge(tag.copy()));
        return out;
    }

    public boolean alreadyApplied(ItemStack center) {
        CompoundTag tag = StackData.peekOrNull(center);
        if (tag == null || setNbt.isEmpty()) {
            return false;
        }
        for (String key : setNbt.getAllKeys()) {
            if (!sameValue(setNbt.get(key), tag.get(key))) {
                return false;
            }
        }
        return true;
    }

    private static boolean sameValue(@Nullable Tag want, @Nullable Tag have) {
        if (want == null || have == null) {
            return false;
        }
        if (want instanceof NumericTag a && have instanceof NumericTag b) {
            return a.getAsNumber().doubleValue() == b.getAsNumber().doubleValue();
        }
        return want.equals(have);
    }

    @Override
    public boolean acceptsAt(int index, ItemStack stack) {
        if (index < 0 || index >= getIngredients().size() || !getIngredients().get(index).test(stack)) {
            return false;
        }
        return index != 0 || stack.isEmpty() || !alreadyApplied(stack);
    }

    @Override
    public boolean matches(Container container, Level level) {
        return super.matches(container, level) && !container.getItem(0).isEmpty() && !alreadyApplied(container.getItem(0));
    }

    @Override
    public ItemStack assemble(Container container, HolderLookup.Provider registries) {
        ItemStack center = container.getItem(0);
        if (center.isEmpty() || alreadyApplied(center)) {
            return ItemStack.EMPTY;
        }
        return applied(center, setNbt);
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ECRecipes.MAGICIAN_TABLE_KEEP_NBT_SERIALIZER.get();
    }

    public static class Serializer implements RecipeSerializer<MagicianTableKeepNbtRecipe> {

        private static final Codec<CompoundTag> SET_NBT = TagParser.LENIENT_CODEC.validate(
                tag -> tag.isEmpty() ? DataResult.error(() -> "set_nbt 不能为空") : DataResult.success(tag));

        public static final MapCodec<MagicianTableKeepNbtRecipe> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                RecipeJson.positional(INPUTS).fieldOf("ingredients").forGetter(MagicianTableRecipe::getIngredients),
                ItemStack.STRICT_CODEC.fieldOf("result").forGetter(MagicianTableRecipe::getResult),
                Codec.INT.fieldOf("mru").forGetter(MagicianTableRecipe::getMRU),
                SET_NBT.fieldOf("set_nbt").forGetter(MagicianTableKeepNbtRecipe::setNbt)
        ).apply(i, MagicianTableKeepNbtRecipe::new));

        public static final StreamCodec<RegistryFriendlyByteBuf, MagicianTableKeepNbtRecipe> STREAM_CODEC = StreamCodec.composite(
                RecipeJson.INGREDIENTS_STREAM_CODEC, MagicianTableRecipe::getIngredients,
                ItemStack.STREAM_CODEC, MagicianTableRecipe::getResult,
                ByteBufCodecs.VAR_INT, MagicianTableRecipe::getMRU,
                ByteBufCodecs.COMPOUND_TAG, MagicianTableKeepNbtRecipe::setNbt,
                MagicianTableKeepNbtRecipe::new);

        @Override
        public MapCodec<MagicianTableKeepNbtRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, MagicianTableKeepNbtRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    }
}
