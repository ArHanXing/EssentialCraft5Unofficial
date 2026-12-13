package com.flameforge.essentialcraft5.mru;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.CorruptionEffects;
import com.flameforge.essentialcraft5.blockentity.MRUBlockEntity;
import com.flameforge.essentialcraft5.corruption.MRUCorruption;
import com.flameforge.essentialcraft5.entity.MRUPresenceEntity;
import com.flameforge.essentialcraft5.util.ECProtection;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

// 泄漏先按位置攒着，每 20 tick 统一结算：原作每台机器每 tick 在 64×32×64 的范围里找实体。
// 取到 0 也给玩家叠一层，不然泄漏上限 1 的机器只有一半 tick 在叠，正好被自然衰减抵消。
// 区块已经卸载就作废这笔：不能为结算加载区块，也不能在没加载实体的地方另凝一团，会和已有的重复。
// respect_claims 开着时只汇进泄漏方能动的聚集体、MRU 腐化只叠给主人；每问一次都是对那一格发破坏事件，只在主人在线、没记过或过期时问。
public final class ECCorruption {

    public static final int SETTLE_INTERVAL = 20;
    /** 原作 getClosestMRUCU(w, p, 32)：水平 ±32、竖直 ±16 */
    public static final int SEARCH_RADIUS = 32;
    public static final int MAX_FEED_TRIES = 4;
    /** 机器上「这团能不能汇」的结论记多久（游戏刻，1 小时） */
    public static final int FEED_RECORD_TICKS = 72_000;
    public static final int MAX_DEFERRALS = 3;
    /** 原作 new AxisAlignedBB(p).grow(6, 3, 6) */
    private static final double EFFECT_RANGE_XZ = 6D;
    private static final double EFFECT_RANGE_Y = 3D;

    private static final class Pending {
        int amount;
        int calls;
        @Nullable
        UUID actor;
        /** 走过带「谁漏的」的重载（仪式）：这时没有人（发射器吐的钻石）也不能随便汇进别人的聚集体 */
        boolean attributed;
        int deferred;
    }

    /** 选汇进哪团的结果：target 为 null 时 retry 表示「主人在线、只是这一轮问不出来」 */
    private record Choice(@Nullable MRUPresenceEntity target, boolean retry) {
        static final Choice NONE = new Choice(null, false);
    }

    /** 外层各维度的 tick 都会来取，里层那张只有本维度自己的 tick 读写 */
    private static final Map<ResourceKey<Level>, Long2ObjectOpenHashMap<Pending>> PENDING = new ConcurrentHashMap<>();

    private ECCorruption() {
    }

    /** 原作 randomIncreaseCorruptionAt：泄漏 0~maxAmount 之间的随机量；取到 0 也算一次（照样给附近玩家叠效果） */
    public static void randomIncreaseAt(Level level, BlockPos pos, RandomSource random, int maxAmount) {
        if (maxAmount <= 0) {
            return;
        }
        record(level, pos, maxAmount == Integer.MAX_VALUE ? random.nextInt(maxAmount) : random.nextInt(maxAmount + 1));
    }

    public static void increaseAt(Level level, BlockPos pos, int amount) {
        if (amount > 0) {
            record(level, pos, amount);
        }
    }

    // 记下是谁漏的：结算时只汇进他能动的聚集体，MRU 腐化只叠给他；传 null 的只汇进泄漏点那一格的。
    public static void increaseAt(Level level, BlockPos pos, int amount, @Nullable Player actor) {
        if (amount > 0) {
            Pending pending = record(level, pos, amount);
            if (pending != null) {
                pending.attributed = true;
                if (actor != null) {
                    pending.actor = actor.getUUID();
                }
            }
        }
    }

    @Nullable
    private static Pending record(Level level, BlockPos pos, int amount) {
        if (amount < 0 || !(level instanceof ServerLevel)) {
            return null;
        }
        Long2ObjectOpenHashMap<Pending> byPos = PENDING.computeIfAbsent(level.dimension(), key -> new Long2ObjectOpenHashMap<>());
        long key = pos.asLong();
        Pending pending = byPos.get(key);
        if (pending == null) {
            pending = new Pending();
            byPos.put(key, pending);
        }
        pending.amount = (int) Math.min(Integer.MAX_VALUE, (long) pending.amount + amount);
        pending.calls++;
        return pending;
    }

