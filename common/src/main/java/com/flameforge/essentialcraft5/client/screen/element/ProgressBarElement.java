package com.flameforge.essentialcraft5.client.screen.element;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.client.screen.ECTextures;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

// 原作 GuiProgressBar_FurnaceMagic 按 25 像素算宽度、箭头只有 24 宽，满的时候多画一列；这里按贴图区域本身的宽高算。
// 当前、最大都是 int；ESPE 这类小数进度同步时用 MachineData.wideFixed，只影响像素和提示里的取整
public record ProgressBarElement(int x, int y, Bar bar, Grow grow, IntSupplier current, IntSupplier max,
                                 @Nullable Supplier<List<Component>> details) implements ScreenElement {

    /** 原作 progressbars.png（256×256）：横箭头亮图 (0,0)、底图 (0,17)，各 24×17；竖箭头亮图 (24,0)、底图 (24,28)，各 9×28 */
    public static final ResourceLocation PROGRESS_BARS = EssentialCraft5.id("textures/gui/progressbars.png");

    public enum Grow {
        RIGHT,
        LEFT,
        DOWN,
        UP;

        boolean horizontal() {
            return this == RIGHT || this == LEFT;
        }
    }

    public record Bar(ResourceLocation texture, int backgroundU, int backgroundV, int fillU, int fillV, int width, int height,
                      int textureWidth, int textureHeight) {

        public static final Bar ARROW_RIGHT = new Bar(PROGRESS_BARS, 0, 17, 0, 0, 24, 17);
        public static final Bar ARROW_DOWN = new Bar(PROGRESS_BARS, 24, 28, 24, 0, 9, 28);
        public static final Bar MITHRILINE_FURNACE = new Bar(ESPEStorageElement.TEXTURE, 0, 0, 14, 0, 14, 14);

        public Bar(ResourceLocation texture, int backgroundU, int backgroundV, int fillU, int fillV, int width, int height) {
            this(texture, backgroundU, backgroundV, fillU, fillV, width, height, 256, 256);
        }
    }

    public ProgressBarElement(int x, int y, Bar bar, Grow grow, IntSupplier current, IntSupplier max) {
        this(x, y, bar, grow, current, max, null);
    }

    @Override
    public void render(GuiGraphics graphics, int left, int top) {
        int w = bar.width();
        int h = bar.height();
        blit(graphics, left, top, bar.backgroundU(), bar.backgroundV(), w, h);
        int filled = ECTextures.scaled(current.getAsInt(), max.getAsInt(), grow.horizontal() ? w : h);
        if (filled <= 0) {
            return;
        }
        switch (grow) {
            case RIGHT -> blit(graphics, left, top, bar.fillU(), bar.fillV(), filled, h);
            case LEFT -> blit(graphics, left + w - filled, top, bar.fillU() + w - filled, bar.fillV(), filled, h);
            case DOWN -> blit(graphics, left, top, bar.fillU(), bar.fillV(), w, filled);
            case UP -> blit(graphics, left, top + h - filled, bar.fillU(), bar.fillV() + h - filled, w, filled);
        }
    }

    private void blit(GuiGraphics graphics, int screenX, int screenY, int u, int v, int w, int h) {
        graphics.blit(bar.texture(), screenX, screenY, u, v, w, h, bar.textureWidth(), bar.textureHeight());
    }

    @Override
    public int width() {
        return bar.width();
    }

    @Override
    public int height() {
        return bar.height();
    }

    @Override
    public List<Component> tooltip() {
        if (details != null) {
            return details.get();
        }
        int total = max.getAsInt();
        if (total <= 0) {
            return List.of(Component.translatable("gui.essentialcraft5.progress.idle"));
        }
        int done = Math.max(0, Math.min(current.getAsInt(), total));
        return List.of(Component.translatable("gui.essentialcraft5.progress", done, total, (int) ((long) done * 100 / total)));
    }
}
