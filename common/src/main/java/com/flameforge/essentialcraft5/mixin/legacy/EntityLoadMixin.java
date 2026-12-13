package com.flameforge.essentialcraft5.mixin.legacy;

import com.flameforge.essentialcraft5.data.LegacyEntityData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public abstract class EntityLoadMixin {

    // 区块里读出来的实体、PlayerDataStorage 读的玩家最后都走 Entity.load；到这里升级器已经跑完
    @Inject(method = "load", at = @At("HEAD"))
    private void ec5$legacyData(CompoundTag tag, CallbackInfo ci) {
        LegacyEntityData.migrate(tag);
    }
}
