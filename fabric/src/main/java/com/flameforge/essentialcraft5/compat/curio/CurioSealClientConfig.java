package com.flameforge.essentialcraft5.compat.curio;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.shim.eventbus.api.SubscribeEvent;
import com.flameforge.essentialcraft5.shim.fml.common.Mod;
import com.flameforge.essentialcraft5.shim.fml.event.config.ModConfigEvent;
import net.minecraftforge.common.ForgeConfigSpec;

@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class CurioSealClientConfig {

    public static final boolean DEFAULT_HUD_ICON = true;

    private static ForgeConfigSpec.BooleanValue hudIcon;
    // 快捷栏每帧读取，配置加载或热改时再更新一次。
    private static volatile boolean cachedHudIcon = DEFAULT_HUD_ICON;

    private CurioSealClientConfig() {
    }

    public static void define(ForgeConfigSpec.Builder builder) {
        builder.comment("Curio Seal Field (client only).", "饰品封禁场（只影响这台电脑）").push("curio_seal");
        hudIcon = builder.comment("Show a small icon left of the hotbar while your trinkets are sealed.",
                        "饰品被封时在快捷栏左边显示一个小图标")
                .define("hud_icon", DEFAULT_HUD_ICON);
        builder.pop();
    }

    public static boolean hudIcon() {
        return cachedHudIcon;
    }

    private static void refresh() {
        cachedHudIcon = hudIcon == null ? DEFAULT_HUD_ICON : ECConfig.getClient(hudIcon);
    }

    @SubscribeEvent
    public static void onCurioSealClientConfigLoading(ModConfigEvent.Loading event) {
        if (ECConfig.isClientConfig(event.getConfig())) {
            refresh();
        }
    }

    @SubscribeEvent
    public static void onCurioSealClientConfigReloading(ModConfigEvent.Reloading event) {
        if (ECConfig.isClientConfig(event.getConfig())) {
            refresh();
        }
    }
}
