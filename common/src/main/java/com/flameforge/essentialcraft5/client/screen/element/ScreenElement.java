package com.flameforge.essentialcraft5.client.screen.element;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.List;

// 对应原作 DummyCore 的 GuiElement；坐标相对界面左上角，和原作各 Gui 类里 new XxxElement(x, y, …) 的数字一致
public interface ScreenElement {

    int x();

    int y();

    void render(GuiGraphics graphics, int left, int top);

    int width();

    int height();

    default List<Component> tooltip() {
        return List.of();
    }
}
