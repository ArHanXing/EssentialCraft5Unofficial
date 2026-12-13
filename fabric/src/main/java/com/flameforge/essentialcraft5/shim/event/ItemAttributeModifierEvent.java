package com.flameforge.essentialcraft5.shim.event;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.flameforge.essentialcraft5.shim.bus.api.Event;
import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.ItemAttributeModifiers.Entry;

public class ItemAttributeModifierEvent extends Event {
    private final ItemStack stack;
    private final ItemAttributeModifiers defaults;
    private List<Entry> changes;
    private List<Entry> view;

    public ItemAttributeModifierEvent(ItemStack stack, ItemAttributeModifiers defaults) {
        this.stack = stack;
        this.defaults = defaults;
        this.view = defaults.modifiers();
    }

    public ItemStack getItemStack() {
        return stack;
    }

    public ItemAttributeModifiers getDefaultModifiers() {
        return defaults;
    }

    public List<Entry> getModifiers() {
        return view;
    }

    public void replaceModifier(Holder<Attribute> attribute, AttributeModifier modifier, EquipmentSlotGroup slot) {
        if (changes == null) {
            changes = new ArrayList<>(defaults.modifiers());
            view = Collections.unmodifiableList(changes);
        }
        Entry replacement = new Entry(attribute, modifier, slot);
        for (int i = 0; i < changes.size(); i++) {
            Entry current = changes.get(i);
            if (current.attribute().equals(attribute) && current.modifier().id().equals(modifier.id())) {
                changes.set(i, replacement);
                return;
            }
        }
        changes.add(replacement);
    }

    public ItemAttributeModifiers build() {
        return changes == null ? defaults : new ItemAttributeModifiers(List.copyOf(changes), defaults.showInTooltip());
    }

    public static ItemAttributeModifiers apply(ItemStack stack, ItemAttributeModifiers defaults) {
        return ShimLoading.GAME_BUS.post(new ItemAttributeModifierEvent(stack, defaults)).build();
    }
}