    public static void settle(ServerLevel level) {
        settle(level, level.players());
    }

    // GameTest 的真玩家不在 level.players() 里，由测试传进来
    public static void settle(ServerLevel level, List<? extends ServerPlayer> players) {
        // 先整张表拿出来再处理：结算过程中如果又有泄漏进来（含往后挪的），记到新表里，下一轮再算
        Long2ObjectOpenHashMap<Pending> byPos = PENDING.remove(level.dimension());
        if (byPos == null || byPos.isEmpty()) {
            return;
        }
        for (Long2ObjectMap.Entry<Pending> entry : byPos.long2ObjectEntrySet()) {
            settleAt(level, BlockPos.of(entry.getLongKey()), entry.getValue(), players);
        }
    }

    private static void settleAt(ServerLevel level, BlockPos pos, Pending pending, List<? extends ServerPlayer> players) {
        if (!level.areEntitiesLoaded(ChunkPos.asLong(pos))) {
            return;
        }
        if (pending.amount > 0) {
            Choice choice = chooseTarget(level, pos, pending);
            if (choice.target() != null) {
                choice.target().getStorage().addMRU(pending.amount, true);
            } else if (choice.retry() && pending.deferred < MAX_DEFERRALS) {
                defer(level, pos, pending);
            } else {
                RandomSource random = level.getRandom();
                float balance = 1F + random.nextFloat() - random.nextFloat();
                level.addFreshEntity(MRUPresenceEntity.create(level, pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D,
                        pending.amount, balance, true, false));
            }
        }
        AABB range = new AABB(pos).inflate(EFFECT_RANGE_XZ, EFFECT_RANGE_Y, EFFECT_RANGE_XZ);
        Predicate<ServerPlayer> recipient = stackRecipients(level, pos, pending);
        for (ServerPlayer player : players) {
            if (!player.isCreative() && !player.isSpectator() && player.isAlive() && range.intersects(player.getBoundingBox())
                    && recipient.test(player)) {
                MRUCorruption.stack(player, pending.calls);
            }
        }
    }

    /** 这一轮问不出结论：泄漏量（不含叠效果的次数，那一步这一轮已经做了）留到下一轮 */
    private static void defer(ServerLevel level, BlockPos pos, Pending pending) {
        Pending next = record(level, pos, pending.amount);
        if (next != null) {
            next.calls--;   // record 记了一次调用；叠效果的次数这一轮已经用掉了
            next.attributed |= pending.attributed;
            if (next.actor == null) {
                next.actor = pending.actor;
            }
            next.deferred = Math.max(next.deferred, pending.deferred + 1);
        }
    }

    private static Choice chooseTarget(ServerLevel level, BlockPos pos, Pending pending) {
        if (!CorruptionEffects.respectClaims()) {
            return new Choice(MRUPresenceEntity.findClosest(level, pos, SEARCH_RADIUS), false);
        }
        MRUBlockEntity machine = level.getBlockEntity(pos) instanceof MRUBlockEntity found ? found : null;
        if (machine == null && !pending.attributed) {
            return new Choice(MRUPresenceEntity.findClosest(level, pos, SEARCH_RADIUS), false);   // 别的模组直接调本类，照旧
        }
        List<MRUPresenceEntity> near = MRUPresenceEntity.findNear(level, pos, SEARCH_RADIUS);
        if (near.isEmpty()) {
            return Choice.NONE;
        }
        for (MRUPresenceEntity presence : near) {
            if (presence.blockPosition().equals(pos)) {
                return new Choice(presence, false);   // 就是在这里凝出来的那团：不问
            }
        }
        if (machine != null) {
            ServerPlayer owner = ECProtection.onlineOwner(machine);
            boolean undecided = false;
            for (int i = 0; i < near.size() && i < MAX_FEED_TRIES; i++) {
                ECProtection.Verdict verdict = feedVerdict(level, machine, owner, near.get(i));
                if (verdict == ECProtection.Verdict.ALLOW) {
                    return new Choice(near.get(i), false);
                }
                undecided |= verdict == ECProtection.Verdict.UNKNOWN && owner != null;
            }
            return new Choice(null, undecided);
        }
        ServerPlayer actor = pending.actor == null ? null : ECProtection.onlinePlayer(level.getServer(), pending.actor);
        if (actor == null) {
            return Choice.NONE;   // 没有人（发射器）或人已下线：只汇进泄漏点那一格的，上面没找到
        }
        boolean undecided = false;
        for (int i = 0; i < near.size() && i < MAX_FEED_TRIES; i++) {
            ECProtection.Verdict verdict = ECProtection.check(actor, level, near.get(i).blockPosition(), null);
            if (verdict == ECProtection.Verdict.ALLOW) {
                return new Choice(near.get(i), false);
            }
            undecided |= verdict == ECProtection.Verdict.UNKNOWN;
        }
        return new Choice(null, undecided);
    }

