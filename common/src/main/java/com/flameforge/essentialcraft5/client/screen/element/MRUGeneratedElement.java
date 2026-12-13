package com.flameforge.essentialcraft5.client.screen.element;

import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntSupplier;

// 悬停说明的键依次是 hintKey 加 .0、.1……
public class MRUGeneratedElement extends TextBarElement {

    private final String hintKey;
    private final int hintLines;

    public MRUGeneratedElement(int x, int y, IntSupplier generation, String hintKey, int hintLines) {
        super(x, y, NORMAL_WIDTH, () -> Component.translatable("gui.essentialcraft5.mru_per_tick", generation.getAsInt()),
                () -> 0xFFFFFF, false);
        this.hintKey = hintKey;
        this.hintLines = hintLines;
    }

    @Override
    public List<Component> tooltip() {
        List<Component> lines = new ArrayList<>(hintLines);
        for (int i = 0; i < hintLines; i++) {
            lines.add(Component.translatable(hintKey + "." + i));
        }
        return lines;
    }
}
