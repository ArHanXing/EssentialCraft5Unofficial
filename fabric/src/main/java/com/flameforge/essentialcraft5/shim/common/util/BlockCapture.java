package com.flameforge.essentialcraft5.shim.common.util;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.ArrayList;

public final class BlockCapture {
    public interface Access {
        BlockCapture ec5$capture();
    }

    public boolean captureBlockSnapshots;
    public boolean restoringBlockSnapshots;
    public ArrayList<BlockSnapshot> capturedBlockSnapshots = new ArrayList<>();
    private final Level level;
    private Replay replay;

    private record Replay(BlockPos pos, BlockState placed, BlockState previous) {
    }

    public BlockCapture(Level level) {
        this.level = level;
    }

    public static BlockCapture of(Level level) {
        return ((Access) level).ec5$capture();
    }

    public BlockState consumeReplay(BlockPos pos, BlockState state) {
        if (replay == null || !replay.pos.equals(pos) || replay.placed != state) {
            return null;
        }
        BlockState previous = replay.previous;
        replay = null;
        return previous;
    }

    // 提交时方块已在区块里。只跳过这一次写入，后续光照、邻居、客户端通知仍走原版。
    public void markAndNotifyBlock(BlockPos pos, LevelChunk chunk, BlockState before, BlockState placed, int flags, int depth) {
        Replay parent = replay;
        replay = new Replay(pos.immutable(), placed, before);
        try {
            level.setBlock(pos, placed, flags, depth);
        } finally {
            replay = parent;
        }
    }
}
