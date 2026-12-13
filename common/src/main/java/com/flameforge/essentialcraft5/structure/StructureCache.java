package com.flameforge.essentialcraft5.structure;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

// 不每 tick 重扫，只读已完全加载的区块；有格子没加载时结果是 UNKNOWN，formed() 照上次确定的结果回答。
// neighborChanged 只报紧挨机器的 6 格，离得远的方块被拆收不到通知，靠定期复查兜底；米斯莱熔炉的护板没有一块紧挨熔炉，必须保留默认 20 tick 复查。
// 只存上次确定的结果：读档后邻区块晚加载一会儿，富集仓这类结构决定容量的机器不会把存量截断。
public final class StructureCache {

    public static final int MIN_INTERVAL = 20;
    public static final String NBT_KEY = "structure";

    private final StructurePattern pattern;
    private final int recheckInterval;
    private boolean dirty = true;
    private long computedAt = Long.MIN_VALUE;
    private StructureResult status = StructureResult.UNKNOWN;
    private StructureResult lastKnown = StructureResult.UNKNOWN;
    @Nullable
    private StructurePattern.Mismatch mismatch;

    public StructureCache(StructurePattern pattern) {
        this(pattern, MIN_INTERVAL);
    }

    // recheckInterval 小于 20 按 20 算；传 Integer.MAX_VALUE 只靠标脏
    public StructureCache(StructurePattern pattern, int recheckInterval) {
        this.pattern = Objects.requireNonNull(pattern);
        this.recheckInterval = Math.max(MIN_INTERVAL, recheckInterval);
    }

    public StructurePattern pattern() {
        return pattern;
    }

    // 放下、邻居变化、读档后都要调
    public void markDirty() {
        dirty = true;
    }

    // 返回值可能是 UNKNOWN，机器该不该工作看 formed()
    public StructureResult check(Level level, BlockPos origin, Direction facing) {
        long now = level.getGameTime();
        if (computedAt != Long.MIN_VALUE) {
            long elapsed = now - computedAt;
            // gameTime 正常不会倒退（/time set 改的是 dayTime）；保险起见倒退也当作到期
            boolean due = elapsed < 0 || elapsed >= (dirty ? MIN_INTERVAL : recheckInterval);
            if (!due) {
                return status;
            }
        }
        return compute(level, origin, facing, now);
    }

    // 不管节流立即重算，别每 tick 调
    public StructureResult checkNow(Level level, BlockPos origin, Direction facing) {
        return compute(level, origin, facing, level.getGameTime());
    }

    private StructureResult compute(Level level, BlockPos origin, Direction facing, long now) {
        computedAt = now;
        StructurePattern.Match match = pattern.match(level, origin, facing);
        status = match.result();
        if (status == StructureResult.UNKNOWN) {
            dirty = true;
        } else {
            dirty = false;
            lastKnown = status;
            mismatch = match.mismatch();
        }
        return status;
    }

    public StructureResult status() {
        return status;
    }

    public StructureResult lastKnown() {
        return lastKnown;
    }

    public boolean formed() {
        return lastKnown == StructureResult.MATCH;
    }

    @Nullable
    public StructurePattern.Mismatch mismatch() {
        return mismatch;
    }

    public void save(CompoundTag tag) {
        save(tag, NBT_KEY);
    }

    public void save(CompoundTag tag, String key) {
        if (lastKnown != StructureResult.UNKNOWN) {
            tag.putByte(key, (byte) lastKnown.ordinal());
        }
    }

    public void load(CompoundTag tag) {
        load(tag, NBT_KEY);
    }

    public void load(CompoundTag tag, String key) {
        if (tag.contains(key, Tag.TAG_BYTE)) {
            int ordinal = tag.getByte(key);
            StructureResult[] values = StructureResult.values();
            lastKnown = ordinal >= 0 && ordinal < values.length ? values[ordinal] : StructureResult.UNKNOWN;
        }
        mismatch = null;
        status = StructureResult.UNKNOWN;
        computedAt = Long.MIN_VALUE;
        dirty = true;
    }
}
