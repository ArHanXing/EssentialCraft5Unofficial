package com.flameforge.essentialcraft5.shim.client.event;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.flameforge.essentialcraft5.shim.bus.api.Event;
import net.fabricmc.fabric.api.resource.IdentifiableResourceReloadListener;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;

public final class RegisterClientReloadListenersEvent extends Event {
    private int nextId;

    public void registerReloadListener(PreparableReloadListener listener) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(ShimLoading.MOD_ID, "client_reload_" + nextId++);
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(new Listener(id, listener));
    }

    private record Listener(ResourceLocation id, PreparableReloadListener delegate) implements IdentifiableResourceReloadListener {
        @Override
        public ResourceLocation getFabricId() {
            return id;
        }

        @Override
        public CompletableFuture<Void> reload(PreparationBarrier barrier, ResourceManager resources,
                                              ProfilerFiller preparationProfiler, ProfilerFiller reloadProfiler,
                                              Executor preparationExecutor, Executor reloadExecutor) {
            return delegate.reload(barrier, resources, preparationProfiler, reloadProfiler, preparationExecutor, reloadExecutor);
        }
    }
}
