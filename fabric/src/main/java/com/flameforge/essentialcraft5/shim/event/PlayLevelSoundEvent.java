package com.flameforge.essentialcraft5.shim.event;

import com.flameforge.essentialcraft5.shim.bus.api.Event;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import net.minecraft.core.Holder;

public abstract class PlayLevelSoundEvent extends Event {
    private final Level level;
    private final Holder<SoundEvent> sound;

    protected PlayLevelSoundEvent(Level level, Holder<SoundEvent> sound) {
        this.level = level;
        this.sound = sound;
    }

    public Level getLevel() {
        return level;
    }

    public Holder<SoundEvent> getSound() {
        return sound;
    }

    public static final class AtPosition extends PlayLevelSoundEvent {
        private final Vec3 position;

        public AtPosition(Level level, Vec3 position, Holder<SoundEvent> sound) {
            super(level, sound);
            this.position = position;
        }

        public Vec3 getPosition() {
            return position;
        }
    }
}
