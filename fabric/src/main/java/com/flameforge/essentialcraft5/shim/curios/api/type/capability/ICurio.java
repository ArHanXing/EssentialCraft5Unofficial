package com.flameforge.essentialcraft5.shim.curios.api.type.capability;

import java.util.UUID;

import com.flameforge.essentialcraft5.shim.curios.api.SlotContext;
import com.google.common.collect.Multimap;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;

public record ICurio(ICurioItem item, ItemStack stack) {
    public ItemStack getStack() {
        return stack;
    }

    // 封禁期间的装备检查会在事件里再问一次物品，不能在这里重新发事件。
    public boolean canEquip(SlotContext context) {
        return item.canEquip(context, stack);
    }

    public boolean canEquipFromUse(SlotContext context) {
        return item.canEquipFromUse(context, stack);
    }

    public Multimap<Attribute, AttributeModifier> getAttributeModifiers(SlotContext context, UUID id) {
        return item.getAttributeModifiers(context, id, stack);
    }

    public boolean makesPiglinsNeutral(SlotContext context) {
        return item.makesPiglinsNeutral(context, stack);
    }

    public boolean canWalkOnPowderedSnow(SlotContext context) {
        return item.canWalkOnPowderedSnow(context, stack);
    }

    public boolean isEnderMask(SlotContext context, EnderMan enderMan) {
        return item.isEnderMask(context, enderMan, stack);
    }

    public int getFortuneLevel(SlotContext context, LootContext loot) {
        return item.getFortuneLevel(context, loot, stack);
    }

    public int getLootingLevel(SlotContext context, DamageSource damage, LivingEntity target, int base) {
        return item.getLootingLevel(context, damage, target, base, stack);
    }
}
