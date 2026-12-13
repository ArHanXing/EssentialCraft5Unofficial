package com.flameforge.essentialcraft5.shim.common.extensions;

import com.flameforge.essentialcraft5.shim.common.ForgeMod;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.state.BlockState;

public interface IForgeEntity {
    default boolean canTrample(BlockState state, BlockPos pos, float fallDistance) {
        Entity entity = (Entity) this;
        return entity.level().random.nextFloat() < fallDistance - 0.5F
                && entity instanceof LivingEntity
                && (entity instanceof Player || entity.level().getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING))
                && entity.getBbWidth() * entity.getBbWidth() * entity.getBbHeight() > 0.512F;
    }

    default float getStepHeight() {
        Entity entity = (Entity) this;
        return adjustedStep(entity, entity.maxUpStep());
    }

    static float adjustedStep(Entity entity, float base) {
        if (entity instanceof LivingEntity living && living.getAttributes() != null) {
            var extra = living.getAttribute(ForgeMod.STEP_HEIGHT_ADDITION.get());
            if (extra != null) {
                return (float) Math.max(0.0D, base + extra.getValue());
            }
        }
        return base;
    }

    default CompoundTag getPersistentData() {
        return ((EntityDataAccess) this).ec5$persistentData();
    }

    default boolean isAddedToWorld() {
        return ((EntityDataAccess) this).ec5$added();
    }

    default void onAddedToWorld() {
        ((EntityDataAccess) this).ec5$setAdded(true);
    }

    default void onRemovedFromWorld() {
        ((EntityDataAccess) this).ec5$setAdded(false);
    }

    default void revive() {
        ((EntityDataAccess) this).ec5$revive();
    }
}
