package com.flameforge.essentialcraft5.hoanna.survey;

import com.flameforge.essentialcraft5.hoanna.HoannaSearchBudget;
import com.flameforge.essentialcraft5.worldgen.hoanna.StructureForecast;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;

// 和故障核心解码共用 HoannaSearchBudget，全服每刻合计 ≤ 256 个群系采样点、≤ 2 ms；只读结构集的格子哈希和群系源，不加载、不生成区块。
// 采样上限靠包一层跳过表：Search 只在真要采样前问跳过表，问满 cap 次以后一律答跳过，已经找到的最近一处照样作数。
public final class SurveySearches {

    @FunctionalInterface
    public interface Finish {
        void done(ServerPlayer player, Optional<BlockPos> result);
    }

    public static final class Job {

        private final UUID player;
        private final ResourceKey<Level> dimension;
        private final StructureForecast.Search search;
        private final Finish finish;
        private boolean done;
        @Nullable
        private BlockPos result;

        private Job(UUID player, ResourceKey<Level> dimension, StructureForecast.Search search, Finish finish) {
            this.player = player;
            this.dimension = dimension;
            this.search = search;
            this.finish = finish;
        }

        public boolean done() {
            return done;
        }

        public Optional<BlockPos> result() {
            return Optional.ofNullable(result);
        }

        public int samples() {
            return search.samples();
        }

        public UUID player() {
            return player;
        }
    }

    private static final class CappedSkip implements Predicate<ChunkPos> {

        private final Predicate<ChunkPos> base;
        private final int cap;
        private int asked;

        CappedSkip(Predicate<ChunkPos> base, int cap) {
            this.base = base;
            this.cap = cap;
        }

        @Override
        public boolean test(ChunkPos chunk) {
            if (base.test(chunk)) {
                return true;
            }
            if (cap > 0 && asked >= cap) {
                return true;
            }
            asked++;
            return false;
        }
    }

    private static final Map<UUID, Job> JOBS = new LinkedHashMap<>();
    @Nullable
    private static volatile StructureForecast.World testWorld;

    private SurveySearches() {
    }

    public static StructureForecast.World world(ServerLevel level) {
        StructureForecast.World forced = testWorld;
        return forced != null ? forced : StructureForecast.World.of(level);
    }

    public static boolean busy(UUID player) {
        return JOBS.containsKey(player);
    }

    public static void cancel(UUID player) {
        JOBS.remove(player);
    }

    @Nullable
    public static Job start(ServerPlayer player, ServerLevel level, StructureForecast.World world, List<StructureForecast.Target> targets,
                            BlockPos center, int radius, Predicate<ChunkPos> skip, int sampleCap, Finish finish) {
        UUID id = player.getUUID();
        if (JOBS.containsKey(id)) {
            return null;
        }
        StructureForecast.Search search = new StructureForecast.Search(world, targets, center, radius, new CappedSkip(skip, sampleCap));
        Job job = new Job(id, level.dimension(), search, finish);
        JOBS.put(id, job);
        return job;
    }

    public static void tick(MinecraftServer server) {
        if (JOBS.isEmpty()) {
            return;
        }
        List<Job> finished = new ArrayList<>();
        Iterator<Job> it = JOBS.values().iterator();
        while (it.hasNext()) {
            Job job = it.next();
            ServerPlayer player = server.getPlayerList().getPlayer(job.player);
            if (player == null || !player.level().dimension().equals(job.dimension)) {
                it.remove();
                continue;
            }
            if (job.search.step(server)) {
                it.remove();
                finished.add(job);
            } else if (HoannaSearchBudget.take(server).empty()) {
                break;
            }
        }
        for (Job job : finished) {
            complete(server, job);
        }
    }

    private static void complete(@Nullable MinecraftServer server, Job job) {
        job.done = true;
        job.result = job.search.result().orElse(null);
        ServerPlayer player = server == null ? null : server.getPlayerList().getPlayer(job.player);
        if (player != null) {
            job.finish.done(player, job.search.result());
        }
    }

    // 搜索拿着世界的生成器，服务器停了要丢掉
    public static void clear() {
        JOBS.clear();
    }

    // GameTest 的测试世界是超平坦，没有城镇结构集；同一段同步代码里设、测、还原
    public static void setTestWorld(@Nullable StructureForecast.World world) {
        testWorld = world;
    }

    // 测试里的玩家不在服务器的玩家列表里，所以按传入的玩家回调
    public static void finishAllForTest(ServerPlayer... players) {
        List<Job> jobs = new ArrayList<>(JOBS.values());
        JOBS.clear();
        for (Job job : jobs) {
            job.search.finish();
            job.done = true;
            job.result = job.search.result().orElse(null);
            for (ServerPlayer player : players) {
                if (player.getUUID().equals(job.player)) {
                    job.finish.done(player, job.search.result());
                }
            }
        }
    }

    public static int stepAllForTest(MinecraftServer server) {
        int pending = 0;
        for (Job job : JOBS.values()) {
            if (!job.search.step(server)) {
                pending++;
            }
        }
        return pending;
    }
}
