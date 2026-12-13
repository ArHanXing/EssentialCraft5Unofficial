package com.flameforge.essentialcraft5.client.guide;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.ForgeHooksClient;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import org.joml.Matrix4f;

import javax.annotation.Nullable;
import java.lang.reflect.Field;

// 改窗口倍数而不缩放 PoseStack：投影、鼠标、裁剪都从窗口读，手册里自动一致、倍数是整数；缩放 PoseStack 要逐处换算裁剪和鼠标。
// apply、restore 都不能调 resizeDisplay（它先按选项改回倍数再 resize → init，无限递归）；每 tick 兜底还原，不碰 options.guiScale。
// HUD 和界面共用投影：RenderGuiEvent.Pre 换回游戏倍数和 ForgeGui 提前读好的屏幕宽高，Post 换回手册的；Pre 被取消时由 render() 开头 ensure 补。
// toast 没事件可挂，按手册倍数画；别的模组改写了 setGuiScale 时设完读回不一致就放弃这次，照游戏倍数画。
@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class GuideScale {

    static final int NO_OVERRIDE = Integer.MIN_VALUE;
    // 开发时截图用，不写配置，允许 1 倍（只看版式）；正常游戏恒为 NO_OVERRIDE
    static volatile int showroomOverride = NO_OVERRIDE;

    private static boolean active;
    private static int applied;
    // 有模组改写了 Window#setGuiScale、上次设不成时置上，needsReapply 不再因倍数不同反复重设
    private static boolean overridden;
    private static boolean hudSwitched;
    // RenderSystem.setProjectionMatrix 会复制一份，可以复用
    private static final Matrix4f PROJECTION = new Matrix4f();
    // Gui.screenWidth / screenHeight 是 protected，用 SRG 名 f_92977_ / f_92978_，开发环境由 ObfuscationReflectionHelper 换成官方名
    @Nullable
    private static Field screenWidthField;
    @Nullable
    private static Field screenHeightField;
    private static boolean fieldsLooked;

    private GuideScale() {
    }

    // 和 Minecraft#resizeDisplay 同一个算法
    static int gameScale(Minecraft mc) {
        return mc.getWindow().calculateScale(mc.options.guiScale().get(), mc.isEnforceUnicode());
    }

    private static int setting() {
        int o = showroomOverride;
        return o != NO_OVERRIDE ? o : GuideScaleConfig.guiScale();
    }

    static int want(Minecraft mc) {
        Window w = mc.getWindow();
        int game = gameScale(mc);
        int o = showroomOverride;
        if (o != NO_OVERRIDE && o >= 1) {
            // 展示厅的开发入口：可以低于最小 2 倍，但仍不超过游戏倍数
            return Math.max(1, Math.min(o, game));
        }
        return GuideScaleMath.resolve(setting(), w.getWidth(), w.getHeight(), mc.options.guiScale().get(), game, mc.isEnforceUnicode());
    }

    static int current(Minecraft mc) {
        return active ? applied : (int) Math.round(mc.getWindow().getGuiScale());
    }

    static boolean adjustable(Minecraft mc) {
        int game = gameScale(mc);
        return GuideScaleMath.step(GuideScaleMath.min(game), 1, game, mc.isEnforceUnicode()) != GuideScaleMath.min(game);
    }

    // 要在手册 init() 的第一行调
    static void apply(Screen screen, Minecraft mc) {
        Window w = mc.getWindow();
        int game = gameScale(mc);
        int target = want(mc);
        hudSwitched = false;
        if ((int) Math.round(w.getGuiScale()) != target) {
            w.setGuiScale(target);
        }
        if ((int) Math.round(w.getGuiScale()) != target) {
            // 有模组强制自己的倍数：放弃这次，手册照游戏倍数画
            GuideLog.warnOnce("scale:override", "窗口的界面倍数设不成 " + target + "（读回 " + w.getGuiScale()
                    + "，可能有别的模组改写了 Window#setGuiScale），手册照游戏倍数画");
            w.setGuiScale(game);
            active = false;
            overridden = true;
        } else {
            active = target != game;
            applied = target;
            overridden = false;
        }
        screen.width = w.getGuiScaledWidth();
        screen.height = w.getGuiScaledHeight();
    }

    // 在手册 removed() 里调
    static void restore(Minecraft mc) {
        if (active) {
            mc.getWindow().setGuiScale(gameScale(mc));
        }
        active = false;
        hudSwitched = false;
    }

    // 展示厅入口开着时只改入口；调用方随后要重建界面
    static boolean step(Minecraft mc, int dir) {
        int now = current(mc);
        int next = GuideScaleMath.step(now, dir, gameScale(mc), mc.isEnforceUnicode());
        if (next == now) {
            return false;
        }
        if (showroomOverride != NO_OVERRIDE) {
            showroomOverride = next;
        } else {
            GuideScaleConfig.set(next);
        }
        return true;
    }

    // 倍数没变时返回 false，配置照样改回自动，调用方不用重建
    static boolean reset(Minecraft mc) {
        int before = current(mc);
        if (showroomOverride != NO_OVERRIDE) {
            showroomOverride = GuideScaleMath.AUTO;
        } else {
            GuideScaleConfig.set(GuideScaleMath.AUTO);
        }
        return want(mc) != before;
    }

    static Component label(Minecraft mc) {
        int s = current(mc);
        int setting = setting();
        String key = setting == GuideScaleMath.FOLLOW_GAME ? "guide.essentialcraft5.ui.scale.game"
                : setting <= GuideScaleMath.AUTO ? "guide.essentialcraft5.ui.scale.auto" : "guide.essentialcraft5.ui.scale.fixed";
        return Component.translatable("guide.essentialcraft5.ui.scale.title", Component.translatable(key, s));
    }

    // HUD 那一段换回游戏倍数后 Post 没来时由这里设回来，在手册 render() 开头调
    static void ensure(GuiGraphics g) {
        if (!active) {
            return;
        }
        Window w = Minecraft.getInstance().getWindow();
        if (!hudSwitched && (int) Math.round(w.getGuiScale()) == applied) {
            return;
        }
        g.flush();
        w.setGuiScale(applied);
        projection(w);
        hudSwitched = false;
    }

    // 同 GameRenderer.render 里那一段
    private static void projection(Window w) {
        PROJECTION.setOrtho(0f, (float) (w.getWidth() / w.getGuiScale()), (float) (w.getHeight() / w.getGuiScale()), 0f,
                1000f, ForgeHooksClient.getGuiFarPlane());
        RenderSystem.setProjectionMatrix(PROJECTION, VertexSorting.ORTHOGRAPHIC_Z);
    }

    // ForgeGui 在发 Pre 之前就记下了屏幕宽高，各浮层按它摆位置
    private static void syncGuiSize(Minecraft mc, Window w) {
        if (!fieldsLooked) {
            fieldsLooked = true;
            try {
                // f_92977_ = Gui.screenWidth、f_92978_ = Gui.screenHeight（Gradle 缓存 mcp_mappings.tsrg：eow S / T）
                screenWidthField = ObfuscationReflectionHelper.findField(Gui.class, "f_92977_");
                screenHeightField = ObfuscationReflectionHelper.findField(Gui.class, "f_92978_");
            } catch (RuntimeException e) {
                GuideLog.warnOnce("scale:gui_fields", "找不到 Gui 的屏幕宽高字段，开着手册时快捷栏可能偏位：" + e);
                screenWidthField = null;
                screenHeightField = null;
            }
        }
        if (screenWidthField == null || screenHeightField == null) {
            return;
        }
        try {
            screenWidthField.setInt(mc.gui, w.getGuiScaledWidth());
            screenHeightField.setInt(mc.gui, w.getGuiScaledHeight());
        } catch (IllegalAccessException | RuntimeException e) {
            GuideLog.warnOnce("scale:gui_fields_set", "改不了 Gui 的屏幕宽高字段，开着手册时快捷栏可能偏位：" + e);
            screenWidthField = null;
            screenHeightField = null;
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onGuideScaleHudPre(RenderGuiEvent.Pre event) {
        if (!active) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Window w = mc.getWindow();
        event.getGuiGraphics().flush();
        w.setGuiScale(gameScale(mc));
        projection(w);
        syncGuiSize(mc, w);
        hudSwitched = true;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onGuideScaleHudPost(RenderGuiEvent.Post event) {
        if (!active || !hudSwitched) {
            return;
        }
        Window w = Minecraft.getInstance().getWindow();
        event.getGuiGraphics().flush();
        w.setGuiScale(applied);
        projection(w);
        hudSwitched = false;
    }

    /**
     * 兜底：倍数是手册的、当前界面却已经不是手册就还原。有模组直接改 {@code minecraft.screen} 绕开了 setScreen，或者用 Forge 的
     * {@code pushGuiLayer} 在手册上面压了一层（手册不调 {@code removed()}，新的一层按手册的倍数 init）。还原以后当前界面按游戏倍数重排一次
     * （{@code Screen.resize}），不然它按手册的尺寸排的版、却按游戏的投影画，偏出屏幕。那一层关掉、回到手册时（{@code popGuiLayer} 不 init）
     * 由手册 {@code render()} 开头的 {@link #needsReapply} 发现尺寸对不上，重新设倍数
     */
    @SubscribeEvent
    public static void onGuideScaleClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !active) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.screen instanceof GuideScreen)) {
            restore(mc);
            Screen screen = mc.screen;
            if (screen != null) {
                Window w = mc.getWindow();
                screen.resize(mc, w.getGuiScaledWidth(), w.getGuiScaledHeight());
            }
        }
    }

    static boolean needsReapply(Screen screen, Minecraft mc) {
        if (active || mc.screen != screen) {
            return false;
        }
        Window w = mc.getWindow();
        return screen.width != w.getGuiScaledWidth() || screen.height != w.getGuiScaledHeight()
                || (!overridden && (int) Math.round(w.getGuiScale()) != want(mc));
    }
}
