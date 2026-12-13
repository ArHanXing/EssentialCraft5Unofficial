package com.flameforge.essentialcraft5.util;

import com.flameforge.essentialcraft5.blockentity.MRUBlockEntity;
import it.unimi.dsi.fastutil.longs.Long2IntMap;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.Objects;
import java.util.UUID;

// 线圈（半径最多 32）、恶魔（12）的射程会伸进邻居的领地，伤害不带攻击者或攻击者是恶魔，PvP、领地规则都管不到，只能以主人身份探测那一格。
// 混合端上每次探测都是真的破坏事件：被拒时主人会收到没有权限的提示，能动时会被统计插件当成挖了一格，所以两种结论都记下，记着时不再探测。
// 只往先不打的方向用：没记过、过期的格子主人在线才探测，离线时不打；关了 require_owner_online 时离线放行，和 checkAsOwner 一致。
// 一次要问很多格的（线圈一次放电、恶魔一次清怪）先 peek，已知不能动的跳过，再自己限制每次新探测几格。只在服务端线程上用。
public final class OwnerCellMemory {

    // 主人在线时探测成能动的格子，主人离线后还认这么久
    public static final int REMEMBER_TICKS = 72_000;
    // 主人在线时，能动的记录这么久以内直接用、不再探测
    public static final int RECHECK_TICKS = 6_000;
    // 这段时间里不再探测，主人在不在线都按不能动算
    public static final int DENY_TICKS = 6_000;
    public static final int MAX_CELLS = 4096;

    private final Long2IntOpenHashMap allowedAt = new Long2IntOpenHashMap();
    private final Long2IntOpenHashMap deniedAt = new Long2IntOpenHashMap();
    @Nullable
    private ResourceKey<Level> dimension;
    @Nullable
    private UUID memoryOwner;

    // 只有 ALLOW 才下手
    public ECProtection.Verdict check(MRUBlockEntity machine, BlockPos pos) {
        if (!(machine.getLevel() instanceof ServerLevel level)) {
            return ECProtection.Verdict.DENY;
        }
        return resolve(level, ECProtection.onlineOwner(machine), machine.getOwner(), pos, machine, true);
    }

