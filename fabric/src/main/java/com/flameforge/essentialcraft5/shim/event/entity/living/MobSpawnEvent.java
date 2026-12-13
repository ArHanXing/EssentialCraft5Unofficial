package com.flameforge.essentialcraft5.shim.event.entity.living;

import com.flameforge.essentialcraft5.shim.event.entity.EntityEvent;
import com.flameforge.essentialcraft5.shim.bus.api.Event;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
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

    public static class SpawnPlacementCheck extends Event {
        public enum Result {
            SUCCEED, DEFAULT, FAIL
        }

        private Result result = Result.DEFAULT;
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

        public Result getResult() {
            return result;
        }

        public void setResult(Result result) {
            this.result = result;
        }

        public boolean getPlacementCheckResult() {
            return result == Result.SUCCEED || (result == Result.DEFAULT && defaultResult);
        }
    }

    public static class PositionCheck extends MobSpawnEvent {
        public enum Result {
            SUCCEED, DEFAULT, FAIL
        }

        private Result result = Result.DEFAULT;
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

        public Result getResult() {
            return result;
        }

        public void setResult(Result result) {
            this.result = result;
        }
    }
}
