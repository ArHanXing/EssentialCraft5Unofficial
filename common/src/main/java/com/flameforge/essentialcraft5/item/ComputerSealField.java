package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.network.GearFx;
import com.flameforge.essentialcraft5.network.S2CGearFxPacket;
import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.ECCapabilities;
import com.flameforge.essentialcraft5.api.IMRUHandlerItem;
import com.flameforge.essentialcraft5.api.event.CurioSealEvent;
import com.flameforge.essentialcraft5.compat.curio.CurioSeal;
import com.flameforge.essentialcraft5.compat.curio.CurioSealConfig;
import com.flameforge.essentialcraft5.item.module.ModuleTerminal;
import com.flameforge.essentialcraft5.mru.MRUDrain;
import com.flameforge.essentialcraft5.network.C2SComputerTerminalPacket;
import com.flameforge.essentialcraft5.network.ECNetwork;
import com.flameforge.essentialcraft5.network.S2CComputerTerminalPacket;
import com.flameforge.essentialcraft5.network.S2CComputerTerminalPacket.FieldState;
import com.flameforge.essentialcraft5.network.S2CComputerTerminalPacket.TargetState;
import com.flameforge.essentialcraft5.util.ECCombatTags;
import com.flameforge.essentialcraft5.util.ECProtection;
import com.flameforge.essentialcraft5.util.OwnerCellMemory;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

