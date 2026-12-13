package com.flameforge.essentialcraft5.gametest;

import com.flameforge.essentialcraft5.EssentialCraft5;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.energy.EnergyStorage;
import net.neoforged.bus.api.SubscribeEvent;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

// GameTest 世界里没有收 FE 的方块，借登记过的坐标上的木桶；先放木桶后登记的要 invalidateCapabilities 一次，转换器才会重查。
// 类名别叫 Events / Registration：监听器按包名 + 简单类名 + 方法名 + 事件类型认，同一个包里撞名只调一个。
@EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD)
public final class ConverterTestEnergy {

    private static final Map<BlockPos, Receiver> EXPECTED = new ConcurrentHashMap<>();
    // 1.20.1 是方块实体构造时挂上、跟着它走；这里按方块实体对象记住第一次认下的接收方，forget 以后已有的木桶照旧能收
    private static final Map<BlockEntity, Receiver> ATTACHED = Collections.synchronizedMap(new WeakHashMap<>());

    private ConverterTestEnergy() {
    }

    public static final class Receiver extends EnergyStorage {
        private long received;
        private int calls;

        public Receiver(int capacity, int maxReceive) {
            super(capacity, maxReceive, 0);
        }

        @Override
        public int receiveEnergy(int maxReceive, boolean simulate) {
            int got = super.receiveEnergy(maxReceive, simulate);
            if (!simulate) {
                received += got;
                calls++;
            }
            return got;
        }

        public long received() {
            return received;
        }

        public int calls() {
            return calls;
        }

        public void setStored(int amount) {
            energy = Math.max(0, Math.min(amount, capacity));
        }
    }

    public static Receiver expect(BlockPos absolute, int capacity, int maxReceive) {
        Receiver receiver = new Receiver(capacity, maxReceive);
        EXPECTED.put(absolute.immutable(), receiver);
        return receiver;
    }

    public static void forget(BlockPos absolute) {
        EXPECTED.remove(absolute);
    }

    @SubscribeEvent
    public static void converterTestEnergyRegister(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, BlockEntityType.BARREL, (barrel, side) -> receiverFor(barrel));
    }

    private static @Nullable Receiver receiverFor(BlockEntity barrel) {
        if (EXPECTED.isEmpty() && ATTACHED.isEmpty()) {
            return null;
        }
        return ATTACHED.computeIfAbsent(barrel, be -> EXPECTED.get(be.getBlockPos()));
    }
}
