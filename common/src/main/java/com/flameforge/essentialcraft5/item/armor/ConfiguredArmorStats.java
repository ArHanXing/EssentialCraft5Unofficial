package com.flameforge.essentialcraft5.item.armor;

import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;

// 护甲、韧性、击退抗性用原版同部位的修饰符 UUID，别的模组认得出是盔甲本身的数值；改了配置，已经穿着的要换一次装才更新。
// 数额为 0 也照放：原版脱装时按旧物品现在算出的表去掉修饰符，穿着时配置热改成 0、表里没这一条的话，穿上时加的那条一直去不掉。
public final class ConfiguredArmorStats {

    // maxHealth 按生命值算，2 = 一颗心；movementSpeed 是 ADDITION，玩家基础 0.1
    public record Piece(double armor, double toughness, double knockbackResistance, double maxHealth, double movementSpeed) {

        public static Piece of(double armor, double toughness, double knockbackResistance, double maxHealth) {
            return new Piece(armor, toughness, knockbackResistance, maxHealth, 0D);
        }
    }

    private record Cached(Piece piece, Multimap<Attribute, AttributeModifier> modifiers) {
    }

    private static final Map<ArmorItem.Type, UUID> VANILLA_IDS = new EnumMap<>(ArmorItem.Type.class);

    private final ArmorItem.Type type;
    private final String key;
    private final boolean configuredSpeed;
    private final ArmorBonus bonus;
    @Nullable
    private volatile Cached cached;

    // key 用来生成生命、移速修饰符的 UUID：同一套四件用同一个，不同套装不能重
    public ConfiguredArmorStats(ArmorItem.Type type, String key, boolean configuredSpeed, ArmorBonus bonus) {
        this.type = type;
        this.key = key;
        this.configuredSpeed = configuredSpeed;
        this.bonus = bonus;
    }

    public ArmorItem.Type type() {
        return type;
    }

    public Multimap<Attribute, AttributeModifier> modifiers(Piece piece) {
        Cached current = cached;
        if (current == null || !current.piece().equals(piece)) {
            current = new Cached(piece, build(piece));
            cached = current;
        }
        return current.modifiers();
    }

    private Multimap<Attribute, AttributeModifier> build(Piece piece) {
        UUID armorId = vanillaArmorModifierId(type);
        ImmutableMultimap.Builder<Attribute, AttributeModifier> builder = ImmutableMultimap.builder();
        builder.put(Attributes.ARMOR, new AttributeModifier(armorId, "Armor modifier", piece.armor(), AttributeModifier.Operation.ADDITION));
        builder.put(Attributes.ARMOR_TOUGHNESS, new AttributeModifier(armorId, "Armor toughness", piece.toughness(), AttributeModifier.Operation.ADDITION));
        builder.put(Attributes.KNOCKBACK_RESISTANCE, new AttributeModifier(armorId, "Armor knockback resistance",
                piece.knockbackResistance(), AttributeModifier.Operation.ADDITION));
        builder.put(Attributes.MAX_HEALTH, new AttributeModifier(healthModifierId(type, key), "essentialcraft5 " + key + " health",
                piece.maxHealth(), AttributeModifier.Operation.ADDITION));
        if (configuredSpeed) {
            builder.put(Attributes.MOVEMENT_SPEED, new AttributeModifier(speedModifierId(type, key), "essentialcraft5 " + key + " speed",
                    piece.movementSpeed(), AttributeModifier.Operation.ADDITION));
        }
        if (!bonus.isEmpty()) {
            builder.putAll(bonus.modifiers(type));
        }
        return builder.build();
    }

    // 虚空套装的 key 是 void_armor，算出来和原先写死的 UUID 一样
    public static UUID healthModifierId(ArmorItem.Type type, String key) {
        return ArmorBonus.uuid(type, "essentialcraft5:" + key + "/max_health");
    }

    // 和 ArmorBonus 的固定移速不是同一个，可以同时有
    public static UUID speedModifierId(ArmorItem.Type type, String key) {
        return ArmorBonus.uuid(type, "essentialcraft5:" + key + "/movement_speed");
    }

    // ArmorItem.ARMOR_MODIFIER_UUID_PER_TYPE 是私有的，从同部位原版铁盔甲的修饰符里取，原版盔甲同部位都是这一个
    public static UUID vanillaArmorModifierId(ArmorItem.Type type) {
        synchronized (VANILLA_IDS) {
            UUID id = VANILLA_IDS.get(type);
            if (id == null) {
                Item vanilla = switch (type) {
                    case HELMET -> Items.IRON_HELMET;
                    case CHESTPLATE -> Items.IRON_CHESTPLATE;
                    case LEGGINGS -> Items.IRON_LEGGINGS;
                    case BOOTS -> Items.IRON_BOOTS;
                };
                for (AttributeModifier modifier : vanilla.getDefaultAttributeModifiers(type.getSlot()).get(Attributes.ARMOR)) {
                    id = modifier.getId();
                    break;
                }
                if (id == null) {
                    id = ArmorBonus.uuid(type, "minecraft:generic.armor/ADDITION");
                }
                VANILLA_IDS.put(type, id);
            }
            return id;
        }
    }
}
