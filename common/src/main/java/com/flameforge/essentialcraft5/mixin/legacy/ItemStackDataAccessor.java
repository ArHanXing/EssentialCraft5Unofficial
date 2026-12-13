package com.flameforge.essentialcraft5.mixin.legacy;

import com.mojang.serialization.Dynamic;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(targets = "net.minecraft.util.datafix.fixes.ItemStackComponentizationFix$ItemStackData")
public interface ItemStackDataAccessor {

    @Accessor("item")
    String ec5$item();

    @Accessor("tag")
    Dynamic<?> ec5$tag();

    @Accessor("tag")
    void ec5$setTag(Dynamic<?> tag);

    @Invoker("setComponent")
    void ec5$setComponent(String id, Dynamic<?> value);
}
