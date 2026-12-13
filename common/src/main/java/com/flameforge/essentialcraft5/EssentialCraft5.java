package com.flameforge.essentialcraft5;

import com.flameforge.essentialcraft5.api.ECCapabilities;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.network.ECNetwork;
import com.flameforge.essentialcraft5.registry.ECRegistries;
import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import org.slf4j.Logger;

// 源质魔法5非官方版（EssentialCraft 5 Unofficial）主类。
// 这是 EssentialCraft 4 Unofficial（TheLMiffy1111，1.12.2）的高版本移植，EC4U 又源自 Modbder 的 EssentialCraft 3。
// 原作按 CC BY-SA 4.0 授权，本模组同样按 CC BY-SA 4.0 授权，署名见仓库根目录的 CREDITS。
// 原作重度依赖 DummyCore（626 个类里 403 个引用它），这里不移植，用到的部分按新版的写法重写在各自的包里。
@Mod(EssentialCraft5.MODID)
public final class EssentialCraft5 {

    public static final String MODID = "essentialcraft5";
    public static final Logger LOGGER = LogUtils.getLogger();

    public EssentialCraft5(IEventBus modBus, ModContainer container) {
        ECRegistries.register(modBus);
        ECConfig.register(container);
        modBus.addListener(ECCapabilities::register);
        modBus.addListener(this::commonSetup);
        modBus.addListener(ECNetwork::onRegisterPayloads);
    }

    private void commonSetup(FMLCommonSetupEvent event) {
        ECNetwork.register();
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }
}
