package com.flameforge.essentialcraft5.shim.client.event;

import com.flameforge.essentialcraft5.shim.eventbus.api.Event;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;

public final class RegisterKeyMappingsEvent extends Event {
    public void register(KeyMapping key) {
        KeyBindingHelper.registerKeyBinding(key);
    }
}
