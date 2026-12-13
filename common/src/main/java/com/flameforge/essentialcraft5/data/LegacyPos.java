package com.flameforge.essentialcraft5.data;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.Tag;

import java.util.Optional;

/**
 * 坐标两种存法都认：1.21.1 NbtUtils.writeBlockPos 的 int[3]，1.20.1 的 {X,Y,Z}。
 * 写回一律用 NbtUtils.writeBlockPos。
 */
public final class LegacyPos {

    private LegacyPos() {
    }

    public static Optional<BlockPos> read(CompoundTag tag, String key) {
        Tag value = tag.get(key);
        if (value instanceof IntArrayTag array) {
            int[] xyz = array.getAsIntArray();
            return xyz.length == 3 ? Optional.of(new BlockPos(xyz[0], xyz[1], xyz[2])) : Optional.empty();
        }
        if (value instanceof CompoundTag old && old.contains("X", Tag.TAG_ANY_NUMERIC)
                && old.contains("Y", Tag.TAG_ANY_NUMERIC) && old.contains("Z", Tag.TAG_ANY_NUMERIC)) {
            return Optional.of(new BlockPos(old.getInt("X"), old.getInt("Y"), old.getInt("Z")));
        }
        return Optional.empty();
    }

    /** 1.20.1 的 NbtUtils.readBlockPos(tag.getCompound(key)) 读不到时给原点，这里照旧 */
    public static BlockPos readOrOrigin(CompoundTag tag, String key) {
        return read(tag, key).orElse(BlockPos.ZERO);
    }
}
