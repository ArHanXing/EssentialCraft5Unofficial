package com.flameforge.essentialcraft5.shim.client.event;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.flameforge.essentialcraft5.shim.client.IItemDecorator;
import com.flameforge.essentialcraft5.shim.eventbus.api.Event;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ItemLike;

public final class RegisterItemDecorationsEvent extends Event {
    private final Map<Item, List<IItemDecorator>> decorators;

    public RegisterItemDecorationsEvent(Map<Item, List<IItemDecorator>> decorators) {
        this.decorators = decorators;
    }

    public void register(ItemLike item, IItemDecorator decorator) {
        decorators.computeIfAbsent(item.asItem(), key -> new ArrayList<>()).add(decorator);
    }
}
