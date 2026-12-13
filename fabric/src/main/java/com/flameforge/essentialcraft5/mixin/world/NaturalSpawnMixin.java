package com.flameforge.essentialcraft5.mixin.world;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.flameforge.essentialcraft5.shim.event.ForgeEventFactory;
import com.flameforge.essentialcraft5.shim.event.entity.living.MobSpawnEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.random.WeightedRandomList;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(NaturalSpawner.class)
abstract class NaturalSpawnMixin {
    @ModifyReturnValue(method = "mobsAt", at = @At("RETURN"), require = 1)
    private static WeightedRandomList<MobSpawnSettings.SpawnerData> ec5$spawns(
            WeightedRandomList<MobSpawnSettings.SpawnerData> entries, ServerLevel level,
            StructureManager structures, ChunkGenerator generator, MobCategory category, BlockPos pos) {
        return ForgeEventFactory.getPotentialSpawns(level, category, pos, entries);
    }

    // 三参数的入口只转调六参数重载，实际的生成和区块生成各拦截一次。
    @WrapOperation(method = "spawnCategoryForPosition(Lnet/minecraft/world/entity/MobCategory;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/chunk/ChunkAccess;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/NaturalSpawner$SpawnPredicate;Lnet/minecraft/world/level/NaturalSpawner$AfterSpawnCallback;)V", require = 1,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Mob;finalizeSpawn(Lnet/minecraft/world/level/ServerLevelAccessor;Lnet/minecraft/world/DifficultyInstance;Lnet/minecraft/world/entity/MobSpawnType;Lnet/minecraft/world/entity/SpawnGroupData;Lnet/minecraft/nbt/CompoundTag;)Lnet/minecraft/world/entity/SpawnGroupData;"))
    private static SpawnGroupData ec5$naturalSpawn(Mob mob, ServerLevelAccessor level, DifficultyInstance difficulty,
                                             MobSpawnType reason, SpawnGroupData group, CompoundTag tag,
                                             Operation<SpawnGroupData> original) {
        return ec5$prepare(mob, level, difficulty, reason, group, tag, original);
    }

    @WrapOperation(method = "spawnMobsForChunkGeneration", require = 1,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Mob;finalizeSpawn(Lnet/minecraft/world/level/ServerLevelAccessor;Lnet/minecraft/world/DifficultyInstance;Lnet/minecraft/world/entity/MobSpawnType;Lnet/minecraft/world/entity/SpawnGroupData;Lnet/minecraft/nbt/CompoundTag;)Lnet/minecraft/world/entity/SpawnGroupData;"))
    private static SpawnGroupData ec5$chunkGeneration(Mob mob, ServerLevelAccessor level, DifficultyInstance difficulty,
                                             MobSpawnType reason, SpawnGroupData group, CompoundTag tag,
                                             Operation<SpawnGroupData> original) {
        return ec5$prepare(mob, level, difficulty, reason, group, tag, original);
    }

    @Unique
    private static SpawnGroupData ec5$prepare(Mob mob, ServerLevelAccessor level, DifficultyInstance difficulty,
                                             MobSpawnType reason, SpawnGroupData group, CompoundTag tag,
                                             Operation<SpawnGroupData> original) {
        var event = new MobSpawnEvent.FinalizeSpawn(mob, level, mob.getX(), mob.getY(), mob.getZ(),
                difficulty, reason, group, tag, null);
        if (ShimLoading.GAME_BUS.post(event)) {
            return null;
        }
        return original.call(mob, level, event.getDifficulty(), reason, event.getSpawnData(), event.getSpawnTag());
    }
}
