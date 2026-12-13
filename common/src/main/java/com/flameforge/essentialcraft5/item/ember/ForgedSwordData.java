package com.flameforge.essentialcraft5.item.ember;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.data.StackData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

// 原作锻炉先扣掉物品再读名字，焦点扣完是空栈，1.12 的剑全是「复合 / 复合」；锻炉现在先记下注册名再扣，这里的规则第一次真正起作用。
// 副元素用世界的随机数：原作是种子固定为 8192 的静态 Random，所有剑共用一条序列。
// MRU 仍在顶层 mru 键（MRUItemStorage），不进子标签。
public record ForgedSwordData(List<ResourceLocation> embers, List<ResourceLocation> foci, Element primary, Element secondary) {

    public static final String TAG = "ec5_forged";
    private static final String TAG_EMBERS = "embers";
    private static final String TAG_FOCI = "foci";
    private static final String TAG_PRIMARY = "primary";
    private static final String TAG_SECONDARY = "secondary";
    public static final int SLOTS = 4;

    public ForgedSwordData {
        embers = List.copyOf(embers);
        foci = List.copyOf(foci);
    }

    public enum Element {
        FIRE(7, "fire_focus"),
        WATER(3, "water_focus"),
        EARTH(8, "earth_focus"),
        AIR(8, "air_focus"),
        COMBINED(5, null);

        private static final Element[] VALUES = values();
        public static final List<Element> SINGLE = List.of(FIRE, WATER, EARTH, AIR);

        private final int damage;
        @Nullable
        private final ResourceLocation focus;

        Element(int damage, @Nullable String focus) {
            this.damage = damage;
            this.focus = focus == null ? null : EssentialCraft5.id(focus);
        }

        public int damage() {
            return damage;
        }

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }

        public String layer() {
            return this == COMBINED ? "normal" : id();
        }

        public String translationKey() {
            return "tooltip.essentialcraft5.element." + id();
        }

        @Nullable
        public ResourceLocation focus() {
            return focus;
        }

        @Nullable
        public static Element byId(String id) {
            for (Element element : VALUES) {
                if (element.id().equals(id)) {
                    return element;
                }
            }
            return null;
        }

        @Nullable
        public static Element ofFocus(@Nullable ResourceLocation id) {
            if (id == null) {
                return null;
            }
            for (Element element : SINGLE) {
                if (id.equals(element.focus)) {
                    return element;
                }
            }
            return null;
        }
    }

    public static ForgedSwordData forge(List<ResourceLocation> embers, List<ResourceLocation> foci, RandomSource random) {
        int[] counts = new int[Element.SINGLE.size()];
        for (ResourceLocation id : foci) {
            Element element = Element.ofFocus(id);
            if (element != null) {
                counts[element.ordinal()]++;
            }
        }
        Element primary = Element.COMBINED;
        for (int i = 0; i < counts.length; i++) {
            boolean most = true;
            for (int j = 0; j < counts.length; j++) {
                if (j != i && counts[i] <= counts[j]) {
                    most = false;
                    break;
                }
            }
            if (most) {
                primary = Element.SINGLE.get(i);
                break;
            }
        }
        List<Element> present = new ArrayList<>(4);
        for (Element element : Element.SINGLE) {
            if (counts[element.ordinal()] > 0) {
                present.add(element);
            }
        }
        Element secondary = present.isEmpty() ? primary : present.get(random.nextInt(present.size()));
        return new ForgedSwordData(embers, foci, primary, secondary);
    }

    // 都由存下来的注册名现算，表改了旧剑跟着变

    public Set<EmberKind> emberKinds() {
        Set<EmberKind> kinds = EnumSet.noneOf(EmberKind.class);
        for (ResourceLocation id : embers) {
            EmberKind kind = EmberKind.byId(id);
            if (kind != null) {
                kinds.add(kind);
            }
        }
        return kinds;
    }

    public List<EmberEffect.Combo> combos() {
        return EmberEffect.combosOf(emberKinds());
    }

    // 不封顶，封顶在 ForgedElementalSwordItem.emberBonus
    public int emberDamage() {
        int sum = 0;
        for (EmberEffect.Combo combo : combos()) {
            sum += combo.damage();
        }
        return sum;
    }

    public Set<EmberEffect> effects() {
        Set<EmberEffect> effects = EnumSet.noneOf(EmberEffect.class);
        for (EmberEffect.Combo combo : combos()) {
            effects.addAll(combo.effects());
        }
        return effects;
    }

    // 不封顶，剑的属性和提示用 ForgedElementalSwordItem.attackBonus
    public int attackDamage() {
        return primary.damage() + emberDamage();
    }

    public static boolean isForged(ItemStack stack) {
        return StackData.peekOrNull(stack, TAG) != null;
    }

    public static Optional<ForgedSwordData> read(ItemStack stack) {
        CompoundTag tag = StackData.peekOrNull(stack, TAG);
        return tag == null ? Optional.empty() : Optional.of(load(tag));
    }

    public static ForgedSwordData load(CompoundTag tag) {
        Element primary = Element.byId(tag.getString(TAG_PRIMARY));
        Element secondary = Element.byId(tag.getString(TAG_SECONDARY));
        primary = primary == null ? Element.COMBINED : primary;
        return new ForgedSwordData(ids(tag.getList(TAG_EMBERS, Tag.TAG_STRING)), ids(tag.getList(TAG_FOCI, Tag.TAG_STRING)),
                primary, secondary == null ? primary : secondary);
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.put(TAG_EMBERS, list(embers));
        tag.put(TAG_FOCI, list(foci));
        tag.putString(TAG_PRIMARY, primary.id());
        tag.putString(TAG_SECONDARY, secondary.id());
        return tag;
    }

    public void writeTo(ItemStack stack) {
        CompoundTag saved = save();
        StackData.edit(stack, d -> d.put(TAG, saved));
    }

    // 渲染线程每帧都调，只读两个字符串
    public static String modelKey(ItemStack stack) {
        CompoundTag tag = StackData.peekOrNull(stack, TAG);
        if (tag == null) {
            return modelKey(Element.COMBINED, Element.COMBINED);
        }
        Element primary = Element.byId(tag.getString(TAG_PRIMARY));
        Element secondary = Element.byId(tag.getString(TAG_SECONDARY));
        primary = primary == null ? Element.COMBINED : primary;
        return modelKey(primary, secondary == null ? primary : secondary);
    }

    public static String modelKey(Element bottom, Element top) {
        return bottom.layer() + "/" + top.layer();
    }

    private static List<ResourceLocation> ids(ListTag list) {
        if (list.isEmpty()) {
            return Collections.emptyList();
        }
        List<ResourceLocation> out = new ArrayList<>(Math.min(list.size(), SLOTS));
        for (int i = 0; i < list.size() && out.size() < SLOTS; i++) {
            ResourceLocation id = ResourceLocation.tryParse(list.getString(i));
            if (id != null) {
                out.add(id);
            }
        }
        return out;
    }

    private static ListTag list(List<ResourceLocation> ids) {
        ListTag list = new ListTag();
        for (ResourceLocation id : ids) {
            list.add(StringTag.valueOf(id.toString()));
        }
        return list;
    }
}