// 过门依次判断，前一步不过不做后一步：canHarmPlayer → 交过手（默认关）→ 领地探测；探测 UNKNOWN 时沿用这人上次的结论，新来的先不压。
// 「交过手」是唯一可靠的信号：插件靠取消伤害事件做的 PvP 保护不伤人就问不到，混合端上 0 伤害照样发真的伤害事件。
// 先算后扣，付不起这一秒谁都不压、一分不扣；压制到期刻多留 HOLD_SLACK 刻，漏一次评估不断。
// 开关存在 PlayerPersisted 下，跟人不跟盔甲；压制开始时人在空中给一次缓降，免得飞行饰品一失效就摔死。
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class ComputerSealField {

    public static final String FIELD_TAG = "essentialcraft5:computer_seal_field";
    public static final ResourceLocation GUIDE_SEAL_FIELD = EssentialCraft5.id("guide/computer/seal_field");
    public static final int TOGGLE_MIN_INTERVAL = 5;
    public static final int REFRESH_MIN_INTERVAL = 10;
    public static final int HOLD_SLACK = 10;
    private static final int PROBE_CACHE_PRUNE = 256;

    public record Result(FieldState state, List<ServerPlayer> sealed, boolean selfSealed, int cost, Map<ServerPlayer, TargetState> statuses) {

        public TargetState statusOf(Player player) {
            return statuses.get(player);
        }
    }

    // 不存盘，只在服务端线程读写
    private static final class Field {
        FieldState state = FieldState.OFF;
        @Nullable
        ResourceKey<Level> dimension;
        // 离开要超过半径 + 2，免得在边上来回进出
        final Set<UUID> inside = new HashSet<>();
        // 探测 UNKNOWN 时沿用这里的
        final Map<UUID, Boolean> claimVerdict = new HashMap<>();
        // 格子 → (到期刻 << 1 | 能不能动)；不能动的记 5 分钟，同线圈、恶魔记主人的格子，
        // 站在邻居领地里挂机的人 5 分钟才探测一次
        final Long2LongOpenHashMap probeCache = new Long2LongOpenHashMap();
        // 只沿用 DENY：结论只会少罩、不会误罩；能动的不沿用，人走进领地要马上解除
        final Map<UUID, Long> denyUntil = new HashMap<>();
        final Map<UUID, ServerPlayer> holding = new HashMap<>();
        int mruPerSecond;
        int sealedOthers;
        List<S2CComputerTerminalPacket.Entry> entries = List.of();
        int pushedState = -1;
        int pushedSealed = -1;

        Field() {
            probeCache.defaultReturnValue(Long.MIN_VALUE);
        }
    }

    private static final Map<UUID, Field> FIELDS = new HashMap<>();
    private static final Map<Player, Long> LAST_TOGGLE = new WeakHashMap<>();
    private static final Map<Player, Long> LAST_REFRESH = new WeakHashMap<>();
    private static final Map<UUID, List<S2CComputerTerminalPacket>> TERMINAL_CAPTURE = new ConcurrentHashMap<>();
    // 观察者 UUID → 他的客户端正显示着的玩家
    private static final Map<UUID, Set<UUID>> TRACKING = new ConcurrentHashMap<>();
    // 每个服务端刻开头取一次：玩家刻里每人每刻都要看间隔
    private static CurioSealConfig.Values tickValues = CurioSealConfig.DEFAULTS;

    private ComputerSealField() {
    }

    // 存在 PlayerPersisted 下，死亡复制玩家时 Forge 会带过去
    public static boolean isOn(Player player) {
        return player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getBoolean(FIELD_TAG);
    }

    public static void setOn(Player player, boolean on) {
        CompoundTag root = player.getPersistentData();
        CompoundTag persisted = root.getCompound(Player.PERSISTED_NBT_TAG);
        if (on) {
            persisted.putBoolean(FIELD_TAG, true);
        } else {
            persisted.remove(FIELD_TAG);
        }
        root.put(Player.PERSISTED_NBT_TAG, persisted);
    }

    // now 用 CurioSeal#now，交手记录也是这个时钟；压制状态在这一刻末尾的结算里才翻转
    public static Result evaluate(ServerPlayer wearer, Collection<? extends Player> candidates, long now) {
        CurioSealConfig.Values cfg = CurioSealConfig.values();
        Field field = FIELDS.computeIfAbsent(wearer.getUUID(), id -> new Field());
        ResourceKey<Level> dimension = wearer.level().dimension();
        if (field.dimension != dimension) {
            field.dimension = dimension;
            field.inside.clear();
            field.claimVerdict.clear();
            field.probeCache.clear();
            field.denyUntil.clear();
        }
        FieldState blocked = blockedState(wearer);
        if (blocked != null || wearer.isSpectator() || !wearer.isAlive()) {
            FieldState state = blocked != null ? blocked : FieldState.STANDBY;
            stop(wearer, field, state);
            return new Result(state, List.of(), false, 0, Map.of());
        }

        double radius = cfg.radius();
        double enterSq = radius * radius;
        double leaveSq = (radius + 2D) * (radius + 2D);
        int tick = (int) now;
        int probesLeft = cfg.maxProbesPerTick();
        int interval = cfg.evaluateInterval();
        ItemStack chest = wearer.getItemBySlot(EquipmentSlot.CHEST);
        // 运转就会把自己的饰品栏也封住：那里的储存从第一次就不算，免得「这一秒用饰品栏的电付了、下一秒被封了付不起」来回启停
        boolean skipOwnCurios = selfPays(wearer, cfg);
        // 付不付得起一人份：第一次真要探测时才算（范围里没人、全走缓存时不算，不会把「待机」变成「电量不足」）；付不起就不探测
        Boolean affordOne = null;
        boolean unpowered = false;
        Map<ServerPlayer, TargetState> statuses = new LinkedHashMap<>();
        Map<ServerPlayer, Double> distances = new HashMap<>();
        List<ServerPlayer> pass = new ArrayList<>();
        Set<UUID> seen = new HashSet<>();
        for (Player candidate : candidates) {
            if (!(candidate instanceof ServerPlayer target) || target instanceof FakePlayer || target == wearer
                    || target.getUUID().equals(wearer.getUUID()) || !target.isAlive() || target.level() != wearer.level()) {
                continue;
            }
            double distSq = target.distanceToSqr(wearer);
            if (distSq > (field.inside.contains(target.getUUID()) ? leaveSq : enterSq)) {
                continue;
            }
            seen.add(target.getUUID());
            distances.put(target, Math.sqrt(distSq));
            TargetState status;
            if (target.isCreative() || target.isSpectator()) {
                status = TargetState.EXEMPT_MODE;
            } else if (!wearer.canHarmPlayer(target)) {
                status = TargetState.CANT_HARM;
            } else if (cfg.requireRecentCombat() && !ECCombatTags.landedEither(wearer, target, tick, cfg.combatWindowTicks())) {
                status = TargetState.NO_FIGHT;
            } else if (cfg.respectClaims()) {
                Boolean allowed = null;
                boolean cantPay = false;
                UUID id = target.getUUID();
                BlockPos pos = target.blockPosition();
                long key = pos.asLong();
                long cached = field.probeCache.get(key);
                Long deniedUntil = field.denyUntil.get(id);
                if (cached != Long.MIN_VALUE && (cached >> 1) > now) {
                    allowed = (cached & 1L) != 0L;
                } else if (deniedUntil != null && deniedUntil > now) {
                    // 刚被拒过的人换了格子：沿用「没有权限」，不再探测（最多晚 probe_cache_ticks 才罩住走出领地的人）
                    allowed = false;
                } else if (probesLeft > 0) {
                    if (affordOne == null) {
                        long one = ((long) cfg.mruBase() + cfg.mruPerTarget()) * interval / 20L;
                        affordOne = MRUDrain.canAfford(wearer, chest, (int) Math.min(Integer.MAX_VALUE, one), skipOwnCurios);
                    }
                    if (affordOne) {
                        probesLeft--;
                        ECProtection.Verdict verdict = ECProtection.check(wearer, wearer.level(), pos, field);
                        if (verdict != ECProtection.Verdict.UNKNOWN) {
                            allowed = verdict.allowed();
                            int ttl = allowed ? ECProtection.Config.probeCacheTicks() : OwnerCellMemory.DENY_TICKS;
                            field.probeCache.put(key, ((now + ttl) << 1) | (allowed ? 1L : 0L));
                            if (allowed) {
                                field.denyUntil.remove(id);
                            } else {
                                field.denyUntil.put(id, now + ECProtection.Config.probeCacheTicks());
                            }
                        }
                    } else {
                        cantPay = true;
                    }
                }
                if (cantPay) {
                    status = TargetState.UNPOWERED;
                    unpowered = true;
                } else {
                    if (allowed == null) {
                        allowed = field.claimVerdict.get(id);
                    } else {
                        field.claimVerdict.put(id, allowed);
                    }
                    status = allowed == null ? TargetState.PENDING : allowed ? TargetState.SEALED : TargetState.NO_PERMISSION;
                }
            } else {
                status = TargetState.SEALED;
            }
            statuses.put(target, status);
            if (status == TargetState.SEALED) {
                pass.add(target);
            }
        }
        field.inside.clear();
        field.inside.addAll(seen);
        field.claimVerdict.keySet().retainAll(seen);
        field.denyUntil.keySet().retainAll(seen);
        if (field.probeCache.size() > PROBE_CACHE_PRUNE) {
            field.probeCache.long2LongEntrySet().removeIf(entry -> (entry.getLongValue() >> 1) <= now);
        }

        // 没人过门、但有人因为付不起一人份而没探测：按一人份的价算「电量不足」
        long perSecondLong = pass.isEmpty() ? (unpowered ? (long) cfg.mruBase() + cfg.mruPerTarget() : 0L)
                : (long) cfg.mruBase() + (long) cfg.mruPerTarget() * pass.size();
        int perSecond = (int) Math.min(Integer.MAX_VALUE, perSecondLong);
        int cost = (int) Math.min(Integer.MAX_VALUE, perSecondLong * interval / 20L);
        FieldState state;
        boolean selfSealed = false;
        // 电量不足时进出提示不动：名单上的人并没有离开，供上电以后接着从原来的名单算
        boolean notify = true;
        Set<UUID> keep = new HashSet<>();
        if (pass.isEmpty() && unpowered) {
            state = FieldState.NO_POWER;
            SealNotifier.noPower(wearer, perSecond);
            notify = false;
        } else if (pass.isEmpty()) {
            state = FieldState.STANDBY;
            SealNotifier.powered(wearer, false, now);
        } else {
            if (!MRUDrain.canAfford(wearer, chest, cost, skipOwnCurios)) {
                state = FieldState.NO_POWER;
                for (ServerPlayer target : pass) {
                    statuses.put(target, TargetState.UNPOWERED);
                }
                SealNotifier.noPower(wearer, perSecond);
                notify = false;
            } else {
                MRUDrain.playerUseMRU(wearer, chest, cost, skipOwnCurios);
                state = FieldState.RUNNING;
                SealNotifier.powered(wearer, true, now);
                long until = now + interval + HOLD_SLACK;
                for (ServerPlayer target : pass) {
                    CurioSeal.hold(target, wearer, until);
                    keep.add(target.getUUID());
                    field.holding.put(target.getUUID(), target);
                }
                if (cfg.affectsSelf() && !wearer.isCreative()) {
                    CurioSeal.hold(wearer, wearer, until);
                    keep.add(wearer.getUUID());
                    field.holding.put(wearer.getUUID(), wearer);
                    selfSealed = true;
                }
            }
        }
        release(wearer, field, keep);

        // 名单：同时被别的穿戴者压制的标出一个名字（目标自己的场不算「别人」）；终端只列穿戴者看得见的人（见 visibleTo）
        List<S2CComputerTerminalPacket.Entry> entries = new ArrayList<>();
        Map<UUID, String> sealedOthers = new LinkedHashMap<>();
        for (Map.Entry<ServerPlayer, TargetState> entry : statuses.entrySet()) {
            ServerPlayer target = entry.getKey();
            TargetState status = entry.getValue();
            String other = "";
            if (status == TargetState.SEALED) {
                sealedOthers.put(target.getUUID(), target.getGameProfile().getName());
                for (Map.Entry<UUID, String> source : CurioSeal.sourcesOf(target).entrySet()) {
                    if (!source.getKey().equals(wearer.getUUID()) && !source.getKey().equals(target.getUUID())) {
                        other = source.getValue();
                        status = TargetState.SEALED_SHARED;
                        entry.setValue(status);
                        break;
                    }
                }
            }
            if (visibleTo(wearer, target)) {
                entries.add(new S2CComputerTerminalPacket.Entry(target.getGameProfile().getName(), (byte) status.ordinal(),
                        (int) Math.round(distances.getOrDefault(target, 0D)), other));
            }
        }
        entries.sort(Comparator.comparingInt(S2CComputerTerminalPacket.Entry::distance));
        field.entries = List.copyOf(entries);
        domeFx(wearer, field.state, state, radius);
        field.state = state;
        field.mruPerSecond = state == FieldState.STANDBY ? 0 : perSecond;
        field.sealedOthers = state == FieldState.RUNNING ? pass.size() : 0;
        if (notify) {
            SealNotifier.update(wearer, state == FieldState.RUNNING ? sealedOthers : Map.of(), state == FieldState.RUNNING, now);
        }
        pushState(wearer, field);
        return new Result(state, state == FieldState.RUNNING ? List.copyOf(pass) : List.of(), selfSealed,
                state == FieldState.STANDBY ? 0 : cost, Collections.unmodifiableMap(statuses));
    }

    private static boolean selfPays(Player wearer, CurioSealConfig.Values cfg) {
        return cfg.affectsSelf() && !wearer.isCreative();
    }

    // 终端不能拿来当透视：看不见的人照常压、照常算钱，只是不进名单和人数。
    // 混合端插件 hidePlayer 藏的人走 removePairing、照发 StopTracking，所以按追踪表判断，不用碰插件接口。
    private static boolean visibleTo(ServerPlayer wearer, ServerPlayer target) {
        if (target.isSpectator() || target.isInvisibleTo(wearer)) {
            return false;
        }
        Set<UUID> seen = TRACKING.get(wearer.getUUID());
        return seen != null && seen.contains(target.getUUID());
    }

    @Nullable
    private static FieldState blockedState(ServerPlayer wearer) {
        if (!isOn(wearer)) {
            return FieldState.OFF;
        }
        if (CurioSeal.availability() != CurioSeal.Availability.AVAILABLE) {
            return FieldState.UNAVAILABLE;
        }
        if (!ComputerArmorEvents.hasFullSet(wearer)) {
            return FieldState.INCOMPLETE;
        }
        if (CurioSealConfig.values().disabledIn(wearer.level().dimension())) {
            return FieldState.DISABLED_WORLD;
        }
        return null;
    }

    private static void release(ServerPlayer wearer, Field field, Set<UUID> keep) {
        field.holding.entrySet().removeIf(entry -> {
            if (keep.contains(entry.getKey())) {
                return false;
            }
            CurioSeal.drop(entry.getValue(), wearer.getUUID());
            return true;
        });
    }

    private static void stop(ServerPlayer wearer, Field field, FieldState state) {
        release(wearer, field, Set.of());
        CurioSeal.dropEverywhere(wearer.getUUID());
        field.inside.clear();
        field.claimVerdict.clear();
        field.denyUntil.clear();
        field.entries = List.of();
        field.mruPerSecond = 0;
        field.sealedOthers = 0;
        if (field.state == FieldState.RUNNING || field.state == FieldState.STANDBY || field.state == FieldState.NO_POWER) {
            SealNotifier.reset(wearer.getUUID());
            if (state == FieldState.DISABLED_WORLD) {
                SealNotifier.disabledWorld(wearer);
            }
        }
        domeFx(wearer, field.state, state, 0D);
        field.state = state;
        pushState(wearer, field);
    }

    // param 是半径，待机取负，发 0 让客户端收掉；两次评估之间客户端自己续着画
    private static void domeFx(ServerPlayer wearer, FieldState before, FieldState after, double radius) {
        boolean wasShown = before == FieldState.RUNNING || before == FieldState.STANDBY;
        float param;
        if (after == FieldState.RUNNING) {
            param = (float) radius;
        } else if (after == FieldState.STANDBY && radius > 0D) {
            param = (float) -radius;
        } else if (wasShown) {
            param = 0F;
        } else {
            return;
        }
        S2CGearFxPacket.sendAround(wearer.serverLevel(), GearFx.SEAL_FIELD, wearer, wearer.position(), param);
    }

    public static void handleTerminalPacket(ServerPlayer player, C2SComputerTerminalPacket packet) {
        if (packet.action() == C2SComputerTerminalPacket.TOGGLE_SEAL) {
            toggle(player);
        } else if (packet.action() == C2SComputerTerminalPacket.REFRESH) {
            refresh(player);
        } else if (packet.action() == C2SComputerTerminalPacket.MODULE_TOGGLE || packet.action() == C2SComputerTerminalPacket.MODULE_REMOVE) {
            ModuleTerminal.handle(player, packet);
        }
    }

    // 关掉不看穿齐、可用：脱了盔甲以后也要关得掉；只有切换成功才记间隔
    public static boolean toggle(ServerPlayer player) {
        if (player.isSpectator()) {
            return false;
        }
        long time = player.level().getGameTime();
        Long last = LAST_TOGGLE.get(player);
        if (last != null && time - last >= 0 && time - last < TOGGLE_MIN_INTERVAL) {
            return false;
        }
        boolean on = !isOn(player);
        if (on && !ComputerArmorEvents.hasFullSet(player)) {
            SealNotifier.incomplete(player);
            return false;
        }
        CurioSeal.Availability availability = CurioSeal.availability();
        if (on && availability != CurioSeal.Availability.AVAILABLE) {
            SealNotifier.unavailable(player, reasonText(availability));
            return false;
        }
        LAST_TOGGLE.put(player, time);
        setOn(player, on);
        CurioSealConfig.Values cfg = CurioSealConfig.values();
        // 在不起作用的维度里照样能打开（开关跟人走），只是这里不运转；离开这个维度就按开着算
        boolean disabledHere = on && cfg.disabledIn(player.level().dimension());
        if (disabledHere) {
            SealNotifier.disabledWorld(player);
        } else {
            SealNotifier.toggled(player, on, cfg);
        }
        Field field = FIELDS.computeIfAbsent(player.getUUID(), id -> new Field());
        if (on) {
            award(player);
            field.state = disabledHere ? FieldState.DISABLED_WORLD : FieldState.STANDBY;
            pushState(player, field);
        } else {
            stop(player, field, FieldState.OFF);
        }
        return true;
    }

    public static boolean refresh(ServerPlayer player) {
        if (!ComputerArmorEvents.wears(player, ArmorItem.Type.HELMET)) {
            return false;
        }
        long time = player.level().getGameTime();
        Long last = LAST_REFRESH.get(player);
        if (last != null && time - last >= 0 && time - last < REFRESH_MIN_INTERVAL) {
            return false;
        }
        LAST_REFRESH.put(player, time);
        send(player, packet(player, true));
        return true;
    }

    // 状态现核一遍，名单用上一次评估的
    public static S2CComputerTerminalPacket packet(ServerPlayer player, boolean detail) {
        Field field = FIELDS.get(player.getUUID());
        FieldState blocked = blockedState(player);
        FieldState state = blocked != null ? blocked : field != null && field.state != FieldState.OFF ? field.state : FieldState.STANDBY;
        boolean working = blocked == null && field != null;
        byte availability = (byte) CurioSeal.availability().ordinal();
        return new S2CComputerTerminalPacket((byte) state.ordinal(), availability, working ? field.mruPerSecond : 0, availableMru(player),
                working ? field.sealedOthers : 0, detail, detail && working ? field.entries : List.of(),
                detail ? ModuleTerminal.panel(player) : S2CComputerTerminalPacket.ModulePanel.EMPTY);
    }

    // 不受刷新间隔限制：模块页操作以后马上调，界面不用等下一次刷新
    public static void sendTerminal(ServerPlayer player) {
        send(player, packet(player, true));
    }

    // 口径要和 evaluate 付钱的一致：被压制的饰品栏、运转会封住的自己饰品栏里的储存都不算
    public static long availableMru(ServerPlayer player) {
        long storages = MRUDrain.availableFromStorages(player, selfPays(player, CurioSealConfig.values()));
        if (storages == Long.MAX_VALUE) {
            return Long.MAX_VALUE;
        }
        IMRUHandlerItem own = player.getItemBySlot(EquipmentSlot.CHEST).getCapability(ECCapabilities.MRU_ITEM).orElse(null);
        return storages + (own != null ? Math.max(0, own.getMRU()) : 0);
    }

    public static Component reasonText(CurioSeal.Availability availability) {
        return Component.translatable("gui.essentialcraft5.computer_terminal.reason." + availability.name().toLowerCase(java.util.Locale.ROOT));
    }

    private static void pushState(ServerPlayer player, Field field) {
        int sealed = field.state == FieldState.RUNNING ? field.sealedOthers : 0;
        if (field.pushedState == field.state.ordinal() && field.pushedSealed == sealed) {
            return;
        }
        field.pushedState = field.state.ordinal();
        field.pushedSealed = sealed;
        send(player, packet(player, false));
    }

    private static void send(ServerPlayer player, S2CComputerTerminalPacket packet) {
        List<S2CComputerTerminalPacket> capture = TERMINAL_CAPTURE.get(player.getUUID());
        if (capture != null) {
            capture.add(packet);
        }
        if (!(player instanceof FakePlayer)) {
            ECNetwork.sendTo(player, packet);
        }
    }

    // 照 HoannaEvents.awardGuideStep，条件名不写死
    private static void award(ServerPlayer player) {
        Advancement advancement = player.server.getAdvancements().getAdvancement(GUIDE_SEAL_FIELD);
        if (advancement == null) {
            return;
        }
        AdvancementProgress progress = player.getAdvancements().getOrStartProgress(advancement);
        if (progress.isDone()) {
            return;
        }
        for (String criterion : progress.getRemainingCriteria()) {
            player.getAdvancements().award(advancement, criterion);
        }
    }

    public static boolean isAirborne(Player player) {
        return !player.onGround() && !player.isFallFlying() && !player.isInWater() && !player.onClimbable() && !player.isPassenger();
    }

    // 饰品撤飞行属性、滑翔停下一般在下一刻，留点余量
    public static final int GLIDE_WATCH_TICKS = 5;
    private static final Map<UUID, Long> GLIDE_WATCH = new HashMap<>();

    // 靠饰品鞘翅滑翔的，压制下一刻才撤飞行属性，这一刻 isFallFlying 还是真的；靠别处来的滑翔属性的压制撤不掉。
    // 所以只先记下，滑翔真停了、人还在空中才给缓降：滑翔时有缓降，重力只剩八分之一，被封反而飞得更远。
    public static boolean glidingOnCurio(Player player) {
        return player.isFallFlying() && !player.getItemBySlot(EquipmentSlot.CHEST).canElytraFly(player);
    }

    public static void followUpGlide(ServerPlayer player, long now) {
        Long until = GLIDE_WATCH.get(player.getUUID());
        if (until == null) {
            return;
        }
        if (now > until || player.isSpectator() || !CurioSeal.isSealed(player)) {
            GLIDE_WATCH.remove(player.getUUID());
            return;
        }
        if (player.isFallFlying()) {
            return;
        }
        GLIDE_WATCH.remove(player.getUUID());
        int ticks = CurioSealConfig.values().slowFallTicks();
        if (ticks > 0 && isAirborne(player)) {
            player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, ticks, 0, false, true, true));
        }
    }

    public static List<S2CComputerTerminalPacket> captureTerminalForTest(UUID player) {
        List<S2CComputerTerminalPacket> list = Collections.synchronizedList(new ArrayList<>());
        TERMINAL_CAPTURE.put(player, list);
        return list;
    }

    // 测试玩家不进世界、没有追踪关系，名单断言前要先登记
    public static void trackForTest(ServerPlayer observer, ServerPlayer... targets) {
        Set<UUID> seen = TRACKING.computeIfAbsent(observer.getUUID(), id -> ConcurrentHashMap.newKeySet());
        for (ServerPlayer target : targets) {
            seen.add(target.getUUID());
        }
    }

    public static void forgetForTest(ServerPlayer player) {
        TERMINAL_CAPTURE.remove(player.getUUID());
        FIELDS.remove(player.getUUID());
        LAST_TOGGLE.remove(player);
        LAST_REFRESH.remove(player);
        SealNotifier.reset(player.getUUID());
        CurioSeal.dropEverywhere(player.getUUID());
        forgetTracking(player.getUUID());
        GLIDE_WATCH.remove(player.getUUID());
    }

    // 测试里改的覆盖值要到下一刻才生效
    public static int evaluateIntervalThisTick() {
        return tickValues.evaluateInterval();
    }

    private static void forgetTracking(UUID player) {
        TRACKING.remove(player);
        TRACKING.values().removeIf(seen -> seen.remove(player) && seen.isEmpty());
    }

    @SubscribeEvent
    public static void onSealFieldServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            tickValues = CurioSealConfig.values();
        }
    }

    @SubscribeEvent
    public static void onSealFieldPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer wearer) || wearer instanceof FakePlayer) {
            return;
        }
        if (Math.floorMod(wearer.tickCount + wearer.getId(), tickValues.evaluateInterval()) != 0) {
            return;
        }
        if (!isOn(wearer)) {
            Field field = FIELDS.get(wearer.getUUID());
            if (field != null && field.state != FieldState.OFF) {
                stop(wearer, field, FieldState.OFF);
            }
            return;
        }
        evaluate(wearer, wearer.serverLevel().players(), CurioSeal.now(wearer.server));
    }

    @SubscribeEvent
    public static void onSealFieldSealed(CurioSealEvent event) {
        if (!event.isSealed() || !(event.getEntity() instanceof ServerPlayer target) || target.level().isClientSide) {
            return;
        }
        int ticks = CurioSealConfig.values().slowFallTicks();
        if (ticks <= 0 || target.isSpectator()) {
            return;
        }
        if (isAirborne(target)) {
            target.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, ticks, 0, false, true, true));
        } else if (glidingOnCurio(target)) {
            GLIDE_WATCH.put(target.getUUID(), target.serverLevel().getGameTime() + GLIDE_WATCH_TICKS);
        }
    }

    @SubscribeEvent
    public static void onSealFieldGlideWatch(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && !GLIDE_WATCH.isEmpty() && event.player instanceof ServerPlayer player) {
            followUpGlide(player, player.serverLevel().getGameTime());
        }
    }

    @SubscribeEvent
    public static void onSealFieldLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && isOn(player)) {
            Field field = FIELDS.computeIfAbsent(player.getUUID(), id -> new Field());
            field.pushedState = -1;
            pushState(player, field);
        }
    }

    @SubscribeEvent
    public static void onSealFieldLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            // 他登记的压制由压制核心在下线时撤掉
            FIELDS.remove(player.getUUID());
            SealNotifier.reset(player.getUUID());
            forgetTracking(player.getUUID());
            GLIDE_WATCH.remove(player.getUUID());
        }
    }

    // 所有真玩家都记，场随时可能打开；重生、换维度时原版先 removePairing 再 addPairing，按 UUID 记自然接上
    @SubscribeEvent
    public static void onSealFieldStartTracking(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer observer && !(observer instanceof FakePlayer)
                && event.getTarget() instanceof ServerPlayer target && target != observer) {
            TRACKING.computeIfAbsent(observer.getUUID(), id -> ConcurrentHashMap.newKeySet()).add(target.getUUID());
        }
    }

    @SubscribeEvent
    public static void onSealFieldStopTracking(PlayerEvent.StopTracking event) {
        if (event.getEntity() instanceof ServerPlayer observer && event.getTarget() instanceof ServerPlayer target) {
            TRACKING.computeIfPresent(observer.getUUID(), (id, seen) -> seen.remove(target.getUUID()) && seen.isEmpty() ? null : seen);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onSealFieldDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && !(player instanceof FakePlayer)) {
            dropAll(player);
        }
    }

    @SubscribeEvent
    public static void onSealFieldChangeDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            dropAll(player);
        }
    }

    private static void dropAll(ServerPlayer player) {
        CurioSeal.dropEverywhere(player.getUUID());
        Field field = FIELDS.get(player.getUUID());
        if (field != null) {
            field.holding.clear();
            field.inside.clear();
            field.claimVerdict.clear();
            field.probeCache.clear();
            field.denyUntil.clear();
            field.entries = List.of();
            field.sealedOthers = 0;
        }
        SealNotifier.reset(player.getUUID());
    }

    @SubscribeEvent
    public static void onSealFieldServerStopped(ServerStoppedEvent event) {
        FIELDS.clear();
        LAST_TOGGLE.clear();
        LAST_REFRESH.clear();
        TRACKING.clear();
        GLIDE_WATCH.clear();
        SealNotifier.clear();
        tickValues = CurioSealConfig.DEFAULTS;
    }
}
