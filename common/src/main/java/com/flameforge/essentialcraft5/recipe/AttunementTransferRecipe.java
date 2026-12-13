package com.flameforge.essentialcraft5.recipe;

import com.flameforge.essentialcraft5.data.StackData;
import com.flameforge.essentialcraft5.item.attunement.Attunement;
import com.flameforge.essentialcraft5.item.attunement.AttunementFamily;
import com.flameforge.essentialcraft5.recipe.AttunementAscensionRecipe.Counted;
import com.flameforge.essentialcraft5.registry.ECAttunement;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

// 旧件留在左上角（工作台只有一个输出格），只清同调度和累计，阶照留；只在同一条线（AttunementFamily#line()）里转，剑和枪不能互转。
// 没写 family 的只从低档家族转到高档；写了的只认这个家族、同家族之间也能转：枪这条线只有一个家族，换一把枪靠它带走一半。
// 余烬元素剑 → 裁决之刃不走这里，升格配方自带一半。
// JSON：kind（armor / weapon）、family（可省）、ingredients（右上、左下、右下，可带 count）、mru
public class AttunementTransferRecipe extends MagicianTableRecipe implements PositionalInsertRule.SlotTest {

    public static final int OLD_SLOT = 1;
    private static final int FIRST_EXTRA = 2;
    private static final int EXTRAS = 3;

    private final AttunementFamily.Kind kind;
    @Nullable
    private final ResourceLocation family;
    private final int[] counts;

    public AttunementTransferRecipe(AttunementFamily.Kind kind, NonNullList<Ingredient> extras, int[] extraCounts, int mru) {
        this(kind, null, extras, extraCounts, mru);
    }

    public AttunementTransferRecipe(AttunementFamily.Kind kind, @Nullable ResourceLocation family, NonNullList<Ingredient> extras,
                                    int[] extraCounts, int mru) {
        super(inputs(kind, family, extras), ItemStack.EMPTY, mru);
        this.kind = kind;
        this.family = family;
        this.counts = new int[INPUTS];
        this.counts[0] = 1;
        this.counts[OLD_SLOT] = 1;
        for (int i = 0; i < EXTRAS; i++) {
            this.counts[FIRST_EXTRA + i] = i < extraCounts.length ? Math.max(1, extraCounts[i]) : 1;
        }
    }

    private static NonNullList<Ingredient> inputs(AttunementFamily.Kind kind, @Nullable ResourceLocation family, NonNullList<Ingredient> extras) {
        NonNullList<Ingredient> list = NonNullList.withSize(INPUTS, Ingredient.EMPTY);
        Ingredient gear = family != null ? Ingredient.of(AttunementFamily.tagFor(family)) : gearOf(kind);
        list.set(0, gear);
        list.set(OLD_SLOT, gear);
        for (int i = 0; i < EXTRAS && i < extras.size(); i++) {
            list.set(FIRST_EXTRA + i, extras.get(i));
        }
        return list;
    }

    // 家族登记在配方加载之前就做完了，这里可以直接取
    private static Ingredient gearOf(AttunementFamily.Kind kind) {
        return Ingredient.fromValues(AttunementFamily.all().stream()
                .filter(family -> family.kind() == kind)
                .map(family -> (Ingredient.Value) new Ingredient.TagValue(family.tag())));
    }

    public AttunementFamily.Kind kind() {
        return kind;
    }

    @Nullable
    public ResourceLocation family() {
        return family;
    }

    @Override
    public int countAt(int index) {
        return index >= 0 && index < INPUTS ? counts[index] : 1;
    }

    @Override
    public boolean acceptsAt(int index, ItemStack stack) {
        if (index == 0) {
            AttunementFamily family = familyOf(stack);
            return family != null && family.active() && Attunement.stage(stack) == 0 && Attunement.need(stack) > Attunement.points(stack);
        }
        if (index == OLD_SLOT) {
            return familyOf(stack) != null && Attunement.total(stack) > 0;
        }
        return index > 0 && index < INPUTS && getIngredients().get(index).test(stack);
    }

