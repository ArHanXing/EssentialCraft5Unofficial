package com.flameforge.essentialcraft5.shim.core.wire.client;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;

import com.flameforge.essentialcraft5.shim.client.event.RenderGuiEvent;
import com.flameforge.essentialcraft5.shim.client.event.RenderGuiOverlayEvent;
import com.flameforge.essentialcraft5.shim.client.gui.overlay.ForgeGui;
import com.flameforge.essentialcraft5.shim.client.gui.overlay.NamedGuiOverlay;
import com.flameforge.essentialcraft5.shim.client.gui.overlay.VanillaGuiOverlay;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.LoggerFactory;

import static com.flameforge.essentialcraft5.shim.core.ShimLoading.GAME_BUS;

public final class HudLayers {
    private static final ForgeGui GUI = new ForgeGui();
    private static final Map<VanillaGuiOverlay, NamedGuiOverlay> VANILLA = new EnumMap<>(VanillaGuiOverlay.class);
    private static final Map<VanillaGuiOverlay, List<NamedGuiOverlay>> ABOVE = new EnumMap<>(VanillaGuiOverlay.class);
    private static final List<NamedGuiOverlay> BOTTOM = new ArrayList<>();
    private static final EnumSet<VanillaGuiOverlay> PENDING = EnumSet.noneOf(VanillaGuiOverlay.class);
    private static final EnumSet<VanillaGuiOverlay> WARNED = EnumSet.noneOf(VanillaGuiOverlay.class);
    private static float partialTick;

    private HudLayers() {
    }

    static void register() {
        List<NamedGuiOverlay> current = BOTTOM;
        for (ResourceLocation id : ClientEvents.overlayOrder()) {
            NamedGuiOverlay named = new NamedGuiOverlay(id, ClientEvents.overlay(id));
            if (named.overlay() != null) {
                current.add(named);
                continue;
            }
            for (VanillaGuiOverlay anchor : VanillaGuiOverlay.values()) {
                if (anchor.id().equals(id)) {
                    VANILLA.put(anchor, named);
                    current = new ArrayList<>();
                    ABOVE.put(anchor, current);
                    break;
                }
            }
        }
        HudRenderCallback.EVENT.register(HudLayers::finish);
    }

    public static boolean begin(GuiGraphics graphics, float tick) {
        partialTick = tick;
        PENDING.clear();
        if (GAME_BUS.post(new RenderGuiEvent.Pre(graphics, tick))) {
            return false;
        }
        PENDING.addAll(ABOVE.keySet());
        draw(graphics, BOTTOM);
        return true;
    }

    public static void after(GuiGraphics graphics, VanillaGuiOverlay anchor) {
        if (PENDING.remove(anchor)) {
            draw(graphics, ABOVE.get(anchor));
        }
    }

    public static void renderVanilla(GuiGraphics graphics, VanillaGuiOverlay anchor, Runnable draw) {
        NamedGuiOverlay layer = VANILLA.get(anchor);
        Window window = GUI.getMinecraft().getWindow();
        if (!GAME_BUS.post(new RenderGuiOverlayEvent.Pre(window, graphics, partialTick, layer))) {
            draw.run();
            GAME_BUS.post(new RenderGuiOverlayEvent.Post(window, graphics, partialTick, layer));
        }
        after(graphics, anchor);
    }

    private static void draw(GuiGraphics graphics, List<NamedGuiOverlay> layers) {
        if (layers.isEmpty()) {
            return;
        }
        Window window = GUI.getMinecraft().getWindow();
        for (NamedGuiOverlay layer : layers) {
            if (!GAME_BUS.post(new RenderGuiOverlayEvent.Pre(window, graphics, partialTick, layer))) {
                layer.overlay().render(GUI, graphics, partialTick, graphics.guiWidth(), graphics.guiHeight());
                GAME_BUS.post(new RenderGuiOverlayEvent.Post(window, graphics, partialTick, layer));
            }
        }
        RenderSystem.enableDepthTest();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
    }

    private static void finish(GuiGraphics graphics, float tick) {
        // F1 会正常跳过准星和首领条。其它锚点没走到时，至少把剩余叠层补在最上面。
        for (VanillaGuiOverlay anchor : PENDING) {
            List<NamedGuiOverlay> layers = ABOVE.get(anchor);
            if (anchor != VanillaGuiOverlay.PLAYER_LIST && !layers.isEmpty() && !GUI.getMinecraft().options.hideGui
                    && WARNED.add(anchor)) {
                LoggerFactory.getLogger("EssentialCraft5/hud").warn("未经过 {}，对应叠层改在最上方绘制", anchor.id());
            }
            draw(graphics, layers);
        }
        PENDING.clear();
    }
}
