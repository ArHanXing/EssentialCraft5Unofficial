package com.flameforge.essentialcraft5.shim.client.event;

import java.util.List;
import java.util.Map;

import com.flameforge.essentialcraft5.shim.client.gui.overlay.IGuiOverlay;
import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.flameforge.essentialcraft5.shim.eventbus.api.Event;
import net.minecraft.resources.ResourceLocation;

public final class RegisterGuiOverlaysEvent extends Event {
    private final Map<ResourceLocation, IGuiOverlay> overlays;
    private final List<ResourceLocation> order;

    public RegisterGuiOverlaysEvent(Map<ResourceLocation, IGuiOverlay> overlays, List<ResourceLocation> order) {
        this.overlays = overlays;
        this.order = order;
    }

    public void registerBelowAll(String name, IGuiOverlay overlay) {
        insert(0, name, overlay);
    }

    public void registerAbove(ResourceLocation anchor, String name, IGuiOverlay overlay) {
        int index = order.indexOf(anchor);
        if (index < 0) {
            throw new IllegalArgumentException("找不到界面叠层 " + anchor);
        }
        insert(index + 1, name, overlay);
    }

    public void registerAboveAll(String name, IGuiOverlay overlay) {
        insert(order.size(), name, overlay);
    }

    private void insert(int index, String name, IGuiOverlay overlay) {
        ResourceLocation id = new ResourceLocation(ShimLoading.MOD_ID, name);
        if (overlays.putIfAbsent(id, overlay) != null) {
            throw new IllegalArgumentException("界面叠层重复登记 " + id);
        }
        order.add(index, id);
    }
}
