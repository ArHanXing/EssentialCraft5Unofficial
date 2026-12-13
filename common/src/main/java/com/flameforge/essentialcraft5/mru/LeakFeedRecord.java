package com.flameforge.essentialcraft5.mru;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

// 问一次就是以主人身份对那一格发一次破坏事件，混合端插件会当成他真挖了一格，所以结论要记下来、要存盘。
// 重启后主人不在线也认以前问出「能动」的那团，不然机器会在旁边另凝一团。
// 聚集体被挪到别的格子以后这条不算数；机器换了主人整份清掉。
public final class LeakFeedRecord {

    public static final String TAG = "leak_feed";
    /** 每台机器最多记几团：泄漏一次最多试 {@link ECCorruption#MAX_FEED_TRIES} 团 */
    public static final int MAX_ENTRIES = 4;

    private record Entry(UUID presence, long cell, boolean allowed, long until) {
    }

    @Nullable
    private UUID by;
    private final List<Entry> entries = new ArrayList<>(MAX_ENTRIES);

    @Nullable
    public UUID by() {
        return by;
    }

    @Nullable
    public Boolean lookup(UUID presence, long cell, long now, boolean ignoreExpiry) {
        for (Entry entry : entries) {
            if (entry.presence.equals(presence)) {
                if (entry.cell != cell || !ignoreExpiry && entry.until - now <= 0) {
                    return null;
                }
                return entry.allowed;
            }
        }
        return null;
    }

    public void put(UUID owner, UUID presence, long cell, boolean allowed, long until) {
        if (!owner.equals(by)) {
            entries.clear();
            by = owner;
        }
        entries.removeIf(entry -> entry.presence.equals(presence));
        if (entries.size() >= MAX_ENTRIES) {
            Entry oldest = entries.get(0);
            for (Entry entry : entries) {
                if (entry.until < oldest.until) {
                    oldest = entry;
                }
            }
            entries.remove(oldest);
        }
        entries.add(new Entry(presence, cell, allowed, until));
    }

    public void clear() {
        entries.clear();
        by = null;
    }

    public boolean isEmpty() {
        return entries.isEmpty();
    }

    public int size() {
        return entries.size();
    }

    // 空的不写，老存档格式不变
    public void save(CompoundTag tag) {
        if (by == null || entries.isEmpty()) {
            return;
        }
        CompoundTag record = new CompoundTag();
        record.putUUID("by", by);
        ListTag list = new ListTag();
        for (Entry entry : entries) {
            CompoundTag item = new CompoundTag();
            item.putUUID("presence", entry.presence);
            item.putLong("cell", entry.cell);
            item.putBoolean("allowed", entry.allowed);
            item.putLong("until", entry.until);
            list.add(item);
        }
        record.put("entries", list);
        tag.put(TAG, record);
    }

    public void load(CompoundTag tag) {
        clear();
        if (!tag.contains(TAG, Tag.TAG_COMPOUND)) {
            return;
        }
        CompoundTag record = tag.getCompound(TAG);
        if (!record.hasUUID("by")) {
            return;
        }
        by = record.getUUID("by");
        ListTag list = record.getList("entries", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size() && entries.size() < MAX_ENTRIES; i++) {
            CompoundTag item = list.getCompound(i);
            if (item.hasUUID("presence")) {
                entries.add(new Entry(item.getUUID("presence"), item.getLong("cell"), item.getBoolean("allowed"), item.getLong("until")));
            }
        }
        if (entries.isEmpty()) {
            by = null;
        }
    }

    public void ageForTest(long ticks) {
        entries.replaceAll(entry -> new Entry(entry.presence, entry.cell, entry.allowed, entry.until - ticks));
    }
}
