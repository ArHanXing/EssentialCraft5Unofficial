package com.flameforge.essentialcraft5.blockentity.creative;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;

// 不逐格查方块（半径 8 的立方体有 4 913 格），把范围压到的区块的方块实体表各翻一遍；没完全加载的区块跳过，绝不触发加载。
// 每轮最多看 maxExamined 个，机器摆得比这还密的地方本来就不该放一个源顶全部；Cursor 接着上一轮轮，每台都轮得到。
public final class CreativeScan {

    private CreativeScan() {
    }

    public static <T> List<T> collect(Level level, BlockPos center, int radius, int maxExamined, Function<BlockEntity, T> mapper) {
        List<T> out = new ArrayList<>();
        int minCx = SectionPos.blockToSectionCoord(center.getX() - radius);
        int maxCx = SectionPos.blockToSectionCoord(center.getX() + radius);
        int minCz = SectionPos.blockToSectionCoord(center.getZ() - radius);
        int maxCz = SectionPos.blockToSectionCoord(center.getZ() + radius);
        int examined = 0;
        for (int cx = minCx; cx <= maxCx; cx++) {
            for (int cz = minCz; cz <= maxCz; cz++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) {
                    continue;
                }
                for (BlockEntity blockEntity : chunk.getBlockEntities().values()) {
                    BlockPos pos = blockEntity.getBlockPos();
                    if (blockEntity.isRemoved() || pos.equals(center)
                            || Math.abs(pos.getX() - center.getX()) > radius
                            || Math.abs(pos.getY() - center.getY()) > radius
                            || Math.abs(pos.getZ() - center.getZ()) > radius) {
                        continue;
                    }
                    if (++examined > maxExamined) {
                        return out;
                    }
                    T mapped = mapper.apply(blockEntity);
                    if (mapped != null) {
                        out.add(mapped);
                    }
                }
            }
        }
        return out;
    }

    public static final class Cursor {
        private int next;

        public <T> int serve(List<T> targets, int maxServed, Predicate<T> serve) {
            int size = targets.size();
            if (size == 0) {
                return 0;
            }
            int begin = Math.floorMod(next, size);
            int served = 0;
            int visited = 0;
            while (visited < size && served < maxServed) {
                if (serve.test(targets.get((begin + visited) % size))) {
                    served++;
                }
                visited++;
            }
            next = begin + visited;
            return served;
        }
    }
}
