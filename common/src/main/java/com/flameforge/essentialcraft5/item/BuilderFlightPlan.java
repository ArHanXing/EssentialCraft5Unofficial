package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.network.ECNetwork;
import com.flameforge.essentialcraft5.network.S2CBuilderFlightPacket;
import com.flameforge.essentialcraft5.registry.ECBuilder;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

// 飞行特效要提前 D 刻告诉客户端哪些格子要放，所以放置类在刻 t 只挑格子发包，到 t + D 才逐格复核、真放。
// 计划不取料、不扣 MRU、不改世界，执行时全部重查；每个任务最多攒 D + 1 段，执行落后就先不计划。
public final class BuilderFlightPlan {

    static final class Ring {
        final int lead;
        private final long[] due;
        private final int[] toIndex;
        private int head;
        private int size;
        int planNext;
        boolean sent;

        Ring(int lead) {
            this.lead = lead;
            this.due = new long[lead + 1];
            this.toIndex = new int[lead + 1];
        }

        boolean full() {
            return size == due.length;
        }

        int size() {
            return size;
        }

        void push(long dueTick, int to) {
            int slot = (head + size) % due.length;
            due[slot] = dueTick;
            toIndex[slot] = to;
            size++;
        }

        int executableUntil(long now, int next) {
            int until = next;
            for (int k = 0; k < size; k++) {
                int slot = (head + k) % due.length;
                if (due[slot] > now) {
                    break;
                }
                until = Math.max(until, toIndex[slot]);
            }
            return until;
        }

        void retire(int next) {
            while (size > 0 && toIndex[head] <= next) {
                head = (head + 1) % due.length;
                size--;
            }
        }

        void reset(int next) {
            head = 0;
            size = 0;
            planNext = next;
        }
    }

    public record Sent(ServerPlayer to, S2CBuilderFlightPacket packet) {
    }

    @Nullable
    private static List<Sent> recorder;

    private BuilderFlightPlan() {
    }

    // 要放在单独的 batch 里，@BeforeBatch 开、@AfterBatch 关
    public static void startRecording() {
        recorder = Collections.synchronizedList(new ArrayList<>());
    }

    public static void stopRecording() {
        recorder = null;
    }

    public static List<Sent> recorded() {
        List<Sent> list = recorder;
        return list == null ? List.of() : List.copyOf(list);
    }

    // 顺序照传进来的，客户端按包里的顺序错开落位时刻
    public static List<S2CBuilderFlightPacket> pack(int kind, int casterId, int jobId, int lead, LongArrayList positions, IntArrayList stateIds) {
        List<S2CBuilderFlightPacket> packets = new ArrayList<>();
        int n = Math.min(positions.size(), stateIds.size());
        int start = 0;
        while (start < n) {
            BlockPos first = BlockPos.of(positions.getLong(start));
            int minX = first.getX(), minY = first.getY(), minZ = first.getZ();
            int maxX = minX, maxY = minY, maxZ = minZ;
            IntArrayList palette = new IntArrayList();
            palette.add(stateIds.getInt(start));
            int end = start + 1;
            while (end < n && end - start < S2CBuilderFlightPacket.MAX_CELLS) {
                BlockPos pos = BlockPos.of(positions.getLong(end));
                int nMinX = Math.min(minX, pos.getX()), nMaxX = Math.max(maxX, pos.getX());
                int nMinY = Math.min(minY, pos.getY()), nMaxY = Math.max(maxY, pos.getY());
                int nMinZ = Math.min(minZ, pos.getZ()), nMaxZ = Math.max(maxZ, pos.getZ());
                if (nMaxX - nMinX > S2CBuilderFlightPacket.MAX_OFFSET || nMaxY - nMinY > S2CBuilderFlightPacket.MAX_OFFSET
                        || nMaxZ - nMinZ > S2CBuilderFlightPacket.MAX_OFFSET) {
                    break;
                }
                int state = stateIds.getInt(end);
                if (!palette.contains(state)) {
                    if (palette.size() >= S2CBuilderFlightPacket.MAX_PALETTE) {
                        break;
                    }
                    palette.add(state);
                }
                minX = nMinX;
                maxX = nMaxX;
                minY = nMinY;
                maxY = nMaxY;
                minZ = nMinZ;
                maxZ = nMaxZ;
                end++;
            }
            int[] cells = new int[end - start];
            for (int i = start; i < end; i++) {
                BlockPos pos = BlockPos.of(positions.getLong(i));
                cells[i - start] = S2CBuilderFlightPacket.packCell(pos.getX() - minX, pos.getY() - minY, pos.getZ() - minZ,
                        palette.indexOf(stateIds.getInt(i)));
            }
            packets.add(new S2CBuilderFlightPacket(kind, casterId, jobId, lead, BlockPos.asLong(minX, minY, minZ), palette.toIntArray(), cells));
            start = end;
        }
        return packets;
    }

    static S2CBuilderFlightPacket endPacket(int casterId, int jobId, int lead) {
        return new S2CBuilderFlightPacket(S2CBuilderFlightPacket.KIND_END, casterId, jobId, lead, 0L, new int[0], new int[0]);
    }

    static void send(@Nullable ServerLevel level, ServerPlayer caster, BoundingBox box, List<S2CBuilderFlightPacket> packets) {
        if (packets.isEmpty()) {
            return;
        }
        List<ServerPlayer> targets = recipients(level, caster, box, caster.server.getPlayerList().getPlayers());
        List<Sent> list = recorder;
        for (ServerPlayer target : targets) {
            for (S2CBuilderFlightPacket packet : packets) {
                if (list != null) {
                    list.add(new Sent(target, packet));
                }
                ECNetwork.sendTo(target, packet);
            }
        }
    }

    // 按离施工外框最近一点算距离，大范围施工时边上的人也收得到；施法者本人不管在哪个维度都收
    public static List<ServerPlayer> recipients(@Nullable ServerLevel level, ServerPlayer caster, BoundingBox box, Iterable<ServerPlayer> candidates) {
        List<ServerPlayer> targets = new ArrayList<>();
        if (!caster.hasDisconnected()) {
            targets.add(caster);
        }
        if (level == null) {
            return targets;
        }
        double radius = ECBuilder.Config.vfxSendRadius();
        for (ServerPlayer other : candidates) {
            if (other != caster && !other.getUUID().equals(caster.getUUID()) && !other.hasDisconnected() && other.level() == level
                    && BuilderSelection.distanceSqToBox(other.position(), box) <= radius * radius) {
                targets.add(other);
            }
        }
        return targets;
    }
}
