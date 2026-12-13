package com.flameforge.essentialcraft5.blockentity;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

// 上升沿后 1 刻、过了最小间隔时在方块的计划刻里调 onRedstonePulse，不靠方块实体 ticker，纯脉冲机器可以完全不 tick。
// 续做最长到间隔结束，到点没做完就算了；冷却中来的上升沿只记一次，计划刻原版按位置 + 方块去重，不会越排越多。
// 两个回调只在服务端、所在区块在 tick 时调；抛出的 RuntimeException 由 RedstonePulse 接住记日志：计划刻随区块存盘，不接住每次读档都崩服。
// 闸门要由方块实体在 saveAdditional / load 里调 gate.save / gate.load。
public interface RedstonePulseReceiver {

    PulseGate pulseGate();

    // 返回 true 表示没做完（比如探测预算用完），下一刻调 continuePulse
    boolean onRedstonePulse(ServerLevel level, BlockState state);

    // 只在 onRedstonePulse 或上一次续做返回 true 之后、间隔结束之前每刻调；返回 true 下一刻再调
    default boolean continuePulse(ServerLevel level, BlockState state) {
        return false;
    }
}
