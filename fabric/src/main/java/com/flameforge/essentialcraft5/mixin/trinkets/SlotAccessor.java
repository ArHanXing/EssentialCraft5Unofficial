package com.flameforge.essentialcraft5.mixin.trinkets;

import com.flameforge.essentialcraft5.shim.core.trinkets.TrinketSeal;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Slot.class)
public interface SlotAccessor extends TrinketSeal.AccessHook {
    @Accessor("container")
    @Mutable
    void ec5$setTrinketContainer(Container container);
}
