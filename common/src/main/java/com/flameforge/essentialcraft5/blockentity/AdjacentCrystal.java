package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.api.IElementalCrystal;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

// 只缓存方向、不缓存水晶对象（接口约定别跨 tick 持有）；重找照原作北、南、西、东的顺序，四面都有时取北边
// 两端都用：客户端拿它找粒子往哪边飞
public final class AdjacentCrystal {

    public static final int RECHECK_INTERVAL = 20;

    @Nullable
    private Direction side;
    private int recheck;

    public void markDirty() {
        recheck = 0;
    }

    @Nullable
    public IElementalCrystal find(Level level, BlockPos pos) {
        if (recheck > 0) {
            recheck--;
            if (side == null) {
                return null;
            }
            IElementalCrystal cached = IElementalCrystal.at(level, pos.relative(side));
            if (cached != null) {
                return cached;
            }
        }
        recheck = RECHECK_INTERVAL;
        side = null;
        for (Direction direction : IElementalCrystal.ADJACENT_ORDER) {
            IElementalCrystal crystal = IElementalCrystal.at(level, pos.relative(direction));
            if (crystal != null) {
                side = direction;
                return crystal;
            }
        }
        return null;
    }

    @Nullable
    public Direction side() {
        return side;
    }
}
