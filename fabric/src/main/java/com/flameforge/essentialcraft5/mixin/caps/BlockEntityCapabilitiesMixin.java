package com.flameforge.essentialcraft5.mixin.caps;

import com.flameforge.essentialcraft5.shim.capabilities.CapabilityLifetime;
import com.flameforge.essentialcraft5.shim.common.extensions.IBlockEntityExtension;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BlockEntity.class)
abstract class BlockEntityCapabilitiesMixin implements IBlockEntityExtension, CapabilityLifetime {
    @Unique private long ec5$capabilityVersion;
    @Unique private boolean ec5$capabilitiesLoaded;

    @Override
    public long ec5$version() {
        return ec5$capabilityVersion;
    }

    @Override
    public boolean ec5$loaded() {
        return ec5$capabilitiesLoaded;
    }

    @Override
    public void ec5$setLoaded(boolean loaded) {
        ec5$capabilitiesLoaded = loaded;
    }

    @Override
    public void ec5$invalidate() {
        ec5$capabilityVersion++;
    }

    @Inject(method = "setRemoved", at = @At("RETURN"), require = 1)
    private void ec5$removed(CallbackInfo ci) {
        CapabilityLifetime.unload((BlockEntity) (Object) this);
    }
}
