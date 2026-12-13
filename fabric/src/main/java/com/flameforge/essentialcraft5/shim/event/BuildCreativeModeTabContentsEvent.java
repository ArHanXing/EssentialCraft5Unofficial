package com.flameforge.essentialcraft5.shim.event;

import com.flameforge.essentialcraft5.shim.eventbus.api.Event;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.level.ItemLike;

public final class BuildCreativeModeTabContentsEvent extends Event {
    private final ResourceKey<CreativeModeTab> tab;
    private final CreativeModeTab.Output output;

    public BuildCreativeModeTabContentsEvent(ResourceKey<CreativeModeTab> tab, CreativeModeTab.Output output) {
        this.tab = tab;
        this.output = output;
    }

    public ResourceKey<CreativeModeTab> getTabKey() {
        return tab;
    }

    public void accept(ItemLike item) {
        output.accept(item);
    }
}
