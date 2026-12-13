package com.flameforge.essentialcraft5.shim.common.extensions;

import com.flameforge.essentialcraft5.shim.common.util.ITeleporter;
import com.flameforge.essentialcraft5.shim.core.wire.FixedTravel;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

public interface IForgePlayer {
    String PERSISTED_NBT_TAG = "PlayerPersisted";

    default Entity changeDimension(ServerLevel target, ITeleporter teleporter) {
        return FixedTravel.change((ServerPlayer) this, target, teleporter);
    }

    default boolean curePotionEffects(ItemStack cure) {
        Player player = (Player) this;
        if (player.level().isClientSide || cure.isEmpty()) {
            return false;
        }
        boolean changed = false;
        for (var effect : java.util.List.copyOf(player.getActiveEffects())) {
            if (effect.getEffect().getCurativeItems().stream().anyMatch(stack -> stack.is(cure.getItem()))) {
                changed |= player.removeEffect(effect.getEffect());
            }
        }
        return changed;
    }

    default double getBlockReach() {
        return ((Player) this).getAbilities().instabuild ? 5.0 : 4.5;
    }

    default boolean canReach(BlockPos pos, double padding) {
        double range = getBlockReach() + padding;
        return ((Player) this).getEyePosition().distanceToSqr(Vec3.atCenterOf(pos)) <= range * range;
    }
}
