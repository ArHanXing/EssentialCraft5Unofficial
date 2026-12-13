package com.flameforge.essentialcraft5.shim.capabilities;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.util.Objects;
import java.util.function.BooleanSupplier;

public final class BlockCapabilityCache<T, C> {
    private final BlockCapability<T, C> capability;
    private final ServerLevel level;
    private final BlockPos pos;
    private final C context;
    private final BooleanSupplier valid;
    private final Runnable onInvalidated;
    private BlockState state;
    private T value;
    private boolean known;
    private boolean queryable = true;

    public static <T, C> BlockCapabilityCache<T, C> create(BlockCapability<T, C> capability, ServerLevel level,
                                                            BlockPos pos, C context) {
        return create(capability, level, pos, context, () -> true, () -> {});
    }

    public static <T, C> BlockCapabilityCache<T, C> create(BlockCapability<T, C> capability, ServerLevel level,
            BlockPos pos, C context, BooleanSupplier valid, Runnable onInvalidated) {
        var cache = new BlockCapabilityCache<>(capability, level, pos, context, valid, onInvalidated);
        var ref = new WeakReference<>(cache);
        level.registerCapabilityListener(pos, () -> {
            var live = ref.get();
            return live != null && live.invalidate();
        });
        return cache;
    }

    private BlockCapabilityCache(BlockCapability<T, C> capability, ServerLevel level, BlockPos pos, C context,
                                  BooleanSupplier valid, Runnable onInvalidated) {
        this.capability = Objects.requireNonNull(capability);
        this.level = level;
        this.pos = pos.immutable();
        this.context = context;
        this.valid = Objects.requireNonNull(valid);
        this.onInvalidated = Objects.requireNonNull(onInvalidated);
    }

    private boolean invalidate() {
        boolean notify = known;
        known = false;
        queryable = false;
        value = null;
        state = null;
        if (!valid.getAsBoolean()) {
            return false;
        }
        if (notify) {
            onInvalidated.run();
        }
        queryable = true;
        return true;
    }

    public @Nullable T getCapability() {
        if (!queryable) {
            throw new IllegalStateException("不能在能力失效回调内或缓存作废后查询");
        }
        BlockState current = level.isLoaded(pos) ? level.getBlockState(pos) : null;
        if (known && current != state && !invalidate()) {
            return null;
        }
        if (!known) {
            state = current;
            value = state == null ? null : level.getCapability(capability, pos, state, null, context);
            known = true;
        }
        return value;
    }

    public ServerLevel level() {
        return level;
    }

    public BlockPos pos() {
        return pos;
    }

    public C context() {
        return context;
    }
}
