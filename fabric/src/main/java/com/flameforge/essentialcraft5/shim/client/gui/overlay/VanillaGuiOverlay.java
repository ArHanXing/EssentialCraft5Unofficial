package com.flameforge.essentialcraft5.shim.client.gui.overlay;

import net.minecraft.resources.ResourceLocation;

public enum VanillaGuiOverlay {
    SPYGLASS("spyglass"),
    FROSTBITE("frostbite"),
    PORTAL("portal"),
    HOTBAR("hotbar"),
    CROSSHAIR("crosshair"),
    BOSS_EVENT_PROGRESS("boss_event_progress"),
    PLAYER_LIST("player_list");

    private final ResourceLocation id;

    VanillaGuiOverlay(String path) {
        id = new ResourceLocation("minecraft", path);
    }

    public ResourceLocation id() {
        return id;
    }
}
