package com.flameforge.essentialcraft5.recipe;

import com.flameforge.essentialcraft5.blockentity.MagicalCultivatorBlockEntity;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.data.StackData;
import com.flameforge.essentialcraft5.registry.ECCultivator;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.registries.BuiltInRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * 魔力栽培器的配方（类型 {@code essentialcraft5:cultivator}）。种子 / 树苗放进机器当样本、不消耗，
 * 每轮按株数各掷一遍产物。
 * <pre>
 * { "type": "essentialcraft5:cultivator",
 *   "kind": "crop",                                 crop / tree，下面省略的字段按它取默认（作物 2400 刻 / 800 MRU / 16 株，树 6000 / 6000 / 4）
 *   "input": {"item": "minecraft:wheat_seeds"},     样本（Ingredient）
 *   "ticks": 2400,                                  一轮多少刻（机器再乘配置的倍率）
 *   "mru_per_plant": 800,                           每株一轮多少 MRU（边做边扣）
 *   "max_plants": 16,                               株数上限（株数 = min(样本数量, 这个)）
 *   "needs_water": true,                            要不要水（默认要）
 *   "bonemeal": true,                               能不能用骨粉催长（默认能）
 *   "outputs": [ {"item": "minecraft:wheat", "min": 1, "max": 1},
 *                {"item": "minecraft:wheat_seeds", "chance": 0.25} ] }   每株：先按 chance（默认 1）判出不出，再在 [min, max]（默认 1）里取数量
 * </pre>
 * 配方 JSON 由 {@code tools/gen/cultivator_recipes.py} 生成到 {@code data/essentialcraft5/recipe/cultivator/}。
 * <p>
 * <b>通用作物路线</b>（{@link #generic}）：没有显式配方的种子，方块是 {@link CropBlock} 的子类、并且自己说能种在普通耕地上（{@link #growsOnFarmland}），
 * 就按成熟状态的方块掉落每株掷一遍，减去 1 个样本（相当于补种），每株最多 {@code generic_max_items_per_plant} 件。
 * 这种配方不进配方管理器，开工时临时造。要特殊土壤、特殊底座的作物不收，免得栽培器绕开它们自己的门槛。
 */
public class CultivatorRecipe implements Recipe<ContainerInput> {

    /** 输出格数（机器 4~12 号槽） */
    public static final int OUTPUT_SLOTS = 9;
    /** 通用路线开工时按每个空输出格能放这么多件估最坏情况（掉落是什么事先不知道） */
    public static final int GENERIC_ITEMS_PER_SLOT = 64;

    public enum Kind {
        CROP(2400, 800, 16),
        TREE(6000, 6000, 4);

        public final int ticks;
        public final int mruPerPlant;
        public final int maxPlants;

        Kind(int ticks, int mruPerPlant, int maxPlants) {
            this.ticks = ticks;
            this.mruPerPlant = mruPerPlant;
            this.maxPlants = maxPlants;
        }

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }

        static final Codec<Kind> CODEC = Codec.STRING.comapFlatMap(key -> {
            for (Kind kind : values()) {
                if (kind.key().equals(key)) {
                    return DataResult.success(kind);
                }
            }
            return DataResult.error(() -> "kind 只能是 crop 或 tree，实际 " + key);
        }, Kind::key);
    }

    public record Output(Item item, int min, int max, float chance) {

        static final Codec<Output> CODEC = RecordCodecBuilder.<Output>create(i -> i.group(
                BuiltInRegistries.ITEM.byNameCodec().fieldOf("item").forGetter(Output::item),
                Codec.INT.optionalFieldOf("min", 1).forGetter(Output::min),
                Codec.INT.optionalFieldOf("max").forGetter(output -> Optional.of(output.max())),
                Codec.FLOAT.optionalFieldOf("chance", 1F).forGetter(Output::chance)
        ).apply(i, (item, min, max, chance) -> new Output(item, min, max.orElse(Math.max(1, min)), chance))).validate(output -> {
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(output.item());
            if (output.min() < 0 || output.max() < output.min() || output.max() < 1) {
                return DataResult.error(() -> id + " 的数量范围不对：" + output.min() + "～" + output.max());
            }
            if (!(output.chance() > 0F) || output.chance() > 1F) {
                return DataResult.error(() -> id + " 的 chance 要在 (0, 1] 里，实际 " + output.chance());
            }
            return DataResult.success(output);
        });

        static final StreamCodec<RegistryFriendlyByteBuf, Output> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.registry(Registries.ITEM), Output::item,
                ByteBufCodecs.VAR_INT, Output::min,
                ByteBufCodecs.VAR_INT, Output::max,
                ByteBufCodecs.FLOAT, Output::chance,
                Output::new);

        public int worst() {
            return max;
        }

        public ItemStack display() {
            return new ItemStack(item, Math.max(1, Math.min(max, new ItemStack(item).getMaxStackSize())));
        }
    }

    private final Kind kind;
    private final Ingredient input;
    private final int ticks;
    private final int mruPerPlant;
    private final int maxPlants;
    private final boolean needsWater;
    private final boolean bonemeal;
    private final List<Output> outputs;
    @Nullable
    private final CropBlock crop;
    private final int maxItemsPerPlant;

    public CultivatorRecipe(Kind kind, Ingredient input, int ticks, int mruPerPlant, int maxPlants,
                            boolean needsWater, boolean bonemeal, List<Output> outputs) {
        this(kind, input, ticks, mruPerPlant, maxPlants, needsWater, bonemeal, outputs, null, 0);
    }

    private CultivatorRecipe(Kind kind, Ingredient input, int ticks, int mruPerPlant, int maxPlants,
                             boolean needsWater, boolean bonemeal, List<Output> outputs, @Nullable CropBlock crop, int maxItemsPerPlant) {
        this.kind = kind;
        this.input = input;
        this.ticks = ticks;
        this.mruPerPlant = mruPerPlant;
        this.maxPlants = maxPlants;
        this.needsWater = needsWater;
        this.bonemeal = bonemeal;
        this.outputs = List.copyOf(outputs);
        this.crop = crop;
        this.maxItemsPerPlant = maxItemsPerPlant;
    }

    public Kind kind() {
        return kind;
    }

    public Ingredient input() {
        return input;
    }

    /** 配方写的一轮时长（还没乘机器配置的倍率） */
    public int ticks() {
        return ticks;
    }

    public int mruPerPlant() {
        return mruPerPlant;
    }

    public int maxPlants() {
        return maxPlants;
    }

    public boolean needsWater() {
        return needsWater;
    }

    public boolean bonemeal() {
        return bonemeal;
    }

    public List<Output> outputs() {
        return outputs;
    }

    public boolean isGeneric() {
        return crop != null;
    }

    @Nullable
    public CropBlock genericCrop() {
        return crop;
    }

    public int maxItemsPerPlant() {
        return maxItemsPerPlant;
    }

    public boolean accepts(ItemStack stack) {
        return !stack.isEmpty() && input.test(stack);
    }

    // mayPlaceOn 靠访问转换器放开了 BushBlock 上的声明，按 BushBlock 调用会分派到子类。
    // 不看光照、不看世界里的方块；要特殊土壤、特殊底座的作物在这里就是 false
    public static boolean growsOnFarmland(Block block) {
        if (!(block instanceof BushBlock bush)) {
            return false;
        }
        try {
            return bush.mayPlaceOn(Blocks.FARMLAND.defaultBlockState(), EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        } catch (RuntimeException e) {
            // 别的模组的 mayPlaceOn 可能要读世界（空世界里什么都没有），出错就当种不了
            return false;
        }
    }

    public static boolean genericEligible(Block block) {
        return block instanceof CropBlock && growsOnFarmland(block);
    }

    @Nullable
    public static CropBlock genericCropOf(ItemStack stack) {
        if (stack.isEmpty() || !(stack.getItem() instanceof BlockItem blockItem)) {
            return null;
        }
        Block block = blockItem.getBlock();
        return genericEligible(block) ? (CropBlock) block : null;
    }

    public static CultivatorRecipe generic(CropBlock crop, Item input) {
        return generic(crop, input, ECConfig.get(MagicalCultivatorBlockEntity.Config.genericTicks),
                ECConfig.get(MagicalCultivatorBlockEntity.Config.genericMruPerPlant),
                ECConfig.get(MagicalCultivatorBlockEntity.Config.genericMaxPlants),
                ECConfig.get(MagicalCultivatorBlockEntity.Config.genericMaxItemsPerPlant));
    }

    // 不进配方管理器，开工时临时造；GameTest 直接拿原版小麦调
    public static CultivatorRecipe generic(CropBlock crop, Item input, int ticks, int mruPerPlant, int maxPlants, int maxItemsPerPlant) {
        return new CultivatorRecipe(Kind.CROP, Ingredient.of(input), Math.max(1, ticks), Math.max(0, mruPerPlant),
                Math.max(1, maxPlants), true, true, List.of(), crop, Math.max(1, maxItemsPerPlant));
    }

    // 只给位置、空手、方块状态，不给实体（谁也没在挖）；掷表抛的异常照原样抛给调用的人
    public List<ItemStack> rollGenericPlant(ServerLevel level, Vec3 origin, Item sample) {
        if (crop == null) {
            return List.of();
        }
        BlockState mature = crop.getStateForAge(crop.getMaxAge());
        LootParams.Builder params = new LootParams.Builder(level)
                .withParameter(LootContextParams.ORIGIN, origin)
                .withParameter(LootContextParams.TOOL, ItemStack.EMPTY);
        List<ItemStack> drops = new ArrayList<>();
        for (ItemStack drop : mature.getDrops(params)) {
            if (!drop.isEmpty()) {
                drops.add(drop.copy());
            }
        }
        for (ItemStack drop : drops) {
            if (drop.is(sample)) {
                drop.shrink(1);
                break;
            }
        }
        List<ItemStack> out = new ArrayList<>();
        int room = maxItemsPerPlant;
        for (ItemStack drop : drops) {
            if (room <= 0) {
                break;
            }
            if (drop.isEmpty()) {
                continue;
            }
            int take = Math.min(room, drop.getCount());
            out.add(drop.copyWithCount(take));
            room -= take;
        }
        return out;
    }

    public List<ItemStack> rollExplicit(RandomSource random, int plants) {
        Map<Item, Integer> totals = new LinkedHashMap<>();
        for (int plant = 0; plant < plants; plant++) {
            for (Output output : outputs) {
                if (output.chance() < 1F && random.nextFloat() >= output.chance()) {
                    continue;
                }
                int count = output.min() + (output.max() > output.min() ? random.nextInt(output.max() - output.min() + 1) : 0);
                if (count > 0) {
                    totals.merge(output.item(), count, Integer::sum);
                }
            }
        }
        List<ItemStack> out = new ArrayList<>();
        totals.forEach((item, count) -> split(out, new ItemStack(item), count));
        return out;
    }

    public List<ItemStack> worstCase(int plants) {
        List<ItemStack> out = new ArrayList<>();
        for (Output output : outputs) {
            split(out, new ItemStack(output.item()), output.worst() * plants);
        }
        return out;
    }

    public int genericSlotsNeeded(int plants) {
        long items = (long) maxItemsPerPlant * plants;
        return (int) Math.min(OUTPUT_SLOTS + 1, (items + GENERIC_ITEMS_PER_SLOT - 1) / GENERIC_ITEMS_PER_SLOT);
    }

    public static void split(List<ItemStack> out, ItemStack kind, int count) {
        int max = Math.max(1, kind.getMaxStackSize());
        while (count > 0) {
            int take = Math.min(max, count);
            out.add(kind.copyWithCount(take));
            count -= take;
        }
    }

    // 同一样东西对上几条时取 id 最小的，结果可重复
    public static final Comparator<RecipeHolder<CultivatorRecipe>> ORDER = Comparator.comparing(RecipeHolder::id);

    @Nullable
    public static CultivatorRecipe find(RecipeManager recipes, ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        RecipeHolder<CultivatorRecipe> best = null;
        for (RecipeHolder<CultivatorRecipe> recipe : recipes.getAllRecipesFor(ECCultivator.CULTIVATOR.get())) {
            if (recipe.value().accepts(stack) && (best == null || ORDER.compare(recipe, best) < 0)) {
                best = recipe;
            }
        }
        return best == null ? null : best.value();
    }

    public static List<CultivatorRecipe> all(RecipeManager recipes) {
        return recipes.getAllRecipesFor(ECCultivator.CULTIVATOR.get()).stream().sorted(ORDER).map(RecipeHolder::value).toList();
    }

    // 样本的物品种类或配方表换了才重新查，不每刻遍历配方表
    public static final class Cache {
        @Nullable
        private RecipeManager seenRecipes;
        private Item seenItem = Items.AIR;
        @Nullable
        private Object seenTag;
        @Nullable
        private CultivatorRecipe result;

        @Nullable
        public CultivatorRecipe get(Level level, ItemStack stack) {
            RecipeManager recipes = level.getRecipeManager();
            Item item = stack.isEmpty() ? Items.AIR : stack.getItem();
            if (recipes != seenRecipes || item != seenItem || StackData.identity(stack) != seenTag) {
                seenRecipes = recipes;
                seenItem = item;
                seenTag = StackData.identity(stack);
                result = find(recipes, stack);
            }
            return result;
        }
    }

    public boolean matches(Container container, Level level) {
        return container.getContainerSize() > 0 && accepts(container.getItem(0));
    }

    public ItemStack assemble(Container container, HolderLookup.Provider registries) {
        return getResultItem(registries);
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
        return outputs.isEmpty() ? ItemStack.EMPTY : outputs.get(0).display();
    }

    @Override
    public NonNullList<Ingredient> getIngredients() {
        return NonNullList.of(Ingredient.EMPTY, input);
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ECCultivator.CULTIVATOR_SERIALIZER.get();
    }

    @Override
    public RecipeType<?> getType() {
        return ECCultivator.CULTIVATOR.get();
    }

    @Override
    public boolean isSpecial() {
        return true;
    }

    public static class Serializer implements RecipeSerializer<CultivatorRecipe> {

        public static final MapCodec<CultivatorRecipe> CODEC = RecordCodecBuilder.<CultivatorRecipe>mapCodec(i -> i.group(
                Kind.CODEC.optionalFieldOf("kind", Kind.CROP).forGetter(CultivatorRecipe::kind),
                Ingredient.CODEC_NONEMPTY.fieldOf("input").forGetter(CultivatorRecipe::input),
                Codec.INT.optionalFieldOf("ticks").forGetter(recipe -> Optional.of(recipe.ticks)),
                Codec.INT.optionalFieldOf("mru_per_plant").forGetter(recipe -> Optional.of(recipe.mruPerPlant)),
                Codec.INT.optionalFieldOf("max_plants").forGetter(recipe -> Optional.of(recipe.maxPlants)),
                Codec.BOOL.optionalFieldOf("needs_water", true).forGetter(CultivatorRecipe::needsWater),
                Codec.BOOL.optionalFieldOf("bonemeal", true).forGetter(CultivatorRecipe::bonemeal),
                Output.CODEC.listOf().fieldOf("outputs").forGetter(CultivatorRecipe::outputs)
        ).apply(i, (kind, input, ticks, mru, maxPlants, needsWater, bonemeal, outputs) -> new CultivatorRecipe(kind, input,
                ticks.orElse(kind.ticks), mru.orElse(kind.mruPerPlant), maxPlants.orElse(kind.maxPlants), needsWater, bonemeal, outputs)))
                .validate(Serializer::check);

        private static DataResult<CultivatorRecipe> check(CultivatorRecipe recipe) {
            if (recipe.ticks < 1) {
                return DataResult.error(() -> "ticks 至少 1，实际 " + recipe.ticks);
            }
            if (recipe.mruPerPlant < 0) {
                return DataResult.error(() -> "mru_per_plant 不能为负，实际 " + recipe.mruPerPlant);
            }
            if (recipe.maxPlants < 1 || recipe.maxPlants > 64) {
                return DataResult.error(() -> "max_plants 要在 1～64 之间，实际 " + recipe.maxPlants);
            }
            if (recipe.outputs.isEmpty()) {
                return DataResult.error(() -> "outputs 不能为空");
            }
            // 最坏情况要的格数超过输出格时，这台机器永远开不了工（开工前要按最坏情况放得下），配方直接判错
            int slots = recipe.worstCase(recipe.maxPlants).size();
            if (slots > OUTPUT_SLOTS) {
                return DataResult.error(() -> "满株数的最坏情况要 " + slots + " 格，输出格只有 " + OUTPUT_SLOTS + " 格");
            }
            return DataResult.success(recipe);
        }

        public static final StreamCodec<RegistryFriendlyByteBuf, CultivatorRecipe> STREAM_CODEC = StreamCodec.of(
                Serializer::toNetwork, Serializer::fromNetwork);

        private static CultivatorRecipe fromNetwork(RegistryFriendlyByteBuf buf) {
            Kind kind = buf.readEnum(Kind.class);
            Ingredient input = Ingredient.CONTENTS_STREAM_CODEC.decode(buf);
            int ticks = buf.readVarInt();
            int mru = buf.readVarInt();
            int maxPlants = buf.readVarInt();
            boolean needsWater = buf.readBoolean();
            boolean bonemeal = buf.readBoolean();
            List<Output> outputs = Output.STREAM_CODEC.apply(ByteBufCodecs.list()).decode(buf);
            return new CultivatorRecipe(kind, input, ticks, mru, maxPlants, needsWater, bonemeal, outputs);
        }

        private static void toNetwork(RegistryFriendlyByteBuf buf, CultivatorRecipe recipe) {
            buf.writeEnum(recipe.kind);
            Ingredient.CONTENTS_STREAM_CODEC.encode(buf, recipe.input);
            buf.writeVarInt(recipe.ticks);
            buf.writeVarInt(recipe.mruPerPlant);
            buf.writeVarInt(recipe.maxPlants);
            buf.writeBoolean(recipe.needsWater);
            buf.writeBoolean(recipe.bonemeal);
            Output.STREAM_CODEC.apply(ByteBufCodecs.list()).encode(buf, recipe.outputs);
        }

        @Override
        public MapCodec<CultivatorRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, CultivatorRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    }
}
