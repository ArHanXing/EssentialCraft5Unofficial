package com.flameforge.essentialcraft5.shim.core.wire;

import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.flameforge.essentialcraft5.shim.event.entity.living.FinalizeSpawnEvent;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.datafixers.util.Either;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.vehicle.MinecartSpawner;
import net.minecraft.world.level.BaseSpawner;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.entity.TrialSpawnerBlockEntity;
import net.minecraft.world.level.block.entity.trialspawner.TrialSpawner;
import net.minecraft.world.phys.AABB;

public final class SpawnEvents {
    public static final String FINALIZE = "Lnet/minecraft/world/entity/Mob;finalizeSpawn(Lnet/minecraft/world/level/ServerLevelAccessor;Lnet/minecraft/world/DifficultyInstance;Lnet/minecraft/world/entity/MobSpawnType;Lnet/minecraft/world/entity/SpawnGroupData;)Lnet/minecraft/world/entity/SpawnGroupData;";
    public static final String ADD = "Lnet/minecraft/server/level/ServerLevel;tryAddFreshEntityWithPassengers(Lnet/minecraft/world/entity/Entity;)Z";

    private SpawnEvents() {
    }

    public static SpawnGroupData prepare(Mob mob, ServerLevelAccessor level, DifficultyInstance difficulty,
                                         MobSpawnType reason, SpawnGroupData group,
                                         Either<BlockEntity, Entity> source, Operation<SpawnGroupData> original) {
        var event = new FinalizeSpawnEvent(mob, level, mob.getX(), mob.getY(), mob.getZ(),
                difficulty, reason, group, source);
        if (ShimLoading.GAME_BUS.post(event).isCanceled()) {
            return null;
        }
        return original.call(mob, level, event.getDifficulty(), reason, event.getSpawnData());
    }

    public static boolean add(ServerLevel level, Entity entity, Mob initialized, MobSpawnType reason,
                              Either<BlockEntity, Entity> source, Operation<Boolean> original) {
        if (entity instanceof Mob mob) {
            // 自带完整数据的刷怪笼跳过原版初始化，仍要记录来源并检查生成限制。
            if (initialized != mob) {
                ShimLoading.GAME_BUS.post(new FinalizeSpawnEvent(mob, level, mob.getX(), mob.getY(), mob.getZ(),
                        level.getCurrentDifficultyAt(mob.blockPosition()), reason, null, source));
            }
            if (mob.isSpawnCancelled()) {
                return false;
            }
        }
        return original.call(level, entity);
    }

    public static Either<BlockEntity, Entity> source(ServerLevel level, BlockPos pos, TrialSpawner spawner) {
        return level.getBlockEntity(pos) instanceof TrialSpawnerBlockEntity block && block.getTrialSpawner() == spawner
                ? Either.left(block) : null;
    }

    public static Either<BlockEntity, Entity> source(ServerLevel level, BlockPos pos, BaseSpawner spawner) {
        if (level.getBlockEntity(pos) instanceof SpawnerBlockEntity block && block.getSpawner() == spawner) {
            return Either.left(block);
        }
        for (MinecartSpawner cart : level.getEntitiesOfClass(MinecartSpawner.class, new AABB(pos))) {
            if (cart.getSpawner() == spawner) {
                return Either.right(cart);
            }
        }
        return null;
    }
}
