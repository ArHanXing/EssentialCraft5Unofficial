package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.hoanna.HoannaSearchBudget;
import com.flameforge.essentialcraft5.item.GlitchyCoreItem;
import com.flameforge.essentialcraft5.item.InquisitoriumCoordinatesItem;
import com.flameforge.essentialcraft5.mru.ECCorruption;
import com.flameforge.essentialcraft5.registry.ECHoanna;
import com.flameforge.essentialcraft5.registry.ECInquisitorium;
import com.flameforge.essentialcraft5.registry.ECInquisitoriumOutpost;
import com.flameforge.essentialcraft5.worldgen.hoanna.StructureForecast;
import com.flameforge.essentialcraft5.worldgen.hoanna.outpost.OutpostStructures;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.RandomSupport;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

// 两格都有东西时照普通配方走；漏斗、管道塞不进故障核心（按配方表放位置），要手放。平衡值跑出窗口只停住不清零，换了输入才清零。
// 找坐标只采样群系噪声、不加载区块：海纳尔七个群系的深度参数都是 [0, 1]，看一个高度就够；一个点约 7~8 µs，全服每刻合计有预算。
// 找不到就退回解码处朝某个方向 fallback_distance 格，方向只由世界种子和解码处的 x / z 定，同一处解码每次都是这一点。
// GameTest 造的真玩家不在世界的玩家表里，候选人、群系源、预算都用 setTest* 换，同一段同步代码里设、测、置回。
public final class GlitchyCoreDecoder {

    /** 看群系的高度（海纳尔的海平面附近） */
    public static final int SEARCH_Y = 64;
    /** 找坐标全服每刻合计最多看几个点（和别的找地方的共用 {@link HoannaSearchBudget}；一个点约 7~8 µs，256 个约 2 ms） */
    public static final int SEARCH_BUDGET_PER_TICK = HoannaSearchBudget.POINTS_PER_TICK;
    /** 找坐标全服每刻合计最多花多少纳秒（慢一些的机器上点数没用完也停） */
    public static final long SEARCH_NANOS_PER_TICK = HoannaSearchBudget.NANOS_PER_TICK;
    public static final int SEARCH_CLOCK_CHUNK = 32;
    /** 一次搜索最多几圈（螺旋 (2n + 1)² 个点，256 圈约 26 万个点）；半径 ÷ 步长超过时步长加大 */
    public static final int MAX_RINGS = 256;
    // 只给测试用，不受全服预算管
    private static final int FINISH_CHUNK = 1024;
    // 同富集仓成形、定向培育的 16 格
    public static final double GUIDE_RADIUS = 16D;
    /** 平衡值比较时放过 float 误差（目标是两位小数） */
    private static final double BALANCE_EPSILON = 1.0E-4D;

    public static final String TAG = "decode";
    private static final String TAG_SLOT = "slot";
    private static final String TAG_TARGET = "target";
    private static final String TAG_PROGRESS = "progress";

    @Nullable
    private static List<? extends Player> testCandidates;
    @Nullable
    private static SiteSource testSiteSource;
    @Nullable
    private static Set<Holder<Biome>> testSites;
    @Nullable
    private static Integer testBudget;

    public record Input(int slot, float target) {
    }

    public record SiteSource(BiomeSource source, Climate.Sampler sampler, @Nullable StructureForecast.World forecast, List<StructureForecast.Target> outposts) {

        public SiteSource {
            outposts = List.copyOf(outposts);
        }

        public SiteSource(BiomeSource source, Climate.Sampler sampler) {
            this(source, sampler, null, List.of());
        }

        public static SiteSource of(StructureForecast.World forecast, List<StructureForecast.Target> outposts) {
            return new SiteSource(forecast.biomes(), forecast.sampler(), forecast, outposts);
        }

        public SiteSource withoutOutposts() {
            return forecast == null && outposts.isEmpty() ? this : new SiteSource(source, sampler);
        }

        public boolean findsOutposts() {
            return forecast != null && !outposts.isEmpty();
        }
    }

    public record View(int progress, int required, float balanceMin, float balanceMax, int costPerTick) {
    }

    @Nullable
    private Input tracked;
    private int progress;
    @Nullable
    private SiteSearch search;

    @Nullable
    public static Input input(ItemStack top, ItemStack bottom) {
        Float upper = GlitchyCoreItem.targetBalance(top);
        Float lower = GlitchyCoreItem.targetBalance(bottom);
        if (upper != null && bottom.isEmpty()) {
            return new Input(RadiatingChamberBlockEntity.SLOT_TOP, upper);
        }
        if (lower != null && top.isEmpty()) {
            return new Input(RadiatingChamberBlockEntity.SLOT_BOTTOM, lower);
        }
        return null;
    }

