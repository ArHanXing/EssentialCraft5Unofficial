package com.flameforge.essentialcraft5.util;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.gun.RayHitGate;
import com.flameforge.essentialcraft5.item.bauble.BaubleEffects;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import com.flameforge.essentialcraft5.event.damage.ECLivingHurtEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

// 看 LivingDamageEvent.Post：PvP、队伍、领地模组和混合端插件拦攻击都在它前面，走到这里的就是放行过的一下。
// 不靠假装打一下去问：混合端上 0 伤害也会发真的伤害事件，战斗标记插件会当真。反伤、饰品自己打出的、hurt 原值就是 0 的不算动过手。
// 到了受伤阶段（ECLivingHurtEvent）以后被挡掉、被取消的一下两种环境都算：混合端会按 0 发 LivingDamageEvent，纯 NeoForge 由 onCombatTagHurt 补记。
// 刻数用 server.getTickCount()，不受 /time 影响；重启后刻数从 0 算，比现在还晚的当过期。只在服务端线程读写。
@EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class ECCombatTags {

    public static final int MAX_PER_ATTACKER = 32;
    public static final int PRUNE_THRESHOLD = 256;
    public static final int PRUNE_INTERVAL = 600;
    // 和配置窗口的上限 1200 一致，上限改了这里跟着改
    public static final int MAX_AGE = 1200;

    public static final int MAX_PENDING_HURT = 256;
    public static final int MAX_ZERO_INPUT = 256;

    private record PendingHurt(ECLivingHurtEvent event, UUID attacker, UUID victim, int tick) {
    }

    private static final Map<UUID, Object2IntOpenHashMap<UUID>> LANDED = new HashMap<>();
    private static final List<PendingHurt> PENDING_HURT = Collections.synchronizedList(new ArrayList<>());
    private static final Set<DamageSource> ZERO_INPUT = ConcurrentHashMap.newKeySet();
    private static int size;
    private static int lastPrune;

    private ECCombatTags() {
    }

    public static void record(ServerPlayer attacker, ServerPlayer victim, int tick) {
        if (attacker instanceof FakePlayer || victim instanceof FakePlayer || attacker == victim) {
            return;
        }
        record(attacker.getUUID(), victim.getUUID(), tick);
    }

    // 调用方保证两边都是真玩家；GameTest 测上限时不用建几十个玩家
    public static synchronized void record(UUID attacker, UUID victim, int tick) {
        if (attacker.equals(victim)) {
            return;
        }
        Object2IntOpenHashMap<UUID> victims = LANDED.computeIfAbsent(attacker, id -> {
            Object2IntOpenHashMap<UUID> map = new Object2IntOpenHashMap<>();
            map.defaultReturnValue(-1);
            return map;
        });
        if (!victims.containsKey(victim)) {
            if (victims.size() >= MAX_PER_ATTACKER) {
                dropOldest(victims);
            }
            size++;
        }
        victims.put(victim, tick);
        if (size > PRUNE_THRESHOLD || tick - lastPrune >= PRUNE_INTERVAL || tick < lastPrune) {
            prune(tick);
        }
    }

    public static synchronized int lastLanded(UUID attacker, UUID victim) {
        Object2IntOpenHashMap<UUID> victims = LANDED.get(attacker);
        return victims == null ? -1 : victims.getInt(victim);
    }

    public static boolean landedEither(Player a, Player b, int now, int window) {
        return fresh(lastLanded(a.getUUID(), b.getUUID()), now, window) || fresh(lastLanded(b.getUUID(), a.getUUID()), now, window);
    }

    public static boolean inMutualCombat(Player a, Player b, int now, int window) {
        return fresh(lastLanded(a.getUUID(), b.getUUID()), now, window) && fresh(lastLanded(b.getUUID(), a.getUUID()), now, window);
    }

    static boolean fresh(int t, int now, int window) {
        if (t < 0) {
            return false;
        }
        int age = now - t;
        return age >= 0 && age <= window;
    }

    public static synchronized void forget(UUID player) {
        Object2IntOpenHashMap<UUID> own = LANDED.remove(player);
        if (own != null) {
            size -= own.size();
        }
        for (Iterator<Object2IntOpenHashMap<UUID>> it = LANDED.values().iterator(); it.hasNext(); ) {
            Object2IntOpenHashMap<UUID> victims = it.next();
            if (victims.removeInt(player) >= 0) {
                size--;
            }
            if (victims.isEmpty()) {
                it.remove();
            }
        }
    }

    // 要在伤害事件发生的当时问：饰品伤害、σ 反弹的作用域只在那一下的 hurt 里有效
    public static boolean countsAsAttack(DamageSource source) {
        return !ECDamageKinds.isReflected(source) && !BaubleEffects.isBaubleDamage();
    }

    public static synchronized void clearForTest() {
        LANDED.clear();
        PENDING_HURT.clear();
        ZERO_INPUT.clear();
        size = 0;
        lastPrune = 0;
    }

    private static void dropOldest(Object2IntOpenHashMap<UUID> victims) {
        UUID oldest = null;
        int oldestTick = Integer.MAX_VALUE;
        for (Object2IntMap.Entry<UUID> entry : victims.object2IntEntrySet()) {
            if (entry.getIntValue() < oldestTick) {
                oldestTick = entry.getIntValue();
                oldest = entry.getKey();
            }
        }
        if (oldest != null) {
            victims.removeInt(oldest);
            size--;
        }
    }

    private static void prune(int now) {
        lastPrune = now;
        for (Iterator<Object2IntOpenHashMap<UUID>> it = LANDED.values().iterator(); it.hasNext(); ) {
            Object2IntOpenHashMap<UUID> victims = it.next();
            int before = victims.size();
            victims.object2IntEntrySet().removeIf(entry -> !fresh(entry.getIntValue(), now, MAX_AGE));
            size -= before - victims.size();
            if (victims.isEmpty()) {
                it.remove();
            }
        }
    }

    // 读 getOriginalAmount，就是 hurt 收到的原值，别的监听器改了数值也不影响；本刻内同一个伤害源对象到了 onCombatTagDamage 也不记
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onCombatTagAttack(LivingIncomingDamageEvent event) {
        if (!(event.getOriginalAmount() > 0F) && event.getEntity() instanceof ServerPlayer && event.getSource().getEntity() instanceof ServerPlayer
                && ZERO_INPUT.size() < MAX_ZERO_INPUT) {
            ZERO_INPUT.add(event.getSource());
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onCombatTagDamage(LivingDamageEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer victim && !(victim instanceof FakePlayer)
                && event.getSource().getEntity() instanceof ServerPlayer attacker && !(attacker instanceof FakePlayer)
                && attacker != victim && countsAsAttack(event.getSource()) && !ZERO_INPUT.contains(event.getSource())) {
            record(attacker, victim, victim.server.getTickCount());
        }
    }

    // 纯 NeoForge 上被挡掉、被取消、改成 0 的一下到不了 LivingDamageEvent，在这里补记；
    // 混合端那边插件放行后会发 LivingDamageEvent(0)，由 onCombatTagDamage 记。
    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    public static void onCombatTagHurt(ECLivingHurtEvent event) {
        if (RayHitGate.isBukkitHybrid()
                || !(event.getEntity() instanceof ServerPlayer victim) || victim instanceof FakePlayer
                || !(event.getSource().getEntity() instanceof ServerPlayer attacker) || attacker instanceof FakePlayer
                || attacker == victim || !countsAsAttack(event.getSource())) {
            // 反伤要在这里当场判：σ 的反弹在本刻末打出，等到 flushPending 时作用域早就没了
            return;
        }
        int tick = victim.server.getTickCount();
        if (RayHitGate.hurtZeroed(event)) {
            record(attacker, victim, tick);
        } else if (PENDING_HURT.size() < MAX_PENDING_HURT) {
            PENDING_HURT.add(new PendingHurt(event, attacker.getUUID(), victim.getUUID(), tick));
        }
    }

    @SubscribeEvent
    public static void onCombatTagServerTick(ServerTickEvent.Post event) {
        ZERO_INPUT.clear();
        if (!PENDING_HURT.isEmpty()) {
            flushPending();
        }
    }

    public static int flushPending() {
        if (PENDING_HURT.isEmpty()) {
            return 0;
        }
        List<PendingHurt> batch = new ArrayList<>(PENDING_HURT);
        PENDING_HURT.clear();
        int recorded = 0;
        for (PendingHurt pending : batch) {
            if (RayHitGate.hurtZeroed(pending.event())) {
                record(pending.attacker(), pending.victim(), pending.tick());
                recorded++;
            }
        }
        return recorded;
    }

    @SubscribeEvent
    public static void onCombatTagLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            forget(player.getUUID());
        }
    }

    @SubscribeEvent
    public static void onCombatTagServerStopped(ServerStoppedEvent event) {
        clearForTest();
    }
}
