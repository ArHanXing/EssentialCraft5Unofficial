package com.flameforge.essentialcraft5.mixin.world;

import com.flameforge.essentialcraft5.shim.common.util.BlockCapture;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.Supplier;

@Mixin(Block.class)
abstract class BlockRestoreMixin {
    // 两种抛出方向都走这里。撤销放置时不能再给出物品或经验。
    @Inject(method = "popResource(Lnet/minecraft/world/level/Level;Ljava/util/function/Supplier;Lnet/minecraft/world/item/ItemStack;)V",
            at = @At("HEAD"), cancellable = true, require = 1)
    private static void ec5$cancelRestoredDrop(Level level, Supplier<ItemEntity> create, ItemStack stack, CallbackInfo ci) {
        if (BlockCapture.of(level).restoringBlockSnapshots) {
            ci.cancel();
        }
    }

    @Inject(method = "popExperience", at = @At("HEAD"), cancellable = true, require = 1)
    private void ec5$cancelRestoredExperience(ServerLevel level, BlockPos pos, int amount, CallbackInfo ci) {
        if (BlockCapture.of(level).restoringBlockSnapshots) {
            ci.cancel();
        }
    }
}
