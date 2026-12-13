package com.flameforge.essentialcraft5.mixin.world;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BlockBehaviour.BlockStateBase.class)
abstract class BlockStateBaseMixin {
    @ModifyReturnValue(method = "getMapColor", at = @At("RETURN"), require = 1)
    private MapColor essentialcraft5$mapColor(MapColor original, BlockGetter level, BlockPos pos) {
        BlockState state = (BlockState) (Object) this;
        return state.getBlock().getMapColor(state, level, pos, original);
    }
}
