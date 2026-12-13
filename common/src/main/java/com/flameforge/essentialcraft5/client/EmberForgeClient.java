package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.client.model.ForgedSwordModel;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

// 锻炉没有方块实体渲染器，粒子和火焰声在 EmberForgeBlockEntity.clientTick 里放
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class EmberForgeClient {

    private EmberForgeClient() {
    }

    @SubscribeEvent
    public static void registerForgedSwordGeometry(ModelEvent.RegisterGeometryLoaders event) {
        event.register(ForgedSwordModel.LOADER_NAME, ForgedSwordModel.Loader.INSTANCE);
    }
}
