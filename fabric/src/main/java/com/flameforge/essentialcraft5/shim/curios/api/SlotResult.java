package com.flameforge.essentialcraft5.shim.curios.api;

import net.minecraft.world.item.ItemStack;

public record SlotResult(SlotContext slotContext, ItemStack stack) {
}
