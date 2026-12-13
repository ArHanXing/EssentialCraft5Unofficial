package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.mru.MRUItemStorage;
import com.flameforge.essentialcraft5.registry.ECEssentialTools;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import org.jetbrains.annotations.Nullable;

import java.util.List;

// 面取服务端记下的最后一次左键的格子和面，挖掉的不是那一格才用视线射线；挖地板、天花板时是水平的 3×3。
// 创造模式拆方块不走 mineBlock，所以不连带。
public class EssentialPickaxeItem extends PickaxeItem implements EssentialTool, CreativeVariants {

    public EssentialPickaxeItem(Tier tier, int attackModifier, float attackSpeed, Properties properties) {
        super(tier, attackModifier, attackSpeed, properties);
    }

    @Override
    public int mruCost() {
        return ECEssentialTools.Config.values().mruPerBlock();
    }

    @Override
    public TagKey<Block> effectiveBlocks() {
        return BlockTags.MINEABLE_WITH_PICKAXE;
    }

    @Override
    public @Nullable ICapabilityProvider initCapabilities(ItemStack stack, @Nullable CompoundTag nbt) {
        return new MRUItemStorage(stack, EssentialTool.capacity());
    }

    @Override
    public float getDestroySpeed(ItemStack stack, BlockState state) {
        return EssentialTool.isCharged(stack) ? super.getDestroySpeed(stack, state) : 1F;
    }

    // 只登记待办，本 tick 末尾再扣钱、连带挖，理由见 EssentialToolEvents。
    // 连带挖自己调的 destroyBlock 也会走到这里，那时什么都不做；不调 super，super 扣耐久
    @Override
    public boolean mineBlock(ItemStack stack, Level level, BlockState state, BlockPos pos, LivingEntity entity) {
        EssentialToolEvents.onToolMined(stack, level, state, pos, entity);
        return true;
    }

    // MRU 变了不重置挖掘进度，同魔力挖掘器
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

    // 没有耐久的物品原版默认不能附魔，这里放开；时运、精准采集对连带挖的每一格都有效
    @Override
    public boolean isEnchantable(ItemStack stack) {
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        EssentialTool.appendTooltip(stack, tooltip, "tooltip.essentialcraft5.essential_pickaxe");
    }

    // 每挖一格 NBT 都会变，不能触发重新举起的动画
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || !oldStack.is(newStack.getItem());
    }

    @Override
    public List<ItemStack> creativeVariants() {
        return List.of(new ItemStack(this), EssentialTool.full(this));
    }
}
