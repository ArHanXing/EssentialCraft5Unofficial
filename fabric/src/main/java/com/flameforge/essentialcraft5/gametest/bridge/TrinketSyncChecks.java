package com.flameforge.essentialcraft5.gametest.bridge;

import com.flameforge.essentialcraft5.shim.core.trinkets.TrinketSeal;
import dev.emi.trinkets.api.LivingEntityTrinketComponent;
import dev.emi.trinkets.api.TrinketsApi;
import io.netty.buffer.Unpooled;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.concurrent.atomic.AtomicBoolean;

public final class TrinketSyncChecks {
    private TrinketSyncChecks() {
    }

    private static ItemStack belt(ServerPlayer player) {
        return TrinketsApi.getTrinketComponent(player).orElseThrow()
                .getInventory().get("legs").get("belt").getItem(0);
    }

    public static void verify(GameTestHelper helper, ServerPlayer sender, ServerPlayer receiver)
            throws InterruptedException {
        helper.assertTrue(belt(sender).isEmpty(), "佩戴者被封禁时公开视图应为空");
        var target = (LivingEntityTrinketComponent) TrinketsApi.getTrinketComponent(receiver).orElseThrow();
        var packet = new RegistryFriendlyByteBuf(Unpooled.buffer(), sender.registryAccess());
        AtomicBoolean leaked = new AtomicBoolean();
        try {
            try (var ignored = TrinketSeal.realSlots(sender, null)) {
                var source = (LivingEntityTrinketComponent) TrinketsApi.getTrinketComponent(sender).orElseThrow();
                source.writeSyncPacket(packet, receiver);
                Thread other = new Thread(() -> leaked.set(TrinketSeal.seesReal(sender)));
                other.start();
                other.join();
                helper.assertFalse(leaked.get(), "读取真实装备的范围不能扩散到别的线程");
                target.applySyncPacket(packet);
                ItemStack copy = belt(receiver);
                helper.assertTrue(copy.is(Items.NAUTILUS_SHELL) && copy != belt(sender), "组件同步应使用真实腰带的副本");
                helper.assertTrue(target.getInventory().get("hand").get("ring").getItem(0).isEmpty(), "同步腰带不应改动戒指栏");
            }
            helper.assertTrue(belt(sender).isEmpty() && !TrinketSeal.seesReal(sender), "同步完成后佩戴者仍受封禁");
        } finally {
            packet.release();
        }
    }
}
