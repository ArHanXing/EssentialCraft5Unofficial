package com.flameforge.essentialcraft5.recipe;

import com.flameforge.essentialcraft5.data.StackData;
import com.flameforge.essentialcraft5.registry.ECMagmatic;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;

// 粗矿倍率减半，算出来不是整数时（岩浆熔炉的粗铁：1 × 1 ÷ 2）改成吃两个出一份。
// 原作按物品的第一个矿辞查表，排序不对就认不出；原作按「ore 前缀换成 ingot」拼成品，1.20 的标签不能这么拼，每条配方写明产物。
// 矿表只带原版和本模组的矿，别的模组的矿由整合包自己写数据包。
// 下界金矿单列一条（priority 1）：原版下界金矿掉金粒，整合包调它的产量时不牵连金矿
public class OreSmeltingRecipe implements Recipe<ContainerInput> {

    /** 冶炼炉：矿石 → 掉落数 × 2 个合金（原作 TileMagmaticSmelter） */
    public static final int SMELTERY_MULTIPLIER = 2;
    /** 岩浆熔炉：矿石 → 掉落数 × 1 个合金（原作 TileFurnaceMagic） */
    public static final int FURNACE_MULTIPLIER = 1;
    /** 一个岩浆合金炼成几个成品（原作两台机器都写死 2） */
    public static final int PRODUCTS_PER_ALLOY = 2;
    /** 掉落数上限：冶炼炉一次出 掉落数 × 2 个合金，要装得进一格 */
    public static final int MAX_DROP_AMOUNT = 32;

    private final Ingredient ore;
    private final Ingredient raw;
    private final ItemStack outputItem;
    @Nullable
    private final TagKey<Item> outputTag;
    private final int dropAmount;
    private final int color;
    private final int priority;

    public OreSmeltingRecipe(Ingredient ore, Ingredient raw, ItemStack outputItem, @Nullable TagKey<Item> outputTag,
                             int dropAmount, int color, int priority) {
        this.ore = ore;
        this.raw = raw;
        this.outputItem = outputItem;
        this.outputTag = outputTag;
        this.dropAmount = dropAmount;
        this.color = color & 0xFFFFFF;
        this.priority = priority;
    }

    public Ingredient getOre() {
        return ore;
    }

    public Ingredient getRaw() {
        return raw;
    }

    public boolean hasRaw() {
        return !raw.isEmpty();
    }

    public int getDropAmount() {
        return dropAmount;
    }

    public int getColor() {
        return color;
    }

    public int getPriority() {
        return priority;
    }

    public boolean isOre(ItemStack stack) {
        return !stack.isEmpty() && ore.test(stack);
    }

    public boolean isRaw(ItemStack stack) {
        return !stack.isEmpty() && hasRaw() && raw.test(stack);
    }

    public boolean accepts(ItemStack stack) {
        return isOre(stack) || isRaw(stack);
    }

    // 产物写成标签时现查：优先 minecraft 命名空间的物品，没有就取注册名最小的，结果可重复
    public ItemStack product() {
        if (!outputItem.isEmpty()) {
            return outputItem.copyWithCount(1);
        }
        if (outputTag == null) {
            return ItemStack.EMPTY;
        }
        Item best = null;
        ResourceLocation bestId = null;
        for (Holder<Item> holder : BuiltInRegistries.ITEM.getTagOrEmpty(outputTag)) {
            Item item = holder.value();
            ResourceLocation key = BuiltInRegistries.ITEM.getKey(item);
            if (item == Items.AIR || key == null) {
                continue;
            }
            if (best == null || better(key, bestId)) {
                best = item;
                bestId = key;
            }
        }
        return best == null ? ItemStack.EMPTY : new ItemStack(best);
    }

    private static boolean better(ResourceLocation candidate, ResourceLocation current) {
        boolean candidateVanilla = "minecraft".equals(candidate.getNamespace());
        boolean currentVanilla = "minecraft".equals(current.getNamespace());
        if (candidateVanilla != currentVanilla) {
            return candidateVanilla;
        }
        return candidate.compareTo(current) < 0;
    }

    public record Yield(int consumed, int alloys) {
    }

