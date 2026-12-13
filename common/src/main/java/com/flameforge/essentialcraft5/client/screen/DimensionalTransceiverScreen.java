package com.flameforge.essentialcraft5.client.screen;

import com.flameforge.essentialcraft5.menu.DimensionalTransceiverMenu;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

// 元素和坐标照搬原作 GuiMRUDimTransciever；宝石状态改由服务端算好随菜单同步，原作在客户端现算，指向别的维度时什么都不显示
public class DimensionalTransceiverScreen extends MachineScreen<DimensionalTransceiverMenu> {

    public DimensionalTransceiverScreen(DimensionalTransceiverMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        elements.add(mruStorage(7, 4));
        elements.add(boundGemState(88, 4));
        elements.add(balance(46, 31));
        elements.add(mruState(25, 58));
    }
}
