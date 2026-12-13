package com.flameforge.essentialcraft5.shim.core;

import com.flameforge.essentialcraft5.shim.core.transfer.ClientTransferEvents;
import com.flameforge.essentialcraft5.shim.core.wire.ClientEntityEvents;
import com.flameforge.essentialcraft5.shim.core.wire.ClientPlayerEvents;
import com.flameforge.essentialcraft5.shim.core.wire.ClientTicks;
import com.flameforge.essentialcraft5.shim.core.wire.client.ClientEvents;
import com.flameforge.essentialcraft5.shim.fml.event.lifecycle.FMLClientSetupEvent;
import com.flameforge.essentialcraft5.shim.fml.event.lifecycle.FMLLoadCompleteEvent;
import com.flameforge.essentialcraft5.shim.network.ClientNetwork;
import net.fabricmc.api.ClientModInitializer;

public final class ShimClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        if (ShimLoading.modInstance() == null) {
            throw new IllegalStateException("客户端入口先于主入口执行");
        }
        ClientTicks.register();
        ClientTransferEvents.register();
        ClientEntityEvents.register();
        ClientNetwork.register();
        ClientPlayerEvents.register();
        ClientEvents.register();
        ShimLoading.MOD_BUS.post(new FMLClientSetupEvent());
        ShimLoading.MOD_BUS.post(new FMLLoadCompleteEvent());
    }
}
