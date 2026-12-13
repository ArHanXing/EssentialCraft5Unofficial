package com.flameforge.essentialcraft5.shim.event;

import com.flameforge.essentialcraft5.shim.eventbus.api.Event;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.function.Supplier;

public abstract class PlayLevelSoundEvent extends Event {
    private final Level level;
    private final Supplier<SoundEvent> sound;

    protected PlayLevelSoundEvent(Level level, Supplier<SoundEvent> sound) {
        this.level = level;
        this.sound = sound;
    }

    public Level getLevel() {
        return level;
    }

    public Supplier<SoundEvent> getSound() {
        return sound;
    }

    public static final class AtPosition extends PlayLevelSoundEvent {
        private final Vec3 position;

        public AtPosition(Level level, Vec3 position, Supplier<SoundEvent> sound) {
            super(level, sound);
            this.position = position;
        }

        public Vec3 getPosition() {
            return position;
        }
    }
}
