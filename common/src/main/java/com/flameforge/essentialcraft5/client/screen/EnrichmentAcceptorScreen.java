package com.flameforge.essentialcraft5.client.screen;

import com.flameforge.essentialcraft5.client.screen.element.TextBarElement;
import com.flameforge.essentialcraft5.menu.EnrichmentAcceptorMenu;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public class EnrichmentAcceptorScreen extends MachineScreen<EnrichmentAcceptorMenu> {

    public EnrichmentAcceptorScreen(EnrichmentAcceptorMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        elements.add(new TextBarElement(48, 50, TextBarElement.NORMAL_WIDTH,
                () -> menu.linked() ? data().linkStatus().label() : Component.translatable("gui.essentialcraft5.enrichment.no_chamber"),
                () -> menu.linked() ? data().linkStatus().color : 0xFF0000, true));
    }
}
