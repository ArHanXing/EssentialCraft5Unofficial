package com.flameforge.essentialcraft5.shim.event;

import com.flameforge.essentialcraft5.shim.bus.api.Event;
import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import net.fabricmc.fabric.api.resource.IdentifiableResourceReloadListener;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

public final class AddReloadListenerEvent extends Event {
    private int index;

    public void addListener(PreparableReloadListener listener) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(ShimLoading.MOD_ID, "data_reload/" + index++);
        ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(new ReloadListener(id, listener));
    }

    private record ReloadListener(ResourceLocation id, PreparableReloadListener delegate)
            implements IdentifiableResourceReloadListener {
        @Override
        public ResourceLocation getFabricId() {
            return id;
        }

        @Override
        public CompletableFuture<Void> reload(PreparationBarrier barrier, ResourceManager resources,
                                              ProfilerFiller prepare, ProfilerFiller apply,
                                              Executor preparation, Executor game) {
            return delegate.reload(barrier, resources, prepare, apply, preparation, game);
        }
    }
}
