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
import org.jetbrains.annotations.Nullable;

/**
 * 魔术师台配方。对应原作 MagicianTableRecipe：5 个按位置对应的原料（中心 + 四角，空位必须空着）、产物、所需 MRU。
 * <p>
 * 「所需 MRU」在原作里其实是进度：每 tick 进度 +速度系数、同时消耗 MRU，进度满了出产物。
 * 配方原来写死在 RecipesCore 里，这里改成数据包 JSON（type = essentialcraft5:magician_table），
 * 由 datagen 生成，整合包作者可以用数据包或 KubeJS 增删。
 * <pre>
 * { "type": "essentialcraft5:magician_table",
 *   "ingredients": [ 中心, 左上, 右上, 左下, 右下 ]（空位写 null）,
 *   "result": { "id": "...", "count": 1 },
 *   "mru": 1000 }
 * </pre>
 * 容器第 i 格对应第 i 个原料（机器把输入槽按这个顺序包成 Container，查配方时套一层 {@link ContainerInput}）。
 * <p>
 * 同一个配方类型下还有同调的升阶、转移配方（{@link AttunementAscensionRecipe}、{@link AttunementTransferRecipe}，
 * 继承这个类、用自己的序列化器）：产物按输入算（{@link #assemble}），每格可以要好几个（{@link #countAt}），转移配方的旧件做完留在原格（{@link #remainderAt}）。
 * 工作台出产物、扣料都走这三个方法；普通配方的产物是固定的、每格扣 1，行为和以前一样。
 */
public class MagicianTableRecipe implements Recipe<ContainerInput> {

    public static final int INPUTS = 5;

    private final NonNullList<Ingredient> inputs;
    private final ItemStack result;
    private final int mru;

    public MagicianTableRecipe(NonNullList<Ingredient> inputs, ItemStack result, int mru) {
        this.inputs = inputs;
        this.result = result;
        this.mru = mru;
    }

    public int getMRU() {
        return mru;
    }

    public ItemStack getResult() {
        return result;
    }

    public int countAt(int index) {
        return 1;
    }

    // 返回 null 照 countAt 扣；inSlot 是格子里的物品本身，别改它
    @Nullable
    public ItemStack remainderAt(int index, ItemStack inSlot) {
        return null;
    }

    // 产物已经放进输出格以后调；inputs 是扣料之前的五格
    public void crafted(Container inputs, ItemStack result) {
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
    public final boolean matches(ContainerInput input, Level level) {
        return matches(input.container(), level);
    }

    @Override
    public final ItemStack assemble(ContainerInput input, HolderLookup.Provider registries) {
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
        return ECRecipes.MAGICIAN_TABLE_SERIALIZER.get();
    }

    @Override
    public RecipeType<?> getType() {
        return ECRecipes.MAGICIAN_TABLE.get();
    }

    @Override
    public boolean isSpecial() {
        return true;
    }

    public static class Serializer implements RecipeSerializer<MagicianTableRecipe> {

        public static final MapCodec<MagicianTableRecipe> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                RecipeJson.positional(INPUTS).fieldOf("ingredients").forGetter(MagicianTableRecipe::getIngredients),
                ItemStack.STRICT_CODEC.fieldOf("result").forGetter(MagicianTableRecipe::getResult),
                Codec.INT.fieldOf("mru").forGetter(MagicianTableRecipe::getMRU)
        ).apply(i, MagicianTableRecipe::new));

        public static final StreamCodec<RegistryFriendlyByteBuf, MagicianTableRecipe> STREAM_CODEC = StreamCodec.composite(
                RecipeJson.INGREDIENTS_STREAM_CODEC, MagicianTableRecipe::getIngredients,
                ItemStack.STREAM_CODEC, MagicianTableRecipe::getResult,
                ByteBufCodecs.VAR_INT, MagicianTableRecipe::getMRU,
                MagicianTableRecipe::new);

        @Override
        public MapCodec<MagicianTableRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, MagicianTableRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    }
}
