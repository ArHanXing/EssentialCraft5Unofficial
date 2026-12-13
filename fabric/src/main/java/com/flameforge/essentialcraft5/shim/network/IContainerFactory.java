package com.flameforge.essentialcraft5.shim.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;

@FunctionalInterface
public interface IContainerFactory<T extends AbstractContainerMenu> {
    T create(int id, Inventory inventory, FriendlyByteBuf data);
}
