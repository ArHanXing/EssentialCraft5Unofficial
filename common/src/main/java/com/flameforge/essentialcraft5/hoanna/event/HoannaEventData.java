package com.flameforge.essentialcraft5.hoanna.event;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

// 原作是全局 static 加世界根目录的 EC3Data.dat，单人游戏里集成服和客户端共用一份；这里挂在海纳尔的 ServerLevel 上，客户端靠包同步。
// event 存的是 HoannaEvent.id()，上线后不许改编号。lastSeenTick、lastDusk 不存盘：没人时维度不计时，有人回来时补上的日期变化不算黎明、黄昏。
// storm_dawn 让风暴截到黎明，没人时停住、/time 往后拨都按它结束；缺它的旧存档在第一刻按当时的下一个黎明补上，格式版本不变。
// GameTest 里被当成海纳尔的超平坦主世界也会有一份，测试开了事件要在 finally 里停掉。
public final class HoannaEventData extends SavedData {

    public static final String NAME = "essentialcraft5_hoanna_events";
    public static final long UNSET_DAY = Long.MIN_VALUE;
    public static final int VERSION = 1;

    private HoannaEvent event = HoannaEvent.NONE;
    private int remaining;
    private int total;
    private long lastDay = UNSET_DAY;
    long lastSeenTick = Long.MIN_VALUE;
    long lastDusk = UNSET_DAY;
    private long stormDawn = UNSET_DAY;

    public HoannaEventData() {
    }

    // 调用方保证是海纳尔，否则会在别的世界建一份空的
    public static HoannaEventData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(FACTORY, NAME);
    }

    public static final SavedData.Factory<HoannaEventData> FACTORY =
            new SavedData.Factory<>(HoannaEventData::new, (tag, registries) -> load(tag));

    public static HoannaEventData load(CompoundTag tag) {
        HoannaEventData data = new HoannaEventData();
        data.event = HoannaEvent.fromId(tag.getInt("event"));
        data.total = Math.max(0, tag.getInt("total"));
        data.remaining = Math.max(0, Math.min(tag.getInt("remaining"), data.total));
        if (data.event.isNone() || data.total <= 0 || data.remaining <= 0) {
            data.event = HoannaEvent.NONE;
            data.remaining = 0;
            data.total = 0;
        }
        data.lastDay = tag.contains("last_day") ? tag.getLong("last_day") : UNSET_DAY;
        data.stormDawn = data.event == HoannaEvent.LEY_STORM && tag.contains("storm_dawn") ? tag.getLong("storm_dawn") : UNSET_DAY;
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("version", VERSION);
        tag.putInt("event", event.id());
        tag.putInt("remaining", remaining);
        tag.putInt("total", total);
        if (lastDay != UNSET_DAY) {
            tag.putLong("last_day", lastDay);
        }
        if (event == HoannaEvent.LEY_STORM && stormDawn != UNSET_DAY) {
            tag.putLong("storm_dawn", stormDawn);
        }
        return tag;
    }

    public HoannaEvent event() {
        return event;
    }

    public int remaining() {
        return remaining;
    }

    public int total() {
        return total;
    }

    public long lastDay() {
        return lastDay;
    }

    // 旧存档还没补上时也是 UNSET_DAY
    public long stormDawn() {
        return event == HoannaEvent.LEY_STORM ? stormDawn : UNSET_DAY;
    }

    void setStormDawn(long dawn) {
        if (stormDawn != dawn) {
            stormDawn = dawn;
            setDirty();
        }
    }

    public boolean active() {
        return !event.isNone();
    }

    void begin(HoannaEvent event, int ticks) {
        if (event.isNone() || ticks <= 0) {
            clear();
            return;
        }
        this.event = event;
        this.total = ticks;
        this.remaining = ticks;
        this.stormDawn = UNSET_DAY;
        setDirty();
    }

    // 总时长不动：客户端进度条按剩余 / 总时长画
    void limitRemaining(int max) {
        if (!event.isNone() && max >= 1 && remaining > max) {
            remaining = max;
            setDirty();
        }
    }

    int countDown() {
        if (remaining > 0) {
            remaining--;
        }
        return remaining;
    }

    void clear() {
        if (!event.isNone() || remaining != 0 || total != 0) {
            event = HoannaEvent.NONE;
            remaining = 0;
            total = 0;
            stormDawn = UNSET_DAY;
            setDirty();
        }
    }

    void setLastDay(long day) {
        if (lastDay != day) {
            lastDay = day;
            setDirty();
        }
    }
}