    // 向下取整的差分，ticks 刻加起来正好 total
    public static int costAt(int progress, int total, int ticks) {
        if (ticks <= 0 || total <= 0) {
            return 0;
        }
        long next = (long) total * (progress + 1L) / ticks;
        long here = (long) total * progress / ticks;
        return (int) Math.max(0L, next - here);
    }

    public void track(Input input) {
        if (!input.equals(tracked)) {
            tracked = input;
            progress = 0;
            search = null;
        }
    }

    public void reset() {
        tracked = null;
        progress = 0;
        search = null;
    }

    public int progress() {
        return progress;
    }

    public int locateSamples() {
        SiteSearch current = search;
        return current == null ? 0 : current.samples();
    }

    @Nullable
    public View view() {
        Input input = tracked;
        if (input == null) {
            return null;
        }
        ECInquisitorium.Rules.Values values = ECInquisitorium.Rules.values();
        float tolerance = (float) values.decodeTolerance();
        int ticks = values.decodeTicks();
        int cost = ticks <= 0 ? 0 : (int) Math.ceil((double) values.decodeMru() / ticks);
        return new View(Math.min(progress, ticks), ticks, input.target() - tolerance, input.target() + tolerance, cost);
    }

    public static boolean inWindow(float balance, float target, double tolerance) {
        return Math.abs(balance - target) <= tolerance + BALANCE_EPSILON;
    }

    RadiatingChamberBlockEntity.Status tick(RadiatingChamberBlockEntity be, ServerLevel level, Input input) {
        track(input);
        ECInquisitorium.Rules.Values values = ECInquisitorium.Rules.values();
        if (!be.inventory.getStackInSlot(RadiatingChamberBlockEntity.SLOT_OUTPUT).isEmpty()) {
            return RadiatingChamberBlockEntity.Status.OUTPUT_FULL;
        }
        int ticks = values.decodeTicks();
        if (progress < ticks) {
            if (!inWindow(be.mru.getBalance(), input.target(), values.decodeTolerance())) {
                return RadiatingChamberBlockEntity.Status.DECODE_BALANCE;
            }
            int cost = costAt(progress, values.decodeMru(), ticks);
            if (be.mru.getMRU() < cost) {
                return RadiatingChamberBlockEntity.Status.NO_MRU;
            }
            if (cost > 0) {
                be.mru.extractMRU(cost, true);
            }
            if (ECConfig.get(RadiatingChamberBlockEntity.Config.generateCorruption)) {
                ECCorruption.randomIncreaseAt(level, be.getBlockPos(), level.random, ECConfig.get(RadiatingChamberBlockEntity.Config.maxCorruptionGen));
            }
            progress++;
            level.blockEntityChanged(be.getBlockPos());
            if (progress < ticks) {
                return RadiatingChamberBlockEntity.Status.DECODING;
            }
        }
        if (search == null) {
            SiteSource source = siteSource(level);
            if (source != null && !ECInquisitoriumOutpost.Config.decoderTargetsOutpost()) {
                source = source.withoutOutposts();
            }
            Set<Holder<Biome>> sites = testSites;
            int x = be.getBlockPos().getX();
            int z = be.getBlockPos().getZ();
            search = source != null && sites != null
                    ? SiteSearch.start(source, sites, x, z, values.searchRadius(), values.searchStep())
                    : SiteSearch.start(source, x, z, values.searchRadius(), values.searchStep());
        }
        if (!search.done()) {
            Integer fixed = testBudget;
            HoannaSearchBudget.Grant grant = fixed != null ? new HoannaSearchBudget.Grant(fixed, Long.MAX_VALUE) : HoannaSearchBudget.take(level.getServer());
            if (grant.empty()) {
                return RadiatingChamberBlockEntity.Status.LOCATING;
            }
            int before = search.samples();
            long started = System.nanoTime();
            boolean finished = search.advance(grant.points(), grant.nanos());
            if (fixed == null) {
                // 按实际看的点数和花的时间记账：提前找到的不白扣
                HoannaSearchBudget.charge(search.samples() - before, System.nanoTime() - started);
            }
            if (!finished) {
                return RadiatingChamberBlockEntity.Status.LOCATING;
            }
        }
        BlockPos found = search.found();
        InquisitoriumCoordinatesItem.Target target = found != null
                ? new InquisitoriumCoordinatesItem.Target(ECHoanna.ID, found.getX(), found.getZ())
                : fallback(be.getBlockPos(), values.fallbackDistance(), fallbackRandom(level.getSeed(), be.getBlockPos()));
        be.inventory.extractItem(input.slot(), 1, false);
        be.inventory.setStackInSlot(RadiatingChamberBlockEntity.SLOT_OUTPUT, InquisitoriumCoordinatesItem.create(target));
        awardNearby(level, be.getBlockPos());
        reset();
        level.blockEntityChanged(be.getBlockPos());
        return RadiatingChamberBlockEntity.Status.IDLE;
    }

