package com.flameforge.essentialcraft5.item.armor;

import com.flameforge.essentialcraft5.EssentialCraft5;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.crafting.Ingredient;

import java.util.function.Supplier;

// 四个部位的耐久、护甲值直接写数：原作大多用 setMaxDamage 按件覆盖耐久，不按原版「基础 × 系数」算。
// 名字自动加命名空间，原版只在默认贴图路径和纹饰里用它；原作的材料都没设修复材料，默认没有。
public final class ECArmorMaterial implements ArmorMaterial {

    private final String name;
    private final int[] durability;
    private final int[] defense;
    private final int enchantability;
    private final Supplier<SoundEvent> sound;
    private final Supplier<Ingredient> repair;
    private final float toughness;
    private final float knockbackResistance;

    private ECArmorMaterial(Builder builder) {
        this.name = EssentialCraft5.id(builder.name).toString();
        this.durability = builder.durability.clone();
        this.defense = builder.defense.clone();
        this.enchantability = builder.enchantability;
        this.sound = builder.sound;
        this.repair = builder.repair;
        this.toughness = builder.toughness;
        this.knockbackResistance = builder.knockbackResistance;
    }

    public static Builder builder(String name) {
        return new Builder(name);
    }

    // 按 ArmorItem.Type 的声明顺序
    private static int index(ArmorItem.Type type) {
        return type.ordinal();
    }

    @Override
    public int getDurabilityForType(ArmorItem.Type type) {
        return durability[index(type)];
    }

    @Override
    public int getDefenseForType(ArmorItem.Type type) {
        return defense[index(type)];
    }

    @Override
    public int getEnchantmentValue() {
        return enchantability;
    }

    @Override
    public SoundEvent getEquipSound() {
        return sound.get();
    }

    @Override
    public Ingredient getRepairIngredient() {
        return repair.get();
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public float getToughness() {
        return toughness;
    }

    @Override
    public float getKnockbackResistance() {
        return knockbackResistance;
    }

    public static final class Builder {

        private final String name;
        private int[] durability = {0, 0, 0, 0};
        private int[] defense = {0, 0, 0, 0};
        private int enchantability;
        private Supplier<SoundEvent> sound = () -> SoundEvents.ARMOR_EQUIP_GENERIC;
        private Supplier<Ingredient> repair = () -> Ingredient.EMPTY;
        private float toughness;
        private float knockbackResistance;

        private Builder(String name) {
            this.name = name;
        }

        public Builder durability(int helmet, int chestplate, int leggings, int boots) {
            this.durability = new int[]{helmet, chestplate, leggings, boots};
            return this;
        }

        public Builder defense(int helmet, int chestplate, int leggings, int boots) {
            this.defense = new int[]{helmet, chestplate, leggings, boots};
            return this;
        }

        public Builder enchantability(int value) {
            this.enchantability = value;
            return this;
        }

        public Builder sound(Supplier<SoundEvent> sound) {
            this.sound = sound;
            return this;
        }

        /** 修复材料（lambda 在铁砧上用到时才调用，可以引用标签和别的模块的物品） */
        public Builder repair(Supplier<Ingredient> repair) {
            this.repair = repair;
            return this;
        }

        public Builder toughness(float toughness) {
            this.toughness = toughness;
            return this;
        }

        public Builder knockbackResistance(float knockbackResistance) {
            this.knockbackResistance = knockbackResistance;
            return this;
        }

        public ECArmorMaterial build() {
            return new ECArmorMaterial(this);
        }
    }
}
