package com.flameforge.essentialcraft5.block.creative;

import com.flameforge.essentialcraft5.api.IColdBlock;
import com.flameforge.essentialcraft5.api.IHotBlock;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;

// 热源系数 1 即不衰减：热力系数四面连乘，岩浆 0.95 四面才 0.81，四面都放它正好是基础产量
public class InfiniteThermalSourceBlock extends Block implements IHotBlock, IColdBlock {

    public static final BooleanProperty COLD = BooleanProperty.create("cold");

    public static final float HEAT_MODIFIER = 1F;
    // 冷凝器周围 7³ − 1 格全摆霜冻石，每块 0.5
    public static final float COLD_VALUE = 171F;

    public static final String SWITCH_KEY = "message.essentialcraft5.creative.infinite_thermal_source";

    public InfiniteThermalSourceBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(COLD, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(COLD);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState();
    }

    public static boolean isCold(BlockState state) {
        return state.hasProperty(COLD) && state.getValue(COLD);
    }

    @Override
    public float getHeatModifier(BlockGetter level, BlockPos pos, BlockState state) {
        return isCold(state) ? 0F : HEAT_MODIFIER;
    }

    @Override
    public float getColdModifier(BlockGetter level, BlockPos pos, BlockState state) {
        return isCold(state) ? COLD_VALUE : 0F;
    }

    @SuppressWarnings("deprecation")
    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        // 手里拿着东西时不拦：照常靠着它放方块、用物品
        if (!player.getItemInHand(hand).isEmpty() || hand != InteractionHand.MAIN_HAND || !player.mayBuild()) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide) {
            BlockState next = toggle(level, pos, state);
            boolean cold = isCold(next);
            level.playSound(null, pos, cold ? SoundEvents.POWDER_SNOW_PLACE : SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 0.6F, 1.2F);
            player.displayClientMessage(Component.translatable(SWITCH_KEY + (cold ? ".cold" : ".hot"))
                    .withStyle(cold ? ChatFormatting.AQUA : ChatFormatting.GOLD), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    public static BlockState toggle(Level level, BlockPos pos, BlockState state) {
        BlockState next = state.cycle(COLD);
        level.setBlock(pos, next, Block.UPDATE_ALL);
        return next;
    }
}