    // 粗矿减半：能整除就吃 1 个出一半，不能整除就吃 2 个出一整份（冶炼炉 1 粗矿 → 掉落数 × 1）
    public Yield yieldOf(boolean rawInput, int multiplier) {
        int full = Math.max(1, dropAmount) * Math.max(1, multiplier);
        if (!rawInput) {
            return new Yield(1, full);
        }
        return full % 2 == 0 ? new Yield(1, full / 2) : new Yield(2, full);
    }

    @Nullable
    public Yield yieldFor(ItemStack input, int multiplier) {
        if (isOre(input)) {
            return yieldOf(false, multiplier);
        }
        if (isRaw(input)) {
            return yieldOf(true, multiplier);
        }
        return null;
    }

    /** 优先级高的在前，一样高按配方 ID（结果可重复） */
    public static final Comparator<RecipeHolder<OreSmeltingRecipe>> ORDER =
            Comparator.<RecipeHolder<OreSmeltingRecipe>>comparingInt(holder -> holder.value().getPriority()).reversed()
                    .thenComparing(RecipeHolder::id);

    @Nullable
    public static RecipeHolder<OreSmeltingRecipe> find(RecipeManager recipes, ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        RecipeHolder<OreSmeltingRecipe> best = null;
        for (RecipeHolder<OreSmeltingRecipe> recipe : recipes.getAllRecipesFor(ECMagmatic.ORE_SMELTING.get())) {
            if (recipe.value().accepts(stack) && (best == null || ORDER.compare(recipe, best) < 0)) {
                best = recipe;
            }
        }
        return best;
    }

    // 岩浆合金 NBT 里存的就是配方 ID
    @Nullable
    @SuppressWarnings("unchecked")
    public static RecipeHolder<OreSmeltingRecipe> byId(RecipeManager recipes, @Nullable ResourceLocation id) {
        if (id == null) {
            return null;
        }
        return recipes.byKey(id).filter(holder -> holder.value() instanceof OreSmeltingRecipe)
                .map(holder -> (RecipeHolder<OreSmeltingRecipe>) holder).orElse(null);
    }

    public static List<RecipeHolder<OreSmeltingRecipe>> all(RecipeManager recipes) {
        return recipes.getAllRecipesFor(ECMagmatic.ORE_SMELTING.get()).stream().sorted(ORDER).toList();
    }

    // 输入格的物品或配方表换了才重新查，否则每 tick 都要遍历一遍配方表测标签
    public static final class Cache {
        @Nullable
        private RecipeManager seenRecipes;
        private ItemStack seenStack = ItemStack.EMPTY;
        @Nullable
        private Object seenTag;
        private boolean seenEmpty = true;
        private Item seenItem = Items.AIR;
        @Nullable
        private RecipeHolder<OreSmeltingRecipe> result;

        @Nullable
        public RecipeHolder<OreSmeltingRecipe> get(Level level, ItemStack stack) {
            RecipeManager recipes = level.getRecipeManager();
            // 引用变了是换了一堆；NBT 引用变了是物品被改了；原地 shrink 到 0 引用不变，要单独看是否为空
            if (recipes != seenRecipes || stack != seenStack || StackData.identity(stack) != seenTag || stack.isEmpty() != seenEmpty
                    || stack.getItem() != seenItem) {
                seenRecipes = recipes;
                seenStack = stack;
                seenTag = StackData.identity(stack);
                seenEmpty = stack.isEmpty();
                seenItem = stack.getItem();
                result = find(recipes, stack);
            }
            return result;
        }
    }

    public boolean matches(Container container, Level level) {
        return container.getContainerSize() > 0 && accepts(container.getItem(0));
    }

    public ItemStack assemble(Container container, HolderLookup.Provider registries) {
        return product();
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
        return true;
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return product();
    }

    @Override
    public NonNullList<Ingredient> getIngredients() {
        return hasRaw() ? NonNullList.of(Ingredient.EMPTY, ore, raw) : NonNullList.of(Ingredient.EMPTY, ore);
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ECMagmatic.ORE_SMELTING_SERIALIZER.get();
    }

    @Override
    public RecipeType<?> getType() {
        return ECMagmatic.ORE_SMELTING.get();
    }

    /** 不进原版配方书（否则客户端日志会报不认识的配方类别） */
    @Override
    public boolean isSpecial() {
        return true;
    }

    public static class Serializer implements RecipeSerializer<OreSmeltingRecipe> {

