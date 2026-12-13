package com.flameforge.essentialcraft5.mixin.client;

import com.flameforge.essentialcraft5.block.camo.Camo;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.TerrainParticle;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(TerrainParticle.class)
public abstract class TerrainParticleMixin {
    // 敲击和破坏共用这个构造器。只换贴图查询用的状态，保留原来的形状和粒子速度。
    @ModifyArg(method = "<init>(Lnet/minecraft/client/multiplayer/ClientLevel;DDDDDDLnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;)V",
            index = 0, require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/block/BlockModelShaper;getParticleIcon(Lnet/minecraft/world/level/block/state/BlockState;)Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;"))
    private BlockState ec5$particleState(BlockState state, @Local(argsOnly = true) ClientLevel level,
                                        @Local(argsOnly = true) BlockPos pos) {
        if (!state.hasBlockEntity()) {
            return state;
        }
        BlockState camo = Camo.camoAt(level, pos);
        return camo == null ? state : camo;
    }
}
