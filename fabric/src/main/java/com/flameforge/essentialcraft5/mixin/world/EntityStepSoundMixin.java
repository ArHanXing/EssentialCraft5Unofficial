package com.flameforge.essentialcraft5.mixin.world;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Entity.class)
abstract class EntityStepSoundMixin {
    @ModifyExpressionValue(method = "playStepSound", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;getSoundType()Lnet/minecraft/world/level/block/SoundType;"), require = 1)
    private SoundType essentialcraft5$step(SoundType original, BlockPos pos, BlockState state) {
        Entity entity = (Entity) (Object) this;
        return state.getSoundType(entity.level(), pos, entity);
    }
}
