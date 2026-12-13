package com.flameforge.essentialcraft5.mixin.world;

import com.flameforge.essentialcraft5.shim.common.IForgeShearable;
import net.minecraft.world.entity.Shearable;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(Shearable.class)
interface ShearableMixin extends IForgeShearable {
}
