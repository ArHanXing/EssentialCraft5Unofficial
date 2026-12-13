package com.flameforge.essentialcraft5.player;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.IPlayerData;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

// 存在玩家数据的 mob_ledger 里，getMobLedger 返回的就是存着的标签，原地改；只在服务端、不同步，死亡、换维度、重登都接着算。
// 时钟按在线刻走，下线不走：5 分钟一个小桶、共 12 个，所有计数共用这个时钟，每条计数是 12 格整数数组，第 i 格对应第 i（模 12）个小桶。
// 跨进新的小桶时把那一格清零，全 0 的数组整条删掉；合计 12 格就是最近 55~60 分钟在线时间里的数。
// 同一只怪的同一组只记一次（条件里去重）；同种计数给同调的「同种每小时前 30 只全额」用，关服重开也接着算。
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class MobKillLedger {

    public static final int BUCKETS = 12;
    public static final int BUCKET_TICKS = 6_000;
    public static final int WINDOW_TICKS = BUCKETS * BUCKET_TICKS;
    public static final int TICK_STEP = 20;

    public static final String KEY_CLOCK = "c";
    public static final String KEY_GROUPS = "g";
    public static final String KEY_TYPES = "t";

    private MobKillLedger() {
    }

    public static long clock(IPlayerData data) {
        return data.getMobLedger().getLong(KEY_CLOCK);
    }

    public static void advance(IPlayerData data, long ticks) {
        if (ticks <= 0L) {
            return;
        }
        CompoundTag ledger = data.getMobLedger();
        long before = ledger.getLong(KEY_CLOCK);
        long after = before + ticks;
        ledger.putLong(KEY_CLOCK, after);
        long fromBucket = Math.floorDiv(before, BUCKET_TICKS);
        long toBucket = Math.floorDiv(after, BUCKET_TICKS);
        if (toBucket == fromBucket) {
            return;
        }
        long first = Math.max(fromBucket + 1, toBucket - BUCKETS + 1);
        for (String key : new String[]{KEY_GROUPS, KEY_TYPES}) {
            if (!ledger.contains(key, Tag.TAG_COMPOUND)) {
                continue;
            }
            CompoundTag counts = ledger.getCompound(key);
            List<String> empty = new ArrayList<>();
            for (String name : counts.getAllKeys()) {
                int[] slots = slots(counts, name);
                for (long bucket = first; bucket <= toBucket; bucket++) {
                    slots[slot(bucket)] = 0;
                }
                if (sum(slots) == 0) {
                    empty.add(name);
                } else {
                    counts.putIntArray(name, slots);
                }
            }
            empty.forEach(counts::remove);
            if (counts.isEmpty()) {
                ledger.remove(key);
            }
        }
    }

    public static int kills(IPlayerData data, String group) {
        return count(data, KEY_GROUPS, group);
    }

    public static void addKill(IPlayerData data, String group) {
        add(data, KEY_GROUPS, group);
    }

    public static int typeCount(IPlayerData data, EntityType<?> type) {
        String id = typeId(type);
        return id == null ? 0 : count(data, KEY_TYPES, id);
    }

    public static void addType(IPlayerData data, EntityType<?> type) {
        String id = typeId(type);
        if (id != null) {
            add(data, KEY_TYPES, id);
        }
    }

    public static void clearTypes(IPlayerData data) {
        data.getMobLedger().remove(KEY_TYPES);
    }

    @Nullable
    private static String typeId(EntityType<?> type) {
        ResourceLocation id = ForgeRegistries.ENTITY_TYPES.getKey(type);
        return id == null ? null : id.toString();
    }

    private static int count(IPlayerData data, String key, String name) {
        CompoundTag ledger = data.getMobLedger();
        if (!ledger.contains(key, Tag.TAG_COMPOUND)) {
            return 0;
        }
        CompoundTag counts = ledger.getCompound(key);
        return counts.contains(name, Tag.TAG_INT_ARRAY) ? sum(slots(counts, name)) : 0;
    }

    private static void add(IPlayerData data, String key, String name) {
        CompoundTag ledger = data.getMobLedger();
        CompoundTag counts = ledger.getCompound(key);
        int[] slots = slots(counts, name);
        int slot = slot(Math.floorDiv(ledger.getLong(KEY_CLOCK), BUCKET_TICKS));
        if (slots[slot] < Integer.MAX_VALUE) {
            slots[slot]++;
        }
        counts.putIntArray(name, slots);
        ledger.put(key, counts);
    }

    private static int[] slots(CompoundTag counts, String name) {
        int[] stored = counts.getIntArray(name);
        return stored.length == BUCKETS ? stored : new int[BUCKETS];
    }

    private static int slot(long bucket) {
        return (int) Math.floorMod(bucket, (long) BUCKETS);
    }

    private static int sum(int[] slots) {
        long total = 0L;
        for (int value : slots) {
            total += value;
        }
        return (int) Math.min(Integer.MAX_VALUE, total);
    }

    @SubscribeEvent
    public static void onMobLedgerPlayerTick(TickEvent.PlayerTickEvent event) {
        Player player = event.player;
        if (event.phase != TickEvent.Phase.END || player.level().isClientSide() || player.tickCount % TICK_STEP != 0
                || !ECProtection.isRealPlayer(player)) {
            return;
        }
        IPlayerData data = PlayerDataEvents.get(player);
        if (data != null) {
            advance(data, TICK_STEP);
        }
    }
}
