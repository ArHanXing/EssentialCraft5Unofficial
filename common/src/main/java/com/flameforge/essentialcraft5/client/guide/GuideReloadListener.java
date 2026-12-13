package com.flameforge.essentialcraft5.client.guide;

import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import com.flameforge.essentialcraft5.EssentialCraft5;

import javax.annotation.Nonnull;

// F3+T、换资源包、切换语言都走客户端资源重载（1.20 的语言界面点完成就是 reloadResourcePacks），挂这一处就都覆盖了。
// 只做失效不加载，没人看书时重载不多花时间；单独成类是为了删掉或挪走本包时不用去别处拆线。
@OnlyIn(Dist.CLIENT)
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class GuideReloadListener implements ResourceManagerReloadListener {

    private GuideReloadListener() {}

    @SubscribeEvent
    public static void onRegisterReloadListeners(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener(new GuideReloadListener());
    }

    @Override
    public void onResourceManagerReload(@Nonnull ResourceManager manager) {
        GuideContentLoader.invalidate();
    }
}
