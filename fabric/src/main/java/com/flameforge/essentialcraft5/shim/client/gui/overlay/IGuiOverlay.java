package com.flameforge.essentialcraft5.shim.client.gui.overlay;

import net.minecraft.client.gui.GuiGraphics;

@FunctionalInterface
public interface IGuiOverlay {
    void render(ForgeGui gui, GuiGraphics graphics, float partialTick, int width, int height);
}
