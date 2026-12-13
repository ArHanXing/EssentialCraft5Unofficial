package com.flameforge.essentialcraft5.shim.client.event;

import java.util.List;
import java.util.Map;

import com.flameforge.essentialcraft5.shim.bus.api.Event;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.resources.ResourceLocation;

public final class RegisterGuiLayersEvent extends Event {
    private final Map<ResourceLocation, LayeredDraw.Layer> layers;
    private final List<ResourceLocation> order;

    public RegisterGuiLayersEvent(Map<ResourceLocation, LayeredDraw.Layer> layers, List<ResourceLocation> order) {
        this.layers = layers;
        this.order = order;
    }

    public void registerBelowAll(ResourceLocation id, LayeredDraw.Layer layer) {
        insert(0, id, layer);
    }

    public void registerBelow(ResourceLocation anchor, ResourceLocation id, LayeredDraw.Layer layer) {
        insert(indexOf(anchor), id, layer);
    }

    public void registerAbove(ResourceLocation anchor, ResourceLocation id, LayeredDraw.Layer layer) {
        insert(indexOf(anchor) + 1, id, layer);
    }

    public void registerAboveAll(ResourceLocation id, LayeredDraw.Layer layer) {
        insert(order.size(), id, layer);
    }

    private int indexOf(ResourceLocation anchor) {
        int index = order.indexOf(anchor);
        if (index < 0) {
            throw new IllegalArgumentException("找不到界面叠层 " + anchor);
        }
        return index;
    }

    private void insert(int index, ResourceLocation id, LayeredDraw.Layer layer) {
        if (order.contains(id)) {
            throw new IllegalArgumentException("界面叠层重复登记 " + id);
        }
        layers.put(id, layer);
        order.add(index, id);
    }
}
