package com.flameforge.essentialcraft5.shim.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;

public final class RenderTypeHelper {
    private RenderTypeHelper() {
    }

    public static RenderType getEntityRenderType(RenderType layer, boolean cull) {
        if (layer != RenderType.translucent()) {
            return Sheets.cutoutBlockSheet();
        }
        return cull || !Minecraft.useShaderTransparency() ? Sheets.translucentCullBlockSheet() : Sheets.translucentItemSheet();
    }
}