    public static InquisitoriumCoordinatesItem.Target fallback(BlockPos origin, int distance, RandomSource random) {
        double angle = random.nextDouble() * Math.PI * 2D;
        return new InquisitoriumCoordinatesItem.Target(ECHoanna.ID, origin.getX() + Mth.floor(Math.cos(angle) * distance),
                origin.getZ() + Mth.floor(Math.sin(angle) * distance));
    }

    // 高度不算，同一处解码每次掷出同一个方向；相邻的格子先打散再当种子
    public static RandomSource fallbackRandom(long worldSeed, BlockPos origin) {
        long mixed = worldSeed ^ (origin.getX() * 0x9E3779B97F4A7C15L) ^ (origin.getZ() * 0xC2B2AE3D27D4EB4FL);
        return RandomSource.create(RandomSupport.mixStafford13(mixed));
    }

    private static void awardNearby(ServerLevel level, BlockPos pos) {
        List<? extends Player> candidates = testCandidates != null ? testCandidates : level.players();
        Vec3 center = Vec3.atCenterOf(pos);
        for (Player player : candidates) {
            if (player instanceof ServerPlayer serverPlayer && player.level() == level
                    && player.position().distanceToSqr(center) <= GUIDE_RADIUS * GUIDE_RADIUS) {
                PlayerPentacleBlockEntity.award(serverPlayer, ECInquisitorium.ADVANCEMENT_DECODED, ECInquisitorium.ADVANCEMENT_CRITERION);
            }
        }
    }

    @Nullable
    private static SiteSource siteSource(ServerLevel level) {
        SiteSource override = testSiteSource;
        if (override != null) {
            return override;
        }
        ServerLevel hoanna = level.getServer().getLevel(ECHoanna.LEVEL);
        if (hoanna == null) {
            return null;
        }
        StructureForecast.World forecast = StructureForecast.World.of(hoanna);
        Optional<Holder.Reference<StructureSet>> set = hoanna.registryAccess().registryOrThrow(Registries.STRUCTURE_SET).getHolder(OutpostStructures.SET);
        return SiteSource.of(forecast, set.map(holder -> StructureForecast.targets(forecast, holder)).orElse(List.of()));
    }

    // 找坐标的进度不存，读档后重找

    public void save(CompoundTag parent) {
        Input input = tracked;
        if (input == null || progress <= 0) {
            return;
        }
        CompoundTag tag = new CompoundTag();
        tag.putInt(TAG_SLOT, input.slot());
        tag.putFloat(TAG_TARGET, input.target());
        tag.putInt(TAG_PROGRESS, progress);
        parent.put(TAG, tag);
    }

    public void load(CompoundTag parent) {
        reset();
        if (!parent.contains(TAG, Tag.TAG_COMPOUND)) {
            return;
        }
        CompoundTag tag = parent.getCompound(TAG);
        tracked = new Input(tag.getInt(TAG_SLOT), tag.getFloat(TAG_TARGET));
        progress = Math.max(0, tag.getInt(TAG_PROGRESS));
    }

    // 同一段同步代码里设、测、置回
    public static void setTestCandidates(@Nullable List<? extends Player> candidates) {
        testCandidates = candidates;
    }

    public static void setTestSiteSource(@Nullable SiteSource source) {
        testSiteSource = source;
    }

    public static void setTestSites(@Nullable Set<Holder<Biome>> sites) {
        testSites = sites == null ? null : Set.copyOf(sites);
    }

    // 同一刻里连着推几十刻的测试要它：不然第一次调用以后这一刻的预算就用完了，并行的测试也会互相抢
    public static void setTestBudget(@Nullable Integer perCall) {
        testBudget = perCall;
    }

    public static void resetBudgetForTest(MinecraftServer server, int points, long nanos) {
        HoannaSearchBudget.resetForTest(server, points, nanos);
    }

    // 照原版 BiomeSource.findClosestBiome3d 的螺旋，只看一个高度；只读群系噪声和格子哈希，不加载区块
    public static final class SiteSearch {

