package com.flameforge.essentialcraft5.mixin.living;

import com.flameforge.essentialcraft5.shim.event.EventHooks;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.ServerLevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Zombie.class)
public abstract class ZombieReinforcementMixin {
    @WrapOperation(method = "hurt", require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/monster/Zombie;finalizeSpawn(Lnet/minecraft/world/level/ServerLevelAccessor;Lnet/minecraft/world/DifficultyInstance;Lnet/minecraft/world/entity/MobSpawnType;Lnet/minecraft/world/entity/SpawnGroupData;)Lnet/minecraft/world/entity/SpawnGroupData;"))
    private SpawnGroupData ec5$initAid(Zombie aid, ServerLevelAccessor level, DifficultyInstance difficulty,
                                       MobSpawnType type, SpawnGroupData group, Operation<SpawnGroupData> original) {
        return EventHooks.finalizeMobSpawn(aid, level, difficulty, type, group);
    }
}
