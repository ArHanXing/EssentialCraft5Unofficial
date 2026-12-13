package com.flameforge.essentialcraft5.shim.core.trinkets;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

import com.google.common.collect.Multimap;

import dev.emi.trinkets.api.SlotGroup;
import dev.emi.trinkets.api.SlotReference;
import dev.emi.trinkets.api.TrinketComponent;
import dev.emi.trinkets.api.TrinketInventory;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Tuple;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;

public final class SealedTrinketView implements TrinketComponent {
    private final TrinketComponent real;
    private Map<String, Map<String, TrinketInventory>> source;
    private Map<String, Map<String, TrinketInventory>> masked = Map.of();

    public SealedTrinketView(TrinketComponent real) {
        this.real = real;
    }

    public TrinketComponent real() {
        return real;
    }

    @Override
    public LivingEntity getEntity() {
        return real.getEntity();
    }

    @Override
    public Map<String, SlotGroup> getGroups() {
        return real.getGroups();
    }

    @Override
    public Map<String, Map<String, TrinketInventory>> getInventory() {
        Map<String, Map<String, TrinketInventory>> current = real.getInventory();
        if (current != source) {
            Map<String, Map<String, TrinketInventory>> built = new LinkedHashMap<>();
            for (Map.Entry<String, Map<String, TrinketInventory>> group : current.entrySet()) {
                Map<String, TrinketInventory> slots = new LinkedHashMap<>();
                for (Map.Entry<String, TrinketInventory> slot : group.getValue().entrySet()) {
                    slots.put(slot.getKey(), new SealedTrinketInventory(slot.getValue(), this));
                }
                built.put(group.getKey(), Collections.unmodifiableMap(slots));
            }
            masked = Collections.unmodifiableMap(built);
            source = current;
        }
        return masked;
    }

    @Override
    public void update() {
        real.update();
        source = null;
    }

    // 按遮罩里的空栈缩槽会挤掉额外格上的物品。临时格数只随实际装备变化。
    @Override
    public void addTemporaryModifiers(Multimap<String, AttributeModifier> modifiers) {
        if (!modifiers.isEmpty()) {
            TrinketSeal.reconcile(getEntity());
        }
    }

    @Override
    public void removeModifiers(Multimap<String, AttributeModifier> modifiers) {
        if (!modifiers.isEmpty()) {
            TrinketSeal.reconcile(getEntity());
        }
    }

    @Override
    public void addPersistentModifiers(Multimap<String, AttributeModifier> modifiers) {
        real.addPersistentModifiers(modifiers);
    }

    @Override
    public void clearModifiers() {
        real.clearModifiers();
    }

    @Override
    public Multimap<String, AttributeModifier> getModifiers() {
        return real.getModifiers();
    }

    @Override
    public boolean isEquipped(Predicate<ItemStack> predicate) {
        for (Map<String, TrinketInventory> group : getInventory().values()) {
            for (TrinketInventory inv : group.values()) {
                for (int i = 0; i < inv.getContainerSize(); i++) {
                    if (predicate.test(inv.getItem(i))) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    @Override
    public List<Tuple<SlotReference, ItemStack>> getEquipped(Predicate<ItemStack> predicate) {
        List<Tuple<SlotReference, ItemStack>> list = new ArrayList<>();
        forEach((ref, stack) -> {
            if (predicate.test(stack)) {
                list.add(new Tuple<>(ref, stack));
            }
        });
        return list;
    }

    @Override
    public void forEach(BiConsumer<SlotReference, ItemStack> consumer) {
        for (Map<String, TrinketInventory> group : getInventory().values()) {
            for (TrinketInventory inv : group.values()) {
                for (int i = 0; i < inv.getContainerSize(); i++) {
                    consumer.accept(new SlotReference(inv, i), inv.getItem(i));
                }
            }
        }
    }

    @Override
    public Set<TrinketInventory> getTrackingUpdates() {
        return real.getTrackingUpdates();
    }

    @Override
    public void clearCachedModifiers() {
        real.clearCachedModifiers();
    }

    @Override
    public void readFromNbt(CompoundTag tag, HolderLookup.Provider registries) {
        real.readFromNbt(tag, registries);
        source = null;
    }

    @Override
    public void writeToNbt(CompoundTag tag, HolderLookup.Provider registries) {
        real.writeToNbt(tag, registries);
    }
}
