package com.flameforge.essentialcraft5.shim.common.extensions;

import com.flameforge.essentialcraft5.shim.capabilities.EntityCapability;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.state.BlockState;

public interface IEntityExtension {
    default <T, C> T getCapability(EntityCapability<T, C> capability, C context) {
        return capability.getCapability((Entity) this, context);
    }

    default <T> T getCapability(EntityCapability<T, Void> capability) {
        return getCapability(capability, null);
    }

    default boolean canTrample(BlockState state, BlockPos pos, float fallDistance) {
        Entity entity = (Entity) this;
        return entity.level().random.nextFloat() < fallDistance - 0.5F
                && entity instanceof LivingEntity
                && (entity instanceof Player || entity.level().getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING))
                && entity.getBbWidth() * entity.getBbWidth() * entity.getBbHeight() > 0.512F;
    }

    default CompoundTag getPersistentData() {
        return ((EntityDataAccess) this).ec5$persistentData();
    }

    default boolean isAddedToLevel() {
        return ((EntityDataAccess) this).ec5$added();
    }

    default void onAddedToLevel() {
        ((EntityDataAccess) this).ec5$setAdded(true);
    }

    default void onRemovedFromLevel() {
        ((EntityDataAccess) this).ec5$setAdded(false);
    }

    default void revive() {
        ((EntityDataAccess) this).ec5$revive();
    }
}
