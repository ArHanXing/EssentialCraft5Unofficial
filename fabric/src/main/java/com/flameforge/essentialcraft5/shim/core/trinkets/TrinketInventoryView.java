package com.flameforge.essentialcraft5.shim.core.trinkets;

import java.util.LinkedHashMap;
import java.util.Map;

import com.flameforge.essentialcraft5.shim.curios.api.type.capability.ICuriosItemHandler;
import com.flameforge.essentialcraft5.shim.curios.api.type.inventory.ICurioStacksHandler;
import com.flameforge.essentialcraft5.shim.curios.api.type.inventory.IDynamicStackHandler;
import dev.emi.trinkets.TrinketSlot;
import dev.emi.trinkets.api.SlotReference;
import dev.emi.trinkets.api.TrinketComponent;
import dev.emi.trinkets.api.TrinketInventory;
import dev.emi.trinkets.api.TrinketsApi;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;

public final class TrinketInventoryView implements ICuriosItemHandler {
    private final LivingEntity wearer;

    public TrinketInventoryView(LivingEntity wearer) {
        this.wearer = wearer;
    }

    @Override
    public LivingEntity getWearer() {
        return wearer;
    }

    // 存档、原始格子和装备校验要读真物品。只有查询走可见性过滤。
    private TrinketComponent component() {
        return TrinketsApi.TRINKET_COMPONENT.get(wearer);
    }

    @Override
    public CompoundTag writeTag() {
        CompoundTag data = new CompoundTag();
        component().writeToNbt(data, wearer.registryAccess());
        return data;
    }

    @Override
    public Map<String, ICurioStacksHandler> getCurios() {
        Map<String, ICurioStacksHandler> slots = new LinkedHashMap<>();
        component().getInventory().values().forEach(group -> group.values().forEach(inventory ->
                slots.computeIfAbsent(TrinketSlots.identifier(inventory.getSlotType()), Group::new)));
        return slots;
    }

    @Override
    public IDynamicStackHandler getEquippedCurios() {
        return new Stacks() {
            @Override
            public int getSlots() {
                int count = 0;
                for (var group : component().getInventory().values()) {
                    for (TrinketInventory inventory : group.values()) {
                        count += inventory.getContainerSize();
                    }
                }
                return count;
            }

            @Override
            SlotReference resolve(int index) {
                TrinketComponent current = component();
                for (String id : getCurios().keySet()) {
                    int size = TrinketSlots.size(current, id);
                    if (index < size) {
                        return TrinketSlots.reference(current, id, index);
                    }
                    index -= size;
                }
                return null;
            }
        };
    }

    private final class Group extends Stacks implements ICurioStacksHandler {
        private final String identifier;

        private Group(String identifier) {
            this.identifier = identifier;
        }

        @Override
        public String getIdentifier() {
            return identifier;
        }

        @Override
        public int getSlots() {
            return TrinketSlots.size(component(), identifier);
        }

        @Override
        SlotReference resolve(int index) {
            return TrinketSlots.reference(component(), identifier, index);
        }

        @Override
        public IDynamicStackHandler getStacks() {
            return this;
        }

        @Override
        public IDynamicStackHandler getCosmeticStacks() {
            return Stacks.NO_COSMETICS;
        }

        private TrinketInventory primary() {
            TrinketComponent current = component();
            TrinketInventory inventory = TrinketSlots.inventory(current, TrinketSlots.path(identifier));
            return inventory == null ? TrinketSlots.second(current, identifier) : inventory;
        }

        @Override
        public Map<ResourceLocation, AttributeModifier> getModifiers() {
            Map<ResourceLocation, AttributeModifier> modifiers = new LinkedHashMap<>(primary().getModifiers());
            TrinketInventory second = TrinketSlots.second(component(), identifier);
            if (second != null) {
                second.getModifiers().forEach(modifiers::putIfAbsent);
            }
            return modifiers;
        }

        @Override
        public void addTransientModifier(AttributeModifier modifier) {
            TrinketInventory target = primary();
            target.removeModifier(modifier.id());
            target.addModifier(modifier);
        }

        @Override
        public void removeModifier(ResourceLocation id) {
            TrinketInventory target = primary();
            target.removeModifier(id);
            TrinketInventory second = TrinketSlots.second(component(), identifier);
            if (second != null && second != target) {
                second.removeModifier(id);
            }
        }
    }

    private abstract static class Stacks implements IDynamicStackHandler {
        // Trinkets 没有独立的装饰栏，不能把功能槽再暴露一次。
        private static final Stacks NO_COSMETICS = new Stacks() {
            @Override
            public int getSlots() {
                return 0;
            }

            @Override
            SlotReference resolve(int index) {
                return null;
            }
        };

        abstract SlotReference resolve(int index);

        private SlotReference checked(int index) {
            SlotReference ref = resolve(index);
            if (ref == null) {
                throw new IndexOutOfBoundsException(index);
            }
            return ref;
        }

        @Override
        public int getSlotLimit(int slot) {
            checked(slot);
            return 1;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            SlotReference ref = checked(slot);
            return ref.inventory().getItem(ref.index());
        }

        @Override
        public void setStackInSlot(int slot, ItemStack stack) {
            SlotReference ref = checked(slot);
            ref.inventory().setItem(ref.index(), stack);
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            SlotReference ref = resolve(slot);
            return ref != null && !stack.isEmpty() && TrinketSlot.canInsert(stack, ref, ref.inventory().getComponent().getEntity());
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (stack.isEmpty() || !getStackInSlot(slot).isEmpty() || !isItemValid(slot, stack)) {
                return stack;
            }
            if (!simulate) {
                setStackInSlot(slot, stack.copyWithCount(1));
            }
            return stack.getCount() == 1 ? ItemStack.EMPTY : stack.copyWithCount(stack.getCount() - 1);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            SlotReference ref = checked(slot);
            ItemStack stack = ref.inventory().getItem(ref.index());
            if (amount <= 0 || stack.isEmpty() || !TrinketsApi.getTrinket(stack.getItem())
                    .canUnequip(stack, ref, ref.inventory().getComponent().getEntity())) {
                return ItemStack.EMPTY;
            }
            int take = Math.min(stack.getCount(), amount);
            if (!simulate) {
                ref.inventory().setItem(ref.index(), take == stack.getCount()
                        ? ItemStack.EMPTY : stack.copyWithCount(stack.getCount() - take));
            }
            return stack.copyWithCount(take);
        }
    }
}
