package com.flameforge.essentialcraft5.mixin.registry;

import com.flameforge.essentialcraft5.shim.registries.DeferredHolder;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Registry.class)
interface RegistryHolderMixin {
    @ModifyVariable(method = "safeCastToReference", at = @At("HEAD"), argsOnly = true, require = 1)
    private Holder<?> ec5$reference(Holder<?> holder) {
        return DeferredHolder.canonical(holder);
    }
}
