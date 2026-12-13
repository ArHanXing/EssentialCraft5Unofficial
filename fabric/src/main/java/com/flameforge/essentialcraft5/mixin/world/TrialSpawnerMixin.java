package com.flameforge.essentialcraft5.mixin.world;

import com.flameforge.essentialcraft5.shim.core.wire.SpawnEvents;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.entity.trialspawner.TrialSpawner;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(TrialSpawner.class)
abstract class TrialSpawnerMixin {
    @WrapOperation(method = "spawnMob", at = @At(value = "INVOKE", target = SpawnEvents.FINALIZE), require = 1)
    private SpawnGroupData ec5$prepare(Mob mob, ServerLevelAccessor level, DifficultyInstance difficulty,
                                       MobSpawnType reason, SpawnGroupData group,
                                       Operation<SpawnGroupData> original, @Local(argsOnly = true) BlockPos pos,
                                       @Share("initialized") LocalRef<Mob> initialized) {
        initialized.set(mob);
        return SpawnEvents.prepare(mob, level, difficulty, reason, group,
                SpawnEvents.source(level.getLevel(), pos, (TrialSpawner) (Object) this), original);
    }

    @WrapOperation(method = "spawnMob", at = @At(value = "INVOKE", target = SpawnEvents.ADD), require = 1)
    private boolean ec5$spawn(ServerLevel level, Entity entity, Operation<Boolean> original,
                              @Local(argsOnly = true) BlockPos pos, @Share("initialized") LocalRef<Mob> initialized) {
        return SpawnEvents.add(level, entity, initialized.get(), MobSpawnType.TRIAL_SPAWNER,
                initialized.get() == entity ? null : SpawnEvents.source(level, pos, (TrialSpawner) (Object) this), original);
    }
}
