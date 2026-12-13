package com.flameforge.essentialcraft5.client.guide;

import com.flameforge.essentialcraft5.api.IElementalCrystal;
import com.flameforge.essentialcraft5.data.StackData;
import com.flameforge.essentialcraft5.item.ElementalCrystalItem;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

// 元素水晶第 0 档是原作那张全透明贴图，不带数据的默认栈画出来是空格子，手册里换成长成的水晶，提示仍按默认栈显示。
// 配方原料格是从配方表取的，改内容文件解决不了，所以放在引擎里；只在排版时调用，渲染路径不分配。
@OnlyIn(Dist.CLIENT)
final class GuideStacks {

    private static final String MARK = "ec5_guide_display";

    private GuideStacks() {}

    static ItemStack display(ItemStack stack) {
        if (stack.isEmpty() || !(stack.getItem() instanceof ElementalCrystalItem) || ElementalCrystalItem.stage(stack) > 0) {
            return stack;
        }
        ItemStack shown = ElementalCrystalItem.create(IElementalCrystal.MAX_SIZE, 0D, 0D, 0D, 0D);
        shown.setCount(stack.getCount());
        StackData.edit(shown, d -> d.putBoolean(MARK, true));
        return shown;
    }

    // 配方原料的数组是配方自己的，不能改
    static ItemStack[] display(ItemStack[] stacks) {
        ItemStack[] out = null;
        for (int i = 0; i < stacks.length; i++) {
            ItemStack shown = display(stacks[i]);
            if (shown != stacks[i]) {
                if (out == null) {
                    out = stacks.clone();
                }
                out[i] = shown;
            }
        }
        return out == null ? stacks : out;
    }

    // 元素水晶的提示会写大小，替身的「大小 100、已长成」不该出现在「大小不限」的原料格上
    static ItemStack forTooltip(ItemStack stack) {
        if (!stack.isEmpty() && !StackData.isPlain(stack) && StackData.peek(stack).getBoolean(MARK)) {
            return new ItemStack(stack.getItem(), stack.getCount());
        }
        return stack;
    }
}