        @Nullable
        private final SiteSource source;
        @Nullable
        private final StructureForecast.Search outpostSearch;
        private boolean outpostFound;
        private int outpostSamples;
        private final Set<Holder<Biome>> sites;
        private final Iterator<BlockPos.MutableBlockPos> spiral;
        private final int originX;
        private final int originZ;
        private final int step;
        private boolean done;
        @Nullable
        private BlockPos found;
        private int samples;

        private SiteSearch(@Nullable SiteSource source, Set<Holder<Biome>> sites, int x, int z, int radius, int step) {
            this.source = source;
            this.originX = x;
            this.originZ = z;
            this.step = stepFor(radius, step);
            this.sites = sites;
            this.spiral = BlockPos.spiralAround(BlockPos.ZERO, Math.max(0, Math.floorDiv(radius, this.step)), Direction.EAST, Direction.SOUTH).iterator();
            this.outpostSearch = source != null && source.findsOutposts()
                    ? new StructureForecast.Search(source.forecast(), source.outposts(), new BlockPos(x, SEARCH_Y, z), Math.max(0, radius), chunk -> false)
                    : null;
            this.done = source == null || (sites.isEmpty() && outpostSearch == null);
        }

        // 半径 ÷ 步长超过 MAX_RINGS 圈时加大步长，半径不变，一次搜索的总点数有上限
        public static int stepFor(int radius, int step) {
            int base = Math.max(1, step);
            int needed = (int) Math.ceil(Math.max(0, radius) / (double) MAX_RINGS);
            return Math.max(base, needed);
        }

        public static SiteSearch start(@Nullable SiteSource source, int x, int z, int radius, int step) {
            Set<Holder<Biome>> sites = source == null ? Set.of() : source.source().possibleBiomes().stream()
                    .filter(biome -> biome.is(ECInquisitorium.INQUISITORIUM_SITES))
                    .collect(Collectors.toUnmodifiableSet());
            return new SiteSearch(source, sites, x, z, radius, step);
        }

        public static SiteSearch start(SiteSource source, Set<Holder<Biome>> sites, int x, int z, int radius, int step) {
            return new SiteSearch(source, Set.copyOf(sites), x, z, radius, step);
        }

        public boolean advance(int budget) {
            return advance(budget, Long.MAX_VALUE);
        }

        // 头一批总会看完，保证每次都有进展
        public boolean advance(int budget, long nanos) {
            if (done || source == null) {
                done = true;
                return true;
            }
            long started = System.nanoTime();
            int left = budget;
            if (outpostSearch != null && !outpostSearch.done()) {
                int before = outpostSearch.samples();
                boolean finished = outpostSearch.advance(left, nanos);
                int used = outpostSearch.samples() - before;
                outpostSamples += used;
                samples += used;
                left -= used;
                if (!finished) {
                    return false;
                }
                Optional<BlockPos> outpost = outpostSearch.result();
                if (outpost.isPresent()) {
                    found = new BlockPos(outpost.get().getX(), SEARCH_Y, outpost.get().getZ());
                    outpostFound = true;
                    done = true;
                    return true;
                }
                if (sites.isEmpty()) {
                    done = true;
                    return true;
                }
                // 这一次的点数、时间用完了就下一次再找群系（前哨那一步这次已经走完，每次都有进展）
                if (left <= 0 || System.nanoTime() - started >= nanos) {
                    return false;
                }
            }
            int quartY = QuartPos.fromBlock(SEARCH_Y);
            for (int i = 0; i < left; i++) {
                if (i > 0 && i % SEARCH_CLOCK_CHUNK == 0 && System.nanoTime() - started >= nanos) {
                    return false;
                }
                if (!spiral.hasNext()) {
                    done = true;
                    return true;
                }
                BlockPos.MutableBlockPos offset = spiral.next();
                int x = originX + offset.getX() * step;
                int z = originZ + offset.getZ() * step;
                samples++;
                Holder<Biome> biome = source.source().getNoiseBiome(QuartPos.fromBlock(x), quartY, QuartPos.fromBlock(z), source.sampler());
                if (sites.contains(biome)) {
                    found = new BlockPos(x, SEARCH_Y, z);
                    done = true;
                    return true;
                }
            }
            return false;
        }

        public SiteSearch finish() {
            while (!advance(FINISH_CHUNK)) {
            }
            return this;
        }

        public boolean done() {
            return done;
        }

        @Nullable
        public BlockPos found() {
            return found;
        }

        public boolean foundOutpost() {
            return outpostFound;
        }

        public int outpostSamples() {
            return outpostSamples;
        }

        public int samples() {
            return samples;
        }
    }
}
