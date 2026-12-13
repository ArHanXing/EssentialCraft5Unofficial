package com.flameforge.essentialcraft5.shim.event.level;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.flameforge.essentialcraft5.shim.bus.api.ICancellableEvent;
import com.flameforge.essentialcraft5.shim.bus.api.Event;
import net.minecraft.core.BlockPos;
import net.minecraft.util.random.WeightedRandomList;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData;

public abstract class LevelEvent extends Event {
    private final LevelAccessor level;

    public LevelEvent(LevelAccessor level) {
        this.level = level;
    }

    public LevelAccessor getLevel() {
        return level;
    }

    public static class Unload extends LevelEvent {
        public Unload(LevelAccessor level) {
            super(level);
        }
    }

    public static class PotentialSpawns extends LevelEvent implements ICancellableEvent {
        private final MobCategory category;
        private final BlockPos pos;
        private final List<SpawnerData> spawns;
        private final List<SpawnerData> view;

        public PotentialSpawns(LevelAccessor level, MobCategory category, BlockPos pos, WeightedRandomList<SpawnerData> spawns) {
            super(level);
            this.category = category;
            this.pos = pos;
            this.spawns = new ArrayList<>(spawns.unwrap());
            this.view = Collections.unmodifiableList(this.spawns);
        }

        public MobCategory getMobCategory() {
            return category;
        }

        public BlockPos getPos() {
            return pos;
        }

        public List<SpawnerData> getSpawnerDataList() {
            return view;
        }

        public void addSpawnerData(SpawnerData data) {
            spawns.add(data);
        }

        public boolean removeSpawnerData(SpawnerData data) {
            return spawns.remove(data);
        }
    }
}
