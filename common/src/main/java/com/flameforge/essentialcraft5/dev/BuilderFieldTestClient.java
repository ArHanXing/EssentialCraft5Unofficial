package com.flameforge.essentialcraft5.dev;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.client.BuilderClientStatus;
import com.flameforge.essentialcraft5.client.BuilderHud;
import com.flameforge.essentialcraft5.client.BuilderInput;
import com.flameforge.essentialcraft5.client.builder.BuilderFlights;
import com.flameforge.essentialcraft5.client.screen.BuilderPanelScreen;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.ClientHooks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.loading.FMLEnvironment;

import java.util.Locale;
import net.neoforged.neoforge.client.event.ClientTickEvent;

// scroll 从 NeoForge 的滚轮事件那一步往下走，和真滚轮一样先过各监听器（魔杖键按着时魔杖会取消它）。
// 测试窗口压在底层时 isWindowActive 是 false，按住魔杖键会被当成切走了窗口，active 用来把窗口当成在前台。
@EventBusSubscriber(modid = EssentialCraft5.MODID, value = Dist.CLIENT)
public final class BuilderFieldTestClient {

    public static volatile String request = "";
    public static volatile String result = "";

    private BuilderFieldTestClient() {
    }

    @SubscribeEvent
    public static void onBuilderFieldClientTick(ClientTickEvent.Post event) {
        if (FMLEnvironment.production) {
            return;
        }
        String line = request;
        if (line == null || line.isBlank()) {
            return;
        }
        request = "";
        Minecraft mc = Minecraft.getInstance();
        StringBuilder out = new StringBuilder();
        for (String command : line.split(";")) {
            String c = command.trim();
            if (c.isEmpty()) {
                continue;
            }
            String r;
            try {
                r = run(mc, c);
            } catch (RuntimeException e) {
                r = "error " + e;
                EssentialCraft5.LOGGER.warn("[魔杖实测] 客户端指令出错：{}", c, e);
            }
            EssentialCraft5.LOGGER.info("[魔杖实测] 客户端 {} => {}", c, r);
            out.append(out.length() == 0 ? "" : " | ").append(r);
        }
        result = out.toString();
    }

    private static String run(Minecraft mc, String command) {
        String[] a = command.split(" +");
        switch (a[0].toLowerCase(Locale.ROOT)) {
            case "scroll" -> {
                if (mc.player == null) {
                    return "error 没有玩家";
                }
                double delta = Double.parseDouble(a[1]);
                int times = a.length > 2 ? Integer.parseInt(a[2]) : 1;
                StringBuilder b = new StringBuilder("scroll");
                for (int i = 0; i < times; i++) {
                    // 同 MouseHandler.onScroll 在游戏里（没开界面）的后半段：先问 Forge 事件，没人取消才切快捷栏
                    boolean canceled = ClientHooks.onMouseScroll(mc.mouseHandler, 0D, delta);
                    if (!canceled && !mc.player.isSpectator()) {
                        mc.player.getInventory().swapPaint(delta);
                    }
                    b.append(canceled ? " 取消" : " 放行");
                }
                return b.append(" 快捷栏第 ").append(mc.player.getInventory().selected).append(" 格").toString();
            }
            case "active" -> {
                mc.setWindowActive(a[1].equals("on"));
                return "active " + mc.isWindowActive();
            }
            case "hud" -> {
                return "hud " + BuilderHud.showroomLayout();
            }
            case "status" -> {
                return "status " + BuilderClientStatus.latest();
            }
            case "key" -> {
                return "key " + BuilderInput.keyHeld();
            }
            case "panel" -> {
                if (mc.screen instanceof BuilderPanelScreen screen && screen.currentLayout() != null) {
                    String layout = screen.currentLayout().describe();
                    EssentialCraft5.LOGGER.info("[魔杖实测] 面板版面 缩放 {} {}", mc.getWindow().getGuiScale(), layout);
                    return "panel " + mc.getWindow().getGuiScaledWidth() + "x" + mc.getWindow().getGuiScaledHeight() + " " + layout;
                }
                return "panel 没开着";
            }
            case "flatworld" -> {
                if (mc.level != null) {
                    return "error 先退出当前存档";
                }
                String name = a[1];
                if (mc.getLevelSource().levelExists(name)) {
                    net.minecraft.client.gui.screens.Screen back = mc.screen;
                    mc.createWorldOpenFlows().openWorld(name, () -> mc.setScreen(back));
                    return "flatworld 进入 " + name;
                }
                net.minecraft.world.level.GameRules rules = new net.minecraft.world.level.GameRules();
                rules.getRule(net.minecraft.world.level.GameRules.RULE_DAYLIGHT).set(false, null);
                rules.getRule(net.minecraft.world.level.GameRules.RULE_WEATHER_CYCLE).set(false, null);
                rules.getRule(net.minecraft.world.level.GameRules.RULE_DOMOBSPAWNING).set(false, null);
                net.minecraft.world.level.LevelSettings settings = new net.minecraft.world.level.LevelSettings(name,
                        net.minecraft.world.level.GameType.CREATIVE, false, net.minecraft.world.Difficulty.PEACEFUL, true,
                        rules, net.minecraft.world.level.WorldDataConfiguration.DEFAULT);
                mc.createWorldOpenFlows().createFreshLevel(name, settings,
                        new net.minecraft.world.level.levelgen.WorldOptions(0L, false, false),
                        access -> access.registryOrThrow(net.minecraft.core.registries.Registries.WORLD_PRESET)
                                .getHolderOrThrow(net.minecraft.world.level.levelgen.presets.WorldPresets.FLAT)
                                .value().createWorldDimensions(), mc.screen);
                return "flatworld 新建 " + name;
            }
            case "flights" -> {
                return BuilderFlights.stats();
            }
            case "flightstyle" -> {
                BuilderFlights.styleOverride = switch (a[1]) {
                    case "arc" -> 1;
                    case "mote" -> 2;
                    default -> 0;
                };
                return "flightstyle " + BuilderFlights.styleOverride;
            }
            case "shaderbody" -> {
                BuilderFlights.bodyUnderShaders = a[1].equals("on");
                return "shaderbody " + BuilderFlights.bodyUnderShaders;
            }
            default -> {
                return "error 不认识的指令 " + a[0];
            }
        }
    }
}
