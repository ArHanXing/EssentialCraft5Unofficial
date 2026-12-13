package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.compat.curio.CurioSealConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.FakePlayer;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

// 不刷屏：进出合并成一条发、同一人短时间又回来不提、进来又出去的互相抵掉。
// 只在服务端线程用，测试收集表除外。
public final class SealNotifier {

    public static final int MERGE_TICKS = 40;
    public static final int REENTER_QUIET_TICKS = 200;
    public static final int MAX_NAMES = 3;

    private static final String PREFIX = "message.essentialcraft5.computer_seal.";

    public record Sent(String key, boolean actionBar, Component text) {
    }

    private static final class WearerState {
        final Map<UUID, String> current = new LinkedHashMap<>();
        final Map<UUID, String> pendingEnter = new LinkedHashMap<>();
        final Map<UUID, String> pendingLeave = new LinkedHashMap<>();
        final Map<UUID, Long> leftAt = new HashMap<>();
        final Set<UUID> silent = new HashSet<>();
        Boolean pendingRunning;
        boolean running;
        long lastSent = Long.MIN_VALUE / 2;
        boolean noPowerTold;
        long poweredSince = NOT_POWERED;
    }

    private static final long NOT_POWERED = Long.MIN_VALUE;

    private static final Map<UUID, WearerState> WEARERS = new HashMap<>();
    private static final Map<UUID, List<Sent>> CAPTURE = new ConcurrentHashMap<>();

    private SealNotifier() {
    }

    public static void update(ServerPlayer wearer, Map<UUID, String> sealedOthers, boolean running, long now) {
        WearerState state = WEARERS.computeIfAbsent(wearer.getUUID(), id -> new WearerState());
        for (Map.Entry<UUID, String> entry : sealedOthers.entrySet()) {
            UUID id = entry.getKey();
            if (state.current.containsKey(id)) {
                continue;
            }
            if (state.pendingLeave.remove(id) != null) {
                // 出去又在同一个待发窗口里回来：两条抵掉
                continue;
            }
            Long left = state.leftAt.get(id);
            if (left != null && now - left >= 0 && now - left <= REENTER_QUIET_TICKS) {
                state.silent.add(id);
            } else {
                state.pendingEnter.put(id, entry.getValue());
            }
        }
        for (Map.Entry<UUID, String> entry : state.current.entrySet()) {
            UUID id = entry.getKey();
            if (sealedOthers.containsKey(id)) {
                continue;
            }
            state.leftAt.put(id, now);
            if (state.silent.remove(id)) {
                continue;
            }
            if (state.pendingEnter.remove(id) == null) {
                state.pendingLeave.put(id, entry.getValue());
            }
        }
        state.current.clear();
        state.current.putAll(sealedOthers);
        if (running != state.running) {
            state.running = running;
            state.pendingRunning = running;
        }
        state.leftAt.values().removeIf(at -> now - at > REENTER_QUIET_TICKS || now < at);
        flush(wearer, state, now);
    }

    private static void flush(ServerPlayer wearer, WearerState state, long now) {
        if (state.pendingEnter.isEmpty() && state.pendingLeave.isEmpty() && state.pendingRunning == null) {
            return;
        }
        if (now - state.lastSent < MERGE_TICKS && now >= state.lastSent) {
            return;
        }
        List<Component> parts = new ArrayList<>();
        if (!state.pendingEnter.isEmpty()) {
            parts.add(Component.translatable(PREFIX + "enter", names(state.pendingEnter.values())));
        }
        if (!state.pendingLeave.isEmpty()) {
            parts.add(Component.translatable(PREFIX + "leave", names(state.pendingLeave.values())));
        }
        if (state.pendingRunning != null) {
            parts.add(state.pendingRunning
                    ? Component.translatable(PREFIX + "running", state.current.size())
                    : Component.translatable(PREFIX + "standby"));
        }
        state.pendingEnter.clear();
        state.pendingLeave.clear();
        state.pendingRunning = null;
        state.lastSent = now;
        Component body = parts.get(0);
        for (int i = 1; i < parts.size(); i++) {
            body = Component.translatable(PREFIX + "join", body, parts.get(i));
        }
        send(wearer, "status", true, Component.translatable(PREFIX + "status", body).withStyle(ChatFormatting.LIGHT_PURPLE));
    }

    public static Component names(Collection<String> all) {
        List<String> list = new ArrayList<>(all);
        int shown = Math.min(MAX_NAMES, list.size());
        Component head = switch (shown) {
            case 0 -> Component.empty();
            case 1 -> Component.literal(list.get(0));
            case 2 -> Component.translatable(PREFIX + "list2", list.get(0), list.get(1));
            default -> Component.translatable(PREFIX + "list3", list.get(0), list.get(1), list.get(2));
        };
        return list.size() > shown ? Component.translatable(PREFIX + "more", head, list.size()) : head;
    }

