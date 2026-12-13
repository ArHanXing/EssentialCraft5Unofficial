package com.flameforge.essentialcraft5.item;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.TooltipFlag;
import org.jetbrains.annotations.Nullable;

import java.util.List;

// 原作的锄是 1.12 的 ItemHoe 不是 ItemTool，打中生物不会变剑；新版的锄和镐一样是挖掘工具，这里统一成打中后变剑。
public class WindHoeItem extends HoeItem implements WindToolForms.FormItem {

    public WindHoeItem(Tier tier, int attackDamage, float attackSpeed, Properties properties) {
        super(tier, properties.attributes(createAttributes(tier, attackDamage, attackSpeed)));
    }

    @Override
    public WindToolForms.Form windForm() {
        return WindToolForms.Form.HOE;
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
