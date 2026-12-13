package com.flameforge.essentialcraft5.client.screen.element;

import com.flameforge.essentialcraft5.client.screen.ECTextures;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

import java.util.function.IntSupplier;

// 原作亮火苗按 15 像素算、从贴图第 15 行往上取，会多带出一行下面箭头的边；这里照原版熔炉按 13 级画
public record FlameProgressElement(int x, int y, IntSupplier burnTime, IntSupplier maxBurnTime) implements ScreenElement {

    /** 1.20.1 的熔炉界面还是整张贴图（1.20.2 才拆成精灵） */
    private static final ResourceLocation FURNACE = ResourceLocation.withDefaultNamespace("textures/gui/container/furnace.png");
    /** 1.20.2 起火苗从 furnace.png 里挖走了，单独成了精灵图（像素和原来 (176, 0) 那块一样） */
    private static final ResourceLocation LIT = ResourceLocation.withDefaultNamespace("container/furnace/lit_progress");

    @Override
    public void render(GuiGraphics graphics, int left, int top) {
        graphics.blit(FURNACE, left, top, 55, 36, 15, 15);
        int burn = burnTime.getAsInt();
        int max = maxBurnTime.getAsInt();
        if (burn > 0 && max > 0) {
            int lit = ECTextures.scaled(burn, max, 13);
            // 同原版 AbstractFurnaceScreen：火苗底边对齐第 12 行，往上长 lit+1 行
            graphics.blitSprite(LIT, 14, 14, 0, 12 - lit, left + 1, top + 12 - lit, 14, lit + 1);
        }
    }

    @Override
    public int width() {
        return 15;
    }

    @Override
    public int height() {
        return 15;
    }
}
