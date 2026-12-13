package com.flameforge.essentialcraft5.shim.core.world;

import com.flameforge.essentialcraft5.shim.event.entity.player.PlayerInteractEvent;
import com.flameforge.essentialcraft5.shim.event.level.BlockEvent;
import com.flameforge.essentialcraft5.shim.eventbus.api.Event.Result;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.pattern.BlockInWorld;

// 交互里可能再挖一格。内层离开时要还原外层的事件，包括被取消、抛异常的路径。
public final class InteractionFrame implements AutoCloseable {
    private static final ThreadLocal<InteractionFrame> CURRENT = new ThreadLocal<>();

    private final InteractionFrame previous;
    private final Player player;
    private final BlockPos pos;
    private PlayerInteractEvent.BlockInteraction click;
    private BlockEvent.BreakEvent broken;

    public InteractionFrame(Player player, BlockPos pos) {
        this.previous = CURRENT.get();
        this.player = player;
        this.pos = pos.immutable();
        CURRENT.set(this);
    }

    @Override
    public void close() {
        if (previous == null) {
            CURRENT.remove();
        } else {
            CURRENT.set(previous);
        }
    }

    public static void remember(PlayerInteractEvent.BlockInteraction event) {
        InteractionFrame frame = CURRENT.get();
        if (frame != null && frame.player == event.getEntity() && frame.pos.equals(event.getPos())) {
            frame.click = event;
        }
    }

    public static void remember(BlockEvent.BreakEvent event) {
        InteractionFrame frame = CURRENT.get();
        if (frame != null && frame.player == event.getPlayer() && frame.pos.equals(event.getPos())) {
            frame.broken = event;
        }
    }

    public static BlockEvent.BreakEvent mining(Level level, BlockPos pos, BlockState state, Entity breaker) {
        InteractionFrame frame = CURRENT.get();
        if (frame == null || frame.player != breaker || !frame.pos.equals(pos)) {
            return null;
        }
        BlockEvent.BreakEvent event = frame.broken;
        return event != null && event.getLevel() == level && event.getState() == state && event.handlesExperience()
                ? event : null;
    }

    public static boolean useBlock() {
        InteractionFrame frame = CURRENT.get();
        return frame == null || frame.click == null || frame.click.getUseBlock() != Result.DENY;
    }

    public static InteractionResult useFirst(ItemStack stack, UseOnContext context) {
        if (stack.isEmpty()) {
            return InteractionResult.PASS;
        }
        Player player = context.getPlayer();
        Level level = context.getLevel();
        if (player != null && !player.getAbilities().mayBuild && !stack.hasAdventureModePlaceTagForBlock(
                level.registryAccess().registryOrThrow(Registries.BLOCK), new BlockInWorld(level, context.getClickedPos(), false))) {
            return InteractionResult.PASS;
        }
        Item item = stack.getItem();
        InteractionResult result = item.onItemUseFirst(stack, context);
        if (player != null && result.shouldAwardStats()) {
            player.awardStat(Stats.ITEM_USED.get(item));
        }
        return result;
    }

    public static boolean secondaryUse(boolean vanilla) {
        InteractionFrame frame = CURRENT.get();
        if (frame == null || !(frame.click instanceof PlayerInteractEvent.RightClickBlock click)) {
            return vanilla;
        }
        if (click.getUseBlock() != Result.DEFAULT) {
            return click.getUseBlock() == Result.DENY;
        }
        return vanilla && !(frame.bypasses(frame.player.getMainHandItem()) && frame.bypasses(frame.player.getOffhandItem()));
    }

    private boolean bypasses(ItemStack stack) {
        return stack.isEmpty() || stack.getItem().doesSneakBypassUse(stack, player.level(), pos, player);
    }

    public static boolean skipItem(boolean vanilla) {
        InteractionFrame frame = CURRENT.get();
        if (frame == null || !(frame.click instanceof PlayerInteractEvent.RightClickBlock click)) {
            return vanilla;
        }
        return switch (click.getUseItem()) {
            case ALLOW -> false;
            case DENY -> true;
            case DEFAULT -> vanilla;
        };
    }
}
