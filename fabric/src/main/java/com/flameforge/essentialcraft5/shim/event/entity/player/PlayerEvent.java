package com.flameforge.essentialcraft5.shim.event.entity.player;

import java.io.File;
import java.util.Optional;

import com.flameforge.essentialcraft5.shim.event.entity.living.LivingEvent;
import com.flameforge.essentialcraft5.shim.bus.api.ICancellableEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

public abstract class PlayerEvent extends LivingEvent {
    public PlayerEvent(Player player) {
        super(player);
    }

    @Override
    public Player getEntity() {
        return (Player) super.getEntity();
    }

    public static class Clone extends PlayerEvent {
        private final Player original;
        private final boolean wasDeath;

        public Clone(Player player, Player original, boolean wasDeath) {
            super(player);
            this.original = original;
            this.wasDeath = wasDeath;
        }

        public Player getOriginal() {
            return original;
        }

        public boolean isWasDeath() {
            return wasDeath;
        }
    }

    public static class PlayerLoggedInEvent extends PlayerEvent {
        public PlayerLoggedInEvent(Player player) {
            super(player);
        }
    }

    public static class PlayerLoggedOutEvent extends PlayerEvent {
        public PlayerLoggedOutEvent(Player player) {
            super(player);
        }
    }

    public static class LoadFromFile extends PlayerEvent {
        private final File directory;
        private final String uuid;

        public LoadFromFile(Player player, File directory, String uuid) {
            super(player);
            this.directory = directory;
            this.uuid = uuid;
        }

        public File getPlayerDirectory() {
            return directory;
        }

        public String getPlayerUUID() {
            return uuid;
        }
    }

    public static class PlayerRespawnEvent extends PlayerEvent {
        private final boolean endConquered;

        public PlayerRespawnEvent(Player player, boolean endConquered) {
            super(player);
            this.endConquered = endConquered;
        }

        public boolean isEndConquered() {
            return endConquered;
        }
    }

    public static class PlayerChangedDimensionEvent extends PlayerEvent {
        private final ResourceKey<Level> from;
        private final ResourceKey<Level> to;

        public PlayerChangedDimensionEvent(Player player, ResourceKey<Level> from, ResourceKey<Level> to) {
            super(player);
            this.from = from;
            this.to = to;
        }

        public ResourceKey<Level> getFrom() {
            return from;
        }

        public ResourceKey<Level> getTo() {
            return to;
        }
    }

    public static class StartTracking extends PlayerEvent {
        private final Entity target;

        public StartTracking(Player player, Entity target) {
            super(player);
            this.target = target;
        }

        public Entity getTarget() {
            return target;
        }
    }

    public static class StopTracking extends PlayerEvent {
        private final Entity target;

        public StopTracking(Player player, Entity target) {
            super(player);
            this.target = target;
        }

        public Entity getTarget() {
            return target;
        }
    }

    public static class BreakSpeed extends PlayerEvent implements ICancellableEvent {
        private final BlockState state;
        private final float originalSpeed;
        private final Optional<BlockPos> position;
        private float newSpeed;

        public BreakSpeed(Player player, BlockState state, float speed, BlockPos pos) {
            super(player);
            this.state = state;
            this.originalSpeed = speed;
            this.newSpeed = speed;
            this.position = Optional.ofNullable(pos);
        }

        public BlockState getState() {
            return state;
        }

        public float getOriginalSpeed() {
            return originalSpeed;
        }

        public Optional<BlockPos> getPosition() {
            return position;
        }

        public float getNewSpeed() {
            return newSpeed;
        }

        public void setNewSpeed(float speed) {
            newSpeed = speed;
        }
    }
}
