package com.flameforge.essentialcraft5.client.screen.element;

import com.flameforge.essentialcraft5.client.screen.ECTextures;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;

import java.util.List;
import java.util.function.IntSupplier;

// 量和容量从菜单同步：原作直接读客户端方块实体的罐子，打开后不一定跟着变。
// 用静止贴图：流动贴图是 32×32 的斜纹，截一小块看起来是乱的
public record FluidTankElement(int x, int y, Fluid fluid, IntSupplier amount, IntSupplier capacity) implements ScreenElement {

    public static final int WIDTH = 18;
    public static final int HEIGHT = 54;
    private static final int INNER = 52;

    @Override
    public void render(GuiGraphics graphics, int left, int top) {
        graphics.blit(ECTextures.MRU_STORAGE, left, top, 0, 0, WIDTH, HEIGHT);
        graphics.blit(ECTextures.MRU_STORAGE, left, top + HEIGHT - 1, 0, 71, WIDTH, 1);
        int filled = ECTextures.scaled(amount.getAsInt(), capacity.getAsInt(), INNER);
        if (filled <= 0) {
            return;
        }
        IClientFluidTypeExtensions extensions = IClientFluidTypeExtensions.of(fluid);
        int tint = extensions.getTintColor();
        graphics.setColor((tint >> 16 & 0xFF) / 255F, (tint >> 8 & 0xFF) / 255F, (tint & 0xFF) / 255F, 1F);
        ECTextures.spriteTiled(graphics, ECTextures.blockSprite(extensions.getStillTexture()), left + 1, top + 1 + INNER - filled, 16, filled);
        graphics.setColor(1F, 1F, 1F, 1F);
    }

    @Override
    public int width() {
        return WIDTH;
    }

    @Override
    public int height() {
        return HEIGHT;
    }

    @Override
    public List<Component> tooltip() {
        return List.of(Component.translatable("gui.essentialcraft5.fluid_tank", fluid.getFluidType().getDescription(),
                amount.getAsInt(), capacity.getAsInt()));
    }
}
