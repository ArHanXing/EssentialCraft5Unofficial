package com.flameforge.essentialcraft5.mixin.client;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AbstractContainerScreen.class)
public interface ContainerScreenAccessor {
    @Accessor("leftPos")
    int ec5$left();

    @Accessor("topPos")
    int ec5$top();

    @Accessor("imageWidth")
    int ec5$width();

    @Accessor("imageHeight")
    int ec5$height();

    @Accessor("hoveredSlot")
    Slot ec5$hoveredSlot();
}
