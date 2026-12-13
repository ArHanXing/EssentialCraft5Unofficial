package com.flameforge.essentialcraft5.shim.event.entity.living;

import com.flameforge.essentialcraft5.shim.bus.api.ICancellableEvent;
import com.mojang.datafixers.util.Either;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.entity.BlockEntity;

public class FinalizeSpawnEvent extends MobSpawnEvent implements ICancellableEvent {
    private final MobSpawnType spawnType;
    private final Either<BlockEntity, Entity> spawner;
    private DifficultyInstance difficulty;
    private SpawnGroupData spawnData;

    public FinalizeSpawnEvent(Mob mob, ServerLevelAccessor level, double x, double y, double z,
                              DifficultyInstance difficulty, MobSpawnType spawnType, SpawnGroupData spawnData,
                              Either<BlockEntity, Entity> spawner) {
        super(mob, level, x, y, z);
        this.difficulty = difficulty;
        this.spawnType = spawnType;
        this.spawnData = spawnData;
        this.spawner = spawner;
    }

    public DifficultyInstance getDifficulty() {
        return difficulty;
    }

    public void setDifficulty(DifficultyInstance difficulty) {
        this.difficulty = difficulty;
    }

    public MobSpawnType getSpawnType() {
        return spawnType;
    }

    public Either<BlockEntity, Entity> getSpawner() {
        return spawner;
    }

    public SpawnGroupData getSpawnData() {
        return spawnData;
    }

    public void setSpawnData(SpawnGroupData data) {
        spawnData = data;
    }

    // 取消事件只跳过初始化，进世界时还要检查生物身上的生成标记。
    public void setSpawnCancelled(boolean cancel) {
        getEntity().setSpawnCancelled(cancel);
    }

    public boolean isSpawnCancelled() {
        return getEntity().isSpawnCancelled();
    }
}