    // 新件、旧件只许手放：任何攒过点的同调盔甲都像旧件、0 阶没攒满的都像新件，漏斗会塞进配不成对的东西卡住工作台。
    // 转移完旧件也要玩家自己取回
    @Override
    public boolean automatable(int index) {
        return index != 0 && index != OLD_SLOT;
    }

    @Nullable
    private AttunementFamily familyOf(ItemStack stack) {
        AttunementFamily found = AttunementFamily.of(stack);
        if (found == null || found.kind() != kind) {
            return null;
        }
        return family == null || family.equals(found.id()) ? found : null;
    }

    public boolean pairs(ItemStack newPiece, ItemStack oldPiece) {
        AttunementFamily to = familyOf(newPiece);
        AttunementFamily from = familyOf(oldPiece);
        if (to == null || from == null || from.line() != to.line()) {
            return false;
        }
        if (family == null && from.tier() >= to.tier()) {
            return false;
        }
        if (AttunementFamily.slotOf(newPiece, kind) != AttunementFamily.slotOf(oldPiece, kind)) {
            return false;
        }
        return Attunement.transferAmount(oldPiece, newPiece) > 0;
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
        return pairs(container.getItem(0), container.getItem(OLD_SLOT));
    }

    @Override
    public ItemStack assemble(Container container, HolderLookup.Provider registries) {
        ItemStack newPiece = container.getItem(0);
        ItemStack oldPiece = container.getItem(OLD_SLOT);
        AttunementFamily family = familyOf(newPiece);
        if (family == null || !family.active() || !pairs(newPiece, oldPiece)) {
            return ItemStack.EMPTY;
        }
        ItemStack out = newPiece.copyWithCount(1);
        Attunement.addPoints(out, Attunement.transferAmount(oldPiece, out));
        Attunement.stampRank(out, Attunement.rankStamp(oldPiece));
        return out;
    }

    @Override
    @Nullable
    public ItemStack remainderAt(int index, ItemStack inSlot) {
        return index == OLD_SLOT && !inSlot.isEmpty() ? Attunement.cleared(inSlot) : null;
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return ItemStack.EMPTY;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ECAttunement.TRANSFER_SERIALIZER.get();
    }

    public static final int DISPLAY_OLD_TOTAL = 1000;

    public ItemStack[] displayInputs(int index) {
        if (index == 0 || index == OLD_SLOT) {
            List<ItemStack> out = new ArrayList<>();
            for (ItemStack[] pair : displayPairs()) {
                out.add(pair[index == 0 ? 0 : 1]);
            }
            return out.toArray(ItemStack[]::new);
        }
        ItemStack[] items = getIngredients().get(index).getItems();
        ItemStack[] out = new ItemStack[items.length];
        for (int i = 0; i < items.length; i++) {
            out[i] = items[i].copyWithCount(countAt(index));
        }
        return out;
    }

    public List<ItemStack[]> displayPairs() {
        if (family != null) {
            return sameFamilyPairs();
        }
        AttunementFamily low = null;
        AttunementFamily high = null;
        for (AttunementFamily family : AttunementFamily.all()) {
            if (family.kind() != kind) {
                continue;
            }
            if (low == null || family.tier() < low.tier()) {
                low = family;
            }
            if (high == null || family.tier() > high.tier()) {
                high = family;
            }
        }
        List<ItemStack[]> out = new ArrayList<>();
        if (low == null || high == null || low == high) {
            return out;
        }
        List<ItemStack> olds = low.members();
        for (ItemStack neu : high.members()) {
            for (ItemStack old : olds) {
                if (AttunementFamily.slotOf(old, kind) == AttunementFamily.slotOf(neu, kind)) {
                    ItemStack oldCopy = old.copyWithCount(1);
                    Attunement.set(oldCopy, 1, 0);
                    StackData.edit(oldCopy, Attunement.TAG, d -> d.putInt(Attunement.KEY_TOTAL, DISPLAY_OLD_TOTAL));
                    out.add(new ItemStack[]{neu.copyWithCount(1), oldCopy});
                    break;
                }
            }
        }
        return out;
    }

