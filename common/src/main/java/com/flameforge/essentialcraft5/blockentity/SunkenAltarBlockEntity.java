package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.entity.boss.BossDaily;
import com.flameforge.essentialcraft5.registry.ECSunkenDistrict;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

// 今天召过照 BossDaily：日序号变大或离上次满 24 000 刻 gameTime 就算新的一天，
// /time set 往回拨不会多召一次，锁了日夜循环也不会一辈子只召一次。
public class SunkenAltarBlockEntity extends BlockEntity {

    public static final long NEVER = -1L;
    private static final String TAG_LAST_DAY = "last_day";
    private static final String TAG_LAST_GAME_TIME = "last_gt";

    private long lastDay = NEVER;
    private long lastGameTime = Long.MIN_VALUE;

    public SunkenAltarBlockEntity(BlockPos pos, BlockState state) {
        super(ECSunkenDistrict.SUNKEN_ALTAR_BE.get(), pos, state);
    }

    public long lastDay() {
        return lastDay;
    }

    public long lastGameTime() {
        return lastGameTime;
    }

    public boolean usedOn(BossDaily.Stamp now) {
        if (lastDay == NEVER) {
            return false;
        }
        if (lastGameTime == Long.MIN_VALUE) {
            return lastDay >= now.day();
        }
        return !now.isNewDaySince(lastDay, lastGameTime);
    }

    public void markUsed(BossDaily.Stamp now) {
        lastDay = Math.max(lastDay, now.day());
        lastGameTime = now.gameTime();
        setChanged();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (lastDay != NEVER) {
            tag.putLong(TAG_LAST_DAY, lastDay);
        }
        if (lastGameTime != Long.MIN_VALUE) {
            tag.putLong(TAG_LAST_GAME_TIME, lastGameTime);
        }
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        lastDay = tag.contains(TAG_LAST_DAY, Tag.TAG_LONG) ? tag.getLong(TAG_LAST_DAY) : NEVER;
        lastGameTime = tag.contains(TAG_LAST_GAME_TIME, Tag.TAG_LONG) ? tag.getLong(TAG_LAST_GAME_TIME) : Long.MIN_VALUE;
    }
}
