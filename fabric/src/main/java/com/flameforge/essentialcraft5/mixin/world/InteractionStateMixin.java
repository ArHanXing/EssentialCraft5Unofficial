package com.flameforge.essentialcraft5.mixin.world;

import com.flameforge.essentialcraft5.shim.common.extensions.IBlockStateExtension;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(BlockState.class)
abstract class InteractionStateMixin implements IBlockStateExtension {
}
