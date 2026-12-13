package com.flameforge.essentialcraft5.shim.event.entity.player;

import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.flameforge.essentialcraft5.shim.eventbus.api.Cancelable;
import com.flameforge.essentialcraft5.shim.eventbus.api.Event;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

@Cancelable
@Event.HasResult
public class BonemealEvent extends PlayerEvent {
    private final Level level;
    private final BlockPos pos;
    private final BlockState block;
    private final ItemStack stack;

    public BonemealEvent(Player player, Level level, BlockPos pos, BlockState block, ItemStack stack) {
        super(player);
        this.level = level;
        this.pos = pos;
        this.block = block;
        this.stack = stack;
    }

    public Level getLevel() {
        return level;
    }

    public BlockPos getPos() {
        return pos;
    }

    public BlockState getBlock() {
        return block;
    }

    public ItemStack getStack() {
        return stack;
    }

    public static Result beforeApply(ItemStack stack, Level level, BlockPos pos, Player player) {
        var event = new BonemealEvent(player, level, pos, level.getBlockState(pos), stack);
        if (ShimLoading.GAME_BUS.post(event)) {
            return Result.DENY;
        }
        if (event.getResult() == Result.ALLOW) {
            if (!level.isClientSide) {
                stack.shrink(1);
            }
            return Result.ALLOW;
        }
        return Result.DEFAULT;
    }

    public static boolean applyBonemeal(ItemStack stack, Level level, BlockPos pos, Player player) {
        return switch (beforeApply(stack, level, pos, player)) {
            case ALLOW -> true;
            case DENY -> false;
            case DEFAULT -> BoneMealItem.growCrop(stack, level, pos);
        };
    }
}
