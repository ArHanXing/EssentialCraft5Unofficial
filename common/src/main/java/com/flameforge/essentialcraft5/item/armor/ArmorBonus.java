package com.flameforge.essentialcraft5.item.armor;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ArmorItem;
import net.minecraftforge.registries.ForgeRegistries;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;

// 走原版属性系统、脱下自动去掉，不要每刻改属性（原作每刻写 stepHeight，会覆盖别的模组）。
// 同一属性、同一运算方式写两次会合并成一条：同 UUID 的修饰符加两次原版会抛异常。
public final class ArmorBonus {

    private static final ArmorBonus NONE = new ArmorBonus(List.of());

    private record Entry(Supplier<? extends Attribute> attribute, double amount, AttributeModifier.Operation operation) {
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

    public ArmorBonus add(Supplier<? extends Attribute> attribute, double amount, AttributeModifier.Operation operation) {
        List<Entry> list = new ArrayList<>(entries);
        list.add(new Entry(Objects.requireNonNull(attribute), amount, Objects.requireNonNull(operation)));
        return new ArmorBonus(List.copyOf(list));
    }

    public boolean isEmpty() {
        return entries.isEmpty();
    }

    private static final class Sum {
        final Attribute attribute;
        final AttributeModifier.Operation operation;
        double amount;

        Sum(Attribute attribute, AttributeModifier.Operation operation) {
            this.attribute = attribute;
            this.operation = operation;
        }
    }

    // 要在注册表建好之后调
    public Multimap<Attribute, AttributeModifier> modifiers(ArmorItem.Type type) {
        Map<String, Sum> merged = new LinkedHashMap<>();
        for (Entry entry : entries) {
            Attribute attribute = entry.attribute().get();
            ResourceLocation id = ForgeRegistries.ATTRIBUTES.getKey(attribute);
            String key = (id == null ? attribute.getDescriptionId() : id.toString()) + "/" + entry.operation().name();
            merged.computeIfAbsent(key, k -> new Sum(attribute, entry.operation())).amount += entry.amount();
        }
        ImmutableMultimap.Builder<Attribute, AttributeModifier> builder = ImmutableMultimap.builder();
        merged.forEach((key, sum) -> builder.put(sum.attribute,
                new AttributeModifier(uuid(type, key), "essentialcraft5 armor bonus", sum.amount, sum.operation)));
        return builder.build();
    }

    // 换装时原版按 UUID 去掉旧修饰符，随机 UUID 会越叠越多
    public static UUID uuid(ArmorItem.Type type, String attributeAndOperation) {
        String seed = EssentialCraft5.MODID + ":armor_bonus/" + type.getName() + "/" + attributeAndOperation;
        return UUID.nameUUIDFromBytes(seed.getBytes(StandardCharsets.UTF_8));
    }
}
