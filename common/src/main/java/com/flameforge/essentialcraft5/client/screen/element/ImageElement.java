package com.flameforge.essentialcraft5.client.screen.element;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

// MachineScreen 找悬停提示时停在第一个盖住鼠标的元素上，这个元素没有提示，和别的元素重叠时要加在它们后面，免得挡住它们的提示。
// 贴图按 256×256 算，原作界面贴图都是这个尺寸
public record ImageElement(int x, int y, ResourceLocation texture, int u, int v, int width, int height) implements ScreenElement {

    @Override
    public void render(GuiGraphics graphics, int left, int top) {
        graphics.blit(texture, left, top, u, v, width, height);
    }
}
