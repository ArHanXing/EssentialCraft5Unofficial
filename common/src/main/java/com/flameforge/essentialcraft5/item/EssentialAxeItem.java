package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.mru.MRUItemStorage;
import com.flameforge.essentialcraft5.registry.ECEssentialTools;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import org.jetbrains.annotations.Nullable;

import java.util.List;

// 挨着的天然树叶不够 leaves_required 片时只砍这一根：玩家用原木盖的房子、柱子周围没有天然树叶，不会被一斧子拆掉。
// 整棵树分几刻砍完，掉落物都挪到砍的那一格；树叶留给原版自己腐烂。
public class EssentialAxeItem extends AxeItem implements EssentialTool, CreativeVariants {

    public EssentialAxeItem(Tier tier, float attackModifier, float attackSpeed, Properties properties) {
        super(tier, attackModifier, attackSpeed, properties);
    }

    @Override
    public int mruCost() {
        return ECEssentialTools.Config.values().mruPerLog();
    }

    @Override
    public TagKey<Block> effectiveBlocks() {
        return BlockTags.MINEABLE_WITH_AXE;
    }

    @Override
    public @Nullable ICapabilityProvider initCapabilities(ItemStack stack, @Nullable CompoundTag nbt) {
        return new MRUItemStorage(stack, EssentialTool.capacity());
    }

    @Override
    public float getDestroySpeed(ItemStack stack, BlockState state) {
        return EssentialTool.isCharged(stack) ? super.getDestroySpeed(stack, state) : 1F;
    }

    // 只登记待办，本 tick 末尾再扣钱、找树，理由见 EssentialToolEvents
    @Override
    public boolean mineBlock(ItemStack stack, Level level, BlockState state, BlockPos pos, LivingEntity entity) {
        EssentialToolEvents.onToolMined(stack, level, state, pos, entity);
        return true;
    }

    @Override
    public boolean shouldCauseBlockBreakReset(ItemStack oldStack, ItemStack newStack) {
        return !newStack.is(oldStack.getItem()) || EssentialTool.isCharged(oldStack) != EssentialTool.isCharged(newStack)
                || !oldStack.getAllEnchantments().equals(newStack.getAllEnchantments());
    }

    @Override
    public boolean canBeDepleted() {
        return false;
    }

    @Override
    public boolean isDamageable(ItemStack stack) {
        return false;
    }

    @Override
    public boolean isEnchantable(ItemStack stack) {
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        EssentialTool.appendTooltip(stack, tooltip, "tooltip.essentialcraft5.essential_axe");
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || !oldStack.is(newStack.getItem());
    }

    @Override
    public List<ItemStack> creativeVariants() {
        return List.of(new ItemStack(this), EssentialTool.full(this));
    }
}
