package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.effect.MindfoldParadoxEffect;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.effect.MobEffect;
import net.neoforged.neoforge.registries.DeferredHolder;

// 效果的数据表、身上的效果列表、general.corruption 配置、指令和效果名的翻译键都在框架里，这里只写行为。
// 原作 potion.paradox → mindfold_paradox；音效 sound.tinnitus、sound.heartbeat 同名；心智悖论原作的自定义天空不移植。
// 和 mru/ECCorruption（机器泄漏 MRU）同名不同包，那个是泄漏，这个是腐化效果模块的注册类。
public final class ECCorruption {

    // 原作颜色 0xFFFFFF，图标取原作 textures/special/potions.png 的 (7, 2) 格
    public static final DeferredHolder<MobEffect, MindfoldParadoxEffect> MINDFOLD_PARADOX =
            ECEffects.register("mindfold_paradox", MindfoldParadoxEffect::new);

    public static final DeferredHolder<SoundEvent, SoundEvent> TINNITUS = ECSounds.register("sound.tinnitus");

    public static final DeferredHolder<SoundEvent, SoundEvent> HEARTBEAT = ECSounds.register("sound.heartbeat");

    private ECCorruption() {
    }

    // 只为触发类加载；配置和指令归框架的 PlayerSystems
    public static void init() {
    }
}
