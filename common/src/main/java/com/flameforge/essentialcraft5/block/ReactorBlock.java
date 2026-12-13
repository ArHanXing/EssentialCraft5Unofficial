package com.flameforge.essentialcraft5.block;

import com.flameforge.essentialcraft5.blockentity.ReactorBlockEntity;
import com.flameforge.essentialcraft5.registry.ECReactor;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;

// FORMED 只在翻转时 setBlock：原作每 20 刻复查都让客户端重画 3×1×3；状态随区块同步，不另发包。
// 空手右键在动作栏写结构对不对、存了多少 MRU，原作没有界面也没有任何提示；拿着东西照常交给物品。
public class ReactorBlock extends MachineBlock<ReactorBlockEntity> {

    public static final BooleanProperty FORMED = BooleanProperty.create("formed");

    public ReactorBlock(Properties properties) {
        // 原作 setLightOpacity(0)：天空光直接穿过
        super(properties, true);
        registerDefaultState(stateDefinition.any().setValue(FORMED, Boolean.FALSE));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FORMED);
    }

    @Override
    protected BlockEntityType<ReactorBlockEntity> blockEntityType() {
        return ECReactor.REACTOR_BE.get();
    }

    @Override
    protected boolean opensMenu() {
        return false;
    }

    public static boolean isFormed(BlockState state) {
        return state.getBlock() instanceof ReactorBlock && state.getValue(FORMED);
    }

    @SuppressWarnings("deprecation")
    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        // 只有空着主手时才接这次右键；拿着东西（绑定宝石、要贴着它放的方块）交给物品
        if (hand != InteractionHand.MAIN_HAND || !player.getItemInHand(hand).isEmpty()) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof ReactorBlockEntity be) {
            player.displayClientMessage(be.statusMessage(), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    // 只有紧挨着的格子变了才标脏，离得远的靠 20 刻复查
    @SuppressWarnings("deprecation")
    @Override
    public void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos fromPos, boolean moving) {
        super.neighborChanged(state, level, pos, block, fromPos, moving);
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof ReactorBlockEntity be) {
            be.markStructureDirty();
        }
    }
}
