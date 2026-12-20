package com.flameforge.essentialcraft5.shim.capabilities;

import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

import java.util.function.BooleanSupplier;

public interface CapabilityLifetime {
    long ec5$version();

    boolean ec5$loaded();

    void ec5$setLoaded(boolean loaded);

    void ec5$invalidate();

    static boolean local(@Nullable BlockEntity entity) {
        if (entity == null) {
            return false;
        }
        ResourceLocation key = BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(entity.getType());
        return key != null && key.getNamespace().equals(ShimLoading.MOD_ID);
    }

    static void invalidate(BlockEntity entity) {
        ((CapabilityLifetime) entity).ec5$invalidate();
        if (entity.getLevel() != null) {
            entity.getLevel().invalidateCapabilities(entity.getBlockPos());
        }
    }

    static void load(BlockEntity entity) {
        CapabilityLifetime lifetime = (CapabilityLifetime) entity;
        if (!lifetime.ec5$loaded()) {
            lifetime.ec5$setLoaded(true);
            // 其他方块实体可能已有同名回调，只更新它们的传输接口。
            if (local(entity)) {
                entity.ec5$onLoad();
            } else {
                invalidate(entity);
            }
        }
    }

    static void unload(BlockEntity entity) {
        CapabilityLifetime lifetime = (CapabilityLifetime) entity;
        if (lifetime.ec5$loaded()) {
            lifetime.ec5$setLoaded(false);
            if (local(entity)) {
                entity.onChunkUnloaded();
            } else {
                invalidate(entity);
            }
        }
    }

    static BooleanSupplier available(BlockEntity entity) {
        CapabilityLifetime lifetime = (CapabilityLifetime) entity;
        long version = lifetime.ec5$version();
        // 同一个方块实体也可能重新入区块，旧管道不能复用上一次查到的接口。
        return () -> !entity.isRemoved() && lifetime.ec5$loaded() && version == lifetime.ec5$version();
    }
}
