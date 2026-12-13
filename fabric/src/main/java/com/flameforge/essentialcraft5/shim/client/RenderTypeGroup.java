package com.flameforge.essentialcraft5.shim.client;

import net.minecraft.client.renderer.RenderType;

public record RenderTypeGroup(RenderType block, RenderType entity, RenderType entityFabulous) {
    public RenderTypeGroup(RenderType block, RenderType entity) {
        this(block, entity, entity);
    }
}
