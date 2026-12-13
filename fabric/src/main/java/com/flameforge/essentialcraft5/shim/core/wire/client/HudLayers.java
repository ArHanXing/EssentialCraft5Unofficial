package com.flameforge.essentialcraft5.shim.core.wire.client;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.flameforge.essentialcraft5.shim.client.event.RenderGuiEvent;
import com.flameforge.essentialcraft5.shim.client.event.RenderGuiLayerEvent;
import com.flameforge.essentialcraft5.shim.client.gui.VanillaGuiLayers;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.LoggerFactory;

import static com.flameforge.essentialcraft5.shim.core.ShimLoading.GAME_BUS;

public final class HudLayers {
    private record Layer(ResourceLocation id, LayeredDraw.Layer renderer) {
    }

    private static final class Group {
        private final List<Layer> layers = new ArrayList<>();
        private boolean pending;
        private boolean warned;
    }

    private static final List<Layer> BOTTOM = new ArrayList<>();
    private static final Map<ResourceLocation, Group> ABOVE = new LinkedHashMap<>();
    private static GuiGraphics frame;
    private static DeltaTracker tick;

    private HudLayers() {
    }

    static void register() {
        List<Layer> current = BOTTOM;
        for (ResourceLocation id : ClientEvents.overlayOrder()) {
            LayeredDraw.Layer layer = ClientEvents.overlay(id);
            if (layer == null) {
                Group group = new Group();
                ABOVE.put(id, group);
                current = group.layers;
            } else {
                current.add(new Layer(id, layer));
            }
        }
        HudRenderCallback.EVENT.register(HudLayers::finish);
    }

    public static boolean begin(GuiGraphics graphics, DeltaTracker delta) {
        frame = null;
        if (GAME_BUS.post(new RenderGuiEvent.Pre(graphics, delta)).isCanceled()) {
            return false;
        }
        frame = graphics;
        tick = delta;
        for (Group group : ABOVE.values()) {
            group.pending = true;
        }
        if (!BOTTOM.isEmpty()) {
            graphics.pose().pushPose();
            try {
                graphics.pose().translate(0F, 0F, -(BOTTOM.size() + 1) * LayeredDraw.Z_SEPARATION);
                draw(graphics, BOTTOM, false);
            } finally {
                graphics.pose().popPose();
            }
        }
        return true;
    }

    public static boolean cancelVanilla(GuiGraphics graphics, ResourceLocation anchor) {
        if (frame != graphics || !GAME_BUS.post(new RenderGuiLayerEvent.Pre(graphics, tick, anchor)).isCanceled()) {
            return false;
        }
        // 取消准星只跳过准星本身，挂在它上面的层仍要画。
        after(graphics, anchor);
        return true;
    }

    public static void endVanilla(GuiGraphics graphics, ResourceLocation anchor) {
        if (frame == graphics && ABOVE.get(anchor).pending) {
            GAME_BUS.post(new RenderGuiLayerEvent.Post(graphics, tick, anchor));
            after(graphics, anchor);
        }
    }

    public static void after(GuiGraphics graphics, ResourceLocation anchor) {
        Group group = ABOVE.get(anchor);
        if (frame == graphics && group.pending) {
            group.pending = false;
            draw(graphics, group.layers, false);
        }
    }

    private static void draw(GuiGraphics graphics, List<Layer> layers, boolean top) {
        for (Layer layer : layers) {
            if (GAME_BUS.post(new RenderGuiLayerEvent.Pre(graphics, tick, layer.id())).isCanceled()) {
                continue;
            }
            // 接在原版层里时沿用 LayeredDraw 的间距，让后续层继续从新的深度往前画。
            graphics.pose().translate(0F, 0F, LayeredDraw.Z_SEPARATION);
            layer.renderer().render(graphics, tick);
            GAME_BUS.post(new RenderGuiLayerEvent.Post(graphics, tick, layer.id()));
            if (top) {
                RenderSystem.disableDepthTest();
            } else {
                RenderSystem.enableDepthTest();
            }
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        }
    }

    private static void finish(GuiGraphics graphics, DeltaTracker delta) {
        if (frame != graphics) {
            return;
        }
        graphics.pose().pushPose();
        try {
            for (Map.Entry<ResourceLocation, Group> entry : ABOVE.entrySet()) {
                Group group = entry.getValue();
                if (!group.pending || group.layers.isEmpty()) {
                    continue;
                }
                if (!group.warned && !entry.getKey().equals(VanillaGuiLayers.SAVING_INDICATOR)
                        && !Minecraft.getInstance().options.hideGui) {
                    LoggerFactory.getLogger("EssentialCraft5/hud").warn("未经过 {}，对应叠层改在最上方绘制", entry.getKey());
                    group.warned = true;
                }
                draw(graphics, group.layers, true);
            }
        } finally {
            graphics.pose().popPose();
            frame = null;
            tick = null;
        }
    }
}
