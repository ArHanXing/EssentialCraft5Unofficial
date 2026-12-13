package com.flameforge.essentialcraft5.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.UUID;
import java.util.function.DoubleSupplier;

// 用原版的效果属性修饰符：加上、升级、到期、被牛奶清掉都由原版挂摘，不用每刻改属性；UUID 固定，同一只身上只有一份。
// setPerLevel 换的值只在原版挂修饰符时取，已经挂着的要到期或下次升级才换成新值。
public class ArmorShredEffect extends MobEffect {

    public static final int COLOR = 0xB04A3A;
    public static final double DEFAULT_ARMOR_PER_LEVEL = 2D;
    public static final double DEFAULT_TOUGHNESS_PER_LEVEL = 1D;
    public static final UUID ARMOR_MODIFIER = UUID.nameUUIDFromBytes("essentialcraft5:armor_shred/armor".getBytes(StandardCharsets.UTF_8));
    public static final UUID TOUGHNESS_MODIFIER = UUID.nameUUIDFromBytes("essentialcraft5:armor_shred/toughness".getBytes(StandardCharsets.UTF_8));

    private static volatile DoubleSupplier armorPerLevel = () -> DEFAULT_ARMOR_PER_LEVEL;
    private static volatile DoubleSupplier toughnessPerLevel = () -> DEFAULT_TOUGHNESS_PER_LEVEL;

    public ArmorShredEffect() {
        super(MobEffectCategory.HARMFUL, COLOR);
        // 登记的数只是占位，实际挂上去的值由 getAttributeModifierValue 按每级的量算
        addAttributeModifier(Attributes.ARMOR, ARMOR_MODIFIER.toString(), -DEFAULT_ARMOR_PER_LEVEL, AttributeModifier.Operation.ADDITION);
        addAttributeModifier(Attributes.ARMOR_TOUGHNESS, TOUGHNESS_MODIFIER.toString(), -DEFAULT_TOUGHNESS_PER_LEVEL, AttributeModifier.Operation.ADDITION);
    }

    @Override
    public double getAttributeModifierValue(int amplifier, AttributeModifier modifier) {
        double perLevel = ARMOR_MODIFIER.equals(modifier.getId()) ? armorPerLevel() : toughnessPerLevel();
        return -perLevel * (double) (Math.max(0, amplifier) + 1);
    }

    public static double armorPerLevel() {
        return Math.max(0D, armorPerLevel.getAsDouble());
    }

    public static double toughnessPerLevel() {
        return Math.max(0D, toughnessPerLevel.getAsDouble());
    }

    public static void setPerLevel(DoubleSupplier armor, DoubleSupplier toughness) {
        armorPerLevel = Objects.requireNonNullElse(armor, () -> DEFAULT_ARMOR_PER_LEVEL);
        toughnessPerLevel = Objects.requireNonNullElse(toughness, () -> DEFAULT_TOUGHNESS_PER_LEVEL);
    }
}
