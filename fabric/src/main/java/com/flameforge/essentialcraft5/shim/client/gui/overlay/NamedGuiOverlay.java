package com.flameforge.essentialcraft5.shim.client.gui.overlay;

import net.minecraft.resources.ResourceLocation;

public record NamedGuiOverlay(ResourceLocation id, IGuiOverlay overlay) {
}
