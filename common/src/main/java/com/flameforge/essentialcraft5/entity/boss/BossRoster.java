package com.flameforge.essentialcraft5.entity.boss;

import com.flameforge.essentialcraft5.registry.ECBossFramework;
import com.flameforge.essentialcraft5.teleport.ECTeleport;
import com.flameforge.essentialcraft5.util.ECLevels;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

// 死亡在 LivingDeathEvent 里当场移出：开了立即重生时死到重生只隔 1~3 刻，10 刻一次的检查看到的往往已是重生后的新对象
// 拉回按被拉的人探测落点权限：场地可能是召唤者领地里封死的屋子，不能动的人不拽进去
// 拉不回来时不拉、不扣血，但连着拉不回来满 abandon_ticks 按脱战：堵住拉回点换不来免费脱战，也不能无限期挂着
// 下线、脱战不清伤害账，打过的照样算；读档先清空再读，不叠加
public final class BossRoster {

    public static final int CHECK_INTERVAL = 10;
    public static final int PULL_FLOOR_SEARCH = 8;
    // 上限防存档被刷大
    public static final int MAX_LEDGER = 64;
    private static final float EPS = 1.0E-4F;

    private static final String TAG_PARTICIPANTS = "participants";
    private static final String TAG_DEALT = "dealt";
    private static final String TAG_ID = "id";
    private static final String TAG_AMOUNT = "amount";
    private static final String TAG_TOTAL = "total_dealt";
    private static final String TAG_ABANDON = "abandon_ticks";
    private static final String TAG_STRANDED = "stranded";
    private static final String TAG_TICKS = "ticks";

    public record Settings(double engageRange, double pullRange, double escapeRange, boolean abandons, boolean suppressFlight) {

        public Settings {
            engageRange = finiteNonNegative(engageRange);
            pullRange = finiteNonNegative(pullRange);
            escapeRange = Math.max(finiteNonNegative(escapeRange), pullRange);
        }

        // pullRange 为 0 时打得动的距离按 escapeRange 算，不然谁都打不动
        public static Settings arena(double pullRange, double escapeRange) {
            double pull = finiteNonNegative(pullRange);
            return new Settings(pull > 0D ? pull : escapeRange, pull, escapeRange, true, true);
        }

        public double awayRange() {
            return pullRange > 0D ? pullRange : escapeRange;
        }

        public static Settings guardian(double escapeRange) {
            return new Settings(escapeRange, 0D, escapeRange, false, false);
        }

        private static double finiteNonNegative(double value) {
            return Double.isFinite(value) && value > 0D ? value : 0D;
        }
    }

