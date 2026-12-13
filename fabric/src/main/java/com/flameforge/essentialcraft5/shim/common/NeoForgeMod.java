package com.flameforge.essentialcraft5.shim.common;

import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;

public final class NeoForgeMod {
    public static final Holder<Attribute> SWIM_SPEED = Registry.registerForHolder(BuiltInRegistries.ATTRIBUTE,
            ResourceLocation.fromNamespaceAndPath("neoforge", "swim_speed"),
            new RangedAttribute("neoforge.swim_speed", 1.0, 0.0, 1024.0).setSyncable(true));

    private NeoForgeMod() {
    }
}
