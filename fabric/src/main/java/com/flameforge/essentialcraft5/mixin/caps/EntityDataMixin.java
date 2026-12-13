package com.flameforge.essentialcraft5.mixin.caps;

import com.flameforge.essentialcraft5.shim.common.extensions.EntityDataAccess;
import com.flameforge.essentialcraft5.shim.core.trinkets.migration.TrinketMigration;
import com.flameforge.essentialcraft5.shim.common.extensions.IEntityExtension;
import com.flameforge.essentialcraft5.shim.attachment.AttachmentStore;
import com.flameforge.essentialcraft5.shim.attachment.IAttachmentHolder;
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
abstract class EntityDataMixin implements IEntityExtension, EntityDataAccess, IAttachmentHolder, AttachmentStore.Access {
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
    @Unique private AttachmentStore ec5$store;

    @Override
    public AttachmentStore ec5$attachments() {
        if (ec5$store == null) {
            ec5$store = new AttachmentStore(this, (Entity) (Object) this);
        }
        return ec5$store;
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
            data.put("NeoForgeData", ec5$persistent.copy());
        }
        if (ec5$store != null) {
            CompoundTag values = ec5$store.save();
            if (!values.isEmpty()) {
                data.put("neoforge:attachments", values);
            }
        }
        TrinketMigration.write((Entity) (Object) this, data);
    }

    @Inject(method = "load", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;readAdditionalSaveData(Lnet/minecraft/nbt/CompoundTag;)V"), require = 1)
    private void ec5$load(CompoundTag tag, CallbackInfo ci) {
        if (tag.contains("NeoForgeData", Tag.TAG_COMPOUND)) {
            ec5$persistent = tag.getCompound("NeoForgeData").copy();
        }
        if (tag.contains("neoforge:attachments", Tag.TAG_COMPOUND)) {
            ec5$attachments().load(tag.getCompound("neoforge:attachments"));
        }
        TrinketMigration.read((Entity) (Object) this, tag);
    }
}
