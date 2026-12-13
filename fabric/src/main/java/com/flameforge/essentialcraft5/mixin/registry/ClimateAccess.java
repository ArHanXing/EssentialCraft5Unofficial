package com.flameforge.essentialcraft5.mixin.registry;

import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Biome.class)
public interface ClimateAccess {
    @Accessor("climateSettings")
    Biome.ClimateSettings ec5$climate();
}
