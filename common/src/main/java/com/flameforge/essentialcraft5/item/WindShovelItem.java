package com.flameforge.essentialcraft5.item;

import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.neoforged.neoforge.common.ItemAbility;
import org.jetbrains.annotations.Nullable;

import java.util.List;

// 右键先锄地，同原作 onItemUse 转给风之锄；锄不了的方块再照原版锹铲土径、灭营火。
public class WindShovelItem extends ShovelItem implements WindToolForms.FormItem {

    public WindShovelItem(Tier tier, float attackDamage, float attackSpeed, Properties properties) {
        super(tier, properties.attributes(createAttributes(tier, attackDamage, attackSpeed)));
    }

    @Override
    public WindToolForms.Form windForm() {
        return WindToolForms.Form.SHOVEL;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        return WindToolForms.useOn(context, super::useOn);
    }

    @Override
    public boolean canPerformAction(ItemStack stack, ItemAbility toolAction) {
        return super.canPerformAction(stack, toolAction) || WindToolForms.extraAction(toolAction);
    }

    // 不扣耐久，同原作 hitEntity 不调父类（原版挖掘工具打人扣 2）
    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        WindToolForms.afterHit(stack, attacker);
        return true;
    }

    @Override
    public void postHurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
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
