package com.flameforge.essentialcraft5.mixin.caps;

import com.flameforge.essentialcraft5.shim.common.extensions.EntityDataAccess;
import com.flameforge.essentialcraft5.shim.core.trinkets.migration.TrinketMigration;
import com.flameforge.essentialcraft5.shim.common.extensions.IForgeEntity;
import com.flameforge.essentialcraft5.shim.common.capabilities.CapabilityDispatcher;
import com.flameforge.essentialcraft5.shim.common.capabilities.ICapabilityProviderImpl;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
abstract class EntityDataMixin implements IForgeEntity, EntityDataAccess, ICapabilityProviderImpl {
    @Unique private CompoundTag ec5$persistent;
    @Unique private boolean ec5$added;

    @Override
    public boolean ec5$added() {
        return ec5$added;
    }

    @Override
    public void ec5$setAdded(boolean added) {
        ec5$added = added;
    }
    @Unique private CapabilityDispatcher ec5$dispatcher;
    @Unique private CompoundTag ec5$unclaimed;

    @Inject(method = "<init>", at = @At("RETURN"), require = 1)
    private void ec5$attach(CallbackInfo ci) {
        ec5$dispatcher = CapabilityDispatcher.attach(Entity.class, (Entity) (Object) this);
    }

    @Override
    public CapabilityDispatcher ec5$capabilities() {
        return ec5$dispatcher;
    }

    @Inject(method = "remove(Lnet/minecraft/world/entity/Entity$RemovalReason;)V", at = @At("RETURN"), require = 1)
    private void ec5$remove(Entity.RemovalReason reason, CallbackInfo ci) {
        invalidateCaps();
    }

    @Inject(method = "unsetRemoved", at = @At("RETURN"), require = 1)
    private void ec5$restore(CallbackInfo ci) {
        reviveCaps();
    }

    @Shadow protected abstract void unsetRemoved();

    @Override
    public void ec5$revive() {
        unsetRemoved();
    }

    @Override
    public CompoundTag ec5$persistentData() {
        if (ec5$persistent == null) {
            ec5$persistent = new CompoundTag();
        }
        return ec5$persistent;
    }

    @Inject(method = "saveWithoutId", at = @At("RETURN"), require = 1)
    private void ec5$save(CompoundTag target, CallbackInfoReturnable<CompoundTag> cir) {
        CompoundTag data = cir.getReturnValue();
        if (ec5$persistent != null && !ec5$persistent.isEmpty()) {
            data.put("ForgeData", ec5$persistent.copy());
        }
        if (ec5$unclaimed != null) {
            data.put("ForgeCaps", ec5$unclaimed.copy());
        } else if (!ec5$dispatcher.isEmpty()) {
            CompoundTag caps = ec5$dispatcher.save();
            if (!caps.isEmpty()) {
                data.put("ForgeCaps", caps);
            }
        }
        TrinketMigration.write((Entity) (Object) this, data);
    }

    @Inject(method = "load", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;readAdditionalSaveData(Lnet/minecraft/nbt/CompoundTag;)V"), require = 1)
    private void ec5$load(CompoundTag tag, CallbackInfo ci) {
        if (tag.contains("ForgeData", Tag.TAG_COMPOUND)) {
            ec5$persistent = tag.getCompound("ForgeData").copy();
        }
        if (tag.contains("ForgeCaps", Tag.TAG_COMPOUND)) {
            CompoundTag caps = tag.getCompound("ForgeCaps");
            if (ec5$dispatcher.isEmpty()) {
                ec5$unclaimed = caps.copy();
            } else {
                ec5$dispatcher.load(caps);
            }
        }
        TrinketMigration.read((Entity) (Object) this, tag);
    }
}
