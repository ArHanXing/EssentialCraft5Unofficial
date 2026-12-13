package com.flameforge.essentialcraft5.block;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.blockentity.PulseGate;
import com.flameforge.essentialcraft5.blockentity.RedstonePulseReceiver;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

// 照原版发射器：TRIGGERED 记上次看到的信号，上升沿排计划刻，在计划刻里过 PulseGate；设 TRIGGERED 用标志 4，不通知邻居、不发客户端。
// 原作有信号就做一次，拉着拉杆时旁边每次方块更新都扫一遍 25³。放下时按当时的信号初始化 TRIGGERED，放下时已经有信号的不会误触发，要先断再通。
// 不在 onPlace 里直接 setBlock：那时方块实体还没建，嵌套 setBlock 会让外层把旧状态塞回方块实体，所以排一个计划刻去同步。
// 计划刻按位置 + 方块去重，同一格同时只有一个；冷却中来的上升沿排在间隔结束那一刻。计划刻随区块存盘，卸载再加载后照常执行。
public final class RedstonePulse {

    public static final BooleanProperty TRIGGERED = BlockStateProperties.TRIGGERED;
    // 原版发射器是 4，这里取 1
    public static final int DELAY = 1;

    private RedstonePulse() {
    }

    public static boolean isPowered(Level level, BlockPos pos) {
        return level.hasNeighborSignal(pos);
    }

    public static BlockState placementState(BlockState state, BlockPlaceContext context) {
        return state.setValue(TRIGGERED, isPowered(context.getLevel(), context.getClickedPos()));
    }

    // onPlace 里用，先调 super
    public static void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState) {
        if (level.isClientSide || oldState.is(state.getBlock()) || !state.hasProperty(TRIGGERED)) {
            return;
        }
        if (state.getValue(TRIGGERED) != isPowered(level, pos)) {
            level.scheduleTick(pos, state.getBlock(), DELAY);
        }
    }

    public static void neighborChanged(BlockState state, Level level, BlockPos pos) {
        if (level.isClientSide || !state.hasProperty(TRIGGERED)) {
            return;
        }
        boolean powered = isPowered(level, pos);
        boolean triggered = state.getValue(TRIGGERED);
        if (powered && !triggered) {
            level.setBlock(pos, state.setValue(TRIGGERED, true), Block.UPDATE_INVISIBLE);
            if (level.getBlockEntity(pos) instanceof RedstonePulseReceiver receiver) {
                receiver.pulseGate().markPending();
                // 挂起的上升沿也存盘（计划刻本来就随区块存）；只标记区块要保存，不像 setChanged 那样通知比较器
                level.blockEntityChanged(pos);
            }
            level.scheduleTick(pos, state.getBlock(), DELAY);
        } else if (!powered && triggered) {
            level.setBlock(pos, state.setValue(TRIGGERED, false), Block.UPDATE_INVISIBLE);
        }
    }

    public static void tick(BlockState state, ServerLevel level, BlockPos pos) {
        if (state.hasProperty(TRIGGERED)) {
            boolean powered = isPowered(level, pos);
            if (state.getValue(TRIGGERED) != powered) {
                state = state.setValue(TRIGGERED, powered);
                level.setBlock(pos, state, Block.UPDATE_INVISIBLE);
            }
        }
        if (!(level.getBlockEntity(pos) instanceof RedstonePulseReceiver receiver)) {
            return;
        }
        PulseGate gate = receiver.pulseGate();
        long now = level.getGameTime();
        try {
            if (gate.isContinuing()) {
                if (!gate.mayContinue(now) || !receiver.continuePulse(level, state)) {
                    gate.stopContinuing();
                }
            }
            if (gate.isPending() && gate.tryFire(now)) {
                level.blockEntityChanged(pos);
                if (receiver.onRedstonePulse(level, state)) {
                    gate.startContinuing();
                }
            }
        } catch (RuntimeException e) {
            // 计划刻随区块存盘：不接住的话，这台机器每次被加载都会把服务器带崩
            gate.stopContinuing();
            EssentialCraft5.LOGGER.error("{} 在 {} 处理红石脉冲时出错，这次脉冲作废", state.getBlock(), pos, e);
        }
        long wake = gate.nextWake(now);
        if (wake != PulseGate.NEVER && wake > now) {
            level.scheduleTick(pos, state.getBlock(), (int) Math.min(Integer.MAX_VALUE, wake - now));
        }
    }
}
