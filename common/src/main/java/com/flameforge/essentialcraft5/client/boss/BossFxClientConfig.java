package com.flameforge.essentialcraft5.client.boss;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.config.ECConfig;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.event.config.ModConfigEvent;

// 只有 ModConfigSpec、不引用客户端类：专用服上 CLIENT 配置不加载，值一直是默认值。
// 叠层每帧读，所以在 ModConfigEvent 的加载、重载里缓存进 volatile 字段。
@EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD)
public final class BossFxClientConfig {

    public static final boolean DEFAULT_SCREEN_EFFECTS = true;
    public static final boolean DEFAULT_CAMERA_SHAKE = true;

    private static ModConfigSpec.BooleanValue screenEffects;
    private static ModConfigSpec.BooleanValue cameraShake;
    private static volatile boolean cachedScreenEffects = DEFAULT_SCREEN_EFFECTS;
    private static volatile boolean cachedCameraShake = DEFAULT_CAMERA_SHAKE;

    private BossFxClientConfig() {
    }

    public static void define(ModConfigSpec.Builder builder) {
        builder.comment("Full-screen effects during boss fights (client only).", "首领战的整屏画面（只影响这台电脑）").push("boss_fx");
        screenEffects = builder.comment("Draw the edge tint and the rare flash some bosses use. Off = never drawn; the fight itself is unchanged.",
                        "画首领战的边缘晕影和偶尔的闪光；关掉以后一律不画，战斗本身不变")
                .define("screen_effects", DEFAULT_SCREEN_EFFECTS);
        cameraShake = builder.comment("Shake the camera a little at big moments of a boss fight (at most 1.2 degrees, 1 second). Off = never.",
                        "首领战的大场面镜头轻晃一下（最多 1.2°、1 秒）；关掉不晃")
                .define("camera_shake", DEFAULT_CAMERA_SHAKE);
        builder.pop();
    }

    public static boolean screenEffects() {
        return cachedScreenEffects;
    }

    public static boolean cameraShake() {
        return cachedCameraShake;
    }

    private static void refresh() {
        cachedScreenEffects = screenEffects == null ? DEFAULT_SCREEN_EFFECTS : ECConfig.getClient(screenEffects);
        cachedCameraShake = cameraShake == null ? DEFAULT_CAMERA_SHAKE : ECConfig.getClient(cameraShake);
    }

    @SubscribeEvent
    public static void onBossFxClientConfigLoading(ModConfigEvent.Loading event) {
        if (ECConfig.isClientConfig(event.getConfig())) {
            refresh();
        }
    }

    @SubscribeEvent
    public static void onBossFxClientConfigReloading(ModConfigEvent.Reloading event) {
        if (ECConfig.isClientConfig(event.getConfig())) {
            refresh();
        }
    }
}
