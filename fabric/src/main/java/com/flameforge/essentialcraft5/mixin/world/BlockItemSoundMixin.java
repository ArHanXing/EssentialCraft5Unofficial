package com.flameforge.essentialcraft5.mixin.world;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BlockItem.class)
abstract class BlockItemSoundMixin {
    @ModifyExpressionValue(method = "place", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;getSoundType()Lnet/minecraft/world/level/block/SoundType;"), require = 1)
    private SoundType essentialcraft5$placement(SoundType original, @Local(index = 4) BlockPos pos,
                                               @Local(index = 5) Level level, @Local(index = 6) Player player,
                                               @Local(index = 8) BlockState state, @Share("sound") LocalRef<SoundType> sound) {
        SoundType actual = state.getSoundType(level, pos, player);
        if (actual != original) {
            sound.set(actual);
        }
        return actual;
    }

    @ModifyExpressionValue(method = "place", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/BlockItem;getPlaceSound(Lnet/minecraft/world/level/block/state/BlockState;)Lnet/minecraft/sounds/SoundEvent;"), require = 1)
    private SoundEvent essentialcraft5$placeSound(SoundEvent original, @Share("sound") LocalRef<SoundType> sound) {
        return sound.get() == null ? original : sound.get().getPlaceSound();
    }
}
