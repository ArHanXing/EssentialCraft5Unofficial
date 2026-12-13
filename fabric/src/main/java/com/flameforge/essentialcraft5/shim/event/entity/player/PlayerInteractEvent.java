package com.flameforge.essentialcraft5.shim.event.entity.player;

import com.flameforge.essentialcraft5.shim.bus.api.ICancellableEvent;
import com.flameforge.essentialcraft5.shim.common.util.TriState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;

public abstract class PlayerInteractEvent extends PlayerEvent {
    private final InteractionHand hand;
    private final BlockPos pos;
    private final Direction face;

    private PlayerInteractEvent(Player player, InteractionHand hand, BlockPos pos, Direction face) {
        super(player);
        this.hand = hand;
        this.pos = pos;
        this.face = face;
    }

    public InteractionHand getHand() {
        return hand;
    }

    public ItemStack getItemStack() {
        return getEntity().getItemInHand(hand);
    }

    public BlockPos getPos() {
        return pos;
    }

    public Direction getFace() {
        return face;
    }

    public Level getLevel() {
        return getEntity().level();
    }

    public static class EntityInteract extends PlayerInteractEvent implements ICancellableEvent {
        private InteractionResult cancellationResult = InteractionResult.PASS;
        private final Entity target;

        public EntityInteract(Player player, InteractionHand hand, Entity target) {
            super(player, hand, target.blockPosition(), null);
            this.target = target;
        }

        public Entity getTarget() {
            return target;
        }

        public InteractionResult getCancellationResult() {
            return cancellationResult;
        }

        public void setCancellationResult(InteractionResult result) {
            cancellationResult = result;
        }
    }

    public abstract static class BlockInteraction extends PlayerInteractEvent implements ICancellableEvent {
        private TriState useBlock = TriState.DEFAULT;
        private TriState useItem = TriState.DEFAULT;

        private BlockInteraction(Player player, InteractionHand hand, BlockPos pos, Direction face) {
            super(player, hand, pos, face);
        }

        public TriState getUseBlock() {
            return useBlock;
        }

        public TriState getUseItem() {
            return useItem;
        }

        public void setUseBlock(TriState result) {
            useBlock = result;
        }

        public void setUseItem(TriState result) {
            useItem = result;
        }

        @Override
        public void setCanceled(boolean canceled) {
            ICancellableEvent.super.setCanceled(canceled);
            if (canceled) {
                useBlock = useItem = TriState.FALSE;
            }
        }
    }

    public static class LeftClickBlock extends BlockInteraction {
        public enum Action {
            START, STOP, ABORT, CLIENT_HOLD;

            public static Action convert(ServerboundPlayerActionPacket.Action action) {
                return switch (action) {
                    case STOP_DESTROY_BLOCK -> STOP;
                    case ABORT_DESTROY_BLOCK -> ABORT;
                    default -> START;
                };
            }
        }

        private final Action action;

        public LeftClickBlock(Player player, BlockPos pos, Direction face, Action action) {
            super(player, InteractionHand.MAIN_HAND, pos, face);
            this.action = action;
        }

        public Action getAction() {
            return action;
        }
    }

    public static class RightClickBlock extends BlockInteraction {
        private final BlockHitResult hit;
        private InteractionResult cancellationResult = InteractionResult.PASS;

        public RightClickBlock(Player player, InteractionHand hand, BlockPos pos, BlockHitResult hit) {
            super(player, hand, pos, hit.getDirection());
            this.hit = hit;
        }

        public BlockHitResult getHitVec() {
            return hit;
        }

        public InteractionResult getCancellationResult() {
            return cancellationResult;
        }

        public void setCancellationResult(InteractionResult result) {
            cancellationResult = result;
        }
    }
}
