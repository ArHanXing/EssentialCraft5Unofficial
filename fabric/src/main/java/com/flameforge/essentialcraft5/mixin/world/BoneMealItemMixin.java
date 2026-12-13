package com.flameforge.essentialcraft5.mixin.world;

import com.flameforge.essentialcraft5.shim.event.entity.player.BonemealEvent;
import com.flameforge.essentialcraft5.shim.eventbus.api.Event.Result;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BoneMealItem.class)
abstract class BoneMealItemMixin {
    @WrapOperation(method = "useOn", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/BoneMealItem;growCrop(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)Z"), require = 1)
    private boolean essentialcraft5$fertilize(ItemStack stack, Level level, BlockPos pos, Operation<Boolean> original, UseOnContext context) {
        Result decision = BonemealEvent.beforeApply(stack, level, pos, context.getPlayer());
        return decision == Result.DEFAULT ? original.call(stack, level, pos) : decision == Result.ALLOW;
    }
}