        private static final Codec<Ingredient> ORE = Codec.withAlternative(Ingredient.CODEC_NONEMPTY, Codec.STRING.flatXmap(
                text -> ResourceLocation.read(text.startsWith("#") ? text.substring(1) : text)
                        .map(id -> Ingredient.of(TagKey.create(Registries.ITEM, id))),
                ingredient -> DataResult.error(() -> "写出时一律按原料写")));

        private static final Codec<Either<ItemStack, TagKey<Item>>> OUTPUT_OBJECT = Codec.either(
                ItemStack.STRICT_CODEC.xmap(stack -> stack.copyWithCount(1), stack -> stack),
                TagKey.codec(Registries.ITEM).fieldOf("tag").codec());

        private static final Codec<Either<ItemStack, TagKey<Item>>> OUTPUT_STRING = Codec.STRING.comapFlatMap(text -> {
            if (text.startsWith("#")) {
                return ResourceLocation.read(text.substring(1)).map(id -> Either.right(TagKey.create(Registries.ITEM, id)));
            }
            return ResourceLocation.read(text).flatMap(id -> BuiltInRegistries.ITEM.containsKey(id)
                    ? DataResult.success(Either.left(new ItemStack(BuiltInRegistries.ITEM.get(id))))
                    : DataResult.error(() -> "没有物品 " + id));
        }, output -> output.map(stack -> BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), tag -> "#" + tag.location()));

        private static final Codec<Either<ItemStack, TagKey<Item>>> OUTPUT = Codec.withAlternative(OUTPUT_OBJECT, OUTPUT_STRING);

        private static final Codec<Integer> COLOR = Codec.withAlternative(Codec.INT, Codec.STRING.comapFlatMap(raw -> {
            String text = raw.trim().toLowerCase(Locale.ROOT);
            if (text.startsWith("#")) {
                text = text.substring(1);
            } else if (text.startsWith("0x")) {
                text = text.substring(2);
            }
            try {
                return DataResult.success(Integer.parseUnsignedInt(text, 16));
            } catch (NumberFormatException e) {
                return DataResult.error(() -> "color 写法不对：" + raw);
            }
        }, color -> String.format(Locale.ROOT, "#%06X", color & 0xFFFFFF)));

        public static final MapCodec<OreSmeltingRecipe> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                ORE.fieldOf("ore").forGetter(OreSmeltingRecipe::getOre),
                ORE.optionalFieldOf("raw", Ingredient.EMPTY).forGetter(OreSmeltingRecipe::getRaw),
                OUTPUT.fieldOf("output").forGetter(recipe -> recipe.outputTag != null ? Either.right(recipe.outputTag) : Either.left(recipe.outputItem)),
                // 冶炼炉一块矿出 掉落数 × 2 个合金，要装得进一格（64）；超过的话输出格永远放不下，机器会一直卡在「输出槽已满」
                Codec.intRange(1, MAX_DROP_AMOUNT).optionalFieldOf("drop_amount", 1).forGetter(OreSmeltingRecipe::getDropAmount),
                COLOR.optionalFieldOf("color", 0xFFFFFF).forGetter(OreSmeltingRecipe::getColor),
                Codec.INT.optionalFieldOf("priority", 0).forGetter(OreSmeltingRecipe::getPriority)
        ).apply(i, (ore, raw, output, dropAmount, color, priority) -> new OreSmeltingRecipe(ore, raw,
                output.left().orElse(ItemStack.EMPTY), output.right().orElse(null), dropAmount, color, priority)));

        // 产物在服务端就解析成具体物品发过来（客户端的标签可能还没到）
        public static final StreamCodec<RegistryFriendlyByteBuf, OreSmeltingRecipe> STREAM_CODEC = StreamCodec.composite(
                Ingredient.CONTENTS_STREAM_CODEC, OreSmeltingRecipe::getOre,
                Ingredient.CONTENTS_STREAM_CODEC, OreSmeltingRecipe::getRaw,
                ItemStack.OPTIONAL_STREAM_CODEC, OreSmeltingRecipe::product,
                ByteBufCodecs.VAR_INT, OreSmeltingRecipe::getDropAmount,
                ByteBufCodecs.INT, OreSmeltingRecipe::getColor,
                ByteBufCodecs.VAR_INT, OreSmeltingRecipe::getPriority,
                (ore, raw, product, dropAmount, color, priority) -> new OreSmeltingRecipe(ore, raw, product, null, dropAmount, color, priority));

        @Override
        public MapCodec<OreSmeltingRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, OreSmeltingRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    }
}
