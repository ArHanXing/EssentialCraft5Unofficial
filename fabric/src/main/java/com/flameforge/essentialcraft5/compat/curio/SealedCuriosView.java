package com.flameforge.essentialcraft5.compat.curio;

import java.util.LinkedHashMap;
import java.util.Map;

import com.flameforge.essentialcraft5.shim.curios.api.type.capability.ICuriosItemHandler;
import com.flameforge.essentialcraft5.shim.curios.api.type.inventory.ICurioStacksHandler;
import com.flameforge.essentialcraft5.shim.curios.api.type.inventory.IDynamicStackHandler;
import com.flameforge.essentialcraft5.shim.items.IItemHandlerModifiable;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;

public record SealedCuriosView(ICuriosItemHandler real) implements ICuriosItemHandler {
    @Override
    public LivingEntity getWearer() {
        return real.getWearer();
    }

    @Override
    public Map<String, ICurioStacksHandler> getCurios() {
        Map<String, ICurioStacksHandler> wrapped = new LinkedHashMap<>();
        real.getCurios().forEach((id, slots) -> wrapped.put(id, new SealedStacksView(getWearer(), slots)));
        return wrapped;
    }

    @Override
    public IItemHandlerModifiable getEquippedCurios() {
        return new SealedDynamicView(getWearer(), real.getEquippedCurios());
    }

    @Override
    public Tag writeTag() {
        return real.writeTag();
    }

    static boolean visible(ItemStack stack) {
        return stack.isEmpty() || CurioSeal.isExempt(stack);
    }

    private record SealedStacksView(LivingEntity wearer, ICurioStacksHandler real) implements ICurioStacksHandler {
        @Override
        public String getIdentifier() {
            return real.getIdentifier();
        }

        @Override
        public int getSlots() {
            return real.getSlots();
        }

        @Override
        public IDynamicStackHandler getStacks() {
            return new SealedDynamicView(wearer, real.getStacks());
        }

        @Override
        public IDynamicStackHandler getCosmeticStacks() {
            return real.getCosmeticStacks();
        }

        @Override
        public NonNullList<Boolean> getRenders() {
            return real.getRenders();
        }

        @Override
        public NonNullList<Boolean> getActiveStates() {
            return real.getActiveStates();
        }

        @Override
        public Map<ResourceLocation, AttributeModifier> getModifiers() {
            return real.getModifiers();
        }

        @Override
        public void addTransientModifier(AttributeModifier modifier) {
            real.addTransientModifier(modifier);
        }

        @Override
        public void removeModifier(ResourceLocation id) {
            real.removeModifier(id);
        }
    }

    private record SealedDynamicView(LivingEntity wearer, IItemHandlerModifiable real) implements IDynamicStackHandler {
        @Override
        public int getSlots() {
            return real.getSlots();
        }

        @Override
        public int getSlotLimit(int slot) {
            return real.getSlotLimit(slot);
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return visible(real.getStackInSlot(slot)) && real.isItemValid(slot, stack);
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            ItemStack stack = real.getStackInSlot(slot);
            return visible(stack) ? stack : ItemStack.EMPTY;
        }

        @Override
        public void setStackInSlot(int slot, ItemStack stack) {
            ItemStack old = real.getStackInSlot(slot);
            if (visible(old)) {
                real.setStackInSlot(slot, stack);
            } else if (!stack.isEmpty() && stack != old && !wearer.level().isClientSide) {
                // 被遮住的格子看似空着，不能用新物品覆盖原件。
                wearer.spawnAtLocation(stack);
            }
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return visible(real.getStackInSlot(slot)) ? real.insertItem(slot, stack, simulate) : stack;
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return visible(real.getStackInSlot(slot)) ? real.extractItem(slot, amount, simulate) : ItemStack.EMPTY;
        }
    }
}
