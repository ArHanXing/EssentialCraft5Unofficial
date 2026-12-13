package com.flameforge.essentialcraft5.shim.common.util;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class BlockSnapshot {
    private final LevelAccessor level;
    private final BlockPos pos;
    private final BlockState state;
    private final int flag;
    private final CompoundTag tag;

    private BlockSnapshot(LevelAccessor level, BlockPos pos, int flag) {
        this.level = level;
        this.pos = pos.immutable();
        this.state = level.getBlockState(pos);
        this.flag = flag;
        BlockEntity blockEntity = level.getBlockEntity(pos);
        this.tag = blockEntity == null ? null : blockEntity.saveWithFullMetadata(level.registryAccess());
    }

    public static BlockSnapshot create(ResourceKey<Level> dimension, LevelAccessor level, BlockPos pos) {
        return create(dimension, level, pos, Block.UPDATE_ALL);
    }

    public static BlockSnapshot create(ResourceKey<Level> dimension, LevelAccessor level, BlockPos pos, int flag) {
        return new BlockSnapshot(level, pos, flag);
    }

    public BlockState getCurrentState() {
        return level.getBlockState(pos);
    }

    public BlockState getState() {
        return state;
    }

    public LevelAccessor getLevel() {
        return level;
    }

    public BlockPos getPos() {
        return pos;
    }

    public int getFlags() {
        return flag;
    }

    public CompoundTag getTag() {
        return tag;
    }

    public boolean restore(int flags) {
        BlockState current = getCurrentState();
        if (current != state && !level.setBlock(pos, state, flags | Block.UPDATE_SUPPRESS_DROPS)) {
            return false;
        }
        if (tag != null) {
            BlockEntity blockEntity = level.getBlockEntity(pos);
            if (blockEntity == null) {
                return false;
            }
            blockEntity.loadWithComponents(tag.copy(), level.registryAccess());
            blockEntity.setChanged();
        }
        return true;
    }
}