    public static void noPower(ServerPlayer wearer, int perSecond) {
        WearerState state = WEARERS.computeIfAbsent(wearer.getUUID(), id -> new WearerState());
        state.poweredSince = NOT_POWERED;
        if (state.noPowerTold) {
            return;
        }
        state.noPowerTold = true;
        Component text = Component.translatable(PREFIX + "no_power", perSecond).withStyle(ChatFormatting.GOLD);
        send(wearer, "no_power", false, text);
        send(wearer, "no_power", true, text);
    }

    // 运转时要连续供电满 REENTER_QUIET_TICKS 刻才再提：电量卡在边上来回切时，「电量不足」不会每隔几秒刷一次
    public static void powered(ServerPlayer wearer, boolean running, long now) {
        WearerState state = WEARERS.get(wearer.getUUID());
        if (state == null || !state.noPowerTold) {
            return;
        }
        if (!running) {
            state.noPowerTold = false;
            state.poweredSince = NOT_POWERED;
        } else if (state.poweredSince == NOT_POWERED || now < state.poweredSince) {
            state.poweredSince = now;
        } else if (now - state.poweredSince >= REENTER_QUIET_TICKS) {
            state.noPowerTold = false;
            state.poweredSince = NOT_POWERED;
        }
    }

    // 整合包里没读过手册的玩家只看得到这一行，所以打开时说清楚它压制谁
    public static void toggled(ServerPlayer wearer, boolean on, CurioSealConfig.Values cfg) {
        Component text;
        if (!on) {
            text = Component.translatable(PREFIX + "off").withStyle(ChatFormatting.GRAY);
        } else if (cfg.requireRecentCombat()) {
            text = Component.translatable(PREFIX + "on_combat", cfg.radius(), seconds(cfg.combatWindowTicks())).withStyle(ChatFormatting.LIGHT_PURPLE);
        } else {
            text = Component.translatable(PREFIX + "on", cfg.radius()).withStyle(ChatFormatting.LIGHT_PURPLE);
        }
        send(wearer, on ? "on" : "off", true, text);
    }

    public static String seconds(int ticks) {
        return ticks % 20 == 0 ? Integer.toString(ticks / 20) : java.math.BigDecimal.valueOf(ticks / 20D).stripTrailingZeros().toPlainString();
    }

    public static void unavailable(ServerPlayer wearer, Component reason) {
        send(wearer, "unavailable", true, Component.translatable(PREFIX + "unavailable", reason).withStyle(ChatFormatting.GRAY));
    }

    public static void incomplete(ServerPlayer wearer) {
        send(wearer, "incomplete", true, Component.translatable(PREFIX + "incomplete").withStyle(ChatFormatting.GRAY));
    }

    public static void disabledWorld(ServerPlayer wearer) {
        send(wearer, "disabled_world", true, Component.translatable(PREFIX + "disabled_world").withStyle(ChatFormatting.GRAY));
    }

    public static void reset(UUID wearer) {
        WEARERS.remove(wearer);
    }

    public static void clear() {
        WEARERS.clear();
    }

    private static void send(ServerPlayer player, String key, boolean actionBar, Component text) {
        List<Sent> capture = CAPTURE.get(player.getUUID());
        if (capture != null) {
            capture.add(new Sent(PREFIX + key, actionBar, text));
        }
        if (!(player instanceof FakePlayer)) {
            player.displayClientMessage(text, actionBar);
        }
    }

    public static List<Sent> captureForTest(UUID player) {
        List<Sent> list = Collections.synchronizedList(new ArrayList<>());
        CAPTURE.put(player, list);
        return list;
    }

    public static void stopCapture(UUID player) {
        CAPTURE.remove(player);
    }

    // 只被自己的场压着不算一次被压制：不出字，不占这次登录第一次，解除时不出恢复生效、也不记解除时刻，
    // 否则别人随后真来封你会被当成刚解除又被压制，一个字都不出。
    // 逻辑写在这里好测；时钟由调用方给，客户端自己数的刻。
    public static final class VictimDebounce {

        public enum Kind {
            FIRST,
            SEALED,
            QUIET,
            SELF
        }

        private boolean toldThisLogin;
        private boolean lastQuiet;
        private boolean selfOnly;
        private long lastReleased = Long.MIN_VALUE / 2;

        public Kind onSealed(long now) {
            return onSealed(now, false);
        }

        public Kind onSealed(long now, boolean selfOnly) {
            this.selfOnly = selfOnly;
            if (selfOnly) {
                return Kind.SELF;
            }
            if (!toldThisLogin) {
                toldThisLogin = true;
                lastQuiet = false;
                return Kind.FIRST;
            }
            lastQuiet = now - lastReleased >= 0 && now - lastReleased <= REENTER_QUIET_TICKS;
            return lastQuiet ? Kind.QUIET : Kind.SEALED;
        }

        @Nullable
        public Kind onOthersJoined(long now) {
            return selfOnly ? onSealed(now, false) : null;
        }

        public boolean selfOnly() {
            return selfOnly;
        }

        public boolean onReleased(long now) {
            if (selfOnly) {
                selfOnly = false;
                return false;
            }
            lastReleased = now;
            return !lastQuiet;
        }

        public void reset() {
            toldThisLogin = false;
            lastQuiet = false;
            selfOnly = false;
            lastReleased = Long.MIN_VALUE / 2;
        }
    }
}
