package com.flameforge.essentialcraft5.shim.event;

import com.flameforge.essentialcraft5.shim.eventbus.api.Event;
import com.google.common.collect.HashMultimap;
import com.google.common.collect.Multimap;
import com.google.common.collect.Multimaps;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;

public class ItemAttributeModifierEvent extends Event {
    private final ItemStack stack;
    private final EquipmentSlot slot;
    private final Multimap<Attribute, AttributeModifier> original;
    private Multimap<Attribute, AttributeModifier> changes;
    private Multimap<Attribute, AttributeModifier> view;

    public ItemAttributeModifierEvent(ItemStack stack, EquipmentSlot slot, Multimap<Attribute, AttributeModifier> modifiers) {
        this.stack = stack;
        this.slot = slot;
        this.original = Multimaps.unmodifiableMultimap(modifiers);
        this.view = original;
    }

    public ItemStack getItemStack() {
        return stack;
    }

    public EquipmentSlot getSlotType() {
        return slot;
    }

    public Multimap<Attribute, AttributeModifier> getOriginalModifiers() {
        return original;
    }

    public Multimap<Attribute, AttributeModifier> getModifiers() {
        return view;
    }

    public boolean addModifier(Attribute attribute, AttributeModifier modifier) {
        return editable().put(attribute, modifier);
    }

    public boolean removeModifier(Attribute attribute, AttributeModifier modifier) {
        return editable().remove(attribute, modifier);
    }

    private Multimap<Attribute, AttributeModifier> editable() {
        if (changes == null) {
            changes = HashMultimap.create(original);
            view = Multimaps.unmodifiableMultimap(changes);
        }
        return changes;
    }
}
