package com.flameforge.essentialcraft5.shim.client.event;

import java.io.IOException;
import java.util.function.Consumer;

import com.flameforge.essentialcraft5.shim.eventbus.api.Event;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;

public final class RegisterShadersEvent extends Event {
    private final CoreShaderRegistrationCallback.RegistrationContext context;

    public RegisterShadersEvent(CoreShaderRegistrationCallback.RegistrationContext context) {
        this.context = context;
    }

    public void registerShader(ResourceLocation id, VertexFormat format, Consumer<ShaderInstance> onLoaded) throws IOException {
        context.register(id, format, onLoaded);
    }
}
