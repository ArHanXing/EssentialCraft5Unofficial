package com.flameforge.essentialcraft5.shim.capabilities;

import com.flameforge.essentialcraft5.shim.core.transfer.TransferEndpoints;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class BlockCapability<T, C> extends BaseCapability<T, C> {
    private static final Map<ResourceLocation, BlockCapability<?, ?>> TYPES = new ConcurrentHashMap<>();
    private final Map<BlockEntityType<?>, List<ICapabilityProvider<BlockEntity, C, T>>> providers = new IdentityHashMap<>();

    private BlockCapability(ResourceLocation name, Class<T> type, Class<C> context) {
        super(name, type, context);
    }

    public static <T, C> BlockCapability<T, C> create(ResourceLocation name, Class<T> type, Class<C> context) {
        return resolve(TYPES, name, type, context, () -> new BlockCapability<>(name, type, context));
    }

    public static <T> BlockCapability<T, Direction> createSided(ResourceLocation name, Class<T> type) {
        return create(name, type, Direction.class);
    }

    public static <T> BlockCapability<T, Void> createVoid(ResourceLocation name, Class<T> type) {
        return create(name, type, void.class);
    }

    @SuppressWarnings("unchecked")
    <B extends BlockEntity> void register(BlockEntityType<B> type, ICapabilityProvider<? super B, C, T> provider) {
        providers.computeIfAbsent(type, key -> new ArrayList<>()).add((entity, context) -> provider.getCapability((B) entity, context));
    }

    public @Nullable T findProvider(BlockEntity entity, C context) {
        if (!entity.isRemoved()) {
            for (var provider : providers.getOrDefault(entity.getType(), List.of())) {
                T result = provider.getCapability(entity, context);
                if (result != null) {
                    return result;
                }
            }
        }
        return null;
    }

    public @Nullable T getCapability(Level level, BlockPos pos, @Nullable BlockState state,
                                     @Nullable BlockEntity entity, C context) {
        if (entity == null) {
            if (!level.isLoaded(pos)) {
                return null;
            }
            if (state == null) {
                state = level.getBlockState(pos);
            }
            if (state.hasBlockEntity()) {
                entity = level.getBlockEntity(pos);
            }
        } else if (state == null) {
            state = entity.getBlockState();
        }
        if (entity != null) {
            if (entity.isRemoved()) {
                return null;
            }
            T own = findProvider(entity, context);
            if (own != null) {
                return own;
            }
        }
        return TransferEndpoints.external(level, pos, state, entity, this, context);
    }
}
