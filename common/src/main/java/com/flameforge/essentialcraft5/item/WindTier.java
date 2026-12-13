package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.registry.ECTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.Block;

// 原作挖掘等级风 11、元素 6，都高过原版；incorrect_for_wind_tool 是空标签，数据文件不能省，缺了开服时原版会报标签缺失。
// 原作没设修复材料（addToolMaterial 后没调 setRepairItem），铁砧只能两把合一，照旧。
public enum WindTier implements Tier {

    WIND(11, 15684, 15F, 6F, 42, ECTags.NEEDS_WIND_TOOL);

    public static final TagKey<Block> INCORRECT_FOR_WIND_TOOL = BlockTags.create(EssentialCraft5.id("incorrect_for_wind_tool"));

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

    // 只作记录，挖掘判定看 getIncorrectBlocksForDrops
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
    public TagKey<Block> getIncorrectBlocksForDrops() {
        return INCORRECT_FOR_WIND_TOOL;
    }

    public TagKey<Block> getTag() {
        return tag;
    }
}
