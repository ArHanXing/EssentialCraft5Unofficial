package com.flameforge.essentialcraft5.block;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.blockentity.EmberForgeBlockEntity;
import com.flameforge.essentialcraft5.registry.ECEmberForge;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

// 主手空着才接管右键，拿着东西照旧能对着它放方块、用物品；副手拿着东西时的潜行放开靠 EmberForgeSneakRelease。
// 只有正下方的虚空石变了才标脏，别的格子离得远，靠 40 刻复查。
public class EmberForgeBlock extends MachineBlock<EmberForgeBlockEntity> {

    public EmberForgeBlock(Properties properties) {
        // 原作 setLightOpacity(0)：天空光直接穿过
        super(properties, true);
    }

    @Override
    protected BlockEntityType<EmberForgeBlockEntity> blockEntityType() {
        return ECEmberForge.EMBER_FORGE_BE.get();
    }

    @Override
    protected boolean opensMenu() {
        return false;
    }

    @SuppressWarnings("deprecation")
    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND || !player.getMainHandItem().isEmpty()) {
            return InteractionResult.PASS;
        }
        if (!(level.getBlockEntity(pos) instanceof EmberForgeBlockEntity forge)) {
            return InteractionResult.PASS;
        }
        if (level instanceof ServerLevel server) {
            if (player.isShiftKeyDown()) {
                player.displayClientMessage(forge.releaseHeld(server, true), true);
            } else {
                player.displayClientMessage(forge.statusMessage(server), true);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @SuppressWarnings("deprecation")
    @Override
    public void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos fromPos, boolean moving) {
        super.neighborChanged(state, level, pos, block, fromPos, moving);
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof EmberForgeBlockEntity forge) {
            forge.structure().markDirty();
        }
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && level instanceof ServerLevel server && level.getBlockEntity(pos) instanceof EmberForgeBlockEntity forge) {
            forge.releaseHeld(server, false);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    // 潜行时副手拿着东西原版就不调方块的 use（useItemOn 要求两只手都 doesSneakBypassUse，盾、火把为假），两端判断相同。
    // 只把 DEFAULT 升成 ALLOW，同 DyeableBlock.SneakDyeing：别的模组在更高优先级只设了 useBlock DENY 时不改回来。
    @Mod.EventBusSubscriber(modid = EssentialCraft5.MODID)
    public static final class EmberForgeSneakRelease {

        private EmberForgeSneakRelease() {
        }

        @SubscribeEvent
        public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
            Player player = event.getEntity();
            if (event.getHand() == InteractionHand.MAIN_HAND && player.isShiftKeyDown() && player.getMainHandItem().isEmpty()
                    && event.getUseBlock() == Event.Result.DEFAULT
                    && event.getLevel().getBlockState(event.getPos()).is(ECEmberForge.EMBER_FORGE.get())) {
                event.setUseBlock(Event.Result.ALLOW);
            }
        }
    }
}