    // 各个世界的首领进出世界时都会改它，遍历用 active() 取的副本
    private static final Set<BossRoster> ACTIVE = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));

    private final ECBoss boss;
    private final ServerBossEvent bar;
    private final Set<UUID> participants = new LinkedHashSet<>();
    private final Set<UUID> seenInside = new HashSet<>();
    private final Map<UUID, Float> dealt = new LinkedHashMap<>();
    private final Map<UUID, Integer> stranded = new LinkedHashMap<>();
    private float totalDealt;
    private int abandonTicks;
    private int clock;
    private boolean ended;

    public BossRoster(ECBoss boss, BossEvent.BossBarColor color) {
        this.boss = boss;
        this.bar = new ServerBossEvent(boss.bossEntity().getDisplayName(), color, BossEvent.BossBarOverlay.PROGRESS);
    }

    public boolean add(ServerPlayer player) {
        if (!ECProtection.isRealPlayer(player) || !BossRules.fighting(player)) {
            return false;
        }
        participants.add(player.getUUID());
        abandonTicks = 0;
        return true;
    }

    public void remove(UUID player) {
        LivingEntity owner = boss.bossEntity();
        drop(player, owner.level() instanceof ServerLevel server ? ECProtection.onlinePlayer(server.getServer(), player) : null);
    }

    private void drop(UUID player, @Nullable ServerPlayer online) {
        stranded.remove(player);
        if (participants.remove(player)) {
            boss.onFighterLeft(player, online);
        }
    }

    public boolean contains(UUID player) {
        return participants.contains(player);
    }

    public Set<UUID> participants() {
        return Collections.unmodifiableSet(participants);
    }

    public List<ServerPlayer> online() {
        LivingEntity owner = boss.bossEntity();
        if (!(owner.level() instanceof ServerLevel server) || participants.isEmpty()) {
            return List.of();
        }
        List<ServerPlayer> out = new ArrayList<>(participants.size());
        for (UUID id : participants) {
            ServerPlayer player = ECProtection.onlinePlayer(server.getServer(), id);
            if (player != null && player.isAlive() && !player.isRemoved() && player.level() == server && BossRules.fighting(player)) {
                out.add(player);
            }
        }
        return out;
    }

    public void noteDamage(DamageSource source, float effective) {
        if (!(effective > 0F) || !Float.isFinite(effective)) {
            return;
        }
        totalDealt += effective;
        if (source.getEntity() instanceof ServerPlayer player && ECProtection.isRealPlayer(player) && BossRules.fighting(player)) {
            UUID id = player.getUUID();
            if (dealt.containsKey(id) || dealt.size() < MAX_LEDGER) {
                dealt.merge(id, effective, Float::sum);
            }
            add(player);
        }
    }

    public float dealt(UUID player) {
        Float value = dealt.get(player);
        return value == null ? 0F : value;
    }

    public Map<UUID, Float> ledger() {
        return Collections.unmodifiableMap(dealt);
    }

    public float totalDealt() {
        return totalDealt;
    }

    public float playerDealt() {
        float sum = 0F;
        for (float value : dealt.values()) {
            sum += value;
        }
        return sum;
    }

    public float playerShare() {
        return totalDealt > 0F ? Math.min(1F, playerDealt() / totalDealt) : 0F;
    }

    public List<UUID> qualifiers(double share) {
        double clamped = Double.isFinite(share) ? Math.max(0D, Math.min(1D, share)) : 0D;
        float threshold = (float) (boss.bossEntity().getMaxHealth() * clamped);
        List<Map.Entry<UUID, Float>> entries = new ArrayList<>(dealt.entrySet());
        entries.removeIf(entry -> entry.getValue() + EPS < threshold || !(entry.getValue() > 0F));
        entries.sort((a, b) -> Float.compare(b.getValue(), a.getValue()));
        List<UUID> out = new ArrayList<>(entries.size());
        for (Map.Entry<UUID, Float> entry : entries) {
            out.add(entry.getKey());
        }
        return out;
    }

    public void tick() {
        LivingEntity owner = boss.bossEntity();
        if (ended || !(owner.level() instanceof ServerLevel server) || owner.isRemoved() || owner.isDeadOrDying()) {
            return;
        }
        if (server.getDifficulty() == Difficulty.PEACEFUL) {
            end(ECBoss.BossEnd.PEACEFUL);
            return;
        }
        bar.setProgress(Math.max(0F, Math.min(1F, owner.getHealth() / Math.max(1.0E-3F, owner.getMaxHealth()))));
        if (++clock >= CHECK_INTERVAL) {
            clock = 0;
            check(server);
        }
        if (!boss.rosterSettings().abandons()) {
            abandonTicks = 0;
            return;
        }
        if (participants.isEmpty()) {
            if (++abandonTicks >= ECBossFramework.Config.values().abandonTicks()) {
                end(ECBoss.BossEnd.ABANDONED);
            }
        } else {
            abandonTicks = 0;
        }
    }

    private void end(ECBoss.BossEnd reason) {
        ended = true;
        bar.removeAllPlayers();
        boss.endBoss(reason);
    }

    public void check(ServerLevel server) {
        Settings settings = boss.rosterSettings();
        Vec3 center = center();
        seenInside.retainAll(participants);
        for (UUID id : List.copyOf(participants)) {
            ServerPlayer player = ECProtection.onlinePlayer(server.getServer(), id);
            if (player == null || !player.isAlive() || player.isRemoved() || player.level() != server || !BossRules.fighting(player)) {
                seenInside.remove(id);
                drop(id, player);
                continue;
            }
            double distance = player.position().distanceTo(center);
            if (boss.beyondEscape(player, center, settings.escapeRange())) {
                // 进名单时就在范围外的（远处放箭、打实一下被加进来的）静默移出，只对在范围里待过的人说「退出了战斗」
                boolean wasInside = seenInside.remove(id);
                drop(id, player);
                if (wasInside) {
                    player.displayClientMessage(Component.translatable("message.essentialcraft5.boss.left_fight"), true);
                }
                continue;
            }
            seenInside.add(id);
            if (settings.pullRange() > 0D && distance > settings.pullRange()) {
                if (pullBack(server, player)) {
                    stranded.remove(id);
                } else if (stranded.merge(id, CHECK_INTERVAL, Integer::sum) >= ECBossFramework.Config.values().abandonTicks()) {
                    drop(id, player);
                    player.displayClientMessage(Component.translatable("message.essentialcraft5.boss.left_fight_stranded"), true);
                    continue;
                }
            } else {
                stranded.remove(id);
            }
            if (settings.suppressFlight() && player.getAbilities().flying) {
                player.getAbilities().flying = false;
                player.onUpdateAbilities();
            }
        }
        syncBar(server);
    }

    // 探测不出结论（PENDING）这一轮也不拉，等下一轮
    public boolean pullBack(ServerLevel server, ServerPlayer player) {
        BlockPos floor = pullFloor(server);
        if (floor == null) {
            return false;
        }
        LivingEntity owner = boss.bossEntity();
        ECTeleport.Check check = ECTeleport.check(player, server, floor, owner);
        Vec3 landing = check.landing();
        if (!check.ok() || landing == null) {
            return false;
        }
        if (!ECTeleport.teleport(player, server, landing, player.getYRot(), player.getXRot())) {
            return false;
        }
        player.resetFallDistance();
        float damage = (float) ECBossFramework.Config.values().pullDamage();
        if (damage > 0F) {
            player.hurt(owner.damageSources().mobAttack(owner), damage);
        }
        server.playSound(null, landing.x, landing.y, landing.z, ECBossFramework.SOUND_PULL.get(), SoundSource.HOSTILE, 1F, 1F);
        player.displayClientMessage(Component.translatable("message.essentialcraft5.boss.pulled_back"), true);
        return true;
    }

    @Nullable
    public BlockPos pullFloor(ServerLevel server) {
        BlockPos arena = boss.arenaFloor();
        if (arena != null) {
            return ECLevels.isFullyLoaded(server, arena) ? arena : null;
        }
        BlockPos start = boss.bossEntity().blockPosition();
        for (int i = 0; i <= PULL_FLOOR_SEARCH; i++) {
            BlockPos pos = start.below(i);
            if (!ECLevels.isFullyLoaded(server, pos)) {
                return null;
            }
            if (!server.getBlockState(pos).getCollisionShape(server, pos, CollisionContext.empty()).isEmpty()) {
                return pos;
            }
        }
        return null;
    }

    public Vec3 center() {
        BlockPos arena = boss.arenaFloor();
        return arena != null ? Vec3.atBottomCenterOf(arena.above()) : boss.bossEntity().position();
    }

    private void syncBar(ServerLevel server) {
        Set<ServerPlayer> want = new HashSet<>(online());
        for (ServerPlayer player : List.copyOf(bar.getPlayers())) {
            if (!want.remove(player)) {
                bar.removePlayer(player);
            }
        }
        for (ServerPlayer player : want) {
            bar.addPlayer(player);
        }
    }

    public void attach() {
        if (!boss.bossEntity().level().isClientSide) {
            ACTIVE.add(this);
        }
    }

    public void detach() {
        ACTIVE.remove(this);
        bar.removeAllPlayers();
    }

    public ServerBossEvent bar() {
        return bar;
    }

    public boolean ended() {
        return ended;
    }

    public int abandonTicks() {
        return abandonTicks;
    }

    public int strandedTicks(UUID player) {
        return stranded.getOrDefault(player, 0);
    }

    public static boolean isEngaged(ServerPlayer player) {
        if (ACTIVE.isEmpty()) {
            return false;
        }
        UUID id = player.getUUID();
        for (BossRoster roster : active()) {
            LivingEntity owner = roster.boss.bossEntity();
            if (owner.isAlive() && !owner.isRemoved() && owner.level() == player.level() && roster.participants.contains(id)
                    && roster.boss.rosterSettings().suppressFlight()) {
                return true;
            }
        }
        return false;
    }

    public static void forgetFighter(UUID player) {
        if (ACTIVE.isEmpty()) {
            return;
        }
        for (BossRoster roster : active()) {
            if (roster.participants.contains(player)) {
                roster.remove(player);
            }
        }
    }

    private static List<BossRoster> active() {
        synchronized (ACTIVE) {
            return List.copyOf(ACTIVE);
        }
    }

    public void save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (UUID id : participants) {
            list.add(NbtUtils.createUUID(id));
        }
        tag.put(TAG_PARTICIPANTS, list);
        ListTag ledger = new ListTag();
        for (Map.Entry<UUID, Float> entry : dealt.entrySet()) {
            CompoundTag row = new CompoundTag();
            row.putUUID(TAG_ID, entry.getKey());
            row.putFloat(TAG_AMOUNT, entry.getValue());
            ledger.add(row);
        }
        tag.put(TAG_DEALT, ledger);
        tag.putFloat(TAG_TOTAL, totalDealt);
        tag.putInt(TAG_ABANDON, abandonTicks);
        ListTag strandedList = new ListTag();
        for (Map.Entry<UUID, Integer> entry : stranded.entrySet()) {
            CompoundTag row = new CompoundTag();
            row.putUUID(TAG_ID, entry.getKey());
            row.putInt(TAG_TICKS, entry.getValue());
            strandedList.add(row);
        }
        tag.put(TAG_STRANDED, strandedList);
    }

    public void load(CompoundTag tag) {
        participants.clear();
        for (Tag entry : tag.getList(TAG_PARTICIPANTS, Tag.TAG_INT_ARRAY)) {
            try {
                participants.add(NbtUtils.loadUUID(entry));
            } catch (IllegalArgumentException ignored) {
            }
        }
        dealt.clear();
        for (Tag entry : tag.getList(TAG_DEALT, Tag.TAG_COMPOUND)) {
            CompoundTag row = (CompoundTag) entry;
            float amount = row.getFloat(TAG_AMOUNT);
            if (row.hasUUID(TAG_ID) && amount > 0F && Float.isFinite(amount) && dealt.size() < MAX_LEDGER) {
                dealt.put(row.getUUID(TAG_ID), amount);
            }
        }
        float total = tag.getFloat(TAG_TOTAL);
        totalDealt = Float.isFinite(total) && total > 0F ? Math.max(total, playerDealt()) : playerDealt();
        abandonTicks = Math.max(0, tag.getInt(TAG_ABANDON));
        stranded.clear();
        for (Tag entry : tag.getList(TAG_STRANDED, Tag.TAG_COMPOUND)) {
            CompoundTag row = (CompoundTag) entry;
            int ticks = row.getInt(TAG_TICKS);
            if (row.hasUUID(TAG_ID) && ticks > 0 && participants.contains(row.getUUID(TAG_ID))) {
                stranded.put(row.getUUID(TAG_ID), ticks);
            }
        }
    }
}
