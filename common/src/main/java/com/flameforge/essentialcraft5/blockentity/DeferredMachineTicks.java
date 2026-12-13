package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.EssentialCraft5;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.SubscribeEvent;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** {@link MRUBlockEntity#deferTick} 挪出来的机器刻，服务端刻末按入队顺序补跑 */
@EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class DeferredMachineTicks {

    private static final Queue<MRUBlockEntity> QUEUE = new ConcurrentLinkedQueue<>();

    private DeferredMachineTicks() {
    }

    static void add(MRUBlockEntity be) {
        QUEUE.add(be);
    }

    public static int drain() {
        int ran = 0;
        MRUBlockEntity be;
        while ((be = QUEUE.poll()) != null) {
            // 排队的这半刻里机器可能被拆了、区块可能卸了
            if (!be.isRemoved() && be.getLevel() instanceof ServerLevel level && level.isLoaded(be.getBlockPos())) {
                be.runServerTick();
                ran++;
            }
        }
        return ran;
    }

    @SubscribeEvent
    public static void deferredOnServerTick(ServerTickEvent.Post event) {
        if (!QUEUE.isEmpty()) {
            drain();
        }
    }

    @SubscribeEvent
    public static void deferredOnServerStopped(ServerStoppedEvent event) {
        QUEUE.clear();
    }
}