    private List<ItemStack[]> sameFamilyPairs() {
        List<ItemStack[]> out = new ArrayList<>();
        AttunementFamily only = AttunementFamily.byId(family);
        if (only == null) {
            return out;
        }
        List<ItemStack> members = only.members();
        for (int i = 0; i < members.size(); i++) {
            ItemStack oldCopy = members.get((i + members.size() - 1) % members.size()).copyWithCount(1);
            Attunement.set(oldCopy, 1, 0);
            StackData.edit(oldCopy, Attunement.TAG, d -> d.putInt(Attunement.KEY_TOTAL, DISPLAY_OLD_TOTAL));
            out.add(new ItemStack[]{members.get(i).copyWithCount(1), oldCopy});
        }
        return out;
    }

    public ItemStack displayResult(ItemStack newPiece, ItemStack oldPiece) {
        if (newPiece.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack out = newPiece.copyWithCount(1);
        Attunement.addPoints(out, Attunement.transferAmount(oldPiece, out));
        return out;
    }

    private List<Counted> extras() {
        List<Counted> out = new ArrayList<>(EXTRAS);
        for (int i = 0; i < EXTRAS; i++) {
            out.add(new Counted(getIngredients().get(FIRST_EXTRA + i), counts[FIRST_EXTRA + i]));
        }
        return out;
    }

    public static class Serializer implements RecipeSerializer<AttunementTransferRecipe> {

        private static final Codec<AttunementFamily.Kind> KIND = Codec.STRING.comapFlatMap(name -> {
            try {
                return DataResult.success(AttunementFamily.Kind.valueOf(name.toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException e) {
                return DataResult.error(() -> "kind 只认 armor / weapon，实际 " + name);
            }
        }, kind -> kind.name().toLowerCase(Locale.ROOT));

        public static final MapCodec<AttunementTransferRecipe> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                KIND.fieldOf("kind").forGetter(AttunementTransferRecipe::kind),
                AttunementAscensionRecipe.FAMILY.optionalFieldOf("family").forGetter(recipe -> Optional.ofNullable(recipe.family)),
                AttunementAscensionRecipe.countedList(EXTRAS).fieldOf("ingredients").forGetter(AttunementTransferRecipe::extras),
                Codec.INT.fieldOf("mru").forGetter(MagicianTableRecipe::getMRU)
        ).apply(i, (kind, family, extras, mru) -> of(kind, family.orElse(null), extras, mru)));

        private static final StreamCodec<RegistryFriendlyByteBuf, Counted> COUNTED_STREAM_CODEC = StreamCodec.composite(
                Ingredient.CONTENTS_STREAM_CODEC, Counted::ingredient,
                ByteBufCodecs.VAR_INT, Counted::count,
                Counted::new);

        public static final StreamCodec<RegistryFriendlyByteBuf, AttunementTransferRecipe> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT.map(ordinal -> AttunementFamily.Kind.values()[ordinal], Enum::ordinal), AttunementTransferRecipe::kind,
                ByteBufCodecs.optional(ResourceLocation.STREAM_CODEC), recipe -> Optional.ofNullable(recipe.family),
                COUNTED_STREAM_CODEC.apply(ByteBufCodecs.list()), AttunementTransferRecipe::extras,
                ByteBufCodecs.VAR_INT, MagicianTableRecipe::getMRU,
                (kind, family, extras, mru) -> of(kind, family.orElse(null), extras, mru));

        @Override
        public MapCodec<AttunementTransferRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, AttunementTransferRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    }

    public static AttunementTransferRecipe of(AttunementFamily.Kind kind, List<Counted> extras, int mru) {
        return of(kind, null, extras, mru);
    }

    public static AttunementTransferRecipe of(AttunementFamily.Kind kind, @Nullable ResourceLocation family, List<Counted> extras, int mru) {
        NonNullList<Ingredient> ingredients = NonNullList.withSize(EXTRAS, Ingredient.EMPTY);
        int[] counts = new int[EXTRAS];
        for (int i = 0; i < EXTRAS && i < extras.size(); i++) {
            ingredients.set(i, extras.get(i).ingredient());
            counts[i] = extras.get(i).count();
        }
        return new AttunementTransferRecipe(kind, family, ingredients, counts, mru);
    }
}
