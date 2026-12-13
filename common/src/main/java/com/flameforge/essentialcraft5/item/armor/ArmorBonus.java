package com.flameforge.essentialcraft5.item.armor;

import com.flameforge.essentialcraft5.data.ECModifierIds;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.component.ItemAttributeModifiers;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

// 走原版属性系统、脱下自动去掉，不要每刻改属性（原作每刻写 stepHeight，会覆盖别的模组）。
// 同一属性、同一运算方式写两次会合并成一条：同 id 的修饰符加两次原版会抛异常。
public final class ArmorBonus {

    private static final ArmorBonus NONE = new ArmorBonus(List.of());

    private record Entry(Supplier<? extends Holder<Attribute>> attribute, double amount, AttributeModifier.Operation operation) {
    }

    private final List<Entry> entries;

    private ArmorBonus(List<Entry> entries) {
        this.entries = entries;
    }

    public static ArmorBonus none() {
        return NONE;
    }

    public static ArmorBonus of() {
        return NONE;
    }

    public ArmorBonus add(Holder<Attribute> attribute, double amount, AttributeModifier.Operation operation) {
        Objects.requireNonNull(attribute);
        return add(() -> attribute, amount, operation);
    }

    public ArmorBonus add(Supplier<? extends Holder<Attribute>> attribute, double amount, AttributeModifier.Operation operation) {
        List<Entry> list = new ArrayList<>(entries);
        list.add(new Entry(Objects.requireNonNull(attribute), amount, Objects.requireNonNull(operation)));
        return new ArmorBonus(List.copyOf(list));
    }

    public boolean isEmpty() {
        return entries.isEmpty();
    }

    private static final class Sum {
        final Holder<Attribute> attribute;
        final AttributeModifier.Operation operation;
        double amount;

        Sum(Holder<Attribute> attribute, AttributeModifier.Operation operation) {
            this.attribute = attribute;
            this.operation = operation;
        }
    }

    // 要在注册表建好之后调
    public ItemAttributeModifiers modifiers(ArmorItem.Type type) {
        ItemAttributeModifiers.Builder builder = ItemAttributeModifiers.builder();
        addTo(builder, type);
        return builder.build();
    }

    public void addTo(ItemAttributeModifiers.Builder builder, ArmorItem.Type type) {
        Map<String, Sum> merged = new LinkedHashMap<>();
        for (Entry entry : entries) {
            Holder<Attribute> attribute = entry.attribute().get();
            String name = attribute.unwrapKey().map(k -> k.location().toString()).orElseGet(() -> attribute.value().getDescriptionId());
            String key = name + "/" + entry.operation().name();
            merged.computeIfAbsent(key, k -> new Sum(attribute, entry.operation())).amount += entry.amount();
        }
        EquipmentSlotGroup group = EquipmentSlotGroup.bySlot(type.getSlot());
        merged.forEach((key, sum) -> builder.add(sum.attribute, new AttributeModifier(id(type, key), sum.amount, sum.operation), group));
    }

    // 换装时原版按 id 去掉旧修饰符，id 不固定的话会越叠越多
    public static ResourceLocation id(ArmorItem.Type type, String attributeAndOperation) {
        return ECModifierIds.armorBonus(type.getName(), attributeAndOperation);
    }
}
