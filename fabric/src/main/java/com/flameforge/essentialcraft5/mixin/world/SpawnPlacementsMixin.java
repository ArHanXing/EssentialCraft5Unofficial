package com.flameforge.essentialcraft5.mixin.world;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.flameforge.essentialcraft5.shim.event.ForgeEventFactory;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.ServerLevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SpawnPlacements.class)
abstract class SpawnPlacementsMixin {
    @ModifyReturnValue(method = "checkSpawnRules", at = @At("RETURN"), require = 1)
    private static boolean ec5$check(boolean allowed, EntityType<?> type, ServerLevelAccessor level,
                                     MobSpawnType reason, BlockPos pos, RandomSource random) {
        return ForgeEventFactory.checkSpawnPlacements(type, level, reason, pos, random, allowed);
    }
}
