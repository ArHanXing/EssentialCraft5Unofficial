package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.client.model.ForgedSwordModel;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.bus.api.SubscribeEvent;

// 锻炉没有方块实体渲染器，粒子和火焰声在 EmberForgeBlockEntity.clientTick 里放
@EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class EmberForgeClient {

    private EmberForgeClient() {
    }

    @SubscribeEvent
    public static void registerForgedSwordGeometry(ModelEvent.RegisterGeometryLoaders event) {
        event.register(EssentialCraft5.id(ForgedSwordModel.LOADER_NAME), ForgedSwordModel.Loader.INSTANCE);
    }
}
