package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.registry.ECTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.common.TierSortingRegistry;

import java.util.List;

// 原作挖掘等级风 11、元素 6，都高过原版，排序排在 ELEMENTAL 之后；排序要在模组构造阶段登记，ECRegistries.register 里调 init()。
// 原作没设修复材料（addToolMaterial 后没调 setRepairItem），铁砧只能两把合一，照旧。
public enum WindTier implements Tier {

    WIND(11, 15684, 15F, 6F, 42, ECTags.NEEDS_WIND_TOOL);

    static {
        TierSortingRegistry.registerTier(WIND, EssentialCraft5.id("wind"), List.of(ElementalTier.ELEMENTAL), List.of());
    }

    private final int level;
    private final int uses;
    private final float speed;
    private final float attackDamageBonus;
    private final int enchantmentValue;
    private final TagKey<Block> tag;

    WindTier(int level, int uses, float speed, float attackDamageBonus, int enchantmentValue, TagKey<Block> tag) {
        this.level = level;
        this.uses = uses;
        this.speed = speed;
        this.attackDamageBonus = attackDamageBonus;
        this.enchantmentValue = enchantmentValue;
        this.tag = tag;
    }

    /** 触发类加载（登记排序） */
    public static void init() {
    }

    @Override
    public int getUses() {
        return uses;
    }

    @Override
    public float getSpeed() {
        return speed;
    }

    @Override
    public float getAttackDamageBonus() {
        return attackDamageBonus;
    }

    /** 只给没接 TierSortingRegistry 的旧代码看；挖掘判定走排序 */
    @Override
    @Deprecated
    public int getLevel() {
        return level;
    }

    @Override
    public int getEnchantmentValue() {
        return enchantmentValue;
    }

    @Override
    public Ingredient getRepairIngredient() {
        return Ingredient.EMPTY;
    }

    @Override
    public TagKey<Block> getTag() {
        return tag;
    }
}
