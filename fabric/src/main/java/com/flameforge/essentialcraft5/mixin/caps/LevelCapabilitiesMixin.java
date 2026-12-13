package com.flameforge.essentialcraft5.mixin.caps;

import com.flameforge.essentialcraft5.shim.capabilities.CapabilityListeners;
import com.flameforge.essentialcraft5.shim.common.extensions.ILevelExtension;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(Level.class)
abstract class LevelCapabilitiesMixin implements ILevelExtension, CapabilityListeners.Access {
    @Unique private final CapabilityListeners ec5$listeners = new CapabilityListeners();

    @Override
    public CapabilityListeners ec5$capabilityListeners() {
        return ec5$listeners;
    }
}
