package com.flameforge.essentialcraft5.recipe;

import com.flameforge.essentialcraft5.item.WindHornItem;
import com.flameforge.essentialcraft5.registry.ECWind;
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
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.Optional;

// 原作判「是不是灵魂石那条」靠拿灵魂石去试原料，这里改成配方自己声明（grants_windbound），数据包可以另加别的眷顾原料。
// 水瓶那条原料用 neoforge:components，只认装着水的药水瓶，同原作 IngredientUtils.getIngredientNBT
public class WindImbueRecipe implements Recipe<ContainerInput> {

    public static final String CONFIG_GEM_ESPE = "gem_espe";
    public static final String CONFIG_HORN_ESPE = "horn_espe";
    public static final String CONFIG_WINDBOUND_ESPE = "windbound_espe";

    private final Ingredient input;
    private final ItemStack result;
    private final double espe;
    @Nullable
    private final String espeConfig;
    private final boolean grantsWindbound;
    private final boolean requiresWindbound;

    public WindImbueRecipe(Ingredient input, ItemStack result, double espe, @Nullable String espeConfig, boolean grantsWindbound) {
        this(input, result, espe, espeConfig, grantsWindbound, false);
    }

    public WindImbueRecipe(Ingredient input, ItemStack result, double espe, @Nullable String espeConfig, boolean grantsWindbound,
                           boolean requiresWindbound) {
        this.input = input;
        this.result = result;
        this.espe = espe;
        this.espeConfig = espeConfig;
        this.grantsWindbound = grantsWindbound;
        this.requiresWindbound = requiresWindbound;
    }

    // 两端都能调，客户端有同步来的配方表
    @Nullable
    public static WindImbueRecipe find(Level level, ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        return level.getRecipeManager().getRecipeFor(ECWind.WIND_IMBUE.get(), ContainerInput.of(new SimpleContainer(stack)), level)
                .map(RecipeHolder::value).orElse(null);
    }

    public Ingredient getInput() {
        return input;
    }

    // SERVER 配置会同步给客户端，手册显示的也是服务器的值
    public double getEspe() {
        if (CONFIG_GEM_ESPE.equals(espeConfig)) {
            return ECWind.Config.gemESPE();
        }
        if (CONFIG_HORN_ESPE.equals(espeConfig)) {
            return WindHornItem.Config.espe();
        }
        if (CONFIG_WINDBOUND_ESPE.equals(espeConfig)) {
            return ECWind.Config.windboundESPE();
        }
        return espe;
    }

    public double getBaseEspe() {
        return espe;
    }

    @Nullable
    public String getEspeConfig() {
        return espeConfig;
    }

    public boolean grantsWindbound() {
        return grantsWindbound;
    }

    public boolean requiresWindbound() {
        return requiresWindbound;
    }

    public ItemStack assemble(ItemStack input) {
        return result.copy();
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
        return ECWind.WIND_IMBUE_SERIALIZER.get();
    }

    @Override
    public RecipeType<?> getType() {
        return ECWind.WIND_IMBUE.get();
    }

    @Override
    public boolean isSpecial() {
        return true;
    }

    public static class Serializer implements RecipeSerializer<WindImbueRecipe> {

        private static final Codec<String> ESPE_CONFIG = Codec.STRING.xmap(name -> name.toLowerCase(Locale.ROOT), name -> name).validate(
                name -> CONFIG_GEM_ESPE.equals(name) || CONFIG_HORN_ESPE.equals(name) || CONFIG_WINDBOUND_ESPE.equals(name) ? DataResult.success(name)
                        : DataResult.error(() -> "espe_config 只能是 " + CONFIG_GEM_ESPE + "、" + CONFIG_HORN_ESPE + " 或 " + CONFIG_WINDBOUND_ESPE + "，实际 " + name));

        public static final MapCodec<WindImbueRecipe> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Ingredient.CODEC_NONEMPTY.fieldOf("ingredient").forGetter(WindImbueRecipe::getInput),
                ItemStack.STRICT_CODEC.fieldOf("result").forGetter(recipe -> recipe.result),
                MithrilineFurnaceRecipe.Serializer.ESPE.fieldOf("espe").forGetter(WindImbueRecipe::getBaseEspe),
                ESPE_CONFIG.optionalFieldOf("espe_config").forGetter(recipe -> Optional.ofNullable(recipe.espeConfig)),
                Codec.BOOL.optionalFieldOf("grants_windbound", false).forGetter(WindImbueRecipe::grantsWindbound),
                Codec.BOOL.optionalFieldOf("requires_windbound", false).forGetter(WindImbueRecipe::requiresWindbound)
        ).apply(i, (input, result, espe, config, grants, requires) -> new WindImbueRecipe(input, result, espe, config.orElse(null), grants, requires)));

        public static final StreamCodec<RegistryFriendlyByteBuf, WindImbueRecipe> STREAM_CODEC = StreamCodec.composite(
                Ingredient.CONTENTS_STREAM_CODEC, WindImbueRecipe::getInput,
                ItemStack.STREAM_CODEC, recipe -> recipe.result,
                ByteBufCodecs.DOUBLE, WindImbueRecipe::getBaseEspe,
                ByteBufCodecs.optional(ByteBufCodecs.stringUtf8(32)), recipe -> Optional.ofNullable(recipe.espeConfig),
                ByteBufCodecs.BOOL, WindImbueRecipe::grantsWindbound,
                ByteBufCodecs.BOOL, WindImbueRecipe::requiresWindbound,
                (input, result, espe, config, grants, requires) -> new WindImbueRecipe(input, result, espe, config.orElse(null), grants, requires));

        @Override
        public MapCodec<WindImbueRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, WindImbueRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    }
}
