package com.flameforge.essentialcraft5.mixin.caps;

import com.flameforge.essentialcraft5.shim.common.capabilities.CapabilityDispatcher;
import com.flameforge.essentialcraft5.shim.common.capabilities.ICapabilityProviderImpl;
import com.flameforge.essentialcraft5.shim.common.extensions.IForgeBlockEntity;
import com.flameforge.essentialcraft5.shim.core.transfer.TransferEndpoints;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BlockEntity.class)
abstract class BlockEntityCapabilitiesMixin implements ICapabilityProviderImpl, IForgeBlockEntity, TransferEndpoints.Lifetime {
    // 奇数表示已加载，每次进出区块都让旧连接失效。
    @Unique private long ec5$epoch;

    // Porting Lib 的同名默认方法为空。这里保留能力的恢复和失效，子类仍可覆写。
    @Override
    public void onLoad() {
        IForgeBlockEntity.super.onLoad();
    }

    @Override
    public void invalidateCaps() {
        ICapabilityProviderImpl.super.invalidateCaps();
    }

    @Override
    public long ec5$epoch() {
        return ec5$epoch;
    }

    @Override
    public boolean ec5$setLoaded(boolean loaded) {
        if (((ec5$epoch & 1) != 0) == loaded) {
            return false;
        }
        ec5$epoch++;
        return true;
    }

    @Unique private CapabilityDispatcher ec5$dispatcher;

    @Override
    public CapabilityDispatcher ec5$capabilities() {
        if (ec5$dispatcher == null) {
            ec5$dispatcher = CapabilityDispatcher.attach(BlockEntity.class, (BlockEntity) (Object) this);
        }
        return ec5$dispatcher;
    }

    @Inject(method = "setRemoved", at = @At("RETURN"), require = 1)
    private void ec5$remove(CallbackInfo ci) {
        if ((ec5$epoch & 1) != 0) {
            TransferEndpoints.unload((BlockEntity) (Object) this);
        } else {
            invalidateCaps();
        }
    }

    @Inject(method = "clearRemoved", at = @At("RETURN"), require = 1)
    private void ec5$restore(CallbackInfo ci) {
        reviveCaps();
    }
}
