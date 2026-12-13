package com.flameforge.essentialcraft5.client.guide;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;

import javax.annotation.Nullable;

@OnlyIn(Dist.CLIENT)
public final class GuideScreenOpener {

    private GuideScreenOpener() {}

    public static void open() {
        open(null);
    }

    public static void open(@Nullable Screen parent) {
        Minecraft.getInstance().setScreen(new GuideScreen(parent, null, -1, false));
    }

    public static void openAt(@Nullable Screen parent, String entryKey, int block) {
        Minecraft.getInstance().setScreen(new GuideScreen(parent, entryKey, block, true));
    }

    public static void openQuick(@Nullable Screen parent) {
        Minecraft.getInstance().setScreen(new GuideScreen(parent, null, -1, true));
    }
}
