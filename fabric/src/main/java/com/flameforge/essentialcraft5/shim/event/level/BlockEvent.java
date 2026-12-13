package com.flameforge.essentialcraft5.shim.event.level;

import java.util.List;

import com.flameforge.essentialcraft5.shim.bus.api.Event;
import com.flameforge.essentialcraft5.shim.bus.api.ICancellableEvent;
import com.flameforge.essentialcraft5.shim.common.util.BlockSnapshot;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;

public abstract class BlockEvent extends Event {
    private final LevelAccessor level;
    private final BlockPos pos;
    private final BlockState state;

    public BlockEvent(LevelAccessor level, BlockPos pos, BlockState state) {
        this.level = level;
        this.pos = pos;
        this.state = state;
    }

    public LevelAccessor getLevel() {
        return level;
    }

    public BlockPos getPos() {
        return pos;
    }

    public BlockState getState() {
        return state;
    }

    public static class BreakEvent extends BlockEvent implements ICancellableEvent {
        private boolean fabricChecked;

        public boolean ec5$fromFabric() {
            return fabricChecked;
        }

        public BreakEvent ec5$checked() {
            fabricChecked = true;
            return this;
        }

        private final Player player;

        public BreakEvent(Level level, BlockPos pos, BlockState state, Player player) {
            super(level, pos, state);
            this.player = player;
        }

        public Player getPlayer() {
            return player;
        }
    }

    public static class FarmlandTrampleEvent extends BlockEvent implements ICancellableEvent {
        private final float distance;
        private final Entity entity;

        public FarmlandTrampleEvent(Level level, BlockPos pos, BlockState state, float distance, Entity entity) {
            super(level, pos, state);
            this.distance = distance;
            this.entity = entity;
        }

        public Entity getEntity() {
            return entity;
        }

        public float getFallDistance() {
            return distance;
        }
    }

    public static class EntityPlaceEvent extends BlockEvent implements ICancellableEvent {
        private final BlockSnapshot snapshot;
        private final BlockState placedAgainst;
        private final Entity entity;

        public EntityPlaceEvent(BlockSnapshot snapshot, BlockState placedAgainst, Entity entity) {
            super(snapshot.getLevel(), snapshot.getPos(),
                    entity instanceof Player ? snapshot.getCurrentState() : snapshot.getState());
            this.snapshot = snapshot;
            this.placedAgainst = placedAgainst;
            this.entity = entity;
        }

        public Entity getEntity() {
            return entity;
        }

        public BlockSnapshot getBlockSnapshot() {
            return snapshot;
        }

        public BlockState getPlacedBlock() {
            return getState();
        }

        public BlockState getPlacedAgainst() {
            return placedAgainst;
        }
    }

    public static class EntityMultiPlaceEvent extends EntityPlaceEvent {
        private final List<BlockSnapshot> snapshots;

        public EntityMultiPlaceEvent(List<BlockSnapshot> snapshots, BlockState placedAgainst, Entity entity) {
            super(snapshots.get(0), placedAgainst, entity);
            this.snapshots = List.copyOf(snapshots);
        }

        public List<BlockSnapshot> getReplacedBlockSnapshots() {
            return snapshots;
        }
    }
}
