package com.flameforge.essentialcraft5.compat.botania;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.common.util.LazyOptional;
import org.jetbrains.annotations.Nullable;
import vazkii.botania.api.BotaniaForgeCapabilities;
import vazkii.botania.api.mana.ManaCollector;
import vazkii.botania.api.mana.ManaPool;
import vazkii.botania.api.mana.ManaReceiver;

// 全工程只有这个类引用 vazkii.*，只由 ManaBridge.get() 在装了植物魔法时按类名反射加载；别的类除了类名常量不许有任何引用。
// 一律查 MANA_RECEIVER 能力、不做 instanceof，别的模组挂了这个能力的魔力方块也认。
// 记账按实收（推前推后各读一次 getCurrentMana 取增量）：通量场、符文祭坛、附魔台、酿造台快满时会截掉一截，按推出去的量记账转换器白吃 MRU。
// 分配器、魔力销毁器推完存量不动，认不出收了多少：这次照推出去的量记账、带 BLIND，之后不再往这一面推。
public final class BotaniaManaBridge extends ManaBridge {

    public BotaniaManaBridge() {
        // 先碰一下能力字段：api 和运行时的植物魔法对不上时在这里就抛 LinkageError，ManaBridge.create 退回空实现
        if (BotaniaForgeCapabilities.MANA_RECEIVER == null) {
            throw new IllegalStateException("植物魔法的魔力接收能力还没登记");
        }
    }

    @Override
    public boolean available() {
        return true;
    }

    @Override
    public @Nullable Object find(BlockEntity blockEntity, Direction side) {
        if (blockEntity.isRemoved()) {
            return null;
        }
        LazyOptional<ManaReceiver> cap = blockEntity.getCapability(BotaniaForgeCapabilities.MANA_RECEIVER, side);
        return cap.isPresent() ? cap : null;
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
        LazyOptional<?> cap = optional(handle);
        if (cap != null) {
            cap.addListener(invalidated -> listener.run());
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
    private static LazyOptional<?> optional(Object handle) {
        return handle instanceof LazyOptional<?> cap ? cap : null;
    }

    @Nullable
    private static ManaReceiver receiver(Object handle) {
        LazyOptional<?> cap = optional(handle);
        if (cap == null) {
            return null;
        }
        Object value = cap.resolve().orElse(null);
        return value instanceof ManaReceiver receiver ? receiver : null;
    }
}
