package com.flameforge.essentialcraft5.item.armor;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import org.jetbrains.annotations.Nullable;

// 护甲、韧性、击退抗性用原版同部位的修饰符 id，别的模组认得出是盔甲本身的数值；改了配置，已经穿着的要换一次装才更新。
// 数额为 0 也照放：原版脱装时按旧物品现在算出的表去掉修饰符，穿着时配置热改成 0、表里没这一条的话，穿上时加的那条一直去不掉。
public final class ConfiguredArmorStats {

    // maxHealth 按生命值算，2 = 一颗心；movementSpeed 是 ADDITION，玩家基础 0.1
    public record Piece(double armor, double toughness, double knockbackResistance, double maxHealth, double movementSpeed) {

        public static Piece of(double armor, double toughness, double knockbackResistance, double maxHealth) {
            return new Piece(armor, toughness, knockbackResistance, maxHealth, 0D);
        }
    }

    private record Cached(Piece piece, ItemAttributeModifiers modifiers) {
    }

    private final ArmorItem.Type type;
    private final String key;
    private final boolean configuredSpeed;
    private final ArmorBonus bonus;
    @Nullable
    private volatile Cached cached;

    // key 用来生成生命、移速修饰符的 id：同一套四件用同一个，不同套装不能重
    public ConfiguredArmorStats(ArmorItem.Type type, String key, boolean configuredSpeed, ArmorBonus bonus) {
        this.type = type;
        this.key = key;
        this.configuredSpeed = configuredSpeed;
        this.bonus = bonus;
    }

    public ArmorItem.Type type() {
        return type;
    }

    public ItemAttributeModifiers modifiers(Piece piece) {
        Cached current = cached;
        if (current == null || !current.piece().equals(piece)) {
            current = new Cached(piece, build(piece));
            cached = current;
        }
        return current.modifiers();
    }

    private ItemAttributeModifiers build(Piece piece) {
        ResourceLocation armorId = vanillaArmorModifierId(type);
        EquipmentSlotGroup group = EquipmentSlotGroup.bySlot(type.getSlot());
        ItemAttributeModifiers.Builder builder = ItemAttributeModifiers.builder();
        builder.add(Attributes.ARMOR, new AttributeModifier(armorId, piece.armor(), AttributeModifier.Operation.ADD_VALUE), group);
        builder.add(Attributes.ARMOR_TOUGHNESS, new AttributeModifier(armorId, piece.toughness(), AttributeModifier.Operation.ADD_VALUE), group);
        builder.add(Attributes.KNOCKBACK_RESISTANCE, new AttributeModifier(armorId, piece.knockbackResistance(), AttributeModifier.Operation.ADD_VALUE), group);
        builder.add(Attributes.MAX_HEALTH, new AttributeModifier(healthModifierId(type, key), piece.maxHealth(), AttributeModifier.Operation.ADD_VALUE), group);
        if (configuredSpeed) {
            builder.add(Attributes.MOVEMENT_SPEED, new AttributeModifier(speedModifierId(type, key), piece.movementSpeed(),
                    AttributeModifier.Operation.ADD_VALUE), group);
        }
        bonus.addTo(builder, type);
        return builder.build();
    }

    public static ResourceLocation healthModifierId(ArmorItem.Type type, String key) {
        return ArmorBonus.id(type, "essentialcraft5:" + key + "/max_health");
    }

    // 和 ArmorBonus 的固定移速不是同一个，可以同时有
    public static ResourceLocation speedModifierId(ArmorItem.Type type, String key) {
        return ArmorBonus.id(type, "essentialcraft5:" + key + "/movement_speed");
    }

    // 原版盔甲同部位都用这一个 id（ArmorItem 构造器里定的），别的模组靠它认出盔甲本身的数值
    public static ResourceLocation vanillaArmorModifierId(ArmorItem.Type type) {
        return ResourceLocation.withDefaultNamespace("armor." + type.getName());
    }
}
