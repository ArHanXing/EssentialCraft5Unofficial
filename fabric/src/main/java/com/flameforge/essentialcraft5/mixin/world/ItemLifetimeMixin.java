package com.flameforge.essentialcraft5.mixin.world;

import com.flameforge.essentialcraft5.shim.core.world.ItemLifetime;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemEntity.class)
abstract class ItemLifetimeMixin implements ItemLifetime {
    @Unique private int ec5$lifespan = 6000;

    @Override
    public int ec5$lifespan() {
        return ec5$lifespan;
    }

    @Override
    public void ec5$lifespan(int value) {
        ec5$lifespan = value;
    }

    @ModifyConstant(method = {"tick", "isMergable"}, constant = @Constant(intValue = 6000), require = 2)
    private int ec5$expiry(int original) {
        return Math.max(original, ec5$lifespan);
    }

    @Inject(method = "addAdditionalSaveData", at = @At("RETURN"), require = 1)
    private void ec5$save(CompoundTag tag, CallbackInfo ci) {
        if (ec5$lifespan != 6000) {
            tag.putInt("Lifespan", ec5$lifespan);
        }
    }

    @Inject(method = "readAdditionalSaveData", at = @At("RETURN"), require = 1)
    private void ec5$read(CompoundTag tag, CallbackInfo ci) {
        ec5$lifespan = tag.contains("Lifespan", Tag.TAG_ANY_NUMERIC) ? tag.getInt("Lifespan") : 6000;
    }
}
