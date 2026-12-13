package com.flameforge.essentialcraft5.compat.botania;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import vazkii.botania.api.BotaniaFabricCapabilities;
import vazkii.botania.api.mana.ManaCollector;
import vazkii.botania.api.mana.ManaPool;
import vazkii.botania.api.mana.ManaReceiver;

import java.lang.ref.WeakReference;
import java.util.Objects;

public final class BotaniaManaBridge extends ManaBridge {
    public BotaniaManaBridge() {
        Objects.requireNonNull(BotaniaFabricCapabilities.MANA_RECEIVER);
    }

    @Override
    public boolean available() {
        return true;
    }

    @Override
    public @Nullable Object find(BlockEntity blockEntity, Direction side) {
        Endpoint endpoint = new Endpoint(blockEntity, side);
        return endpoint.receiver() != null ? endpoint : null;
    }

    @Override
    public boolean isPresent(Object handle) {
        return receiver(handle) != null;
    }

    @Override
    public int accept(Object handle, int amount) {
        if (amount <= 0) {
            return 0;
        }
        ManaReceiver receiver = receiver(handle);
        if (receiver == null || !receiver.canReceiveManaFromBursts() || receiver.isFull()) {
            return 0;
        }
        int give = amount;
        int max = maxOf(receiver);
        int before = receiver.getCurrentMana();
        if (max >= 0) {
            give = Math.min(give, Math.max(0, max - before));
        }
        if (give <= 0) {
            return 0;
        }
        receiver.receiveMana(give);
        long got = (long) receiver.getCurrentMana() - before;
        if (got <= 0L) {
            // 存量没动：分配器、魔力销毁器这类，收进去多少认不出来（见类注释）
            return give | BLIND;
        }
        return (int) Math.min(give, got);
    }

    @Override
    public void onInvalidate(Object handle, Runnable listener) {
        if (handle instanceof Endpoint endpoint && endpoint.receiver() != null) {
            endpoint.listener = listener;
        } else {
            listener.run();
        }
    }

    @Override
    public int currentMana(Object handle) {
        ManaReceiver receiver = receiver(handle);
        return receiver == null ? 0 : receiver.getCurrentMana();
    }

    @Override
    public int maxMana(Object handle) {
        ManaReceiver receiver = receiver(handle);
        return receiver == null ? -1 : maxOf(receiver);
    }

    @Override
    public boolean receiving(Object handle) {
        ManaReceiver receiver = receiver(handle);
        return receiver != null && receiver.canReceiveManaFromBursts() && !receiver.isFull();
    }

    private static int maxOf(ManaReceiver receiver) {
        if (receiver instanceof ManaPool pool) {
            return pool.getMaxMana();
        }
        if (receiver instanceof ManaCollector collector) {
            return collector.getMaxMana();
        }
        return -1;
    }

    @Nullable
    private static ManaReceiver receiver(Object handle) {
        return handle instanceof Endpoint endpoint ? endpoint.receiver() : null;
    }

    // 接口跟着当前方块走，不让换掉的机器继续收能量，也不为相邻区块发起加载。
    private static final class Endpoint {
        final WeakReference<BlockEntity> owner;
        final Direction side;
        Runnable listener;
        boolean invalid;

        Endpoint(BlockEntity owner, Direction side) {
            this.owner = new WeakReference<>(owner);
            this.side = side;
        }

        @Nullable
        ManaReceiver receiver() {
            if (invalid) {
                return null;
            }
            BlockEntity entity = owner.get();
            Level level = entity == null ? null : entity.getLevel();
            if (level != null && !entity.isRemoved() && level.hasChunkAt(entity.getBlockPos())
                    && level.getBlockEntity(entity.getBlockPos()) == entity) {
                var receiver = BotaniaFabricCapabilities.MANA_RECEIVER.find(level, entity.getBlockPos(),
                        entity.getBlockState(), entity, side);
                if (receiver != null) {
                    return receiver;
                }
            }
            invalid = true;
            Runnable notify = listener;
            listener = null;
            if (notify != null) {
                notify.run();
            }
            return null;
        }
    }
}
