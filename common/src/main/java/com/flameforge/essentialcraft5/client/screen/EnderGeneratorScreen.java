package com.flameforge.essentialcraft5.client.screen;

import com.flameforge.essentialcraft5.client.screen.element.TextBarElement;
import com.flameforge.essentialcraft5.menu.EnderGeneratorMenu;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import java.util.ArrayList;
import java.util.List;

// 元素和坐标照搬原作 GuiEnderGenerator；原作「N MRU/hit」那条写死英文，这里换成语言键
public class EnderGeneratorScreen extends MachineScreen<EnderGeneratorMenu> {

    private static final String HINT_KEY = "gui.essentialcraft5.ender_generator.hint";
    private static final int HINT_LINES = 3;

    public EnderGeneratorScreen(EnderGeneratorMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        elements.add(mruStorage(7, 4));
        elements.add(mruState(25, 58));
        elements.add(balance(25, 22));
        elements.add(new TextBarElement(25, 40, TextBarElement.NORMAL_WIDTH,
                () -> Component.translatable("gui.essentialcraft5.mru_per_hit", menu.generation()), () -> 0xFFFFFF, false) {
            @Override
            public List<Component> tooltip() {
                List<Component> lines = new ArrayList<>(HINT_LINES);
                for (int i = 0; i < HINT_LINES; i++) {
                    lines.add(Component.translatable(HINT_KEY + "." + i));
                }
                return lines;
            }
        });
    }
}
