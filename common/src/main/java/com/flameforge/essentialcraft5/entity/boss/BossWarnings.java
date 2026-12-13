package com.flameforge.essentialcraft5.entity.boss;

import com.flameforge.essentialcraft5.network.ECNetwork;
import com.flameforge.essentialcraft5.network.S2CBossWarningPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

// 只管画面，伤害、判定都不经过这里
// GameTest 同一批并行跑，记录按所属实体分开取，互不干扰
public final class BossWarnings {

    public static final int DANGER = 0xFF2A4A;
    public static final int SOLAR = 0xFFD27A;
    public static final int CORROSION = 0xA8C83A;
    public static final int SHADOW = 0xB070FF;
    public static final int QUAKE = 0xFF7A3A;
    public static final int MATRIX = 0xE040C0;
    public static final int MRU_BLUE = 0x7A70FF;

    public static final double RANGE = 64D;

    private static final int LOG_LIMIT = 256;

    private static boolean capture;
    private static final Map<Integer, List<S2CBossWarningPacket>> LOG = new HashMap<>();
    private static final Map<Integer, List<S2CBossWarningPacket>> RESOLVED = new HashMap<>();
    // 各个世界的首领都往这里记
    private static final Map<Integer, Long> ACTIVE = new ConcurrentHashMap<>();

    private BossWarnings() {
    }

    public static void circle(Entity owner, @Nullable Entity follow, Vec3 center, double radius, int ticks, int color) {
        send(owner, new S2CBossWarningPacket(S2CBossWarningPacket.CIRCLE, owner.getId(), id(follow), center.x, center.y, center.z,
                (float) radius, 0F, 0F, 0F, 0F, ticks, 0, color, 0, 0));
    }

    public static void pillarCircle(Entity owner, Vec3 center, double radius, double height, int ticks, int color) {
        send(owner, new S2CBossWarningPacket(S2CBossWarningPacket.CIRCLE, owner.getId(), -1, center.x, center.y, center.z,
                (float) radius, (float) height, 0F, 0F, 0F, ticks, 0, color, 0, S2CBossWarningPacket.FLAG_PILLAR));
    }

    public static void sector(Entity owner, @Nullable Entity follow, Vec3 center, double radius, Vec3 dir, double halfAngle, int ticks, int color) {
        Vec3 d = horizontalUnit(dir);
        send(owner, new S2CBossWarningPacket(S2CBossWarningPacket.CIRCLE, owner.getId(), id(follow), center.x, center.y, center.z,
                (float) radius, (float) halfAngle, (float) d.x, 0F, (float) d.z, ticks, 0, color, 0, S2CBossWarningPacket.FLAG_SECTOR));
    }

    public static void line(Entity owner, Vec3 a, Vec3 b, double halfWidth, int ticks, int color) {
        Vec3 d = new Vec3(b.x - a.x, 0D, b.z - a.z);
        double half = d.length() * 0.5D;
        Vec3 dir = horizontalUnit(d);
        send(owner, new S2CBossWarningPacket(S2CBossWarningPacket.LINE, owner.getId(), -1, (a.x + b.x) * 0.5D, a.y, (a.z + b.z) * 0.5D,
                (float) half, (float) halfWidth, (float) dir.x, 0F, (float) dir.z, ticks, 0, color, 0, 0));
    }

    public static void tether(Entity owner, Vec3 from, Vec3 to, int ticks, int color, Iterable<ServerPlayer> viewers) {
        Vec3 d = to.subtract(from);
        double len = d.length();
        Vec3 dir = len < 1.0E-6D ? new Vec3(0D, 1D, 0D) : d.scale(1D / len);
        S2CBossWarningPacket packet = new S2CBossWarningPacket(S2CBossWarningPacket.LINE, owner.getId(), -1, from.x, from.y, from.z,
                (float) len, 0F, (float) dir.x, (float) dir.y, (float) dir.z, ticks, 0, color, 0, S2CBossWarningPacket.FLAG_TETHER);
        send(owner, packet, viewers);
    }

    public static void circleFor(Entity owner, Vec3 center, double radius, int ticks, int color, Iterable<ServerPlayer> viewers) {
        send(owner, new S2CBossWarningPacket(S2CBossWarningPacket.CIRCLE, owner.getId(), -1, center.x, center.y, center.z,
                (float) radius, 0F, 0F, 0F, 0F, ticks, 0, color, 0, 0), viewers);
    }

    public static void column(Entity owner, @Nullable Entity follow, Vec3 base, double height, double markRadius, int ticks, int color) {
        send(owner, new S2CBossWarningPacket(S2CBossWarningPacket.COLUMN, owner.getId(), id(follow), base.x, base.y, base.z,
                (float) height, (float) markRadius, 0F, 0F, 0F, ticks, 0, color, 0, 0));
    }

    public static void ring(Entity owner, @Nullable Entity follow, Vec3 center, double from, double to, double speed, double band, int delay,
                            int color) {
        int travel = Math.abs(speed) < 1.0E-6D ? 0 : (int) Math.ceil(Math.abs(to - from) / Math.abs(speed));
        send(owner, new S2CBossWarningPacket(S2CBossWarningPacket.RING, owner.getId(), id(follow), center.x, center.y, center.z,
                (float) from, (float) to, (float) speed, (float) band, 0F, delay + travel, delay, color, 0, 0));
    }

    public static void safeZone(Entity owner, Vec3 center, double safeRadius, double outerRadius, int ticks, int safeColor, int dangerColor) {
        send(owner, new S2CBossWarningPacket(S2CBossWarningPacket.SAFE_ZONE, owner.getId(), -1, center.x, center.y, center.z,
                (float) safeRadius, (float) Math.max(safeRadius, outerRadius), 0F, 0F, 0F, ticks, 0, safeColor, dangerColor, 0));
    }

