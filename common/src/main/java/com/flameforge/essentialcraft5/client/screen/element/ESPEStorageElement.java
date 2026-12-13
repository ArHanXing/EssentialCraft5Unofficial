package com.flameforge.essentialcraft5.client.screen.element;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.espe.ESPEStorage;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.function.DoubleSupplier;

// 对应原作 GuiESPEStorage；原作顺带画的两块米斯莱熔炉装饰（输出槽外的水晶框、进度图标）拆出来，由熔炉界面自己加。
// MachineScreen 先画槽位框再画元素，水晶框会盖住输出槽的框，原作也是这样，物品照常画在最上面
public record ESPEStorageElement(int x, int y, DoubleSupplier espe, DoubleSupplier maxESPE) implements ScreenElement {

    /** 原作 mithrilinefurnaceelements.png（256×256）：(0,0) 绿色进度底图 14×14、(14,0) 红色进度 14×14、(0,14) 空球 18×18、(18,14) 满球 18×18、(0,32) 水晶框 28×28 */
    public static final ResourceLocation TEXTURE = EssentialCraft5.id("textures/gui/mithrilinefurnaceelements.png");

    private static final int SIZE = 18;

    @Override
    public void render(GuiGraphics graphics, int left, int top) {
        graphics.blit(TEXTURE, left, top, 0, 14, SIZE, SIZE);
        int filled = filled(espe.getAsDouble(), maxESPE.getAsDouble());
        if (filled > 0) {
            graphics.blit(TEXTURE, left, top + SIZE - filled, 18, 14 + SIZE - filled, SIZE, filled);
        }
    }

    private static int filled(double current, double max) {
        if (!(max > 0) || !(current > 0)) {
            return 0;
        }
        return (int) Math.floor(Math.min(current, max) / max * SIZE);
    }

    @Override
    public int width() {
        return SIZE;
    }

    @Override
    public int height() {
        return SIZE;
    }

    @Override
    public List<Component> tooltip() {
        return List.of(Component.translatable("tooltip.essentialcraft5.espe",
                ESPEStorage.format(espe.getAsDouble()), ESPEStorage.format(maxESPE.getAsDouble())));
    }
}
