package com.flameforge.essentialcraft5.item.attunement;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.IPlayerData;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

// 成员按物品标签 essentialcraft5:attunement/<家族> 认，数据包往标签里加了别的物品也认；加家族照样调 register，再往标签源里加成员、跑 runData。
public final class AttunementFamily {

    public enum Kind {
        ARMOR(IPlayerData.BudgetKind.ARMOR),
        WEAPON(IPlayerData.BudgetKind.WEAPON);

        private final IPlayerData.BudgetKind budget;

        Kind(IPlayerData.BudgetKind budget) {
            this.budget = budget;
        }

        public IPlayerData.BudgetKind budget() {
            return budget;
        }
    }

    public enum Line {
        BLADE, GUN, ARMOR
    }

    private static final Map<ResourceLocation, AttunementFamily> FAMILIES = Collections.synchronizedMap(new LinkedHashMap<>());

    private final ResourceLocation id;
    private final Kind kind;
    private final int maxStage;
    private final int tier;
    private final Line line;
    private final TagKey<Item> tag;

    private AttunementFamily(ResourceLocation id, Kind kind, int maxStage, int tier, Line line) {
        this.id = id;
        this.kind = kind;
        this.maxStage = maxStage;
        this.tier = tier;
        this.line = line;
        this.tag = tagFor(id);
    }

    public static TagKey<Item> tagFor(ResourceLocation id) {
        return TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(id.getNamespace(), "attunement/" + id.getPath()));
    }

    // mod 构造期调；tier 是档位，同调转移只许从小档转到同种的大档
    public static AttunementFamily register(ResourceLocation id, Kind kind, int maxStage, int tier) {
        return register(id, kind, maxStage, tier, kind == Kind.ARMOR ? Line.ARMOR : Line.BLADE);
    }

    public static AttunementFamily register(ResourceLocation id, Kind kind, int maxStage, int tier, Line line) {
        AttunementFamily family = new AttunementFamily(id, kind, Math.max(1, Math.min(Attunement.MAX_STAGE, maxStage)), tier,
                kind == Kind.ARMOR ? Line.ARMOR : line);
        FAMILIES.put(id, family);
        return family;
    }

    public static AttunementFamily register(String path, Kind kind, int maxStage, int tier) {
        return register(EssentialCraft5.id(path), kind, maxStage, tier);
    }

    public static AttunementFamily register(String path, Kind kind, int maxStage, int tier, Line line) {
        return register(EssentialCraft5.id(path), kind, maxStage, tier, line);
    }

    @Nullable
    public static AttunementFamily byId(@Nullable ResourceLocation id) {
        return id == null ? null : FAMILIES.get(id);
    }

    public static Collection<AttunementFamily> all() {
        synchronized (FAMILIES) {
            return java.util.List.copyOf(FAMILIES.values());
        }
    }

    // 一件物品只该在一个家族里，真有重复时取先登记的
    @Nullable
    public static AttunementFamily of(ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        for (AttunementFamily family : all()) {
            if (stack.is(family.tag)) {
                return family;
            }
        }
        return null;
    }

    public static EquipmentSlot slotOf(ItemStack stack, Kind kind) {
        if (kind == Kind.ARMOR && stack.getItem() instanceof ArmorItem armor) {
            return armor.getEquipmentSlot();
        }
        return EquipmentSlot.MAINHAND;
    }

    public ResourceLocation id() {
        return id;
    }

    public Kind kind() {
        return kind;
    }

    public int maxStage() {
        return maxStage;
    }

    public int tier() {
        return tier;
    }

    public Line line() {
        return line;
    }

    public TagKey<Item> tag() {
        return tag;
    }

    // 不经 Ingredient.getItems()：Forge 会给空标签塞一个屏障方块占位，还没有成员的家族标签就是空的
    public java.util.List<ItemStack> members() {
        java.util.List<ItemStack> out = new java.util.ArrayList<>();
        for (net.minecraft.core.Holder<Item> holder : net.minecraft.core.registries.BuiltInRegistries.ITEM.getTagOrEmpty(tag)) {
            out.add(new ItemStack(holder));
        }
        return out;
    }

    public boolean active() {
        return AttunementConfig.familyActive(id);
    }

    @Override
    public String toString() {
        return id.toString();
    }
}
