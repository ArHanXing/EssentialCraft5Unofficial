package com.flameforge.essentialcraft5.shim.core.trinkets;

import java.util.Collection;
import java.util.Map;

import dev.emi.trinkets.api.TrinketInventory;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

public final class SealedTrinketInventory extends TrinketInventory {
    private final TrinketInventory real;

    SealedTrinketInventory(TrinketInventory real, SealedTrinketView view) {
        super(real.getSlotType(), view, ignored -> real.markUpdate());
        this.real = real;
    }

    public TrinketInventory real() {
        return real;
    }

    public static TrinketInventory unwrap(TrinketInventory inv) {
        return inv instanceof SealedTrinketInventory sealed ? sealed.real : inv;
    }

    @Override
    public int getContainerSize() {
        return real.getContainerSize();
    }

    @Override
    public boolean isEmpty() {
        for (int i = 0; i < getContainerSize(); i++) {
            if (!getItem(i).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    @Override
    public ItemStack getItem(int slot) {
        ItemStack stack = real.getItem(slot);
        return TrinketSeal.visible(stack) ? stack : ItemStack.EMPTY;
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        return TrinketSeal.visible(real.getItem(slot)) ? real.removeItem(slot, amount) : ItemStack.EMPTY;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        return TrinketSeal.visible(real.getItem(slot)) ? real.removeItemNoUpdate(slot) : ItemStack.EMPTY;
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        ItemStack old = real.getItem(slot);
        if (TrinketSeal.visible(old) || (!stack.isEmpty() && real.getComponent().getEntity().level().isClientSide)) {
            real.setItem(slot, stack);
            return;
        }
        // 封住那一刻同步的空栈不能清掉真物品。别处往隐藏格发来的新物品也不能覆盖原件。
        LivingEntity entity = real.getComponent().getEntity();
        if (!stack.isEmpty() && stack != old && !entity.level().isClientSide) {
            entity.spawnAtLocation(stack);
        }
    }

    @Override
    public void clearContent() {
        for (int i = 0; i < getContainerSize(); i++) {
            if (!getItem(i).isEmpty()) {
                real.setItem(i, ItemStack.EMPTY);
            }
        }
    }

    @Override
    public boolean stillValid(Player player) {
        return real.stillValid(player);
    }

    @Override
    public void setChanged() {
        real.setChanged();
    }

    @Override
    public void markUpdate() {
        real.markUpdate();
    }

    @Override
    public Map<ResourceLocation, AttributeModifier> getModifiers() {
        return real.getModifiers();
    }

    @Override
    public Collection<AttributeModifier> getModifiersByOperation(AttributeModifier.Operation operation) {
        return real.getModifiersByOperation(operation);
    }

    @Override
    public void addModifier(AttributeModifier modifier) {
        real.addModifier(modifier);
    }

    @Override
    public void addPersistentModifier(AttributeModifier modifier) {
        real.addPersistentModifier(modifier);
    }

    @Override
    public void removeModifier(ResourceLocation id) {
        real.removeModifier(id);
    }

    @Override
    public void clearModifiers() {
        real.clearModifiers();
    }

    @Override
    public void removeCachedModifier(AttributeModifier modifier) {
        real.removeCachedModifier(modifier);
    }

    @Override
    public void clearCachedModifiers() {
        real.clearCachedModifiers();
    }

    @Override
    public void update() {
        if (real != null) {
            real.update();
        }
    }

    @Override
    public void copyFrom(TrinketInventory other) {
        real.copyFrom(unwrap(other));
    }

    @Override
    public CompoundTag toTag() {
        return real.toTag();
    }

    @Override
    public void fromTag(CompoundTag tag) {
        real.fromTag(tag);
    }

    @Override
    public CompoundTag getSyncTag() {
        return real.getSyncTag();
    }

    @Override
    public void applySyncTag(CompoundTag tag) {
        real.applySyncTag(tag);
    }
}
