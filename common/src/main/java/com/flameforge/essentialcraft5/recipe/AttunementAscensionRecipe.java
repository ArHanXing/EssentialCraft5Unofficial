package com.flameforge.essentialcraft5.recipe;

import com.flameforge.essentialcraft5.item.attunement.Attunement;
import com.flameforge.essentialcraft5.item.attunement.AttunementConfig;
import com.flameforge.essentialcraft5.item.attunement.AttunementFamily;
import com.flameforge.essentialcraft5.item.attunement.AttunementStageEvent;
import com.flameforge.essentialcraft5.registry.ECAttunement;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * 同调升阶：魔力工作台同一个配方类型 {@code essentialcraft5:magician_table}、序列化器
 * {@code essentialcraft5:attunement_ascension}。中心放一件攒满了的同调装备，四角放材料（每格可以要好几个），出来的是同一件升一阶
 * （附魔、染色、模块、MRU、余烬……全部 NBT 照留）；写了 {@code result} 时升格成另一件物品（裁决之刃用），NBT 照搬、同调从 0 阶起、带上旧件累计的一半。
 * <pre>
 * { "type": "essentialcraft5:attunement_ascension",
 *   "gear": "essentialcraft5:computer_armor",          家族（标签 essentialcraft5:attunement/computer_armor）
 *   "parts": ["chest"],                                可省：只认这几个部位（head / chest / legs / feet / mainhand）
 *   "from_stage": 1,                                   中心那件现在是几阶（升到 from_stage + 1）
 *   "ingredients": [ 左上, 右上, 左下, 右下 ],           空位写 null；一格要好几个写 {"item": …, "count": 2}
 *                                                      或 {"ingredient": 任意原料 JSON, "count": 2}
 *   "result": { "id": … },                             可省：省了 = 同一件升一阶
 *   "mru": 70000 }
 * </pre>
 * 匹配（{@link #matches}）：中心是这个家族（和部位）、阶 = {@code from_stage}（升格配方可以等于家族最高阶，最高阶算「攒满」）、本阶同调度攒满、物品上的<b>阶戳</b> ≥ 升到下一阶要的矩阵阶
 * （{@code general.attunement.rank_gate}，默认第 n 阶要 2n − 1 阶）；四角原料对得上、数量够。工作台查配方时只有容器和世界、没有玩家
 * （漏斗进料时主人可能不在线），所以门槛只读阶戳，不读谁的矩阵阶。同调总开关关着、家族被 {@code disabled_families} 关掉时不匹配（不出产物）。
 * <p>
 * 按产物查配方时（研究手册的物品页）不列同一件升一阶的配方：{@link #getResultItem} 返回空，免得每件盔甲的配方页多出五张升阶图；
 * 升格配方照常返回产物。研究手册和 JEI 按 {@link #displayCenter} / {@link #displayResult} 画。
 */
public class AttunementAscensionRecipe extends MagicianTableRecipe implements PositionalInsertRule.SlotTest {

    /** 四角原料在容器里的下标从 1 起 */
    public static final int CORNERS = 4;

    private final ResourceLocation family;
    private final Set<EquipmentSlot> parts;
    private final int fromStage;
    private final int[] counts;
    private final ItemStack promoteTo;

    public AttunementAscensionRecipe(ResourceLocation family, Set<EquipmentSlot> parts, int fromStage,
                                     NonNullList<Ingredient> corners, int[] cornerCounts, ItemStack promoteTo, int mru) {
        super(inputs(family, corners), promoteTo, mru);
        this.family = family;
        this.parts = parts.isEmpty() ? Set.of() : EnumSet.copyOf(parts);
        this.fromStage = fromStage;
        this.counts = new int[INPUTS];
        this.counts[0] = 1;
        for (int i = 0; i < CORNERS; i++) {
            this.counts[i + 1] = i < cornerCounts.length ? Math.max(1, cornerCounts[i]) : 1;
        }
        this.promoteTo = promoteTo;
    }

    private static NonNullList<Ingredient> inputs(ResourceLocation family, NonNullList<Ingredient> corners) {
        NonNullList<Ingredient> list = NonNullList.withSize(INPUTS, Ingredient.EMPTY);
        list.set(0, Ingredient.of(AttunementFamily.tagFor(family)));
        for (int i = 0; i < CORNERS && i < corners.size(); i++) {
            list.set(i + 1, corners.get(i));
        }
        return list;
    }

    public ResourceLocation family() {
        return family;
    }

    public Set<EquipmentSlot> parts() {
        return parts;
    }

    public int fromStage() {
        return fromStage;
    }

    public int toStage() {
        return fromStage + 1;
    }

    public ItemStack promoteTo() {
        return promoteTo;
    }

    public int requiredRank() {
        return AttunementConfig.requiredRank(toStage());
    }

    // 升格的产物从 0 阶起，只写「升格要矩阵 r 阶」，不然读着像中心那件还能再升一阶；门槛照旧按 toStage 算
    @Nullable
    public Component rankNote() {
        int rank = requiredRank();
        if (rank <= 0) {
            return null;
        }
        return promoteTo.isEmpty() ? Component.translatable("guide.essentialcraft5.recipe.attunement.rank", toStage(), rank)
                : Component.translatable("guide.essentialcraft5.recipe.attunement.rank_promote", rank);
    }

    @Override
    public int countAt(int index) {
        return index >= 0 && index < INPUTS ? counts[index] : 1;
    }

    public boolean acceptsCenter(ItemStack stack) {
        AttunementFamily owner = AttunementFamily.byId(family);
        if (owner == null || stack.isEmpty() || !stack.is(owner.tag()) || !owner.active()) {
            return false;
        }
        // 同一件升一阶时中心不能已是最高阶；升格（写了 result）的中心正好是攒满的最高阶（裁决之刃要 2 阶的余烬元素剑），所以放宽到最高阶
        int highest = promoteTo.isEmpty() ? owner.maxStage() - 1 : owner.maxStage();
        if (fromStage < 0 || fromStage > highest || Attunement.stage(stack) != fromStage) {
            return false;
        }
        if (!parts.isEmpty() && !parts.contains(AttunementFamily.slotOf(stack, owner.kind()))) {
            return false;
        }
        return Attunement.points(stack) >= Attunement.need(owner, fromStage) && Attunement.rankStamp(stack) >= requiredRank();
    }

    @Override
    public boolean acceptsAt(int index, ItemStack stack) {
        if (index == 0) {
            return acceptsCenter(stack);
        }
        return index > 0 && index < INPUTS && getIngredients().get(index).test(stack);
    }

    @Override
    public boolean matches(Container container, Level level) {
        if (container.getContainerSize() < INPUTS) {
            return false;
        }
        for (int i = 0; i < INPUTS; i++) {
            ItemStack stack = container.getItem(i);
            if (!acceptsAt(i, stack) || (!stack.isEmpty() && stack.getCount() < countAt(i))) {
                return false;
            }
        }
        return true;
    }

    @Override
    public ItemStack assemble(Container container, HolderLookup.Provider registries) {
        ItemStack center = container.getItem(0);
        AttunementFamily owner = AttunementFamily.byId(family);
        if (center.isEmpty() || owner == null || !owner.active()) {
            return ItemStack.EMPTY;
        }
        return promoteTo.isEmpty() ? Attunement.ascended(center) : Attunement.promoted(center, promoteTo);
    }

    // 发阶变化事件时没有玩家
    @Override
    public void crafted(Container inputs, ItemStack result) {
        AttunementFamily owner = AttunementFamily.of(result);
        if (owner == null) {
            owner = AttunementFamily.byId(family);
        }
        if (owner != null) {
            NeoForge.EVENT_BUS.post(new AttunementStageEvent(null, result, owner, fromStage, Attunement.stage(result),
                    AttunementStageEvent.Cause.ASCENSION));
        }
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return promoteTo;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ECAttunement.ASCENSION_SERIALIZER.get();
    }

    public List<ItemStack> displayCenter() {
        List<ItemStack> out = new ArrayList<>();
        AttunementFamily owner = AttunementFamily.byId(family);
        List<ItemStack> options = owner == null ? List.of() : owner.members();
        for (ItemStack option : options) {
            if (!parts.isEmpty() && !parts.contains(AttunementFamily.slotOf(option, owner.kind()))) {
                continue;
            }
            ItemStack stack = option.copyWithCount(1);
            Attunement.set(stack, fromStage, Attunement.need(owner, fromStage));
            Attunement.stampRank(stack, requiredRank());
            out.add(stack);
        }
        return out;
    }

    public ItemStack displayResult(ItemStack center) {
        if (center.isEmpty()) {
            return ItemStack.EMPTY;
        }
        return promoteTo.isEmpty() ? Attunement.ascended(center) : Attunement.promoted(center, promoteTo);
    }

    public ItemStack[] displayInputs(int index) {
        if (index == 0) {
            return displayCenter().toArray(ItemStack[]::new);
        }
        ItemStack[] items = getIngredients().get(index).getItems();
        ItemStack[] out = new ItemStack[items.length];
        for (int i = 0; i < items.length; i++) {
            out[i] = items[i].copyWithCount(countAt(index));
        }
        return out;
    }

    public record Counted(Ingredient ingredient, int count) {
        public static final Counted EMPTY = new Counted(Ingredient.EMPTY, 1);
    }

    private static final Codec<Counted> SIZED = Codec.withAlternative(SizedIngredient.NESTED_CODEC, SizedIngredient.FLAT_CODEC)
            .xmap(sized -> new Counted(sized.ingredient(), sized.count()), counted -> new SizedIngredient(counted.ingredient(), counted.count()));

    private static final Codec<Counted> NON_EMPTY_COUNTED = Codec.withAlternative(SIZED, Ingredient.CODEC_NONEMPTY, ingredient -> new Counted(ingredient, 1))
            .validate(counted -> counted.count() >= 1 && counted.count() <= 64 ? DataResult.success(counted)
                    : DataResult.error(() -> "count 要在 1 ~ 64，实际 " + counted.count()));

    public static final Codec<Counted> COUNTED = new Codec<>() {
        @Override
        public <T> DataResult<Pair<Counted, T>> decode(DynamicOps<T> ops, T input) {
            if (input == null || input.equals(ops.empty())) {
                return DataResult.success(Pair.of(Counted.EMPTY, input));
            }
            return NON_EMPTY_COUNTED.decode(ops, input);
        }

        @Override
        public <T> DataResult<T> encode(Counted input, DynamicOps<T> ops, T prefix) {
            return input.ingredient().isEmpty() ? DataResult.success(ops.empty()) : NON_EMPTY_COUNTED.encode(input, ops, prefix);
        }
    };

    public static Codec<List<Counted>> countedList(int size) {
        return COUNTED.listOf().comapFlatMap(list -> {
            if (list.size() > size) {
                return DataResult.error(() -> "最多 " + size + " 格，实际 " + list.size());
            }
            List<Counted> out = new ArrayList<>(size);
            for (int i = 0; i < size; i++) {
                out.add(i < list.size() ? list.get(i) : Counted.EMPTY);
            }
            return DataResult.success(out);
        }, list -> list);
    }

    public static final Codec<ResourceLocation> FAMILY = Codec.STRING.comapFlatMap(raw -> {
        ResourceLocation id = AttunementConfig.familyId(raw);
        return id == null ? DataResult.error(() -> "家族名不对：" + raw) : DataResult.success(id);
    }, ResourceLocation::toString);

    public static ResourceLocation familyId(String raw) {
        ResourceLocation id = AttunementConfig.familyId(raw);
        if (id == null) {
            throw new IllegalArgumentException("家族名不对：" + raw);
        }
        return id;
    }

    private static final Codec<EquipmentSlot> PART = Codec.STRING.comapFlatMap(name -> {
        try {
            EquipmentSlot slot = EquipmentSlot.byName(name.toLowerCase(Locale.ROOT));
            if (slot != EquipmentSlot.OFFHAND) {
                return DataResult.success(slot);
            }
        } catch (IllegalArgumentException ignored) {
        }
        return DataResult.error(() -> "parts 只认 head / chest / legs / feet / mainhand，实际 " + name);
    }, EquipmentSlot::getName);

    private List<Counted> corners() {
        List<Counted> out = new ArrayList<>(CORNERS);
        for (int i = 0; i < CORNERS; i++) {
            out.add(new Counted(getIngredients().get(i + 1), counts[i + 1]));
        }
        return out;
    }

    private static AttunementAscensionRecipe create(ResourceLocation family, Set<EquipmentSlot> parts, int fromStage, List<Counted> corners,
                                                    ItemStack promoteTo, int mru) {
        NonNullList<Ingredient> ingredients = NonNullList.withSize(CORNERS, Ingredient.EMPTY);
        int[] counts = new int[CORNERS];
        for (int i = 0; i < CORNERS && i < corners.size(); i++) {
            ingredients.set(i, corners.get(i).ingredient());
            counts[i] = corners.get(i).count();
        }
        return new AttunementAscensionRecipe(family, parts, fromStage, ingredients, counts, promoteTo, mru);
    }

    public static class Serializer implements RecipeSerializer<AttunementAscensionRecipe> {

        public static final MapCodec<AttunementAscensionRecipe> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                FAMILY.fieldOf("gear").forGetter(AttunementAscensionRecipe::family),
                PART.listOf().optionalFieldOf("parts", List.of()).forGetter(recipe -> List.copyOf(recipe.parts)),
                Codec.intRange(0, Attunement.MAX_STAGE - 1).fieldOf("from_stage").forGetter(AttunementAscensionRecipe::fromStage),
                countedList(CORNERS).fieldOf("ingredients").forGetter(AttunementAscensionRecipe::corners),
                ItemStack.STRICT_CODEC.optionalFieldOf("result").forGetter(recipe -> recipe.promoteTo.isEmpty() ? Optional.empty() : Optional.of(recipe.promoteTo)),
                Codec.INT.fieldOf("mru").forGetter(MagicianTableRecipe::getMRU)
        ).apply(i, (family, parts, fromStage, corners, result, mru) -> create(family, parts.isEmpty() ? Set.of() : EnumSet.copyOf(parts),
                fromStage, corners, result.orElse(ItemStack.EMPTY), mru)));

        private static final StreamCodec<RegistryFriendlyByteBuf, Counted> COUNTED_STREAM_CODEC = StreamCodec.composite(
                Ingredient.CONTENTS_STREAM_CODEC, Counted::ingredient,
                ByteBufCodecs.VAR_INT, Counted::count,
                Counted::new);

        public static final StreamCodec<RegistryFriendlyByteBuf, AttunementAscensionRecipe> STREAM_CODEC = StreamCodec.composite(
                ResourceLocation.STREAM_CODEC, AttunementAscensionRecipe::family,
                ByteBufCodecs.VAR_INT, recipe -> partsMask(recipe.parts),
                ByteBufCodecs.VAR_INT, AttunementAscensionRecipe::fromStage,
                COUNTED_STREAM_CODEC.apply(ByteBufCodecs.list()), AttunementAscensionRecipe::corners,
                ItemStack.OPTIONAL_STREAM_CODEC, AttunementAscensionRecipe::promoteTo,
                ByteBufCodecs.VAR_INT, MagicianTableRecipe::getMRU,
                (family, mask, fromStage, corners, result, mru) -> create(family, partsOf(mask), fromStage, corners, result, mru));

        private static int partsMask(Set<EquipmentSlot> parts) {
            int mask = 0;
            for (EquipmentSlot slot : parts) {
                mask |= 1 << slot.ordinal();
            }
            return mask;
        }

        private static Set<EquipmentSlot> partsOf(int mask) {
            Set<EquipmentSlot> parts = EnumSet.noneOf(EquipmentSlot.class);
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                if ((mask & (1 << slot.ordinal())) != 0) {
                    parts.add(slot);
                }
            }
            return parts;
        }

        @Override
        public MapCodec<AttunementAscensionRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, AttunementAscensionRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    }

    public static AttunementAscensionRecipe of(ResourceLocation family, Set<EquipmentSlot> parts, int fromStage, List<Counted> corners,
                                              ItemStack promoteTo, int mru) {
        return create(family, parts, fromStage, corners, promoteTo, mru);
    }
}
