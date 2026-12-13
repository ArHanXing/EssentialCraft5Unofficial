package com.flameforge.essentialcraft5.shim.common;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;

import java.util.function.Supplier;

public final class ForgeMod {
    public static final Supplier<Attribute> STEP_HEIGHT_ADDITION = register("step_height_addition", "step_height", 0, -512, 512);
    public static final Supplier<Attribute> SWIM_SPEED = register("swim_speed", "swim_speed", 1, 0, 1024);

    private static Supplier<Attribute> register(String id, String name, double base, double min, double max) {
        Attribute value = Registry.register(BuiltInRegistries.ATTRIBUTE, new ResourceLocation("forge", id),
                new RangedAttribute("forge." + name, base, min, max).setSyncable(true));
        return () -> value;
    }

    private ForgeMod() {
    }
}
