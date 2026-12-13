package com.flameforge.essentialcraft5.shim.event.entity.player;

import com.flameforge.essentialcraft5.shim.bus.api.Event;
import com.flameforge.essentialcraft5.shim.bus.api.ICancellableEvent;
import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.state.BlockState;

public class BonemealEvent extends Event implements ICancellableEvent {
    private final Player player;
    private final Level level;
    private final BlockPos pos;
    private final BlockState state;
    private final ItemStack stack;
    private final boolean validTarget;
    private boolean successful;

    public BonemealEvent(Player player, Level level, BlockPos pos, BlockState state, ItemStack stack) {
        this.player = player;
        this.level = level;
        this.pos = pos;
        this.state = state;
        this.stack = stack;
        this.validTarget = state.getBlock() instanceof BonemealableBlock plant && plant.isValidBonemealTarget(level, pos, state);
    }

    public Player getPlayer() {
        return player;
    }

    public Level getLevel() {
        return level;
    }

    public BlockPos getPos() {
        return pos;
    }

    public BlockState getState() {
        return state;
    }

    public ItemStack getStack() {
        return stack;
    }

    public boolean isValidBonemealTarget() {
        return validTarget;
    }

    public void setSuccessful(boolean successful) {
        this.successful = successful;
        setCanceled(true);
    }

    public boolean isSuccessful() {
        return successful;
    }

    public static boolean applyBonemeal(ItemStack stack, Level level, BlockPos pos, Player player) {
        var event = ShimLoading.GAME_BUS.post(new BonemealEvent(player, level, pos, level.getBlockState(pos), stack));
        return event.isCanceled() ? event.isSuccessful() : BoneMealItem.growCrop(stack, level, pos);
    }
}
