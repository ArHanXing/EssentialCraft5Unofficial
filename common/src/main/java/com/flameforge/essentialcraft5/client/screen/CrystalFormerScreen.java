package com.flameforge.essentialcraft5.client.screen;

import com.flameforge.essentialcraft5.blockentity.CrystalFormerBlockEntity.Status;
import com.flameforge.essentialcraft5.client.screen.element.ProgressBarElement;
import com.flameforge.essentialcraft5.menu.CrystalFormerMenu;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import java.util.ArrayList;
import java.util.List;

// 原作没有进度显示，1000 tick 里看不出机器在不在做、差什么；宝石槽和产物槽之间正好空着，加了横箭头进度条
public class CrystalFormerScreen extends MachineScreen<CrystalFormerMenu> {

    private static final String KEY = "gui.essentialcraft5.crystal_former.";

    public CrystalFormerScreen(CrystalFormerMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        elements.add(mruStorage(7, 4));
        elements.add(mruState(25, 58));
        elements.add(boundGemState(25, 22));
        elements.add(balance(25, 40));
        elements.add(new ProgressBarElement(50, 5, ProgressBarElement.Bar.ARROW_RIGHT, ProgressBarElement.Grow.RIGHT,
                menu::progress, menu::required, this::details));
    }

    private List<Component> details() {
        List<Component> lines = new ArrayList<>();
        Status status = menu.status();
        lines.add(status.label().withStyle(style -> style.withColor(status.color)));
        int required = menu.required();
        if (required > 0) {
            int done = Math.max(0, Math.min(menu.progress(), required));
            lines.add(Component.translatable("gui.essentialcraft5.progress", done, required, (int) ((long) done * 100 / required)));
        }
        lines.add(Component.translatable(KEY + "cost", menu.costPerTick()));
        if (status == Status.IDLE) {
            lines.add(Component.translatable(KEY + "needs"));
        }
        return lines;
    }
}
