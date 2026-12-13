package com.flameforge.essentialcraft5.item.armor;

import com.flameforge.essentialcraft5.EssentialCraft5;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.crafting.Ingredient;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

// 四个部位的耐久、护甲值直接写数：原作大多用 setMaxDamage 按件覆盖耐久，不按原版「基础 × 系数」算。
// 新版的盔甲材料里没有耐久，ECArmorItem 收本类时按部位写进 Item.Properties；holder() 没进注册表，原版只拿它取数和比对。
public final class ECArmorMaterial {

    private final String name;
    private final int[] durability;
    private final int[] defense;
    private final int enchantability;
    private final Supplier<? extends Holder<SoundEvent>> sound;
    private final Supplier<Ingredient> repair;
    private final float toughness;
    private final float knockbackResistance;
    private volatile Holder<ArmorMaterial> holder;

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

    // 按 ArmorItem.Type 的声明顺序；排在后面的马铠等部位没有数，给 0
    private static int index(ArmorItem.Type type) {
        return type.ordinal();
    }

    public int getDurabilityForType(ArmorItem.Type type) {
        return index(type) < durability.length ? durability[index(type)] : 0;
    }

    public int getDefenseForType(ArmorItem.Type type) {
        return index(type) < defense.length ? defense[index(type)] : 0;
    }

    public int getEnchantmentValue() {
        return enchantability;
    }

    public Holder<SoundEvent> getEquipSound() {
        return sound.get();
    }

    public Ingredient getRepairIngredient() {
        return repair.get();
    }

    public String getName() {
        return name;
    }

    public float getToughness() {
        return toughness;
    }

    public float getKnockbackResistance() {
        return knockbackResistance;
    }

    // 第一次调时才建：音效要等注册表建好
    public Holder<ArmorMaterial> holder() {
        Holder<ArmorMaterial> h = holder;
        if (h == null) {
            Map<ArmorItem.Type, Integer> defenseMap = new EnumMap<>(ArmorItem.Type.class);
            for (ArmorItem.Type type : ArmorItem.Type.values()) {
                defenseMap.put(type, getDefenseForType(type));
            }
            ArmorMaterial material = new ArmorMaterial(defenseMap, enchantability, sound.get(), repair,
                    List.of(new ArmorMaterial.Layer(ResourceLocation.parse(name))), toughness, knockbackResistance);
            h = Holder.direct(material);
            holder = h;
        }
        return h;
    }

    public static final class Builder {

        private final String name;
        private int[] durability = {0, 0, 0, 0};
        private int[] defense = {0, 0, 0, 0};
        private int enchantability;
        private Supplier<? extends Holder<SoundEvent>> sound = () -> SoundEvents.ARMOR_EQUIP_GENERIC;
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

        public Builder sound(Supplier<? extends Holder<SoundEvent>> sound) {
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
