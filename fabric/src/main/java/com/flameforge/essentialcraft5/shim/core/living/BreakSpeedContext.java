package com.flameforge.essentialcraft5.shim.core.living;

import com.flameforge.essentialcraft5.shim.event.entity.player.PlayerEvent;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;

import static com.flameforge.essentialcraft5.shim.core.ShimLoading.GAME_BUS;

// 原版 getDestroySpeed 不带坐标，只有从方块挖掘进度进来的调用能拿到。
public record BreakSpeedContext(Player player, BlockState state, BlockPos pos) {
    private static final ThreadLocal<BreakSpeedContext> CURRENT = new ThreadLocal<>();

    public float measure(Operation<Float> original) {
        BreakSpeedContext previous = CURRENT.get();
        CURRENT.set(this);
        try {
            return original.call(player, state);
        } finally {
            if (previous == null) {
                CURRENT.remove();
            } else {
                CURRENT.set(previous);
            }
        }
    }

    public static float adjust(Player player, BlockState state, float speed) {
        BreakSpeedContext context = CURRENT.get();
        BlockPos position = null;
        if (context != null && context.player == player && context.state == state) {
            position = context.pos;
            CURRENT.remove();
        }
        PlayerEvent.BreakSpeed event = new PlayerEvent.BreakSpeed(player, state, speed, position);
        return GAME_BUS.post(event).isCanceled() ? -1F : event.getNewSpeed();
    }
}
