package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.config.ECConfig;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.config.ModConfigEvent;

// 由 ECBlockEntities.init() 登记，两端都会碰到，所以只用 ForgeConfigSpec、不 import 客户端类；专用服上值一直是默认值。
// 电量条每帧读，在 Loading / Reloading 里缓存进 volatile 字段。
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class HudClientConfig {

    public static final boolean DEFAULT_ARMOR_CHARGE = true;

    private static ForgeConfigSpec.BooleanValue armorCharge;
    private static volatile boolean cachedArmorCharge = DEFAULT_ARMOR_CHARGE;

    private HudClientConfig() {
    }

    public static void define(ForgeConfigSpec.Builder builder) {
        builder.comment("Things drawn next to the hotbar (client only).", "快捷栏旁的显示（只影响这台电脑）").push("hud");
        armorCharge = builder.comment("Show the combined charge of the MRU shield armor you wear, left of the hotbar.",
                        "在快捷栏左边显示身上 MRU 护盾盔甲的电量合计")
                .define("armor_charge", DEFAULT_ARMOR_CHARGE);
        builder.pop();
    }

    public static boolean armorCharge() {
        return cachedArmorCharge;
    }

    private static void refresh() {
        cachedArmorCharge = armorCharge == null ? DEFAULT_ARMOR_CHARGE : ECConfig.getClient(armorCharge);
    }

    @SubscribeEvent
    public static void onHudClientConfigLoading(ModConfigEvent.Loading event) {
        if (ECConfig.isClientConfig(event.getConfig())) {
            refresh();
        }
    }

    @SubscribeEvent
    public static void onHudClientConfigReloading(ModConfigEvent.Reloading event) {
        if (ECConfig.isClientConfig(event.getConfig())) {
            refresh();
        }
    }
}