    public static void resolve(Entity owner, int style, Vec3 at, double size, int color) {
        resolve(owner, style, at, size, 0D, Vec3.ZERO, 0, color, 0);
    }

    // 不记进进行中的预警：之后的撤销包不会把正在炸开的画面撤掉
    public static void resolve(Entity owner, int style, Vec3 at, double size, double size2, Vec3 dir, int delay, int color, int color2) {
        if (!(owner.level() instanceof ServerLevel level)) {
            return;
        }
        S2CBossWarningPacket packet = S2CBossWarningPacket.resolve(style, owner.getId(), -1, at.x, at.y, at.z, (float) size, (float) size2,
                (float) dir.x, (float) dir.y, (float) dir.z, 0, delay, color, color2);
        logResolved(owner, packet);
        broadcast(level, packet, RANGE + Math.max(size, dir.length()));
    }

    public static void attach(Entity owner, @Nullable Entity follow, int style, Vec3 at, double size, int ticks, int color) {
        if (!(owner.level() instanceof ServerLevel level)) {
            return;
        }
        S2CBossWarningPacket packet = S2CBossWarningPacket.resolve(style, owner.getId(), id(follow), at.x, at.y, at.z, (float) size, 0F,
                0F, 0F, 0F, ticks, 0, color, 0);
        long now = level.getGameTime();
        ACTIVE.merge(owner.getId(), now + packet.duration() + 1L, Math::max);
        logResolved(owner, packet);
        broadcast(level, packet, RANGE + size + (follow == null ? 0D : follow.distanceTo(owner)));
    }

    public static void cancel(Entity owner) {
        if (!(owner.level() instanceof ServerLevel level)) {
            return;
        }
        Long end = ACTIVE.remove(owner.getId());
        if (end == null || level.getGameTime() > end) {
            return;
        }
        S2CBossWarningPacket packet = S2CBossWarningPacket.cancel(owner.getId());
        log(owner, packet);
        ECNetwork.CHANNEL.send(PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(owner.getX(), owner.getY(), owner.getZ(),
                RANGE * 2D, level.dimension())), packet);
    }

    private static void send(Entity owner, S2CBossWarningPacket packet) {
        if (!(owner.level() instanceof ServerLevel level)) {
            return;
        }
        remember(owner, level, packet);
        double range = RANGE + Math.max(packet.size(), packet.kind() == S2CBossWarningPacket.CIRCLE ? 0F : packet.size2());
        ECNetwork.CHANNEL.send(PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(packet.x(), packet.y(), packet.z(),
                range, level.dimension())), packet);
    }

    private static void broadcast(ServerLevel level, S2CBossWarningPacket packet, double range) {
        ECNetwork.CHANNEL.send(PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(packet.x(), packet.y(), packet.z(),
                range, level.dimension())), packet);
    }

    private static void send(Entity owner, S2CBossWarningPacket packet, Iterable<ServerPlayer> viewers) {
        if (!(owner.level() instanceof ServerLevel level)) {
            return;
        }
        remember(owner, level, packet);
        for (ServerPlayer viewer : viewers) {
            if (!(viewer instanceof FakePlayer) && viewer.level() == level) {
                ECNetwork.sendTo(viewer, packet);
            }
        }
    }

    private static void remember(Entity owner, ServerLevel level, S2CBossWarningPacket packet) {
        long now = level.getGameTime();
        if (ACTIVE.size() > 64) {
            // 实体 id 一直在涨，不清会越攒越多
            Iterator<Map.Entry<Integer, Long>> it = ACTIVE.entrySet().iterator();
            while (it.hasNext()) {
                if (it.next().getValue() < now) {
                    it.remove();
                }
            }
        }
        ACTIVE.merge(owner.getId(), now + packet.duration() + 1L, Math::max);
        log(owner, packet);
    }

    private static void log(Entity owner, S2CBossWarningPacket packet) {
        if (!capture) {
            return;
        }
        List<S2CBossWarningPacket> list = LOG.computeIfAbsent(owner.getId(), k -> new ArrayList<>());
        if (list.size() < LOG_LIMIT) {
            list.add(packet);
        }
    }

    private static void logResolved(Entity owner, S2CBossWarningPacket packet) {
        if (!capture) {
            return;
        }
        List<S2CBossWarningPacket> list = RESOLVED.computeIfAbsent(owner.getId(), k -> new ArrayList<>());
        if (list.size() < LOG_LIMIT) {
            list.add(packet);
        }
    }

    private static int id(@Nullable Entity entity) {
        return entity == null ? -1 : entity.getId();
    }

    private static Vec3 horizontalUnit(Vec3 v) {
        double len = Math.sqrt(v.x * v.x + v.z * v.z);
        return len < 1.0E-6D ? new Vec3(1D, 0D, 0D) : new Vec3(v.x / len, 0D, v.z / len);
    }

    public static void captureForTest() {
        capture = true;
    }

    public static List<S2CBossWarningPacket> sentForTest(Entity owner) {
        List<S2CBossWarningPacket> list = LOG.get(owner.getId());
        return list == null ? List.of() : List.copyOf(list);
    }

    public static List<S2CBossWarningPacket> resolvedForTest(Entity owner) {
        List<S2CBossWarningPacket> list = RESOLVED.get(owner.getId());
        return list == null ? List.of() : List.copyOf(list);
    }

    public static void clearForTest(Entity owner) {
        LOG.remove(owner.getId());
        RESOLVED.remove(owner.getId());
    }
}
