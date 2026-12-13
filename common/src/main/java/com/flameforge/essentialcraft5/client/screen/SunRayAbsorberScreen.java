package com.flameforge.essentialcraft5.client.screen;

import com.flameforge.essentialcraft5.client.screen.element.MRUGeneratedElement;
import com.flameforge.essentialcraft5.menu.SunRayAbsorberMenu;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

// 元素和坐标照搬原作 GuiSunRayAbsorber
public class SunRayAbsorberScreen extends MachineScreen<SunRayAbsorberMenu> {

    public SunRayAbsorberScreen(SunRayAbsorberMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        elements.add(mruStorage(7, 4));
        elements.add(mruState(25, 58));
        elements.add(balance(25, 22));
        elements.add(new MRUGeneratedElement(25, 40, menu::generation, "gui.essentialcraft5.sun_ray_absorber.hint", 3));
    }
}
