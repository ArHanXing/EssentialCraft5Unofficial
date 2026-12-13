package com.flameforge.essentialcraft5.shim.event.entity.living;

import com.flameforge.essentialcraft5.shim.event.entity.EntityEvent;
import com.flameforge.essentialcraft5.shim.eventbus.api.Cancelable;
import com.flameforge.essentialcraft5.shim.eventbus.api.Event;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.level.BaseSpawner;
import net.minecraft.world.level.ServerLevelAccessor;

public abstract class MobSpawnEvent extends EntityEvent {
    private final ServerLevelAccessor level;
    private final double x;
    private final double y;
    private final double z;

    protected MobSpawnEvent(Mob mob, ServerLevelAccessor level, double x, double y, double z) {
        super(mob);
        this.level = level;
        this.x = x;
        this.y = y;
        this.z = z;
    }

    @Override
    public Mob getEntity() {
        return (Mob) super.getEntity();
    }

    public ServerLevelAccessor getLevel() {
        return level;
    }

    public double getX() {
        return x;
    }

    public double getY() {
        return y;
    }

    public double getZ() {
        return z;
    }

    @Event.HasResult
    public static class SpawnPlacementCheck extends Event {
        private final EntityType<?> type;
        private final ServerLevelAccessor level;
        private final MobSpawnType spawnType;
        private final BlockPos pos;
        private final RandomSource random;
        private final boolean defaultResult;

        public SpawnPlacementCheck(EntityType<?> type, ServerLevelAccessor level, MobSpawnType spawnType,
                                   BlockPos pos, RandomSource random, boolean defaultResult) {
            this.type = type;
            this.level = level;
            this.spawnType = spawnType;
            this.pos = pos;
            this.random = random;
            this.defaultResult = defaultResult;
        }

        public EntityType<?> getEntityType() {
            return type;
        }

        public ServerLevelAccessor getLevel() {
            return level;
        }

        public MobSpawnType getSpawnType() {
            return spawnType;
        }

        public BlockPos getPos() {
            return pos;
        }

        public RandomSource getRandom() {
            return random;
        }

        public boolean getDefaultResult() {
            return defaultResult;
        }
    }

    @Event.HasResult
    public static class PositionCheck extends MobSpawnEvent {
        private final MobSpawnType spawnType;
        private final BaseSpawner spawner;

        public PositionCheck(Mob mob, ServerLevelAccessor level, MobSpawnType spawnType, BaseSpawner spawner) {
            super(mob, level, mob.getX(), mob.getY(), mob.getZ());
            this.spawnType = spawnType;
            this.spawner = spawner;
        }

        public MobSpawnType getSpawnType() {
            return spawnType;
        }

        public BaseSpawner getSpawner() {
            return spawner;
        }
    }

    @Cancelable
    public static class FinalizeSpawn extends MobSpawnEvent {
        private final MobSpawnType spawnType;
        private final BaseSpawner spawner;
        private DifficultyInstance difficulty;
        private SpawnGroupData spawnData;
        private CompoundTag spawnTag;

        public FinalizeSpawn(Mob mob, ServerLevelAccessor level, double x, double y, double z,
                             DifficultyInstance difficulty, MobSpawnType spawnType, SpawnGroupData spawnData,
                             CompoundTag spawnTag, BaseSpawner spawner) {
            super(mob, level, x, y, z);
            this.difficulty = difficulty;
            this.spawnType = spawnType;
            this.spawnData = spawnData;
            this.spawnTag = spawnTag;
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

        public BaseSpawner getSpawner() {
            return spawner;
        }

        public SpawnGroupData getSpawnData() {
            return spawnData;
        }

        public void setSpawnData(SpawnGroupData data) {
            spawnData = data;
        }

        public CompoundTag getSpawnTag() {
            return spawnTag;
        }

        public void setSpawnTag(CompoundTag tag) {
            spawnTag = tag;
        }

        // 取消事件只跳过初始化，禁止入世的标记跟着生物走。
        public void setSpawnCancelled(boolean cancel) {
            getEntity().setSpawnCancelled(cancel);
        }

        public boolean isSpawnCancelled() {
            return getEntity().isSpawnCancelled();
        }
    }
}
