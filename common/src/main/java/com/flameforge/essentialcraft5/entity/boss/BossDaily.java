package com.flameforge.essentialcraft5.entity.boss;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

// 用主世界的日序号：别的世界时间可以和主世界不同，按各自的算，换个世界打就能一天领两份
// 光看日序号不够：关了 doDaylightCycle 它不走，/time set day 会拨回 0；所以另记单调的 gameTime，满 24000 刻或倒退也算新的一天
public final class BossDaily {

    public static final long DAY_TICKS = 24_000L;
    public static final String TIME_SUFFIX = "_t";

    public record Stamp(long day, long gameTime) {

        public boolean isNewDaySince(long storedDay, long storedGameTime) {
            return day > storedDay || gameTime - storedGameTime >= DAY_TICKS || gameTime < storedGameTime;
        }
    }

    private BossDaily() {
    }

    public static long dayIndex(MinecraftServer server) {
        ServerLevel overworld = server == null ? null : server.overworld();
        return overworld == null ? 0L : dayIndex(overworld.getDayTime());
    }

    public static long dayIndex(long dayTime) {
        return Math.max(0L, dayTime) / DAY_TICKS;
    }

    public static long gameTime(MinecraftServer server) {
        ServerLevel overworld = server == null ? null : server.overworld();
        return overworld == null ? 0L : overworld.getGameTime();
    }

    public static Stamp now(MinecraftServer server) {
        return new Stamp(dayIndex(server), gameTime(server));
    }

    // 旧记录没有 _t，只按日序号比
    public static boolean usedToday(CompoundTag table, String key, Stamp now) {
        if (!table.contains(key, Tag.TAG_LONG)) {
            return false;
        }
        long day = table.getLong(key);
        String timeKey = key + TIME_SUFFIX;
        if (!table.contains(timeKey, Tag.TAG_LONG)) {
            return day >= now.day();
        }
        return !now.isNewDaySince(day, table.getLong(timeKey));
    }

    // 日序号只往大里改，往回拨时间不会把记录拨小
    public static void mark(CompoundTag table, String key, Stamp now) {
        long day = table.contains(key, Tag.TAG_LONG) ? Math.max(table.getLong(key), now.day()) : now.day();
        table.putLong(key, day);
        table.putLong(key + TIME_SUFFIX, now.gameTime());
    }
}