    // 主人在线、没记过或过期了才探测：每问一次就是对那一格发一次破坏事件，混合端插件会当成他真挖了一格。
    private static ECProtection.Verdict feedVerdict(ServerLevel level, MRUBlockEntity machine, @Nullable ServerPlayer owner, MRUPresenceEntity presence) {
        LeakFeedRecord record = machine.leakFeedRecord();
        long now = level.getGameTime();
        BlockPos target = presence.blockPosition();
        if (owner != null) {
            Boolean known = owner.getUUID().equals(record.by()) ? record.lookup(presence.getUUID(), target.asLong(), now, false) : null;
            if (known != null) {
                return known ? ECProtection.Verdict.ALLOW : ECProtection.Verdict.DENY;
            }
            ECProtection.Verdict verdict = ECProtection.check(owner, level, target, machine);
            if (verdict != ECProtection.Verdict.UNKNOWN) {
                record.put(owner.getUUID(), presence.getUUID(), target.asLong(), verdict == ECProtection.Verdict.ALLOW, now + FEED_RECORD_TICKS);
                level.blockEntityChanged(machine.getBlockPos());   // 记录要存盘；不通知比较器
            } else if (owner.getUUID().equals(record.by())
                    && Boolean.TRUE.equals(record.lookup(presence.getUUID(), target.asLong(), now, true))) {
                return ECProtection.Verdict.ALLOW;   // 这一刻问不出来（预算用完）：过期的「能动」先照认，下次再问
            }
            return verdict;
        }
        UUID recorded = machine.getOwner();
        if (recorded == null) {
            return ECProtection.Verdict.DENY;
        }
        if (!ECProtection.Config.requireOwnerOnline()) {
            return ECProtection.Verdict.ALLOW;
        }
        Boolean known = recorded.equals(record.by()) ? record.lookup(presence.getUUID(), target.asLong(), now, true) : null;
        return Boolean.TRUE.equals(known) ? ECProtection.Verdict.ALLOW : ECProtection.Verdict.UNKNOWN;
    }

    private static Predicate<ServerPlayer> stackRecipients(ServerLevel level, BlockPos pos, Pending pending) {
        if (!CorruptionEffects.respectClaims()) {
            return player -> true;
        }
        UUID only;
        if (level.getBlockEntity(pos) instanceof MRUBlockEntity machine) {
            ServerPlayer owner = ECProtection.onlineOwner(machine);
            only = owner == null ? null : owner.getUUID();
        } else if (pending.attributed) {
            only = pending.actor;
        } else {
            return player -> true;
        }
        return player -> !ECProtection.isRealPlayer(player) || only != null && only.equals(player.getUUID());
    }

    // 维度卸载、服务器关闭时丢掉没结算的泄漏，单人换存档时不能带过去
    @Mod.EventBusSubscriber(modid = EssentialCraft5.MODID)
    public static final class Events {

        private Events() {
        }

        @SubscribeEvent
        public static void onLevelTick(TickEvent.LevelTickEvent event) {
            if (event.phase == TickEvent.Phase.END && event.level instanceof ServerLevel level
                    && level.getGameTime() % SETTLE_INTERVAL == 0) {
                settle(level);
            }
        }

        @SubscribeEvent
        public static void onLevelUnload(LevelEvent.Unload event) {
            if (event.getLevel() instanceof ServerLevel level) {
                PENDING.remove(level.dimension());
            }
        }

        @SubscribeEvent
        public static void onServerStopped(ServerStoppedEvent event) {
            PENDING.clear();
        }
    }
}
