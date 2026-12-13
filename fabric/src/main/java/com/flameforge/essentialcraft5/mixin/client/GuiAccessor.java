package com.flameforge.essentialcraft5.mixin.client;

import net.minecraft.client.gui.Gui;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Gui.class)
public interface GuiAccessor {
    @Accessor("screenWidth")
    void ec5$setScreenWidth(int width);

    @Accessor("screenHeight")
    void ec5$setScreenHeight(int height);
}
