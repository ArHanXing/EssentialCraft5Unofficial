package com.flameforge.essentialcraft5.gametest;

import com.flameforge.essentialcraft5.EssentialCraft5;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.energy.EnergyStorage;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

// GameTest 世界里没有收 FE 的方块，这里给登记过的绝对坐标上的木桶挂一份能量能力；没有登记时监听直接返回。
// 类名别叫 Events / Registration：Forge 按包名 + 简单类名 + 方法名 + 事件类型认监听器，同一个包里撞名只调一个
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class ConverterTestEnergy {

    private static final ResourceLocation KEY = EssentialCraft5.id("converter_test_energy");
    private static final Map<BlockPos, Receiver> EXPECTED = new ConcurrentHashMap<>();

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
    public static void converterTestEnergyAttach(AttachCapabilitiesEvent<BlockEntity> event) {
        if (EXPECTED.isEmpty() || !(event.getObject() instanceof BarrelBlockEntity barrel)) {
            return;
        }
        Receiver receiver = EXPECTED.get(barrel.getBlockPos());
        if (receiver == null) {
            return;
        }
        LazyOptional<Receiver> optional = LazyOptional.of(() -> receiver);
        event.addCapability(KEY, new ICapabilityProvider() {
            @Override
            public @NotNull <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
                return cap == ForgeCapabilities.ENERGY ? optional.cast() : LazyOptional.empty();
            }
        });
        event.addListener(optional::invalidate);
    }
}
