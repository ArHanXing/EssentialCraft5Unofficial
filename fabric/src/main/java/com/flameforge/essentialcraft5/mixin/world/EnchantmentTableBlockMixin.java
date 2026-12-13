package com.flameforge.essentialcraft5.mixin.world;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EnchantmentTableBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(EnchantmentTableBlock.class)
abstract class EnchantmentTableBlockMixin {
    @ModifyExpressionValue(method = "isValidBookShelf", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;is(Lnet/minecraft/tags/TagKey;)Z", ordinal = 0), require = 1)
    private static boolean essentialcraft5$power(boolean original, Level level, BlockPos table, BlockPos offset) {
        BlockPos pos = table.offset(offset);
        return level.getBlockState(pos).getEnchantPowerBonus(level, pos) != 0F;
    }
}
