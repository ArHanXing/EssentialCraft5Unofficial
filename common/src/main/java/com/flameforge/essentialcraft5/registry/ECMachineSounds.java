package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.ambience.MachineAmbienceConfig;
import com.flameforge.essentialcraft5.config.ECConfig;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredHolder;

// 音频由 tools/gen/machine_sounds.py 合成；环形底噪每 20 刻重播一次，片段 1.1 秒、首尾叠 0.1 秒，
// 这些片段的音高不能变，变了接缝就对不上；点缀音可以变调。
public final class ECMachineSounds {

    public static final DeferredHolder<SoundEvent, SoundEvent> REACTOR_HUM = ECSounds.register("machine.reactor_hum");
    public static final DeferredHolder<SoundEvent, SoundEvent> RADIATION_HUM = ECSounds.register("machine.radiation_hum");
    public static final DeferredHolder<SoundEvent, SoundEvent> EARTH_RUMBLE = ECSounds.register("machine.earth_rumble");
    public static final DeferredHolder<SoundEvent, SoundEvent> ELECTRIC_HUM = ECSounds.register("machine.electric_hum");
    public static final DeferredHolder<SoundEvent, SoundEvent> ARCANE_SHIMMER = ECSounds.register("machine.arcane_shimmer");
    public static final DeferredHolder<SoundEvent, SoundEvent> ENCHANT_SWIRL = ECSounds.register("machine.enchant_swirl");
    public static final DeferredHolder<SoundEvent, SoundEvent> FIRE_ROAR = ECSounds.register("machine.fire_roar");
    public static final DeferredHolder<SoundEvent, SoundEvent> MAGMA_BUBBLE = ECSounds.register("machine.magma_bubble");
    public static final DeferredHolder<SoundEvent, SoundEvent> FROST_HISS = ECSounds.register("machine.frost_hiss");
    public static final DeferredHolder<SoundEvent, SoundEvent> VOID_DRAW = ECSounds.register("machine.void_draw");
    public static final DeferredHolder<SoundEvent, SoundEvent> CRYSTAL_RESONANCE = ECSounds.register("machine.crystal_resonance");

    public static final DeferredHolder<SoundEvent, SoundEvent> GEIGER = ECSounds.register("machine.geiger");
    public static final DeferredHolder<SoundEvent, SoundEvent> REACTOR_VENT = ECSounds.register("machine.reactor_vent");
    public static final DeferredHolder<SoundEvent, SoundEvent> ARCANE_CHIME = ECSounds.register("machine.arcane_chime");
    public static final DeferredHolder<SoundEvent, SoundEvent> CRYSTAL_TINK = ECSounds.register("machine.crystal_tink");
    public static final DeferredHolder<SoundEvent, SoundEvent> SPARK_CRACKLE = ECSounds.register("machine.spark_crackle");

    public static final DeferredHolder<SoundEvent, SoundEvent> ENCHANT_DONE = ECSounds.register("machine.enchant_done");
    public static final DeferredHolder<SoundEvent, SoundEvent> ASCEND_DONE = ECSounds.register("machine.ascend_done");

    private ECMachineSounds() {
    }

    static void init() {
        ECConfig.client(MachineAmbienceConfig::define);
    }
}
