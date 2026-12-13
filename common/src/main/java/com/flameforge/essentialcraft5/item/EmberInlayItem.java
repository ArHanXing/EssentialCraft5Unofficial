package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.data.StackData;
import com.flameforge.essentialcraft5.item.ember.EmberEffect;
import com.flameforge.essentialcraft5.item.ember.EmberKind;
import com.flameforge.essentialcraft5.registry.ECTags;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.Tags;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

// 只给命中效果，不加伤害；只加伤害的 13 对和「混沌 + 阴燃」（伤害 + 反噬）做不出，配方照同一张表生成。
// 能嵌的武器只认通用规则和本模组的标签，不认具体模组。
public class EmberInlayItem extends Item implements CreativeVariants {

    public static final String EMBERS_TAG = "essentialcraft5:embers";
    public static final String INLAY_TAG = "essentialcraft5:inlay";

    // 默认空，给整合包作者加别的模组的武器
    public static final TagKey<Item> INLAYABLE = ECTags.modItem("inlayable");
    public static final TagKey<Item> INLAY_BLACKLIST = ECTags.modItem("inlay_blacklist");

    /**
     * 两层的染色（按 {@link EmberKind} 的顺序）：取各自贴图里发光纹路的颜色再提亮，乘在灰度余烬上要亮、要饱和。
     * 几对相近的拉开了：混沌偏琥珀、和燃烧分开；阴燃偏绯红；腐化偏靛蓝、和魔力分开；水晶带一点冰蓝，免得和合金混在一起。
     * 酸蚀黄绿、混沌橙、阴燃绯红、腐化靛紫、水晶冷白、神圣青绿、魔力亮紫、燃烧猩红。
     */
    private static final int[] TINTS = {0xA8EC1E, 0xFF8A1A, 0xC4243A, 0x5A36D8, 0xE0F0FF, 0x22C8C0, 0xB45CFF, 0xFF3C24};

    // 标签默认是空的，测试世界里没法临时往标签里加东西
    @Nullable
    private static volatile Predicate<ItemStack> testBlacklist;

    public EmberInlayItem(Properties properties) {
        super(properties);
    }

    // GameTest 用 setTestOverrides，同一段同步代码里设、测、置回 null
    public static final class Config {

        public static final boolean DEFAULT_ENABLED = true;
        public static final int DEFAULT_MRU_PER_HIT = 50;
        public static final int DEFAULT_ANVIL_LEVELS = 10;

        private static ModConfigSpec.BooleanValue enabled;
        private static ModConfigSpec.IntValue mruPerHit;
        private static ModConfigSpec.IntValue anvilLevels;

        @Nullable
        private static volatile Boolean testEnabled;
        @Nullable
        private static volatile Integer testMruPerHit;
        @Nullable
        private static volatile Integer testAnvilLevels;

        private Config() {
        }

        public static void define(ModConfigSpec.Builder builder) {
            builder.comment("Ember Inlay: put a pair of embers into any weapon on an anvil.", "余烬嵌片：在铁砧上把一对余烬的效果嵌进武器").push("ember_inlay");
            enabled = builder.comment("Whether inlays can be applied on an anvil and whether inlaid weapons trigger their effects.",
                            "铁砧能不能嵌、已经嵌好的武器触不触发效果")
                    .define("enabled", DEFAULT_ENABLED);
            mruPerHit = builder.comment("MRU spent per landed hit (taken from MRU storages you carry). Not enough MRU = no effect; the damage is never changed.",
                            "每次打实扣多少 MRU（从身上的储存物品扣）；扣不起就不触发，伤害本身从不改变")
                    .defineInRange("mru_per_hit", DEFAULT_MRU_PER_HIT, 0, 100_000);
            anvilLevels = builder.comment("Experience levels the anvil charges for inlaying (an old inlay is replaced, not returned).",
                            "在铁砧上嵌一次花多少级经验（旧的嵌片被换掉，不退）")
                    .defineInRange("anvil_levels", DEFAULT_ANVIL_LEVELS, 1, 39);
            builder.pop();
        }

        public static boolean enabled() {
            Boolean test = testEnabled;
            if (test != null) {
                return test;
            }
            return enabled == null ? DEFAULT_ENABLED : ECConfig.get(enabled);
        }

        public static int mruPerHit() {
            Integer test = testMruPerHit;
            if (test != null) {
                return test;
            }
            return mruPerHit == null ? DEFAULT_MRU_PER_HIT : ECConfig.get(mruPerHit);
        }

        public static int anvilLevels() {
            Integer test = testAnvilLevels;
            if (test != null) {
                return test;
            }
            return anvilLevels == null ? DEFAULT_ANVIL_LEVELS : ECConfig.get(anvilLevels);
        }

        public static void setTestOverrides(@Nullable Boolean enabled, @Nullable Integer mruPerHit, @Nullable Integer anvilLevels) {
            testEnabled = enabled;
            testMruPerHit = mruPerHit;
            testAnvilLevels = anvilLevels;
        }
    }

    // 按注册名排好序，NBT 里就是这个顺序
    public record Pair(EmberKind first, EmberKind second) {

        @Nullable
        public static Pair of(EmberKind x, EmberKind y) {
            if (x == null || y == null || x == y) {
                return null;
            }
            return x.id().toString().compareTo(y.id().toString()) <= 0 ? new Pair(x, y) : new Pair(y, x);
        }

        // 28 对都在表里，一定查得到
        @Nullable
        public EmberEffect.Combo combo() {
            return EmberEffect.combo(first, second);
        }

