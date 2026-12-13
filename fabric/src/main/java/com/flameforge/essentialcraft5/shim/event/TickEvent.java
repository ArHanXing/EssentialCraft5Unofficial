package com.flameforge.essentialcraft5.shim.event;

import com.flameforge.essentialcraft5.shim.eventbus.api.Event;
import com.flameforge.essentialcraft5.shim.fml.LogicalSide;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

public abstract class TickEvent extends Event {
    public enum Phase { START, END }

    public final Phase phase;
    public final LogicalSide side;

    protected TickEvent(Phase phase, LogicalSide side) {
        this.phase = phase;
        this.side = side;
    }

    public static final class ServerTickEvent extends TickEvent {
        private final MinecraftServer server;

        public ServerTickEvent(Phase phase, MinecraftServer server) {
            super(phase, LogicalSide.SERVER);
            this.server = server;
        }

        public MinecraftServer getServer() {
            return server;
        }
    }

    public static final class LevelTickEvent extends TickEvent {
        public final Level level;

        public LevelTickEvent(Phase phase, Level level) {
            super(phase, level.isClientSide ? LogicalSide.CLIENT : LogicalSide.SERVER);
            this.level = level;
        }
    }

    public static final class PlayerTickEvent extends TickEvent {
        public final Player player;

        public PlayerTickEvent(Phase phase, Player player) {
            super(phase, player.level().isClientSide ? LogicalSide.CLIENT : LogicalSide.SERVER);
            this.player = player;
        }
    }

    public static final class ClientTickEvent extends TickEvent {
        public ClientTickEvent(Phase phase) {
            super(phase, LogicalSide.CLIENT);
        }
    }

    public static final class RenderTickEvent extends TickEvent {
        public RenderTickEvent(Phase phase) {
            super(phase, LogicalSide.CLIENT);
        }
    }
}
