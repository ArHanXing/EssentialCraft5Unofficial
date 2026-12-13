package com.flameforge.essentialcraft5.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

// 不加右键换花纹：那会绕开机械纹、符文、星纹、镀面、包边要的红石、魔力精华、MRU 碎片、铁、皮革。
// 损耗值加到 USES 时不再返还，正好 USES 次；原作判的是损耗值 < 最大耐久，多用了一次。
// 配方书自动摆放不认用过的凿子（StackedContents.accountSimpleStack 跳过有损耗的），手动放进格子不受影响。
// 不可修理，见 isRepairable。
public class MagicalChiselItem extends Item {

    public static final int USES = 256;

    public MagicalChiselItem(Properties properties) {
        super(properties);
    }

    @Override
    public boolean hasCraftingRemainingItem(ItemStack stack) {
        return true;
    }

    @Override
    public ItemStack getCraftingRemainingItem(ItemStack stack) {
        int damage = stack.getDamageValue() + 1;
        if (damage >= stack.getMaxDamage()) {
            return ItemStack.EMPTY;
        }
        ItemStack remaining = stack.copyWithCount(1);
        remaining.setDamageValue(damage);
        return remaining;
    }

    // 原版修理配方 repair_item 不覆盖 getRemainingItems，凿子恒有剩余物，两把凿子 2 进 3 出，魔力合成器接红石还能自动刷；原作 1.12 也一样。
    // 连带魔力修复器不再修凿子；凿子只要 4 颗元素晶石 + 1 根木棍，影响可以忽略。
    @Override
    public boolean isRepairable(ItemStack stack) {
        return false;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.essentialcraft5.magical_chisel").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.essentialcraft5.magical_chisel.uses", stack.getMaxDamage() - stack.getDamageValue())
                .withStyle(ChatFormatting.DARK_GRAY));
    }
}
