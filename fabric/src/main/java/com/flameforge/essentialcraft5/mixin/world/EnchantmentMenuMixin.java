package com.flameforge.essentialcraft5.mixin.world;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalFloatRef;
import net.minecraft.core.BlockPos;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(EnchantmentMenu.class)
abstract class EnchantmentMenuMixin {
    // slotsChanged 的原版回调保留中间名。只数中间没有遮挡的方块，全部加完才取整。
    @WrapOperation(method = "method_17411", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/EnchantmentTableBlock;isValidBookShelf(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;)Z"), require = 1)
    private boolean essentialcraft5$count(Level level, BlockPos table, BlockPos offset, Operation<Boolean> original,
                                         @Share("extraPower") LocalFloatRef extra) {
        boolean valid = original.call(level, table, offset);
        if (valid) {
            BlockPos pos = table.offset(offset);
            extra.set(extra.get() + level.getBlockState(pos).getEnchantPowerBonus(level, pos) - 1F);
        }
        return valid;
    }

    @ModifyArg(method = "method_17411", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/enchantment/EnchantmentHelper;getEnchantmentCost(Lnet/minecraft/util/RandomSource;IILnet/minecraft/world/item/ItemStack;)I"),
            index = 2, require = 1)
    private int essentialcraft5$power(int original, @Share("extraPower") LocalFloatRef extra) {
        return (int) (original + extra.get());
    }
}
