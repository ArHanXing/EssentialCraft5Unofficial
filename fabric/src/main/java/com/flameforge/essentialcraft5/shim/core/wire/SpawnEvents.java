package com.flameforge.essentialcraft5.shim.core.wire;

import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.flameforge.essentialcraft5.shim.event.entity.living.MobSpawnEvent;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.level.BaseSpawner;
import net.minecraft.world.level.ServerLevelAccessor;

public final class SpawnEvents {
    public static final String FINALIZE = "Lnet/minecraft/world/entity/Mob;finalizeSpawn(Lnet/minecraft/world/level/ServerLevelAccessor;Lnet/minecraft/world/DifficultyInstance;Lnet/minecraft/world/entity/MobSpawnType;Lnet/minecraft/world/entity/SpawnGroupData;Lnet/minecraft/nbt/CompoundTag;)Lnet/minecraft/world/entity/SpawnGroupData;";
    public static final String ADD = "Lnet/minecraft/server/level/ServerLevel;tryAddFreshEntityWithPassengers(Lnet/minecraft/world/entity/Entity;)Z";

    private SpawnEvents() {
    }

    public static SpawnGroupData prepare(Mob mob, ServerLevelAccessor level, DifficultyInstance difficulty,
                                         MobSpawnType reason, SpawnGroupData group, CompoundTag tag,
                                         BaseSpawner source, Operation<SpawnGroupData> original) {
        var event = new MobSpawnEvent.FinalizeSpawn(mob, level, mob.getX(), mob.getY(), mob.getZ(),
                difficulty, reason, group, tag, source);
        if (ShimLoading.GAME_BUS.post(event)) {
            return null;
        }
        return original.call(mob, level, event.getDifficulty(), reason, event.getSpawnData(), event.getSpawnTag());
    }

    public static boolean add(ServerLevel level, Entity entity, Mob initialized, MobSpawnType reason,
                              BaseSpawner source, Operation<Boolean> original) {
        if (entity instanceof Mob mob) {
            // 自带完整数据的刷怪笼跳过原版初始化，仍要记录来源并检查生成限制。
            if (initialized != mob) {
                ShimLoading.GAME_BUS.post(new MobSpawnEvent.FinalizeSpawn(mob, level, mob.getX(), mob.getY(), mob.getZ(),
                        level.getCurrentDifficultyAt(mob.blockPosition()), reason, null, null, source));
            }
            if (mob.isSpawnCancelled()) {
                return false;
            }
        }
        return original.call(level, entity);
    }
}
