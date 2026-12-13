package com.flameforge.essentialcraft5.shim.curios.api.type.capability;

import java.util.List;
import java.util.UUID;

import com.flameforge.essentialcraft5.shim.curios.api.SlotContext;
import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import net.minecraft.network.chat.Component;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;

public interface ICurioItem {
    default void curioTick(SlotContext context, ItemStack stack) {
    }

    default void onEquip(SlotContext context, ItemStack previous, ItemStack stack) {
    }

    default void onUnequip(SlotContext context, ItemStack replacement, ItemStack stack) {
    }

    default boolean canEquip(SlotContext context, ItemStack stack) {
        return true;
    }

    default boolean canEquipFromUse(SlotContext context, ItemStack stack) {
        return false;
    }

    default Multimap<Attribute, AttributeModifier> getAttributeModifiers(SlotContext context, UUID id, ItemStack stack) {
        return ImmutableMultimap.of();
    }

    default List<Component> getSlotsTooltip(List<Component> tooltips, ItemStack stack) {
        return tooltips;
    }

    default boolean makesPiglinsNeutral(SlotContext context, ItemStack stack) {
        return false;
    }

    default boolean canWalkOnPowderedSnow(SlotContext context, ItemStack stack) {
        return false;
    }

    default boolean isEnderMask(SlotContext context, EnderMan enderMan, ItemStack stack) {
        return false;
    }

    default int getFortuneLevel(SlotContext context, LootContext loot, ItemStack stack) {
        return 0;
    }

    default int getLootingLevel(SlotContext context, DamageSource damage, LivingEntity target, int base, ItemStack stack) {
        return 0;
    }
}
