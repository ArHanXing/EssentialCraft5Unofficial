package com.flameforge.essentialcraft5.block;

import com.flameforge.essentialcraft5.blockentity.WindRuneBlockEntity;
import com.flameforge.essentialcraft5.registry.ECWind;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

// 原作 Material.ROCK 挡液体，这里靠 forceSolidOn：水、岩浆流不进这一格，不会把符文冲掉或烧掉。
// 不覆盖 neighborChanged 给结构缓存标脏：结构里只有正下方的护板是邻居，别的格子通知不到，统一靠方块实体每 20 tick 复查，右键时再判一次。
public class WindRuneBlock extends BaseEntityBlock {

    /** 原作 BLOCK_AABB (0, 0, 0, 1, 0.0625, 1) */
    private static final VoxelShape SHAPE = Block.box(0D, 0D, 0D, 16D, 1D, 16D);

    public WindRuneBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return MapCodec.unit(this);
    }

    @SuppressWarnings("deprecation")
    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    /** BaseEntityBlock 默认 INVISIBLE；改回 MODEL，破坏粒子要用空模型里的 particle 贴图（符文图案由 BER 画） */
    @SuppressWarnings("deprecation")
    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new WindRuneBlockEntity(pos, state);
    }

    @Override
    public @Nullable <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide
                ? createTickerHelper(type, ECWind.WIND_RUNE_BE.get(), WindRuneBlockEntity::clientTick)
                : createTickerHelper(type, ECWind.WIND_RUNE_BE.get(), WindRuneBlockEntity::serverTick);
    }

    // 原作两端都注风，客户端也扣 ESPE 和物品；这里只在服务端做，客户端只预判这次右键会不会被符文吃掉。
    // 是注风原料或空手时返回 SUCCESS，不再发使用物品的包，免得水瓶被顺手喝掉
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player.isSpectator()
                || !(level.getBlockEntity(pos) instanceof WindRuneBlockEntity rune)) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            return rune.wouldHandle(player) ? InteractionResult.SUCCESS : InteractionResult.PASS;
        }
        WindRuneBlockEntity.Outcome outcome = rune.imbue(player);
        return outcome == WindRuneBlockEntity.Outcome.PASS ? InteractionResult.PASS : InteractionResult.CONSUME;
    }
}
