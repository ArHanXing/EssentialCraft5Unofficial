package com.flameforge.essentialcraft5.item.module;

import com.flameforge.essentialcraft5.EssentialCraft5;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.event.config.ModConfigEvent;

// 盔甲槽里换了对象时快照自己会发现，这里补的是同一个物品 NBT 变了、人换了一个对象这两种
@EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class ModuleEvents {

    private ModuleEvents() {
    }

    @SubscribeEvent
    public static void onModuleEquipmentChange(LivingEquipmentChangeEvent event) {
        if (event.getSlot().getType() == EquipmentSlot.Type.HUMANOID_ARMOR && event.getEntity() instanceof Player player) {
            ModuleCache.invalidate(player);
        }
    }

    @SubscribeEvent
    public static void onModuleLogin(PlayerEvent.PlayerLoggedInEvent event) {
        ModuleCache.invalidate(event.getEntity());
    }

    @SubscribeEvent
    public static void onModuleLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        ModuleCache.invalidate(event.getEntity());
        ModuleTicker.forget(event.getEntity());
    }

    @SubscribeEvent
    public static void onModuleRespawn(PlayerEvent.PlayerRespawnEvent event) {
        ModuleCache.invalidate(event.getEntity());
    }

    @SubscribeEvent
    public static void onModuleChangeDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        ModuleCache.invalidate(event.getEntity());
    }

    @SubscribeEvent
    public static void onModuleServerStopped(ServerStoppedEvent event) {
        ModuleCache.clearServer();
        ModuleTicker.clear();
        ModuleTerminal.clear();
    }

    // 可能在文件监视线程上发，只改计数
    @EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD)
    public static final class ConfigBus {

        private ConfigBus() {
        }

        @SubscribeEvent
        public static void onModuleConfigLoad(ModConfigEvent.Loading event) {
            if (EssentialCraft5.MODID.equals(event.getConfig().getModId())) {
                ModuleConfig.bump();
            }
        }

        @SubscribeEvent
        public static void onModuleConfigReload(ModConfigEvent.Reloading event) {
            if (EssentialCraft5.MODID.equals(event.getConfig().getModId())) {
                ModuleConfig.bump();
            }
        }
    }
}