        public Set<EmberEffect> effects() {
            EmberEffect.Combo combo = combo();
            return combo == null ? Set.of() : combo.effects();
        }

        ListTag toTag() {
            ListTag list = new ListTag();
            list.add(StringTag.valueOf(first.id().toString()));
            list.add(StringTag.valueOf(second.id().toString()));
            return list;
        }

        @Nullable
        static Pair fromTag(@Nullable CompoundTag root, String key) {
            if (root == null || !root.contains(key, Tag.TAG_LIST)) {
                return null;
            }
            ListTag list = root.getList(key, Tag.TAG_STRING);
            if (list.size() != 2) {
                return null;
            }
            return of(EmberKind.byId(ResourceLocation.tryParse(list.getString(0))), EmberKind.byId(ResourceLocation.tryParse(list.getString(1))));
        }
    }

    public static List<Pair> craftablePairs() {
        List<Pair> out = new ArrayList<>();
        for (EmberEffect.Combo combo : EmberEffect.COMBOS) {
            if (craftable(combo)) {
                out.add(Pair.of(combo.a(), combo.b()));
            }
        }
        return out;
    }

    // 「混沌 + 阴燃」是伤害 + 反噬，只剩代价，不做
    public static boolean craftable(EmberEffect.Combo combo) {
        return !combo.effects().isEmpty() && !(combo.damage() > 0 && combo.effects().equals(Set.of(EmberEffect.DAMAGE_SELF)));
    }

    public ItemStack create(Pair pair) {
        ItemStack stack = new ItemStack(this);
        StackData.edit(stack, d -> d.put(EMBERS_TAG, pair.toTag()));
        return stack;
    }

    public static Optional<Pair> embers(ItemStack stack) {
        if (stack.isEmpty() || !(stack.getItem() instanceof EmberInlayItem)) {
            return Optional.empty();
        }
        return Optional.ofNullable(Pair.fromTag(StackData.peekOrNull(stack), EMBERS_TAG));
    }

    public static Optional<Pair> inlayOf(ItemStack weapon) {
        return weapon.isEmpty() ? Optional.empty() : Optional.ofNullable(Pair.fromTag(StackData.peekOrNull(weapon), INLAY_TAG));
    }

    public static void setInlay(ItemStack weapon, Pair pair) {
        StackData.edit(weapon, d -> d.put(INLAY_TAG, pair.toTag()));
    }

    public static boolean isInlayable(ItemStack stack) {
        if (stack.isEmpty() || stack.getCount() != 1) {
            return false;
        }
        Item item = stack.getItem();
        Predicate<ItemStack> extra = testBlacklist;
        if (item instanceof EmberInlayItem || item instanceof ForgedElementalSwordItem || stack.is(INLAY_BLACKLIST)
                || (extra != null && extra.test(stack))) {
            return false;
        }
        if (stack.is(INLAYABLE) || item instanceof ProjectileWeaponItem || item instanceof TridentItem || stack.is(Tags.Items.TOOLS)) {
            return true;
        }
        for (ItemAttributeModifiers.Entry entry : stack.getAttributeModifiers().modifiers()) {
            if (entry.attribute().is(Attributes.ATTACK_DAMAGE) && entry.slot().test(EquipmentSlot.MAINHAND) && entry.modifier().amount() > 0D) {
                return true;
            }
        }
        return false;
    }

    public static void setTestBlacklist(@Nullable Predicate<ItemStack> predicate) {
        testBlacklist = predicate;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        Optional<Pair> pair = embers(stack);
        if (pair.isEmpty()) {
            tooltip.add(Component.translatable("tooltip.essentialcraft5.ember_inlay.blank").withStyle(ChatFormatting.GRAY));
            return;
        }
        tooltip.add(Component.translatable("tooltip.essentialcraft5.ember_inlay.pair", emberName(pair.get().first()), emberName(pair.get().second()))
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.essentialcraft5.ember_inlay.effects", effectNames(pair.get())).withStyle(ChatFormatting.GOLD));
        tooltip.add(MRUStaffItem.usage("tooltip.essentialcraft5.ember_inlay.use", Config.anvilLevels()));
        tooltip.add(MRUStaffItem.usage("tooltip.essentialcraft5.ember_inlay.cost", Config.mruPerHit()));
    }

    public static MutableComponent emberName(EmberKind kind) {
        return Component.translatable("tooltip.essentialcraft5.ember_kind." + kind.name().toLowerCase(Locale.ROOT)).withStyle(style -> style.withColor(TINTS[kind.ordinal()]));
    }

    public static MutableComponent effectNames(Pair pair) {
        MutableComponent out = Component.empty();
        boolean first = true;
        for (EmberEffect effect : pair.effects()) {
            if (!first) {
                out.append(Component.translatable("tooltip.essentialcraft5.forged_elemental_sword.separator"));
            }
            out.append(Component.translatable(effect.translationKey()));
            first = false;
        }
        return out;
    }

    public static int tint(ItemStack stack, int tintIndex) {
        if (tintIndex <= 0) {
            return -1;
        }
        Optional<Pair> pair = embers(stack);
        if (pair.isEmpty()) {
            return 0xB0B0B0;
        }
        EmberKind kind = tintIndex == 1 ? pair.get().first() : pair.get().second();
        return TINTS[kind.ordinal()];
    }

    @Override
    public List<ItemStack> creativeVariants() {
        List<ItemStack> out = new ArrayList<>();
        for (Pair pair : craftablePairs()) {
            out.add(create(pair));
        }
        return out;
    }
}
