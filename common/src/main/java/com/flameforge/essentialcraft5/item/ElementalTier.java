package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.EssentialCraft5;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

// 原作两种材料都没设修复材料，铁砧只能两把合一，这里照旧。
// 弱化元素的攻击加成比原作的 2.5 多 0.5，弱化元素剑和钻石剑持平。
public enum ElementalTier implements Tier {

    WEAKENED(3, 754, 7F, 3F, 36, null, BlockTags.INCORRECT_FOR_DIAMOND_TOOL),
    ELEMENTAL(6, 3568, 15F, 5F, 36, BlockTags.create(EssentialCraft5.id("needs_elemental_tool")), BlockTags.INCORRECT_FOR_NETHERITE_TOOL);

    private final int level;
    private final int uses;
    private final float speed;
    private final float attackDamageBonus;
    private final int enchantmentValue;
    @Nullable
    private final TagKey<Block> tag;
    private final TagKey<Block> incorrect;

    ElementalTier(int level, int uses, float speed, float attackDamageBonus, int enchantmentValue, @Nullable TagKey<Block> tag,
                  TagKey<Block> incorrect) {
        this.level = level;
        this.uses = uses;
        this.speed = speed;
        this.attackDamageBonus = attackDamageBonus;
        this.enchantmentValue = enchantmentValue;
        this.tag = tag;
        this.incorrect = incorrect;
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

    /** 原作的挖掘等级，只作参考；挖掘判定走 {@link #getIncorrectBlocksForDrops()} */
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
        return incorrect;
    }

    @Nullable
    public TagKey<Block> getTag() {
        return tag;
    }
}
