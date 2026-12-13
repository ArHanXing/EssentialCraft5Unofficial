package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.item.HomewardCompassItem;
import com.flameforge.essentialcraft5.registry.ECHomewardCompass;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.core.BlockPos;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import org.jetbrains.annotations.Nullable;

@EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class HomewardCompassClient {

    private HomewardCompassClient() {
    }

    @SubscribeEvent
    public static void homewardClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> ItemProperties.register(ECHomewardCompass.HOMEWARD_COMPASS.get(), HomewardCompassItem.BOUND_PREDICATE,
                (stack, level, entity, seed) -> HomewardCompassItem.isBound(stack) ? 1F : 0F));
    }

    // 提示框按看的人自己的位置算距离和价格
    @Nullable
    public static BlockPos viewerPosition() {
        LocalPlayer player = Minecraft.getInstance().player;
        return player == null ? null : player.blockPosition();
    }
}