    // caller 分探测预算，一般传实体自己
    public ECProtection.Verdict check(Level level, @Nullable UUID owner, BlockPos pos, Object caller) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return ECProtection.Verdict.DENY;
        }
        return resolve(serverLevel, ECProtection.onlineActing(serverLevel.getServer(), owner), owner, pos, caller, true);
    }

    // UNKNOWN：主人在线时要探测一次才知道，主人离线时就是不打
    public ECProtection.Verdict peek(MRUBlockEntity machine, BlockPos pos) {
        if (!(machine.getLevel() instanceof ServerLevel level)) {
            return ECProtection.Verdict.DENY;
        }
        return resolve(level, ECProtection.onlineOwner(machine), machine.getOwner(), pos, null, false);
    }

    public ECProtection.Verdict peek(Level level, @Nullable UUID owner, BlockPos pos) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return ECProtection.Verdict.DENY;
        }
        return resolve(serverLevel, ECProtection.onlineActing(serverLevel.getServer(), owner), owner, pos, null, false);
    }

    private ECProtection.Verdict resolve(ServerLevel level, @Nullable ServerPlayer online, @Nullable UUID recorded, BlockPos pos,
                                         @Nullable Object caller, boolean probe) {
        if (online == null && recorded == null) {
            return ECProtection.Verdict.DENY;
        }
        UUID owner = online != null ? online.getUUID() : recorded;
        long key = pos.asLong();
        int now = now(level);
        boolean scoped = level.dimension() == dimension && owner.equals(memoryOwner);
        if (scoped && fresh(deniedAt, key, now, DENY_TICKS)) {
            return ECProtection.Verdict.DENY;
        }
        if (online == null) {
            if (!ECProtection.Config.requireOwnerOnline()) {
                return ECProtection.Verdict.ALLOW;
            }
            return scoped && fresh(allowedAt, key, now, REMEMBER_TICKS) ? ECProtection.Verdict.ALLOW : ECProtection.Verdict.UNKNOWN;
        }
        if (scoped && fresh(allowedAt, key, now, RECHECK_TICKS)) {
            return ECProtection.Verdict.ALLOW;
        }
        return probe ? probe(online, level, pos, caller) : ECProtection.Verdict.UNKNOWN;
    }

    private ECProtection.Verdict probe(ServerPlayer player, ServerLevel level, BlockPos pos, @Nullable Object caller) {
        ECProtection.Verdict verdict = ECProtection.check(player, level, pos, caller);
        if (verdict != ECProtection.Verdict.UNKNOWN) {
            record(level, pos, player.getUUID(), verdict == ECProtection.Verdict.ALLOW);
        }
        return verdict;
    }

    private void record(ServerLevel level, BlockPos pos, UUID owner, boolean allowed) {
        if (level.dimension() != dimension || !Objects.equals(owner, memoryOwner)) {
            allowedAt.clear();
            deniedAt.clear();
            dimension = level.dimension();
            memoryOwner = owner;
        }
        long key = pos.asLong();
        int now = now(level);
        if (allowed) {
            deniedAt.remove(key);
            put(allowedAt, key, now, REMEMBER_TICKS);
        } else {
            allowedAt.remove(key);
            put(deniedAt, key, now, DENY_TICKS);
        }
    }

    private static boolean fresh(Long2IntOpenHashMap table, long key, int now, int lifetime) {
        if (!table.containsKey(key)) {
            return false;
        }
        int age = now - table.get(key);
        return age >= 0 && age < lifetime;
    }

    // 满了先删过期的（含比现在还晚的：单人换存档时服务器刻从 0 重新数），还满再删最早记下的一半。
    // 不整份清空：不然攒满时主人刚好下线，离线时就只剩清空以后这几分钟记下的格子。
    private static void put(Long2IntOpenHashMap table, long key, int now, int lifetime) {
        if (table.size() >= MAX_CELLS && !table.containsKey(key)) {
            table.long2IntEntrySet().removeIf(entry -> {
                int age = now - entry.getIntValue();
                return age < 0 || age >= lifetime;
            });
            if (table.size() >= MAX_CELLS) {
                int[] ages = new int[table.size()];
                int i = 0;
                for (int at : table.values()) {
                    ages[i++] = now - at;
                }
                Arrays.sort(ages);
                // 年龄从小到大：年龄 ≥ 中位数的删掉，留下最新的一半；最新的那一刻就占了一半以上时只删比它旧的
                int median = ages[ages.length / 2];
                int cut = median == ages[0] ? median + 1 : median;
                table.long2IntEntrySet().removeIf(entry -> now - entry.getIntValue() >= cut);
                if (table.size() >= MAX_CELLS) {
                    // 全是同一刻记下的（正常用法到不了：每刻探测有预算）
                    table.clear();
                }
            }
        }
        table.put(key, now);
    }

    private static int now(ServerLevel level) {
        return level.getServer().getTickCount();
    }

    public int size() {
        return allowedAt.size();
    }

    public int deniedSize() {
        return deniedAt.size();
    }

    public boolean remembers(Level level, BlockPos pos) {
        return level instanceof ServerLevel serverLevel && level.dimension() == dimension
                && fresh(allowedAt, pos.asLong(), now(serverLevel), REMEMBER_TICKS);
    }

    public boolean remembersDenied(Level level, BlockPos pos) {
        return level instanceof ServerLevel serverLevel && level.dimension() == dimension
                && fresh(deniedAt, pos.asLong(), now(serverLevel), DENY_TICKS);
    }

    public void clear() {
        allowedAt.clear();
        deniedAt.clear();
        dimension = null;
        memoryOwner = null;
    }

    public void ageForTest(int ticks) {
        for (Long2IntOpenHashMap table : Arrays.asList(allowedAt, deniedAt)) {
            for (Long2IntMap.Entry entry : table.long2IntEntrySet()) {
                entry.setValue(entry.getIntValue() - ticks);
            }
        }
    }

    public void recordForTest(ServerLevel level, BlockPos pos, UUID owner, boolean allowed) {
        record(level, pos, owner, allowed);
    }
}
