package com.flameforge.essentialcraft5.mixin.world;

import com.flameforge.essentialcraft5.shim.core.wire.SpawnEvents;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.level.ServerLevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(EntityType.class)
abstract class EntityTypeSpawnMixin {
    @WrapOperation(method = "create(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/nbt/CompoundTag;Ljava/util/function/Consumer;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/MobSpawnType;ZZ)Lnet/minecraft/world/entity/Entity;",
            at = @At(value = "INVOKE", target = SpawnEvents.FINALIZE), require = 1)
    private SpawnGroupData ec5$prepare(Mob mob, ServerLevelAccessor level, DifficultyInstance difficulty,
                                       MobSpawnType reason, SpawnGroupData group, CompoundTag tag,
                                       Operation<SpawnGroupData> original) {
        return SpawnEvents.prepare(mob, level, difficulty, reason, group, tag, null, original);
    }
}
