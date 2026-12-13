package com.flameforge.essentialcraft5.item.attunement;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.IPlayerData;
import com.flameforge.essentialcraft5.api.MatrixRanks;
import com.flameforge.essentialcraft5.corruption.CorruptionTicker;
import com.flameforge.essentialcraft5.entity.boss.BossTier;
import com.flameforge.essentialcraft5.entity.boss.ECBoss;
import com.flameforge.essentialcraft5.item.bauble.BaubleEffects;
import com.flameforge.essentialcraft5.item.ember.InlayEvents;
import com.flameforge.essentialcraft5.player.MobKillLedger;
import com.flameforge.essentialcraft5.player.PlayerDataEvents;
import com.flameforge.essentialcraft5.registry.ECGuns;
import com.flameforge.essentialcraft5.registry.ECTags;
import com.flameforge.essentialcraft5.util.ECDamageKinds;
import com.flameforge.essentialcraft5.util.ECLandedHit;
import com.flameforge.essentialcraft5.util.ECProtection;
import com.flameforge.essentialcraft5.util.SpawnOrigin;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.ToIntFunction;

// 只在伤害真的打实以后记（LivingDamageEvent.Post，打实照 ECLandedHit.landed）；护盾、闪避、偏转整下吃掉的那一下没有这个事件，由那几处调 armorHitAbsorbed。
// 反伤、觉醒范围伤害、饰品自己打出的伤害不算本人亲手打的，靠打出时的作用域标记认：不然穿全套宅男站着不动，反伤打回去就同时满足两份，挂机也能攒满。
// 防挂机：同一只生物一生给每名玩家的点数有上限（记在生物持久数据里，随实体存盘），同种实体每小时前 30 只全额、之后减半；都在预算封顶之前折。
// 点数先记在内存里，每 40 刻、下线、死亡、换维度时写回；离开装备槽的不追着写（LivingEquipmentChangeEvent 的 from 是副本），最多丢 40 刻的点。
@EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class AttunementGains {

    public static final int RECIPROCAL_TICKS = 200;
    public static final int SAME_ATTACKER_TICKS = 10;
    public static final int ARMOR_CAP_PER_CREATURE = 5;
    public static final int WEAPON_HIT_CAP_PER_CREATURE = 3;
    public static final int FULL_PER_TYPE_PER_HOUR = 30;
    public static final float TYPE_FATIGUE = 0.5F;
    public static final int HOUR_TICKS = 72_000;
    public static final int TYPE_BUCKET_TICKS = MobKillLedger.BUCKET_TICKS;
    public static final int TYPE_BUCKETS = MobKillLedger.BUCKETS;
    public static final String KEY_GIVEN = EssentialCraft5.MODID + ":attunement_given";
    private static final String KEY_ARMOR = "armor";
    private static final String KEY_WEAPON = "weapon";
    public static final int FLUSH_INTERVAL = 40;

    public static final ResourceLocation GUIDE_TERMINAL_ATTUNED = EssentialCraft5.id("guide/terminal/attuned");
    public static final int GUIDE_TERMINAL_STAGE = 2;

    private static final EquipmentSlot[] GEAR_SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND};

    private static final List<ToIntFunction<LivingEntity>> MULTIPLIERS = new CopyOnWriteArrayList<>();

    private static final Map<LivingEntity, Map<UUID, Exchange>> MOBS = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Player, State> PLAYERS = Collections.synchronizedMap(new WeakHashMap<>());

    private static long testNow = -1L;

    private AttunementGains() {
    }

    private static final class Exchange {
        long hitByPlayer = Long.MIN_VALUE / 2;
        long hitPlayer = Long.MIN_VALUE / 2;
        long lastArmor = Long.MIN_VALUE / 2;
        long lastWeapon = Long.MIN_VALUE / 2;
        float armorGiven;
        float weaponGiven;
        boolean counted;
        float factor = 1F;
    }

    // 只认记下时的那个物品对象
    private static final class Pending {
        final ItemStack stack;
        float points;

        Pending(ItemStack stack) {
            this.stack = stack;
        }
    }

    private static final class State {
        final EnumMap<EquipmentSlot, Pending> pending = new EnumMap<>(EquipmentSlot.class);
    }

    // 返回 ≥ 1 的倍数，几个来源取最大；mod 构造期或 FMLCommonSetup 里调
    public static void addMultiplier(ToIntFunction<LivingEntity> multiplier) {
        MULTIPLIERS.add(multiplier);
    }

    public static void removeMultiplier(ToIntFunction<LivingEntity> multiplier) {
        MULTIPLIERS.remove(multiplier);
    }

    public static void setTestTime(long now) {
        testNow = now;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onAttunementDamageLanded(LivingDamageEvent.Post event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide || !ECLandedHit.landed(event)) {
            return;
        }
        DamageSource source = event.getSource();
        Entity attacker = source.getEntity();
        if (attacker == victim || !(attacker instanceof LivingEntity living)) {
            return;
        }
        if (ECProtection.isRealPlayer(attacker)) {
            ServerPlayer player = (ServerPlayer) attacker;
            // 反伤是挨打以后自动打回去的，不算你打实过它（饰品连锁、尖刺圆盾是你自己出的手，照记交手，只是不给武器点）
            if (!ECDamageKinds.isReflected(source)) {
                recordHitByPlayer(victim, player);
            }
            weaponHit(player, victim, source);
        }
        if (ECProtection.isRealPlayer(victim)) {
            ServerPlayer player = (ServerPlayer) victim;
            exchange(living, player).hitPlayer = now(player);
            armorHit(player, living);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onAttunementDeath(LivingDeathEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide) {
            return;
        }
        if (victim instanceof Player player) {
            // 死了先把攒的点写回去（掉落、keepInventory 都在这之后）
            flush(player);
        }
        Entity killer = event.getSource().getEntity();
        if (killer != victim && ECProtection.isRealPlayer(killer)) {
            weaponKill((ServerPlayer) killer, victim, event.getSource());
        }
    }

    @SubscribeEvent
    public static void onAttunementLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        Player player = event.getEntity();
        if (player.level().isClientSide) {
            return;
        }
        flush(player);
        PLAYERS.remove(player);
    }

    @SubscribeEvent
    public static void onAttunementServerStopped(ServerStoppedEvent event) {
        MOBS.clear();
        PLAYERS.clear();
    }

    /** 换维度之前写（从末地回来会换一个新的玩家对象，内存里记的点跟不过去） */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onAttunementTravel(EntityTravelToDimensionEvent event) {
        if (!event.isCanceled() && event.getEntity() instanceof Player player && !player.level().isClientSide) {
            flush(player);
        }
    }

    public static void recordHitByPlayer(LivingEntity mob, Player player) {
        exchange(mob, player).hitByPlayer = now(player);
    }

    public static void recordHitPlayer(LivingEntity mob, Player player) {
        exchange(mob, player).hitPlayer = now(player);
    }

    public static void armorHitAbsorbed(Player victim, DamageSource source) {
        if (victim.level().isClientSide || !ECProtection.isRealPlayer(victim) || !(source.getEntity() instanceof LivingEntity attacker)
                || attacker == victim) {
            return;
        }
        ServerPlayer player = (ServerPlayer) victim;
        exchange(attacker, player).hitPlayer = now(player);
        armorHit(player, attacker);
    }

    public static float armorHit(ServerPlayer player, LivingEntity attacker) {
        int base;
        boolean capped = true;
        int multiplier = 1;
        if (attacker instanceof Player other) {
            if (!ECProtection.isRealPlayer(other)) {
                return 0F;
            }
            base = AttunementConfig.pointsPvp();
        } else {
            if (!attacker.isAlive()) {
                return 0F;
            }
            boolean boss = isBoss(attacker);
            if (!boss && !(attacker instanceof Enemy)) {
                return 0F;
            }
            if (!fair(attacker)) {
                return 0F;
            }
            base = boss ? AttunementConfig.pointsBossHit() : AttunementConfig.pointsHit();
            capped = !boss || !uncappedBoss(attacker, player, false);
            multiplier = multiplier(attacker);
        }
        if (base <= 0) {
            return 0F;
        }
        long now = now(player);
        Exchange exchange = exchange(attacker, player);
        if (now - exchange.hitByPlayer > RECIPROCAL_TICKS || now - exchange.lastArmor < SAME_ATTACKER_TICKS) {
            return 0F;
        }
        List<EquipmentSlot> slots = new ArrayList<>(4);
        for (EquipmentSlot slot : Attunement.ARMOR_SLOTS) {
            if (gaining(player, slot, AttunementFamily.Kind.ARMOR)) {
                slots.add(slot);
            }
        }
        if (slots.isEmpty()) {
            return 0F;
        }
        exchange.lastArmor = now;
        float factor = typeFactor(player, exchange, attacker.getType(), now);
        float points = (float) base * multiplier * factor;
        if (capped) {
            points = Math.min(points, ARMOR_CAP_PER_CREATURE * multiplier - exchange.armorGiven);
        }
        float granted = grant(player, slots, AttunementFamily.Kind.ARMOR, points);
        if (granted > 0F) {
            exchange.armorGiven += granted;
            if (capped) {
                saveGiven(attacker, player.getUUID(), exchange);
            }
            countOnce(player, exchange, attacker.getType(), now, factor);
        }
        return granted;
    }

    // 只在伤害事件发生的当时问：作用域标记是同步的，LivingDeathEvent 在 hurt 里面发，那时标记还在
    public static boolean notOwnHit(DamageSource source) {
        return ECDamageKinds.isReflected(source) || BaubleEffects.isBaubleDamage() || InlayEvents.isNotWeaponHit()
                || source.is(GearAoe.GEAR_BURST);
    }

    private static boolean ownHand(ServerPlayer player, DamageSource source) {
        AttunementFamily family = AttunementFamily.of(player.getMainHandItem());
        if (family != null && family.line() == AttunementFamily.Line.GUN) {
            return source.is(ECGuns.MRU_RAY) && source.getEntity() == player;
        }
        return source.getDirectEntity() == player;
    }

    public static float weaponHit(ServerPlayer player, LivingEntity target, DamageSource source) {
        if (!ownHand(player, source) || notOwnHit(source) || !gaining(player, EquipmentSlot.MAINHAND, AttunementFamily.Kind.WEAPON)) {
            return 0F;
        }
        Engagement engagement = engagement(player, target);
        if (engagement == null) {
            return 0F;
        }
        int base = engagement.pvp ? AttunementConfig.pointsPvp() : AttunementConfig.pointsHit();
        if (base <= 0) {
            return 0F;
        }
        long now = now(player);
        Exchange exchange = exchange(target, player);
        // 横扫、补伤之类同一刻的几下只算一下
        if (exchange.lastWeapon == now) {
            return 0F;
        }
        exchange.lastWeapon = now;
        float factor = typeFactor(player, exchange, target.getType(), now);
        float points = (float) base * engagement.multiplier * factor;
        boolean capped = !engagement.boss || !uncappedBoss(target, player, true);
        if (capped) {
            points = Math.min(points, WEAPON_HIT_CAP_PER_CREATURE * engagement.multiplier - exchange.weaponGiven);
        }
        float granted = grant(player, List.of(EquipmentSlot.MAINHAND), AttunementFamily.Kind.WEAPON, points);
        if (granted > 0F) {
            exchange.weaponGiven += granted;
            if (capped) {
                saveGiven(target, player.getUUID(), exchange);
            }
            countOnce(player, exchange, target.getType(), now, factor);
        }
        return granted;
    }

    public static float weaponKill(ServerPlayer player, LivingEntity victim, DamageSource source) {
        if (!ownHand(player, source) || notOwnHit(source) || !gaining(player, EquipmentSlot.MAINHAND, AttunementFamily.Kind.WEAPON)) {
            return 0F;
        }
        Engagement engagement = engagement(player, victim);
        if (engagement == null) {
            return 0F;
        }
        int base = engagement.pvp ? AttunementConfig.pointsPvp()
                : engagement.boss ? AttunementConfig.pointsBossKill() : AttunementConfig.pointsKill();
        if (base <= 0) {
            return 0F;
        }
        long now = now(player);
        Exchange exchange = exchange(victim, player);
        float factor = typeFactor(player, exchange, victim.getType(), now);
        float points = (float) base * engagement.multiplier * factor;
        float granted = grant(player, List.of(EquipmentSlot.MAINHAND), AttunementFamily.Kind.WEAPON, points);
        if (granted > 0F) {
            countOnce(player, exchange, victim.getType(), now, factor);
        }
        return granted;
    }

    private record Engagement(boolean pvp, boolean boss, int multiplier) {
    }

    @Nullable
    private static Engagement engagement(ServerPlayer player, LivingEntity target) {
        if (target instanceof Player other) {
            return other != player && ECProtection.isRealPlayer(other) ? new Engagement(true, false, 1) : null;
        }
        boolean boss = isBoss(target);
        if (!boss && !(target instanceof Enemy)) {
            return null;
        }
        if (!fair(target) || target instanceof Mob mob && mob.isNoAi()) {
            return null;
        }
        if (!boss) {
            boolean chasing = target instanceof Mob mob && mob.getTarget() == player;
            boolean hitYou = now(player) - exchange(target, player).hitPlayer <= RECIPROCAL_TICKS;
            if (!chasing && !hitYou) {
                return null;
            }
        }
        return new Engagement(false, boss, multiplier(target));
    }

    public static boolean isBoss(LivingEntity entity) {
        return entity.getType().is(Tags.EntityTypes.BOSSES);
    }

    // 上限本来防的是困住一只怪贴身刷，首领不限的前提是首领战有成本、会反击。
    // 本模组小 Boss 档照普通怪的上限：它不散去、吃治疗药水，护盾抽干以后能边砍边喂药吊着刷；别的首领要 200 刻内打中过你武器点才不限，困住打的只拿普通怪那份。
    public static boolean uncappedBoss(LivingEntity mob, Player player, boolean weapon) {
        if (mob instanceof ECBoss boss) {
            return boss.bossTier() != BossTier.MINI;
        }
        return !weapon || now(player) - exchange(mob, player).hitPlayer <= RECIPROCAL_TICKS;
    }

    public static boolean fair(LivingEntity entity) {
        return !SpawnOrigin.isArtificial(entity) && !entity.getType().is(ECTags.GROWTH_EXCLUDED);
    }

    public static int multiplier(LivingEntity entity) {
        int best = 1;
        for (ToIntFunction<LivingEntity> source : MULTIPLIERS) {
            best = Math.max(best, source.applyAsInt(entity));
        }
        return best;
    }

    private static boolean gaining(Player player, EquipmentSlot slot, AttunementFamily.Kind kind) {
        ItemStack stack = player.getItemBySlot(slot);
        return room(player, slot, stack, kind) > 0F;
    }

    private static float room(Player player, EquipmentSlot slot, ItemStack stack, AttunementFamily.Kind kind) {
        AttunementFamily family = AttunementFamily.of(stack);
        if (family == null || family.kind() != kind || AttunementFamily.slotOf(stack, kind) != slot || !family.active()) {
            return 0F;
        }
        int need = Attunement.need(family, Attunement.stage(stack));
        State state = PLAYERS.get(player);
        Pending pending = state == null ? null : state.pending.get(slot);
        float waiting = pending != null && pending.stack == stack ? pending.points : 0F;
        if (need <= 0) {
            // 最高阶：接着攒战痕，攒到战痕封顶为止（封顶以后不拿点、不占预算）
            return Attunement.scarRoom(stack) - waiting;
        }
        return need - Attunement.points(stack) - waiting;
    }

    private static float typeFactor(Player player, Exchange exchange, EntityType<?> type, long now) {
        if (exchange.counted) {
            return exchange.factor;
        }
        return typeCount(player, type) >= FULL_PER_TYPE_PER_HOUR ? TYPE_FATIGUE : 1F;
    }

    private static void countOnce(Player player, Exchange exchange, EntityType<?> type, long now, float factor) {
        if (exchange.counted) {
            return;
        }
        exchange.counted = true;
        exchange.factor = factor;
        IPlayerData data = PlayerDataEvents.get(player);
        if (data != null) {
            MobKillLedger.addType(data, type);
        }
    }

    public static int typeCount(Player player, EntityType<?> type) {
        IPlayerData data = PlayerDataEvents.get(player);
        return data == null ? 0 : MobKillLedger.typeCount(data, type);
    }

    private static float grant(Player player, List<EquipmentSlot> slots, AttunementFamily.Kind kind, float points) {
        if (!(points > 0F)) {
            return 0F;
        }
        IPlayerData data = PlayerDataEvents.get(player);
        if (data == null) {
            return 0F;
        }
        IPlayerData.BudgetKind budgetKind = kind.budget();
        float budget = data.getAttunementBudget(budgetKind);
        float[] rooms = new float[slots.size()];
        float mostRoom = 0F;
        for (int i = 0; i < rooms.length; i++) {
            rooms[i] = room(player, slots.get(i), player.getItemBySlot(slots.get(i)), kind);
            mostRoom = Math.max(mostRoom, rooms[i]);
        }
        // 快满的件只差零点几时，不为它多扣预算
        float granted = Math.min(Math.min(points, budget), mostRoom);
        if (!(granted > 0F)) {
            return 0F;
        }
        data.setAttunementBudget(budgetKind, budget - granted, true);
        State state = state(player);
        for (int i = 0; i < rooms.length; i++) {
            EquipmentSlot slot = slots.get(i);
            ItemStack stack = player.getItemBySlot(slot);
            float room = rooms[i];
            if (room <= 0F) {
                continue;
            }
            Pending pending = state.pending.get(slot);
            if (pending == null || pending.stack != stack) {
                pending = new Pending(stack);
                state.pending.put(slot, pending);
            }
            pending.points += Math.min(granted, room);
        }
        return granted;
    }

    public static float pending(Player player, EquipmentSlot slot) {
        State state = PLAYERS.get(player);
        Pending pending = state == null ? null : state.pending.get(slot);
        return pending != null && pending.stack == player.getItemBySlot(slot) ? pending.points : 0F;
    }

    public static void flush(Player player) {
        if (player.level().isClientSide) {
            return;
        }
        State state = PLAYERS.get(player);
        int rank = MatrixRanks.get(player);
        for (EquipmentSlot slot : GEAR_SLOTS) {
            ItemStack current = player.getItemBySlot(slot);
            if (state != null) {
                Pending pending = state.pending.get(slot);
                if (pending != null) {
                    if (pending.stack != current || current.isEmpty()) {
                        state.pending.remove(slot);
                    } else {
                        int whole = (int) pending.points;
                        if (whole > 0) {
                            int before = BattleScars.level(current);
                            Attunement.addPoints(current, whole);
                            pending.points -= whole;
                            int after = BattleScars.level(current);
                            if (after > before && player instanceof ServerPlayer serverPlayer) {
                                BattleScars.onLevelUp(serverPlayer, current, after);
                            }
                        }
                    }
                }
            }
            if (slot == EquipmentSlot.MAINHAND) {
                BattleScars.flushDealt(player, current);
            }
            AttunementFamily family = AttunementFamily.of(current);
            if (family != null && AttunementFamily.slotOf(current, family.kind()) == slot
                    && (slot == EquipmentSlot.MAINHAND) == (family.kind() == AttunementFamily.Kind.WEAPON)) {
                Attunement.stampRank(current, rank);
            }
        }
        if (player instanceof ServerPlayer serverPlayer && ECProtection.isRealPlayer(serverPlayer)) {
            checkTerminalStep(serverPlayer);
        }
    }

    private static void checkTerminalStep(ServerPlayer player) {
        AttunementFamily computer = AttunementFamily.byId(EssentialCraft5.id("computer_armor"));
        if (computer != null && Attunement.fullSetStage(player, computer) >= GUIDE_TERMINAL_STAGE) {
            CorruptionTicker.award(player, GUIDE_TERMINAL_ATTUNED);
        }
    }

    public static void addPendingForTest(Player player, EquipmentSlot slot, float points) {
        ItemStack stack = player.getItemBySlot(slot);
        State state = state(player);
        Pending pending = state.pending.get(slot);
        if (pending == null || pending.stack != stack) {
            pending = new Pending(stack);
            state.pending.put(slot, pending);
        }
        pending.points += points;
    }

    public static void discardPending(Player player, EquipmentSlot slot) {
        State state = PLAYERS.get(player);
        if (state != null) {
            state.pending.remove(slot);
        }
    }

    public static void forget(Player player) {
        PLAYERS.remove(player);
    }

    public static void forgetTypeCounts(Player player) {
        IPlayerData data = PlayerDataEvents.get(player);
        if (data != null) {
            MobKillLedger.clearTypes(data);
        }
    }

    public static void forget(LivingEntity mob) {
        MOBS.remove(mob);
    }

    private static Exchange exchange(LivingEntity mob, Player player) {
        return MOBS.computeIfAbsent(mob, m -> new HashMap<>(2)).computeIfAbsent(player.getUUID(), id -> loadExchange(mob, id));
    }

    // 一生累计从生物的持久数据读回：区块重新加载、换维度后的新实体对象也接得上
    private static Exchange loadExchange(LivingEntity mob, UUID player) {
        Exchange exchange = new Exchange();
        if (mob instanceof Player) {
            return exchange;
        }
        CompoundTag data = mob.getPersistentData();
        if (data.contains(KEY_GIVEN, Tag.TAG_COMPOUND)) {
            CompoundTag all = data.getCompound(KEY_GIVEN);
            String key = player.toString();
            if (all.contains(key, Tag.TAG_COMPOUND)) {
                CompoundTag given = all.getCompound(key);
                exchange.armorGiven = given.getFloat(KEY_ARMOR);
                exchange.weaponGiven = given.getFloat(KEY_WEAPON);
            }
        }
        return exchange;
    }

    // 条目数受打过它的玩家数限制
    private static void saveGiven(LivingEntity mob, UUID player, Exchange exchange) {
        if (mob instanceof Player) {
            return;
        }
        CompoundTag data = mob.getPersistentData();
        CompoundTag all = data.getCompound(KEY_GIVEN);
        CompoundTag given = new CompoundTag();
        given.putFloat(KEY_ARMOR, exchange.armorGiven);
        given.putFloat(KEY_WEAPON, exchange.weaponGiven);
        all.put(player.toString(), given);
        data.put(KEY_GIVEN, all);
    }

    private static State state(Player player) {
        return PLAYERS.computeIfAbsent(player, p -> new State());
    }

    private static long now(Entity entity) {
        if (testNow >= 0L) {
            return testNow;
        }
        MinecraftServer server = entity.getServer();
        return server != null ? server.getTickCount() : entity.level().getGameTime();
    }
}
