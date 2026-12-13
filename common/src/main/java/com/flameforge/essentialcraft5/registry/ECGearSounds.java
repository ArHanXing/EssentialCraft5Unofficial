package com.flameforge.essentialcraft5.registry;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.registries.DeferredHolder;

// 由 ECAttunement.init() 触发加载；现在先指向原版声音换音调
public final class ECGearSounds {

    public static final DeferredHolder<SoundEvent, SoundEvent> ASCEND = ECSounds.register("sound.gear.ascend");
    public static final DeferredHolder<SoundEvent, SoundEvent> SCAR_UP = ECSounds.register("sound.gear.scar_up");
    public static final DeferredHolder<SoundEvent, SoundEvent> VERDICT_SEAL = ECSounds.register("sound.gear.verdict_seal");
    public static final DeferredHolder<SoundEvent, SoundEvent> VERDICT_BURST = ECSounds.register("sound.gear.verdict_burst");
    public static final DeferredHolder<SoundEvent, SoundEvent> ELEMENT_BURST = ECSounds.register("sound.gear.element_burst");
    public static final DeferredHolder<SoundEvent, SoundEvent> OVERLOAD_READY = ECSounds.register("sound.gear.overload_ready");
    public static final DeferredHolder<SoundEvent, SoundEvent> OVERLOAD_FIRE = ECSounds.register("sound.gear.overload_fire");
    public static final DeferredHolder<SoundEvent, SoundEvent> EXECUTE = ECSounds.register("sound.gear.execute");
    public static final DeferredHolder<SoundEvent, SoundEvent> SURGE = ECSounds.register("sound.gear.surge");
    public static final DeferredHolder<SoundEvent, SoundEvent> STORM_STEP = ECSounds.register("sound.gear.storm_step");
    public static final DeferredHolder<SoundEvent, SoundEvent> AFTERIMAGE = ECSounds.register("sound.gear.afterimage");
    public static final DeferredHolder<SoundEvent, SoundEvent> SENTENCE = ECSounds.register("sound.gear.sentence");
    public static final DeferredHolder<SoundEvent, SoundEvent> OVERCHARGE_PULSE = ECSounds.register("sound.gear.overcharge_pulse");

    private ECGearSounds() {
    }

    static void init() {
    }

    // 服务端调；音效还没注册好时什么都不做
    public static void play(Level level, Vec3 pos, DeferredHolder<SoundEvent, SoundEvent> sound, SoundSource source, float volume, float pitch) {
        if (level.isClientSide || !sound.isBound()) {
            return;
        }
        level.playSound(null, pos.x, pos.y, pos.z, sound.get(), source, volume, pitch);
    }
}
