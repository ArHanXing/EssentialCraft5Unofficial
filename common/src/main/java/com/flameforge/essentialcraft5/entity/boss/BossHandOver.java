package com.flameforge.essentialcraft5.entity.boss;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.util.ECTickPhase;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.SubscribeEvent;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

// 几个世界的 tick 同时跑时，不能从首领这边动别的世界里那人的背包，排到 ServerTickEvent END 再做
// 人在同一个世界、或者世界不是同时跑的，当场做
public final class BossHandOver {

    private static final Queue<Runnable> LATER = new ConcurrentLinkedQueue<>();

    private BossHandOver() {
    }

    public static void run(Level here, Entity receiver, Runnable action) {
        if (receiver.level() != here && ECTickPhase.parallel()) {
            LATER.add(action);
        } else {
            action.run();
        }
    }

    // 类名带模块前缀：同一个包里事件类撞名时只会调到其中一个
    @EventBusSubscriber(modid = EssentialCraft5.MODID)
    public static final class BossHandOverEvents {

        private BossHandOverEvents() {
        }

        @SubscribeEvent
        public static void bossHandOverServerTick(ServerTickEvent.Post event) {
            Runnable action;
            while ((action = LATER.poll()) != null) {
                action.run();
            }
        }

        @SubscribeEvent
        public static void bossHandOverServerStopped(ServerStoppedEvent event) {
            LATER.clear();
        }
    }
}
