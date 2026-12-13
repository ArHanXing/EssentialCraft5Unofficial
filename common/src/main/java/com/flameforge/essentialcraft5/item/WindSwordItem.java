package com.flameforge.essentialcraft5.item;

import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.neoforged.neoforge.common.ItemAbility;
import org.jetbrains.annotations.Nullable;

import java.util.List;

// 右键先锄地，同原作 onItemUse 转给风之锄
public class WindSwordItem extends SwordItem implements WindToolForms.FormItem {

    public WindSwordItem(Tier tier, int attackDamage, float attackSpeed, Properties properties) {
        super(tier, properties.attributes(createAttributes(tier, attackDamage, attackSpeed)));
    }

    @Override
    public WindToolForms.Form windForm() {
        return WindToolForms.Form.SWORD;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        return WindToolForms.useOn(context, super::useOn);
    }

    @Override
    public boolean canPerformAction(ItemStack stack, ItemAbility toolAction) {
        return super.canPerformAction(stack, toolAction) || WindToolForms.extraAction(toolAction);
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return !WindToolForms.isMorph(oldStack, newStack, slotChanged) && super.shouldCauseReequipAnimation(oldStack, newStack, slotChanged);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        WindToolForms.appendTooltip(stack, tooltip, context.registries());
    }
}
