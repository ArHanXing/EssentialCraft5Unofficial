package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.EssentialCraft5;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.common.TierSortingRegistry;
import org.jetbrains.annotations.Nullable;

import java.util.List;

// 原作等级 6 高过所有原版材料，用 TierSortingRegistry 排在下界合金之后；弱化元素和钻石同级，能挖的和钻石完全一样。
// 弱化元素的攻击加成原作 2.5，提到 3 和钻石剑持平；两种都没设修复材料，同原作；排序要在模组构造阶段登记。
public enum ElementalTier implements Tier {

    WEAKENED(3, 754, 7F, 3F, 36, null),
    ELEMENTAL(6, 3568, 15F, 5F, 36, BlockTags.create(EssentialCraft5.id("needs_elemental_tool")));

    static {
        TierSortingRegistry.registerTier(WEAKENED, EssentialCraft5.id("weak_elemental"), List.of(Tiers.DIAMOND), List.of(Tiers.NETHERITE));
        TierSortingRegistry.registerTier(ELEMENTAL, EssentialCraft5.id("elemental"), List.of(Tiers.NETHERITE), List.of());
    }

    private final int level;
    private final int uses;
    private final float speed;
    private final float attackDamageBonus;
    private final int enchantmentValue;
    @Nullable
    private final TagKey<Block> tag;

    ElementalTier(int level, int uses, float speed, float attackDamageBonus, int enchantmentValue, @Nullable TagKey<Block> tag) {
        this.level = level;
        this.uses = uses;
        this.speed = speed;
        this.attackDamageBonus = attackDamageBonus;
        this.enchantmentValue = enchantmentValue;
        this.tag = tag;
    }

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
    @Nullable
    public TagKey<Block> getTag() {
        return tag;
    }
}
