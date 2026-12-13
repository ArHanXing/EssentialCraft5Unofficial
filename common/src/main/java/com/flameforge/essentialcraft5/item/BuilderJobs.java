package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.mru.MRUDrain;
import com.flameforge.essentialcraft5.registry.ECBuilder;
import com.flameforge.essentialcraft5.util.ECItemEntities;
import com.flameforge.essentialcraft5.util.ECLevels;
import com.flameforge.essentialcraft5.util.ECProtection;
import com.flameforge.essentialcraft5.network.S2CBuilderFlightPacket;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.piston.PistonHeadBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.PistonType;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.IntFunction;

// 每刻在 ServerTickEvent END 做一批，不嵌在别的破坏过程里：混合端的破坏事件全局只有一个槽。
// 第一次真被拒以后每格先 ECProtection.check 探测：混合端每次真放置被拒会重发整份背包，领地那边也可能每次提示一句；另数连续被拒，防只禁止放置的领地。
// 放置时手传没拿魔杖的那只：混合端按这只手报放置用的物品，传 null 报主手就成了放下一根魔杖；材料不是副手来的，发事件那一刻临时换成 1 个材料。
// 任务、排队、撤销记录都不存盘，只在服务端线程上用；类名带模块前缀，Forge 按包名 + 简单类名 + 方法名 + 事件类型认监听器。
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class BuilderJobs {

    // 含不用动的格子：4 096 格的选区全是不用动的格子时也要 4 刻才扫完
    public static final int SCAN_PER_TICK = 1024;
    private static final int EFFECT_STRIDE = 16;
    public static final int MAX_EFFECTS_PER_TICK = 4;
    // 按累计算、不按连续算：选区一半在别人领地里时，每层连续被拒的就有上百格，按连续算第一层就误停；
    // 一行被拒一行放行地交替时，连续计数又会不停清零，封不住总量。
    public static final int DENIED_LIMIT = 256;
    // 只在先探后放下数真放 / 真拆被拒，探测被拒的不算，所以选区一半在别人领地里不会误停；
    // 没在先探后放时所有被拒都是真被拒，这时不数连续，只受累计上限管。
    public static final int DENIED_STREAK_LIMIT = 8;
    public static final int CONFIRM_TICKS = 60;
    public static final int PRE_PROBE_SAMPLES = 16;
    public static final int RESUME_CHECK_TICKS = 10;
    public static final int UNDO_DEPTH = 1;
    public static final int DEFAULT_CONFIRM_THRESHOLD = 1024;
    private static final int RESULT_HISTORY = 64;
    // 原版客户端按住右键时每 4 刻重发一次「使用物品」，取 6 刻、被忽略的那一下也刷新时间，按住不放的连发就永远进不来：
    // 二次确认不会被按住自动通过，铺面也不会自动再排一单叠出第二层，必须松开再按。
    public static final int REQUEST_GAP_TICKS = 6;
    // 探测预算一直不够就不再探、直接走真事件：照样受保护，只是多发几次真事件
    public static final int PROBE_WAIT_LIMIT = 40;

    private static final Map<UUID, Job> JOBS = new LinkedHashMap<>();
    private static final List<Job> WAITING = new ArrayList<>();
    private static final Map<UUID, Result> RESULTS = new LinkedHashMap<>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<UUID, Result> eldest) {
            return size() > RESULT_HISTORY;
        }
    };
    private static final Map<UUID, Pending> PENDING = new HashMap<>();
    private static final Map<UUID, Long> LAST_REQUEST = new HashMap<>();
    private static final Map<UUID, Survey> SURVEYS = new LinkedHashMap<>();
    private static final Map<UUID, StartResult> LAST_SURVEY = new HashMap<>();
    private static final Map<UUID, Long> LAST_CLEAR = new HashMap<>();
    private static int rotation;
    private static int surveyRotation;
    private static boolean timeExhausted;
    private static int nextJobId;

    private BuilderJobs() {
    }

    public enum StartResult {
        STARTED,
        QUEUED,
        NEEDS_CONFIRM,
        NOT_REAL_PLAYER,
        BUSY,
        CANNOT_BUILD,
        NOT_A_WAND,
        NO_POINTS,
        OTHER_DIMENSION,
        DISABLED_DIMENSION,
        NO_BLOCK,
        TOO_BIG,
        OUT_OF_REACH,
        NOT_LOADED,
        NOTHING_TO_UNDO,
        UNDO_EXPIRED,
        // 清除的结果不能撤，也不越过它去撤更早那次放置
        UNDO_CLEARED,
        SURVEYING,
        NO_SURFACE
    }

    public enum StopReason {
        FINISHED,
        STOPPED,
        OUT_OF_MATERIAL,
        NO_MRU,
        INTERRUPTED,
        DENIED
    }

    public enum Kind {
        BUILD,
        UNDO
    }

    public record Result(StopReason reason, int done, int denied, int skipped, int peakEffects, int probedDenied, int unloaded, Kind kind, String messageKey,
                         int brokenOnly) {
    }

    // pausedForMru 要服务端给：客户端不能拿手头还有多少料反推，随身容器里看得见、取不出来的料（处理器过滤规则拒绝取出）也算在手头的数里
    public record Snapshot(Kind kind, boolean paused, boolean queued, int done, int total, int queueAhead, int pauseTicksLeft, boolean pausedForMru,
                           boolean surveying) {
    }

    private static final class Survey {
        final ServerPlayer player;
        final InteractionHand hand;
        final ItemStack wand;
        final BuilderMode mode;
        final ResourceKey<Level> dimension;
        final BuilderShapes.Hit hit;
        final boolean confirm;
        /** 点下去的那一刻：二次确认的时限从这一刻算，不从测完算 */
        final long requestedAt;
        final BuilderSurface.Scan scan;

        Survey(ServerPlayer player, InteractionHand hand, ItemStack wand, BuilderMode mode, BuilderShapes.Hit hit, boolean confirm, long requestedAt,
               BuilderSurface.Scan scan) {
            this.player = player;
            this.hand = hand;
            this.wand = wand;
            this.mode = mode;
            this.dimension = player.level().dimension();
            this.hit = hit;
            this.confirm = confirm;
            this.requestedAt = requestedAt;
            this.scan = scan;
        }

        UUID owner() {
            return player.getUUID();
        }
    }

    // 直接存各项按值比，不压成哈希：两单撞出同一个数时，第二单会被当成确认
    private record Pending(Fingerprint fingerprint, long expires) {
    }

    private record Fingerprint(BoundingBox box, BlockPos anchor, int size, BuilderMode mode, @Nullable Block block, BuilderShape shape,
                               @Nullable BuilderMix.Table mix) {
    }

    private static final class Job {
        final int id = ++nextJobId;
        final Kind kind;
        final ServerPlayer player;
        final InteractionHand hand;
        final ItemStack wand;
        final BuilderMode mode;
        final ResourceKey<Level> dimension;
        @Nullable
        final BuilderArea area;
        final BoundingBox box;
        final int total;
        @Nullable
        final Block block;
        @Nullable
        final Item material;
        final Block[] blocks;
        final Item[] items;
        @Nullable
        final BuilderMix.Table mix;
        final long mixSeed;
        final boolean salvage;
        final Set<Item> discard;
        @Nullable
        final BuilderUndo.Record record;
        boolean recordPushed;
        final BuilderMaterials.Cursor cursor = new BuilderMaterials.Cursor();
        int next;
        int done;
        int needed;
        int denied;
        int probedDenied;
        int deniedStreak;
        int brokenOnly;
        boolean stoppedByStreak;
        int skipped;
        int unloaded;
        int effects;
        int peakEffects;
        boolean probeMode;
        long probeWaitSince = -1;
        // 放弃过就不再打开，不然每被拒一格就要再等一轮
        boolean probeAbandoned;
        // 事件监听器在一格的放置、破坏里把人弄死或换维度时，同一个任务会被结束两次
        boolean finished;
        @Nullable
        StopReason finishReason;
        boolean paused;
        @Nullable
        StopReason pauseReason;
        long pauseDeadline = -1;
        long lastResumeCheck;
        @Nullable
        BlockPos lastPlacedPos;
        @Nullable
        BlockState lastPlacedState;
        // 每刻开头按 wand 重算一次，配置重载后下一刻就生效
        BuilderTier.Stats stats;
        final int lead;
        @Nullable
        final BuilderFlightPlan.Ring ring;
        @Nullable
        LongArrayList flewBack;
        @Nullable
        IntArrayList flewBackStates;
        // 进了飞行包的格子，放置声由客户端在落位时放；没进包的（计划时跳过后来又要放的、六面被包住的、预计放不下的）执行时照旧由服务端放
        @Nullable
        final LongOpenHashSet flown;

        Job(Kind kind, ServerPlayer player, InteractionHand hand, ItemStack wand, BuilderMode mode, @Nullable BuilderArea area, BoundingBox box,
            int total, @Nullable Block block, @Nullable BuilderUndo.Record record, @Nullable BuilderMix.Table mix) {
            this.kind = kind;
            this.player = player;
            this.hand = hand;
            this.wand = wand;
            this.mode = mode;
            this.dimension = player.level().dimension();
            this.area = area;
            this.box = box;
            this.total = total;
            this.block = block;
            this.material = block == null ? null : block.asItem();
            this.record = record;
            this.stats = BuilderTier.stats(wand);
            this.mix = kind == Kind.BUILD && area != null ? mix : null;
            if (this.mix != null) {
                int n = this.mix.size();
                this.blocks = new Block[n];
                this.items = new Item[n];
                for (int i = 0; i < n; i++) {
                    this.blocks[i] = this.mix.block(i);
                    this.items[i] = this.blocks[i].asItem();
                }
                this.mixSeed = BuilderMix.seedFor(this.mix, area);
            } else {
                this.blocks = block == null ? new Block[0] : new Block[] {block};
                this.items = block == null ? new Item[0] : new Item[] {this.material};
                this.mixSeed = 0L;
            }
            this.salvage = kind == Kind.BUILD && BuilderSalvage.active(wand);
            this.discard = this.salvage ? BuilderSalvage.discardSet(wand) : Set.of();
            boolean flies = kind == Kind.UNDO || area != null && mode.bottomUp();
            this.lead = flies ? ECBuilder.Config.vfxLeadTicks() : 0;
            this.ring = kind == Kind.BUILD && this.lead > 0 ? new BuilderFlightPlan.Ring(this.lead) : null;
            this.flown = this.ring == null ? null : new LongOpenHashSet();
        }

        UUID owner() {
            return player.getUUID();
        }

        int kindAt(BlockPos pos) {
            return mix == null ? 0 : BuilderMix.kindAt(mix, mixSeed, box, pos);
        }

        boolean matches(BlockState state) {
            return mix != null ? mix.contains(state) : block != null && state.is(block);
        }
    }

    private enum Outcome {
        SKIPPED,
        ATTEMPTED,
        WAIT,
        OUT_OF_MATERIAL,
        NO_MRU
    }

    public static StartResult start(ServerPlayer player, InteractionHand hand) {
        return request(player, hand, null, false);
    }

    // 限频放在这里、不放进 request：别的入口和 GameTest 同一刻连调照常；也压住了改过的客户端狂发「使用物品」，每 6 刻最多扫一次范围。
    // 潜行右键停下不走这里，按住右键时按下潜行要能马上停。
    public static boolean requestThrottled(ServerPlayer player) {
        long now = now(player);
        Long last = LAST_REQUEST.put(player.getUUID(), now);
        return last != null && now >= last && now - last < REQUEST_GAP_TICKS;
    }

    public static StartResult request(ServerPlayer player, InteractionHand hand, @Nullable BuilderShapes.Hit hit, boolean confirm) {
        if (!ECProtection.isRealPlayer(player)) {
            return StartResult.NOT_REAL_PLAYER;
        }
        if (!player.mayBuild()) {
            MagicalBuilderItem.tellError(player, Component.translatable("message.essentialcraft5.builder.cannot_build"));
            return StartResult.CANNOT_BUILD;
        }
        ItemStack wand = player.getItemInHand(hand);
        BuilderMode mode = BuilderMode.of(wand);
        if (mode == null) {
            return StartResult.NOT_A_WAND;
        }
        if (ECBuilder.Config.dimensionDisabled(player.level().dimension().location())) {
            MagicalBuilderItem.tellError(player, Component.translatable("message.essentialcraft5.builder.disabled_dimension"));
            return StartResult.DISABLED_DIMENSION;
        }
        UUID id = player.getUUID();
        if (SURVEYS.containsKey(id)) {
            MagicalBuilderItem.tellError(player, Component.translatable("message.essentialcraft5.builder.surveying_busy"));
            return StartResult.BUSY;
        }
        if (queueFull(id)) {
            MagicalBuilderItem.tellError(player, Component.translatable("message.essentialcraft5.builder.busy"));
            return StartResult.BUSY;
        }
        BuilderShape shape = BuilderSelection.shape(wand);
        if (shape == BuilderShape.FACE) {
            return requestFace(player, hand, wand, mode, hit, confirm);
        }
        BuilderArea area;
        if (shape == BuilderShape.POINTS) {
            BlockPos first = BuilderSelection.first(wand);
            BlockPos second = BuilderSelection.second(wand);
            if (first == null || second == null || BuilderSelection.dimension(wand) == null) {
                MagicalBuilderItem.tellError(player, Component.translatable("message.essentialcraft5.builder.no_points"));
                return StartResult.NO_POINTS;
            }
            if (!BuilderSelection.inDimension(wand, player.level().dimension())) {
                MagicalBuilderItem.tellError(player, Component.translatable("message.essentialcraft5.builder.other_dimension"));
                return StartResult.OTHER_DIMENSION;
            }
            long volume = BuilderSelection.volume(first, second);
            int maxVolume = BuilderTier.stats(wand).maxVolume();
            if (volume > maxVolume) {
                MagicalBuilderItem.tellError(player, Component.translatable("message.essentialcraft5.builder.too_big", volume, maxVolume));
                return StartResult.TOO_BIG;
            }
            area = BuilderArea.box(BuilderSelection.box(first, second));
        } else {
            area = areaOf(player, wand, shape, hit);
        }
        return launch(player, hand, wand, mode, area, confirm, now(player), false);
    }

    private static StartResult launch(ServerPlayer player, InteractionHand hand, ItemStack wand, BuilderMode mode, BuilderArea area, boolean confirm,
                                      long confirmTick, boolean capped) {
        Block block = chooseBlock(player, hand, wand, mode);
        if (mode.needsBlock() && block == null) {
            MagicalBuilderItem.tellError(player, Component.translatable("message.essentialcraft5.builder.no_block"));
            return StartResult.NO_BLOCK;
        }
        BoundingBox box = area.box();
        int reach = BuilderTier.stats(wand).maxReach();
        if (BuilderSelection.distanceSqToBox(player.position(), box) > (double) reach * reach) {
            MagicalBuilderItem.tellError(player, Component.translatable("message.essentialcraft5.builder.out_of_reach", reach));
            return StartResult.OUT_OF_REACH;
        }
        if (!chunksLoaded(player.level(), area)) {
            MagicalBuilderItem.tellError(player, Component.translatable("message.essentialcraft5.builder.not_loaded"));
            return StartResult.NOT_LOADED;
        }
        long now = now(player);
        BuilderMix.Table mix = BuilderMix.forWand(wand, mode);
        if (confirm && needsConfirm(player, wand, mode, area, block, mix, confirmTick, now)) {
            return StartResult.NEEDS_CONFIRM;
        }
        PENDING.remove(player.getUUID());
        BuilderUndo.Record record = mode.bottomUp() ? BuilderUndo.create(player.level().dimension(), now) : null;
        if (record != null) {
            record.shape = BuilderSelection.shape(wand);
        }
        Job job = new Job(Kind.BUILD, player, hand, wand, mode, area, box, area.size(), block, record, mix);
        preProbe(job);
        return enqueue(job, capped
                ? Component.translatable("message.essentialcraft5.builder.started_capped", job.total)
                : Component.translatable("message.essentialcraft5.builder.started", job.total));
    }

    // 登记测量前先查方块、施工距离、区块，免得白测一遍
    private static StartResult requestFace(ServerPlayer player, InteractionHand hand, ItemStack wand, BuilderMode mode, @Nullable BuilderShapes.Hit hit,
                                           boolean confirm) {
        if (hit == null) {
            MagicalBuilderItem.tellError(player, Component.translatable("message.essentialcraft5.builder.face_no_hit"));
            return StartResult.NO_SURFACE;
        }
        if (mode.needsBlock() && chooseBlock(player, hand, wand, mode) == null) {
            MagicalBuilderItem.tellError(player, Component.translatable("message.essentialcraft5.builder.no_block"));
            return StartResult.NO_BLOCK;
        }
        BuilderTier.Stats stats = BuilderTier.stats(wand);
        int reach = stats.maxReach();
        if (BuilderSelection.distanceSqToBox(player.position(), new BoundingBox(hit.pos())) > (double) reach * reach) {
            MagicalBuilderItem.tellError(player, Component.translatable("message.essentialcraft5.builder.out_of_reach", reach));
            return StartResult.OUT_OF_REACH;
        }
        ServerLevel level = player.serverLevel();
        if (!ECLevels.isFullyLoaded(level, hit.pos())) {
            MagicalBuilderItem.tellError(player, Component.translatable("message.essentialcraft5.builder.not_loaded"));
            return StartResult.NOT_LOADED;
        }
        BuilderSurface.Scan scan = new BuilderSurface.Scan(hit.pos(), hit.face(), stats.maxVolume(), BuilderSurface.radius(stats.maxSide()));
        scan.step(BuilderSurface.reader(level), 0);
        if (scan.invalid()) {
            MagicalBuilderItem.tellError(player, Component.translatable("message.essentialcraft5.builder.face_covered"));
            return StartResult.NO_SURFACE;
        }
        UUID id = player.getUUID();
        SURVEYS.put(id, new Survey(player, hand, wand, mode, hit, confirm, now(player), scan));
        LAST_SURVEY.remove(id);
        MagicalBuilderItem.tell(player, Component.translatable("message.essentialcraft5.builder.surveying"));
        return StartResult.SURVEYING;
    }

    @Nullable
    public static StartResult lastSurvey(UUID player) {
        return LAST_SURVEY.get(player);
    }

    public static boolean isSurveying(UUID player) {
        return SURVEYS.containsKey(player);
    }

    public static BuilderArea areaOf(Player player, ItemStack wand, BuilderShape shape, @Nullable BuilderShapes.Hit hit) {
        int[] raw = BuilderSelection.size(wand, shape);
        BuilderTier.Stats stats = BuilderTier.stats(wand);
        BuilderShapes.Size size = BuilderShapes.clamp(raw[0], raw[1], stats.maxSide(), stats.maxVolume());
        BuilderMode mode = BuilderMode.of(wand);
        return BuilderShapes.area(shape, size, player.getDirection(), hit, BuilderShapes.feetAnchor(player), mode != null && mode.inPlace());
    }

    @Nullable
    public static Block chooseBlock(Player player, InteractionHand hand, ItemStack wand, BuilderMode mode) {
        BuilderMix.Table mix = BuilderMix.forWand(wand, mode);
        if (mix != null) {
            return mix.block(0);
        }
        if (hand == InteractionHand.MAIN_HAND && mode.bottomUp()) {
            ItemStack offhand = player.getOffhandItem();
            if (offhand.getItem() instanceof BlockItem blockItem && BuilderMaterials.isPlainMaterial(offhand, offhand.getItem())) {
                Block block = blockItem.getBlock();
                if (block != Blocks.AIR && MagicalBuilderItem.recordFailure(block.defaultBlockState(), net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO) == null) {
                    return block;
                }
            }
        }
        return MagicalBuilderItem.storedBlock(wand);
    }

    public static Item[] materialItems(Player player, InteractionHand hand, ItemStack wand, BuilderMode mode) {
        BuilderMix.Table mix = BuilderMix.forWand(wand, mode);
        if (mix != null) {
            Item[] items = new Item[mix.size()];
            for (int i = 0; i < items.length; i++) {
                items[i] = mix.block(i).asItem();
            }
            return items;
        }
        Block block = chooseBlock(player, hand, wand, mode);
        return block == null ? new Item[0] : new Item[] {block.asItem()};
    }

    // 开工前确认和客户端预览共用这个数，两处「要放几格」的口径才一样；再往后的一律当放得下
    public static final int PREVIEW_DETAIL_LIMIT = 4096;

    public static boolean placeable(Player player, Level level, BlockPos pos, @Nullable Block block, @Nullable Item material) {
        BlockState placed = placementState(player, level, pos, block, material);
        return placed != null && canStand(player, level, pos, placed);
    }

    // 比对用点下去的 clickTick，新记的时限从提示发出的 now 算：沿面要先测几刻才走到这里，
    // 时限也从点下去算的话，测量一长提示出来就已过期，再点永远确认不了，客户端从收到提示起的倒计时也对不上。
    private static boolean needsConfirm(ServerPlayer player, ItemStack wand, BuilderMode mode, BuilderArea area, @Nullable Block block,
                                        @Nullable BuilderMix.Table mix, long clickTick, long now) {
        Plan plan = plan(player, wand, mode, area, block, mix);
        int place = plan.place();
        int breaks = plan.breaks();
        int replace = plan.replace();
        int actions = place + breaks + replace;
        boolean creative = player.getAbilities().instabuild;
        int needMaterial = place + replace;
        Item[] items = plan.items();
        long[] have = new long[items.length];
        long haveAll = 0;
        boolean shortMaterial = false;
        if (!creative && needMaterial > 0) {
            for (int k = 0; k < items.length; k++) {
                if (plan.need()[k] > 0) {
                    long[] counts = BuilderMaterials.count(player, items[k], wand);
                    have[k] = counts[0] + counts[1];
                    haveAll += have[k];
                    // 混铺时哪一种不够都要确认：用完会换别的几种顶上，铺出来的比例就和设定的不一样了
                    shortMaterial |= have[k] < plan.need()[k];
                }
            }
            if (items.length == 0) {
                shortMaterial = true;
            }
        }
        BuilderTier.Stats stats = BuilderTier.stats(wand);
        long needMru = (long) MRUDrain.discounted(player, stats.placeCost()) * place + (long) MRUDrain.discounted(player, stats.breakCost()) * breaks
                + (long) MRUDrain.discounted(player, stats.replaceCost()) * replace;
        long mru = creative ? Long.MAX_VALUE : availableMru(player, wand);
        boolean shortMru = !creative && mru < needMru;
        if (actions <= BuilderActions.confirmThreshold(player.getUUID()) && !shortMaterial && !shortMru) {
            return false;
        }
        UUID id = player.getUUID();
        Fingerprint fingerprint = new Fingerprint(area.box(), area.anchor(), area.size(), mode, block, BuilderSelection.shape(wand), mix);
        Pending pending = PENDING.get(id);
        if (pending != null && pending.fingerprint().equals(fingerprint) && clickTick <= pending.expires()) {
            PENDING.remove(id);
            return false;
        }
        PENDING.put(id, new Pending(fingerprint, now + CONFIRM_TICKS));
        Component message;
        if (shortMaterial && mix != null) {
            message = Component.translatable("message.essentialcraft5.builder.confirm_mix", mixList(items, have, plan.need()));
        } else if (shortMaterial) {
            message = Component.translatable("message.essentialcraft5.builder.confirm_material", haveAll, needMaterial);
        } else if (shortMru) {
            message = Component.translatable("message.essentialcraft5.builder.confirm_mru", mru, needMru);
        } else {
            message = Component.translatable("message.essentialcraft5.builder.confirm_large", actions);
        }
        MagicalBuilderItem.tell(player, message);
        return true;
    }

    public record Plan(int place, int breaks, int replace, Item[] items, int[] need) {
    }

    public static Plan plan(ServerPlayer player, ItemStack wand, BuilderMode mode, BuilderArea area, @Nullable Block block, @Nullable BuilderMix.Table mix) {
        ServerLevel level = player.serverLevel();
        int place = 0;
        int breaks = 0;
        int replace = 0;
        boolean bottomUp = mode.bottomUp();
        Block[] blocks;
        if (mix != null) {
            blocks = new Block[mix.size()];
            for (int k = 0; k < blocks.length; k++) {
                blocks[k] = mix.block(k);
            }
        } else {
            blocks = block == null ? new Block[0] : new Block[] {block};
        }
        Item[] items = new Item[blocks.length];
        for (int k = 0; k < blocks.length; k++) {
            items[k] = blocks[k].asItem();
        }
        int[] need = new int[blocks.length];
        long seed = mix == null ? 0L : BuilderMix.seedFor(mix, area);
        BoundingBox box = area.box();
        for (int i = 0; i < area.size(); i++) {
            BlockPos pos = area.cellAt(i, bottomUp);
            if (level.isOutsideBuildHeight(pos) || !level.getWorldBorder().isWithinBounds(pos) || !ECLevels.isFullyLoaded(level, pos)) {
                continue;
            }
            BlockState state = level.getBlockState(pos);
            boolean same = mix != null ? mix.contains(state) : block != null && state.is(block);
            int k = mix == null ? 0 : BuilderMix.kindAt(mix, seed, box, pos);
            switch (mode.decide(classify(level, pos, state), same)) {
                case PLACE -> {
                    if (blocks.length == 0 || i >= PREVIEW_DETAIL_LIMIT || placeable(player, level, pos, blocks[k], items[k])) {
                        place++;
                        if (blocks.length > 0) {
                            need[k]++;
                        }
                    }
                }
                case BREAK -> breaks++;
                case REPLACE -> {
                    replace++;
                    if (blocks.length > 0) {
                        need[k]++;
                    }
                }
                default -> {
                }
            }
        }
        return new Plan(place, breaks, replace, items, need);
    }

    private static Component mixList(Item[] items, long[] have, int[] need) {
        MutableComponent out = Component.empty();
        boolean first = true;
        for (int k = 0; k < items.length; k++) {
            if (need[k] <= 0) {
                continue;
            }
            if (!first) {
                out.append(Component.translatable("message.essentialcraft5.builder.list_sep"));
            }
            first = false;
            out.append(Component.translatable("message.essentialcraft5.builder.mix_entry", items[k].getDescription(), have[k], need[k]));
        }
        return out;
    }

    public static long availableMru(Player player, ItemStack wand) {
        if (MRUDrain.hasInfiniteStorage(player)) {
            return Long.MAX_VALUE;
        }
        return MRUStaffItem.storedMRU(wand) + MRUDrain.availableFromStorages(player);
    }

    private static void preProbe(Job job) {
        if (job.area == null || job.total == 0) {
            return;
        }
        ServerPlayer player = job.player;
        ServerLevel level = player.serverLevel();
        int asked = 0;
        int denied = 0;
        int step = Math.max(1, job.total / PRE_PROBE_SAMPLES);
        for (int i = 0; i < job.total && asked < PRE_PROBE_SAMPLES; i += step) {
            BlockPos pos = job.area.cellAt(i, job.mode.bottomUp());
            if (level.isOutsideBuildHeight(pos) || !ECLevels.isFullyLoaded(level, pos)) {
                continue;
            }
            if (decide(job, level, pos, level.getBlockState(pos)) == BuilderMode.Action.SKIP) {
                continue;
            }
            ECProtection.Verdict verdict = ECProtection.check(player, level, pos, job);
            if (verdict == ECProtection.Verdict.UNKNOWN) {
                continue;
            }
            asked++;
            if (verdict == ECProtection.Verdict.DENY) {
                denied++;
            }
        }
        if (denied > 0) {
            MagicalBuilderItem.tellError(player, Component.translatable("message.essentialcraft5.builder.pre_probe", denied * 100 / asked));
            if (ECBuilder.Config.probeAfterDenied()) {
                job.probeMode = true;
            }
        }
    }

    // 正在测量的沿面算一个排队的，反复测量也绕不过每人的名额
    private static boolean queueFull(UUID id) {
        int waiting = waitingCount(id) + (SURVEYS.containsKey(id) ? 1 : 0);
        return (JOBS.containsKey(id) || waiting > 0) && waiting >= ECBuilder.Config.maxQueuedPerPlayer();
    }

    private static int waitingCount(UUID id) {
        int n = 0;
        for (Job job : WAITING) {
            if (job.owner().equals(id)) {
                n++;
            }
        }
        return n;
    }

    public static Component queuedMessage(int ahead) {
        return queuedMessage(ahead, false);
    }

    public static Component queuedMessage(int ahead, boolean ownRunning) {
        if (ahead > 0) {
            return Component.translatable("message.essentialcraft5.builder.queued", ahead);
        }
        return ownRunning
                ? Component.translatable("message.essentialcraft5.builder.queued_own")
                : Component.translatable("message.essentialcraft5.builder.queued_slot");
    }

    private static StartResult enqueue(Job job, Component startedMessage) {
        UUID id = job.owner();
        if (!JOBS.containsKey(id) && activeCount() < ECBuilder.Config.maxJobsTotal()) {
            JOBS.put(id, job);
            MagicalBuilderItem.tell(job.player, startedMessage);
            return StartResult.STARTED;
        }
        WAITING.add(job);
        MagicalBuilderItem.tell(job.player, queuedMessage(WAITING.size() - 1, JOBS.containsKey(id)));
        return StartResult.QUEUED;
    }

    // 暂停的也算：暂停的人补料后直接恢复、不再看名额，不算的话恢复时会超过 max_jobs_total
    private static int activeCount() {
        return JOBS.size();
    }

    private static boolean undoWaiting(UUID id) {
        for (Job job : WAITING) {
            if (job.kind == Kind.UNDO && job.owner().equals(id)) {
                return true;
            }
        }
        return false;
    }

    public static boolean stop(ServerPlayer player) {
        UUID id = player.getUUID();
        boolean any = dropWaiting(id, StopReason.STOPPED);
        if (SURVEYS.remove(id) != null) {
            MagicalBuilderItem.tell(player, Component.translatable("message.essentialcraft5.builder.survey_stopped"));
            any = true;
        }
        Job job = JOBS.get(id);
        if (job != null) {
            finish(job, StopReason.STOPPED);
            any = true;
        }
        return any;
    }

    private static boolean dropWaiting(UUID id, StopReason reason) {
        boolean any = false;
        for (Iterator<Job> it = WAITING.iterator(); it.hasNext(); ) {
            Job job = it.next();
            if (job.owner().equals(id)) {
                it.remove();
                settleUndo(job);
                RESULTS.put(id, result(job, reason));
                any = true;
            }
        }
        return any;
    }

    public static StartResult undo(ServerPlayer player) {
        if (!ECProtection.isRealPlayer(player)) {
            return StartResult.NOT_REAL_PLAYER;
        }
        if (!player.mayBuild()) {
            MagicalBuilderItem.tellError(player, Component.translatable("message.essentialcraft5.builder.cannot_build"));
            return StartResult.CANNOT_BUILD;
        }
        InteractionHand hand = BuilderMode.of(player.getMainHandItem()) != null ? InteractionHand.MAIN_HAND
                : BuilderMode.of(player.getOffhandItem()) != null ? InteractionHand.OFF_HAND : null;
        if (hand == null) {
            return StartResult.NOT_A_WAND;
        }
        if (ECBuilder.Config.dimensionDisabled(player.level().dimension().location())) {
            MagicalBuilderItem.tellError(player, Component.translatable("message.essentialcraft5.builder.disabled_dimension"));
            return StartResult.DISABLED_DIMENSION;
        }
        int window = ECBuilder.Config.undoWindowSeconds();
        if (window <= 0) {
            MagicalBuilderItem.tellError(player, Component.translatable("message.essentialcraft5.builder.undo_off"));
            return StartResult.NOTHING_TO_UNDO;
        }
        UUID id = player.getUUID();
        Job running = JOBS.get(id);
        if (running != null && running.kind == Kind.UNDO || undoWaiting(id)) {
            MagicalBuilderItem.tellError(player, Component.translatable("message.essentialcraft5.builder.busy"));
            return StartResult.BUSY;
        }
        // 先看有没有能撤的，能撤才停正在做的和排队的：撤不了时手上的活不该没了。
        // 正在做的这单已经放成过一格的话，它的记录就在栈顶，peek 到的就是它（停下以后照样撤它）；排队的施工还没放过，不在栈里
        // 判断的先后和面板（BuilderPanel.compute）一致：没有记录 → 过期 / 别的维度 → 太远 → 上一单是清除，两边给同一个原因
        BuilderUndo.Record record = BuilderUndo.peek(id);
        if (record == null || record.size() == 0) {
            if (clearedSince(id, null)) {
                MagicalBuilderItem.tellError(player, Component.translatable("message.essentialcraft5.builder.undo_cleared"));
                return StartResult.UNDO_CLEARED;
            }
            MagicalBuilderItem.tellError(player, Component.translatable("message.essentialcraft5.builder.undo_none"));
            return StartResult.NOTHING_TO_UNDO;
        }
        long now = now(player);
        if (record.dimension() != player.level().dimension() || now - record.createdTick() > window * 20L) {
            MagicalBuilderItem.tellError(player, Component.translatable("message.essentialcraft5.builder.undo_expired"));
            return StartResult.UNDO_EXPIRED;
        }
        BoundingBox bounds = Objects.requireNonNull(record.bounds());
        int reach = BuilderTier.stats(player.getItemInHand(hand)).maxReach();
        if (BuilderSelection.distanceSqToBox(player.position(), bounds) > (double) reach * reach) {
            MagicalBuilderItem.tellError(player, Component.translatable("message.essentialcraft5.builder.out_of_reach", reach));
            return StartResult.OUT_OF_REACH;
        }
        if (clearedSince(id, record)) {
            // 上一单是清除：清除的结果不能撤，也不越过它去撤更早那次放置（面板按钮同样变灰）
            MagicalBuilderItem.tellError(player, Component.translatable("message.essentialcraft5.builder.undo_cleared"));
            return StartResult.UNDO_CLEARED;
        }
        // 开工后头几刻（飞行特效的提前量内）这一单还一格没放、记录没进栈，栈顶是上一单：这时按撤销是想撤这一单，
        // 只停下它，不越过它去撤上一单
        if (running != null && running.ring != null && running.record != null && !running.recordPushed) {
            finish(running, StopReason.STOPPED);
            dropWaiting(id, StopReason.STOPPED);
            return StartResult.NOTHING_TO_UNDO;
        }
        if (running != null) {
            finish(running, StopReason.STOPPED);
        }
        dropWaiting(id, StopReason.STOPPED);
        SURVEYS.remove(id);
        BuilderUndo.pop(id);
        ItemStack wand = player.getItemInHand(hand);
        Job job = new Job(Kind.UNDO, player, hand, wand, Objects.requireNonNull(BuilderMode.of(wand)), null, bounds, record.size(), null, record, null);
        return enqueue(job, Component.translatable("message.essentialcraft5.builder.undo_started", record.size()));
    }

    // 等着的必须是两点形状、框就是这根魔杖两个点围成的框：别的魔杖、别的形状在等确认时，点方块不算确认这一单
    public static boolean awaitingConfirm(ServerPlayer player, ItemStack wand) {
        Pending pending = PENDING.get(player.getUUID());
        if (pending == null || now(player) > pending.expires() || pending.fingerprint().shape() != BuilderShape.POINTS
                || BuilderSelection.shape(wand) != BuilderShape.POINTS) {
            return false;
        }
        BlockPos a = BuilderSelection.first(wand);
        BlockPos b = BuilderSelection.second(wand);
        return a != null && b != null && pending.fingerprint().box().equals(BuilderSelection.box(a, b));
    }

    public static boolean isRunning(UUID player) {
        return JOBS.containsKey(player) || waitingCount(player) > 0 || SURVEYS.containsKey(player);
    }

    public static int progress(UUID player) {
        Job job = JOBS.get(player);
        return job == null ? -1 : job.done;
    }

    @Nullable
    public static Snapshot snapshot(UUID player, long now) {
        Job job = JOBS.get(player);
        if (job != null) {
            int left = job.paused && job.pauseDeadline >= 0 ? (int) Math.max(0, job.pauseDeadline - now) : 0;
            return new Snapshot(job.kind, job.paused, false, job.done, job.total, 0, left, job.paused && job.pauseReason == StopReason.NO_MRU, false);
        }
        Survey survey = SURVEYS.get(player);
        if (survey != null) {
            return new Snapshot(Kind.BUILD, false, false, survey.scan.found(), survey.scan.limit(), 0, 0, false, true);
        }
        int ahead = 0;
        for (Job waiting : WAITING) {
            if (waiting.owner().equals(player)) {
                return new Snapshot(waiting.kind, false, true, 0, waiting.total, ahead, 0, false, false);
            }
            ahead++;
        }
        return null;
    }

    @Nullable
    public static Result lastResult(UUID player) {
        return RESULTS.get(player);
    }

    public static void clearAll() {
        JOBS.clear();
        WAITING.clear();
        RESULTS.clear();
        PENDING.clear();
        LAST_REQUEST.clear();
        SURVEYS.clear();
        LAST_SURVEY.clear();
        LAST_CLEAR.clear();
        BuilderUndo.clearAll();
        BuilderActions.clearAll();
        BuilderSalvage.clearAll();
        rotation = 0;
        surveyRotation = 0;
        timeExhausted = false;
    }

    private static long now(ServerPlayer player) {
        return player.server.getTickCount();
    }

    @SubscribeEvent
    public static void onBuilderServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || JOBS.isEmpty() && WAITING.isEmpty() && SURVEYS.isEmpty()) {
            return;
        }
        tickJobs(event.getServer());
    }

    @SubscribeEvent
    public static void onBuilderLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        Job job = JOBS.remove(id);
        if (job != null) {
            job.finished = true;   // 下线发生在一格的事件里时，run 循环回来看到它就不再往下做、也不再 finish
            endFlights(job);
        }
        WAITING.removeIf(waiting -> waiting.owner().equals(id));
        SURVEYS.remove(id);
        LAST_SURVEY.remove(id);
        PENDING.remove(id);
        LAST_REQUEST.remove(id);
        LAST_CLEAR.remove(id);
        BuilderUndo.forget(id);
        BuilderActions.forget(id);
        BuilderSalvage.forget(id);
    }

    public static long lastClearTick(UUID player) {
        return LAST_CLEAR.getOrDefault(player, -1L);
    }

    // 撤销两条路都按这里判；正在做（含暂停）的一单已经拆过的清除也要算，
    // 不然清除做到一半时撤销会先把它停下、再越过它撤更早那次放置。排队里的清除还没拆过，不用看。
    public static boolean clearedSince(UUID player, @Nullable BuilderUndo.Record record) {
        Job running = JOBS.get(player);
        if (running != null && running.kind == Kind.BUILD && !running.mode.bottomUp() && running.done > 0) {
            return true;
        }
        return record == null ? lastClearTick(player) >= 0L : record.clearedAfter();
    }

    public static boolean undoBusy(UUID player) {
        Job running = JOBS.get(player);
        return running != null && running.kind == Kind.UNDO || undoWaiting(player);
    }

    @SubscribeEvent
    public static void onBuilderChangeDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            interruptAll(player.getUUID());
        }
    }

    @SubscribeEvent
    public static void onBuilderDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && !event.isCanceled()) {
            interruptAll(player.getUUID());
        }
    }

    private static void interruptAll(UUID id) {
        dropWaiting(id, StopReason.INTERRUPTED);
        Survey survey = SURVEYS.remove(id);
        if (survey != null) {
            MagicalBuilderItem.tellError(survey.player, Component.translatable("message.essentialcraft5.builder.survey_cancelled"));
        }
        Job job = JOBS.get(id);
        if (job != null) {
            finish(job, StopReason.INTERRUPTED);
        }
        PENDING.remove(id);
    }

    @SubscribeEvent
    public static void onBuilderServerStopped(ServerStoppedEvent event) {
        clearAll();
    }

    private static void tickJobs(MinecraftServer server) {
        long now = server.getTickCount();
        timeExhausted = false;
        promote();
        List<Job> runnable = new ArrayList<>();
        for (Job job : new ArrayList<>(JOBS.values())) {
            if (JOBS.get(job.owner()) != job) {
                continue;
            }
            if (job.paused) {
                tickPaused(job, now);
            } else {
                runnable.add(job);
            }
        }
        // 耗时预算从这里起算（补排队、暂停的复核不占施工的时间）；测量用施工剩下的
        long deadline = System.nanoTime() + (long) (ECBuilder.Config.maxMillisPerTick() * 1_000_000D);
        int count = runnable.size();
        if (count > 0) {
            int startAt = Math.floorMod(rotation++, count);
            int left = ECBuilder.Config.maxCellsPerTickTotal();
            for (int k = 0; k < count; k++) {
                Job job = runnable.get((startAt + k) % count);
                if (JOBS.get(job.owner()) != job || job.paused) {
                    continue;
                }
                int waiting = count - k;
                job.stats = BuilderTier.stats(job.wand);
                int share = left <= 0 || timeExhausted ? 0 : Math.min(job.stats.cellsPerTick(), (left + waiting - 1) / waiting);
                left -= run(job, share, deadline, now);
            }
        }
        tickSurveys(now, deadline);
    }

    // 和施工共用耗时预算，用完了也让轮到的第一个扫，测量不会被大单饿着
    private static void tickSurveys(long now, long deadline) {
        if (SURVEYS.isEmpty()) {
            return;
        }
        List<Survey> surveys = new ArrayList<>(SURVEYS.values());
        int count = surveys.size();
        int startAt = Math.floorMod(surveyRotation++, count);
        int budget = ECBuilder.Config.faceScanPerTick();
        boolean anyScanned = false;
        boolean launched = false;
        for (int k = 0; k < count; k++) {
            Survey survey = surveys.get((startAt + k) % count);
            UUID id = survey.owner();
            if (SURVEYS.get(id) != survey) {
                continue;
            }
            if (!surveyValid(survey)) {
                SURVEYS.remove(id);
                if (!survey.player.hasDisconnected()) {
                    tellSurveyInterrupted(survey);
                }
                continue;
            }
            if (!survey.scan.done()) {
                if (anyScanned && System.nanoTime() >= deadline) {
                    continue;
                }
                anyScanned = true;
                if (!survey.scan.step(BuilderSurface.reader(survey.player.serverLevel()), budget)) {
                    continue;
                }
            }
            // 测完的开工要扫一遍范围（确认、探测），一刻只让一个开工，几个同一刻测完的依次往后挪一刻
            if (launched) {
                continue;
            }
            launched = true;
            SURVEYS.remove(id);
            BuilderArea area = survey.scan.area(survey.mode.inPlace());
            StartResult result;
            if (area.size() == 0) {
                MagicalBuilderItem.tellError(survey.player, Component.translatable("message.essentialcraft5.builder.face_covered"));
                result = StartResult.NO_SURFACE;
            } else {
                result = launch(survey.player, survey.hand, survey.wand, survey.mode, area, survey.confirm, survey.requestedAt, survey.scan.capped());
            }
            LAST_SURVEY.put(id, result);
        }
    }

    private static boolean surveyValid(Survey survey) {
        ServerPlayer player = survey.player;
        if (player.hasDisconnected() || player.isRemoved() || !player.isAlive() || player.isSpectator() || !player.mayBuild()
                || player.level().dimension() != survey.dimension || player.getItemInHand(survey.hand) != survey.wand
                || BuilderSelection.shape(survey.wand) != BuilderShape.FACE) {
            return false;
        }
        int reach = BuilderTier.stats(survey.wand).maxReach();
        return BuilderSelection.distanceSqToBox(player.position(), new BoundingBox(survey.hit.pos())) <= (double) reach * reach;
    }

    private static void tellSurveyInterrupted(Survey survey) {
        MagicalBuilderItem.tellError(survey.player, Component.translatable("message.essentialcraft5.builder.survey_interrupted",
                BuilderTier.stats(survey.wand).maxReach()));
    }

    private static void promote() {
        for (Iterator<Job> it = WAITING.iterator(); it.hasNext(); ) {
            Job job = it.next();
            UUID id = job.owner();
            if (JOBS.containsKey(id) || activeCount() >= ECBuilder.Config.maxJobsTotal()) {
                continue;
            }
            it.remove();
            if (!stillValid(job)) {
                settleUndo(job);
                RESULTS.put(id, result(job, StopReason.INTERRUPTED));
                continue;
            }
            JOBS.put(id, job);
            MagicalBuilderItem.tell(job.player, job.kind == Kind.UNDO
                    ? Component.translatable("message.essentialcraft5.builder.undo_started", job.total)
                    : Component.translatable("message.essentialcraft5.builder.started", job.total));
        }
    }

    private static void tickPaused(Job job, long now) {
        job.stats = BuilderTier.stats(job.wand);
        if (!stillValid(job)) {
            finish(job, StopReason.INTERRUPTED);
            return;
        }
        if (job.pauseDeadline >= 0 && now >= job.pauseDeadline) {
            finish(job, job.pauseReason == null ? StopReason.OUT_OF_MATERIAL : job.pauseReason);
            return;
        }
        if (now - job.lastResumeCheck < RESUME_CHECK_TICKS) {
            return;
        }
        job.lastResumeCheck = now;
        ServerPlayer player = job.player;
        boolean ready = job.pauseReason == StopReason.NO_MRU
                ? MRUDrain.canAfford(player, job.wand, job.needed)
                : player.getAbilities().instabuild || anyMaterial(job, now);
        if (ready) {
            job.paused = false;
            MagicalBuilderItem.tell(player, Component.translatable("message.essentialcraft5.builder.resumed"));
        }
    }

    private static int run(Job job, int share, long deadline, long now) {
        if (!stillValid(job)) {
            finish(job, StopReason.INTERRUPTED);
            return 0;
        }
        ServerPlayer player = job.player;
        ServerLevel level = player.serverLevel();
        List<ItemStack> drops = new ArrayList<>();
        int stride = Math.max(EFFECT_STRIDE, (share + MAX_EFFECTS_PER_TICK - 1) / MAX_EFFECTS_PER_TICK);
        int attempts = 0;
        int scanned = 0;
        job.effects = 0;
        StopReason stop = null;
        int deniedLimit = ECBuilder.Config.deniedLimit();
        int streakLimit = ECBuilder.Config.deniedStreakLimit();
        // 放置类施工只做到已经到期的计划为止（还没计划、没飞过的格子不做）；其余照旧做到底
        int limit = job.ring == null ? job.total : job.ring.executableUntil(now, job.next);
        if (job.kind == Kind.UNDO && job.lead > 0) {
            job.flewBack = new LongArrayList();
            job.flewBackStates = new IntArrayList();
        }
        try {
            while (job.next < limit && attempts < share && scanned < SCAN_PER_TICK) {
                boolean effect = attempts % stride == 0 && job.effects < MAX_EFFECTS_PER_TICK;
                Outcome outcome = job.kind == Kind.UNDO
                        ? processUndo(job, level, drops, effect, now)
                        : process(job, level, job.area.cellAt(job.next, job.mode.bottomUp()), drops, effect, now);
                if (job.finished) {
                    // 这一格的事件里任务已经被结束（死亡、换维度、下线）：不再往下做。结束时这一格还没算进去（事件没取消就是放成了），
                    // 结果按做完这一格的数重记一次
                    if (outcome == Outcome.ATTEMPTED) {
                        attempts++;
                    }
                    if (job.finishReason != null) {
                        RESULTS.put(job.owner(), result(job, job.finishReason));
                    }
                    break;
                }
                if (outcome == Outcome.OUT_OF_MATERIAL) {
                    stop = StopReason.OUT_OF_MATERIAL;
                    break;
                }
                if (outcome == Outcome.NO_MRU) {
                    stop = StopReason.NO_MRU;
                    break;
                }
                if (outcome == Outcome.WAIT) {
                    attempts++;
                    break;
                }
                job.next++;
                scanned++;
                if (outcome == Outcome.ATTEMPTED) {
                    attempts++;
                    if (!stillHolding(job)) {
                        stop = StopReason.INTERRUPTED;
                        break;
                    }
                    // 最后一格就算到了上限也按做完结算（报「已做完、N 格没有权限」，不报「已停工」）
                    boolean more = job.next < job.total;
                    if (more && job.denied + job.probedDenied + job.brokenOnly >= deniedLimit) {
                        stop = StopReason.DENIED;
                        break;
                    }
                    if (more && streakLimit > 0 && job.deniedStreak >= streakLimit) {
                        job.stoppedByStreak = true;
                        stop = StopReason.DENIED;
                        break;
                    }
                    if (System.nanoTime() >= deadline) {
                        timeExhausted = true;
                        break;
                    }
                } else if ((scanned & 63) == 0 && System.nanoTime() >= deadline) {
                    timeExhausted = true;
                    break;
                }
            }
        } finally {
            job.peakEffects = Math.max(job.peakEffects, job.effects);
            deliver(player, job.salvage ? BuilderSalvage.stash(player, job.wand, drops) : drops);
            // 进过飞行包的格子不记 lastPlaced（放置声由客户端在落位时放），这里只剩没进包的
            playPlaceSound(job, level);
            sendFlewBack(job);
        }
        if (job.finished) {
            return attempts;
        }
        if (stop == StopReason.OUT_OF_MATERIAL || stop == StopReason.NO_MRU) {
            if (job.kind == Kind.BUILD && ECBuilder.Config.materialPauseSeconds() > 0 && stillHolding(job)) {
                pause(job, stop, now);
            } else {
                finish(job, stop);
            }
        } else if (stop != null) {
            finish(job, stop);
        } else if (job.next >= job.total) {
            finish(job, StopReason.FINISHED);
        } else if (job.ring != null) {
            job.ring.retire(job.next);
            planFlights(job, level, share, deadline, now);
        }
        return attempts;
    }

    private static void planFlights(Job job, ServerLevel level, int share, long deadline, long now) {
        BuilderFlightPlan.Ring ring = Objects.requireNonNull(job.ring);
        int index = Math.max(ring.planNext, job.next);
        // 本刻耗时用完时，队列里还有没执行的计划就不再计划；已经没有了照样计划一小段（下面每 64 格看一次耗时，最多再看 64 格），
        // 不然攒的计划做完以后要空等 D 刻，预算吃紧时施工会慢将近一半
        boolean starved = ring.planNext <= job.next;
        if (share <= 0 || ring.full() || index >= job.total || timeExhausted && !starved) {
            return;
        }
        BuilderArea area = Objects.requireNonNull(job.area);
        boolean bottomUp = job.mode.bottomUp();
        LongArrayList positions = new LongArrayList();
        IntArrayList states = new IntArrayList();
        int planned = 0;
        int scanned = 0;
        while (index < job.total && planned < share && scanned < SCAN_PER_TICK) {
            BlockPos pos = area.cellAt(index, bottomUp);
            index++;
            scanned++;
            if (!level.isOutsideBuildHeight(pos) && ECLevels.isFullyLoaded(level, pos)) {
                BlockState state = level.getBlockState(pos);
                BuilderMode.Action action = decide(job, level, pos, state);
                if (action != BuilderMode.Action.SKIP) {
                    planned++;
                    BlockState flying = predictPlaced(job, level, pos, state, action);
                    if (flying != null) {
                        positions.add(pos.asLong());
                        states.add(Block.getId(flying));
                        Objects.requireNonNull(job.flown).add(pos.asLong());
                    }
                }
            }
            if ((scanned & 63) == 0 && System.nanoTime() >= deadline) {
                timeExhausted = true;
                break;
            }
        }
        ring.push(now + ring.lead, index);
        ring.planNext = index;
        if (!positions.isEmpty()) {
            ring.sent = true;
            BuilderFlightPlan.send(level, job.player, job.box,
                    BuilderFlightPlan.pack(S2CBuilderFlightPacket.KIND_PLACE, job.player.getId(), job.id, job.lead, positions, states));
        }
    }

    // 只给特效看：混铺用完一种换下一种这类要看材料的情况不在这里算，执行时照 choose 定
    @Nullable
    private static BlockState predictPlaced(Job job, ServerLevel level, BlockPos pos, BlockState state, BuilderMode.Action action) {
        if (job.blocks.length == 0) {
            return null;
        }
        if (enclosed(level, pos)) {
            // 六面都被完整不透光的方块包住：玩家本来看不到这一格，不写进包（否则包里有没有这一格就暴露了里面是什么）
            return null;
        }
        ServerPlayer player = job.player;
        int k = job.kindAt(pos);
        BlockState placed;
        if (action == BuilderMode.Action.REPLACE) {
            if (mainPartCandidate(pos, state) != null) {
                return null;
            }
            placed = job.blocks[k].getStateForPlacement(new PrePlaceContext(level, player, new ItemStack(job.items[k]), pos));
        } else if (action == BuilderMode.Action.PLACE) {
            placed = placementState(player, level, pos, job.blocks[k], job.items[k]);
        } else {
            return null;
        }
        if (placed == null) {
            return null;
        }
        if (canStand(player, level, pos, placed)) {
            return placed;
        }
        // 从下往上做时，下面那格多半是这一单还没放到的格子（沙子、火把这类要靠它撑着）：下面那格在范围内就按放得下算，只看人和实体挡不挡
        return job.box.isInside(pos.below()) && clearOf(player, level, pos, placed) ? placed : null;
    }

    private static boolean enclosed(ServerLevel level, BlockPos pos) {
        BlockPos.MutableBlockPos side = new BlockPos.MutableBlockPos();
        for (Direction direction : Direction.values()) {
            side.setWithOffset(pos, direction);
            // 没加载的邻格不读（读了会把区块加载进来），按露在外面算
            if (!level.isLoaded(side) || !level.getBlockState(side).isSolidRender(level, side)) {
                return false;
            }
        }
        return true;
    }

    // 计划了没执行的格子没取过料、没扣过 MRU，丢掉不用结算；暂停的接着做时从当前这一格重新计划
    private static void endFlights(Job job) {
        BuilderFlightPlan.Ring ring = job.ring;
        if (ring == null) {
            return;
        }
        ring.reset(job.next);
        if (job.flown != null) {
            job.flown.clear();
        }
        if (ring.sent) {
            ring.sent = false;
            BuilderFlightPlan.send(job.player.server.getLevel(job.dimension), job.player, job.box,
                    List.of(BuilderFlightPlan.endPacket(job.player.getId(), job.id, job.lead)));
        }
    }

    private static void sendFlewBack(Job job) {
        LongArrayList positions = job.flewBack;
        IntArrayList states = job.flewBackStates;
        job.flewBack = null;
        job.flewBackStates = null;
        if (positions == null || states == null || positions.isEmpty()) {
            return;
        }
        BuilderFlightPlan.send(job.player.server.getLevel(job.dimension), job.player, job.box,
                BuilderFlightPlan.pack(S2CBuilderFlightPacket.KIND_UNDO, job.player.getId(), job.id, job.lead, positions, states));
    }

    private static void pause(Job job, StopReason reason, long now) {
        endFlights(job);
        job.paused = true;
        job.pauseReason = reason;
        job.lastResumeCheck = now;
        if (job.pauseDeadline < 0) {
            job.pauseDeadline = now + ECBuilder.Config.materialPauseSeconds() * 20L;
        }
        int seconds = (int) Math.max(1, (job.pauseDeadline - now + 19) / 20);
        Component message = reason == StopReason.NO_MRU
                ? Component.translatable("message.essentialcraft5.builder.paused_mru", job.needed, seconds)
                : Component.translatable("message.essentialcraft5.builder.paused_material", materialName(job), seconds);
        MagicalBuilderItem.tellError(job.player, message);
    }

    private static Component materialName(Job job) {
        if (job.mix != null) {
            return Component.translatable("message.essentialcraft5.builder.mix_material");
        }
        return job.material == null ? Component.empty() : job.material.getDescription();
    }

    private static boolean hasMaterial(Job job, int kind, long now) {
        return BuilderMaterials.find(job.player, job.items[kind], job.cursor, job.wand, now) != null;
    }

    private static boolean anyMaterial(Job job, long now) {
        for (int k = 0; k < job.items.length; k++) {
            if (hasMaterial(job, k, now)) {
                return true;
            }
        }
        return false;
    }

    private static boolean stillHolding(Job job) {
        ServerPlayer player = job.player;
        return !player.hasDisconnected() && !player.isRemoved() && player.isAlive() && !player.isSpectator()
                && player.getItemInHand(job.hand) == job.wand;
    }

    private static boolean stillValid(Job job) {
        ServerPlayer player = job.player;
        int reach = job.stats.maxReach();
        return stillHolding(job) && player.mayBuild() && player.level().dimension() == job.dimension
                && BuilderSelection.distanceSqToBox(player.position(), job.box) <= (double) reach * reach;
    }

    // 沿面这种不规则的按格子所在区块查：测量只连已加载的格子，L 形的外框角上可能压着没加载的区块，按外框查会把测好的一单白白拒掉
    private static boolean chunksLoaded(Level level, BuilderArea area) {
        long[] cells = area.cells(true);
        if (cells == null) {
            return chunksLoaded(level, area.box());
        }
        LongOpenHashSet checked = new LongOpenHashSet();
        for (long cell : cells) {
            int cx = SectionPos.blockToSectionCoord(BlockPos.getX(cell));
            int cz = SectionPos.blockToSectionCoord(BlockPos.getZ(cell));
            if (checked.add(ChunkPos.asLong(cx, cz)) && level.getChunkSource().getChunkNow(cx, cz) == null) {
                return false;
            }
        }
        return true;
    }

    private static boolean chunksLoaded(Level level, BoundingBox box) {
        for (int cx = SectionPos.blockToSectionCoord(box.minX()); cx <= SectionPos.blockToSectionCoord(box.maxX()); cx++) {
            for (int cz = SectionPos.blockToSectionCoord(box.minZ()); cz <= SectionPos.blockToSectionCoord(box.maxZ()); cz++) {
                if (level.getChunkSource().getChunkNow(cx, cz) == null) {
                    return false;
                }
            }
        }
        return true;
    }

    private static Result result(Job job, StopReason reason) {
        String key = finishMessage(job, reason).getContents() instanceof TranslatableContents contents ? contents.getKey() : "";
        return new Result(reason, job.done, job.denied + job.probedDenied, job.skipped, job.peakEffects, job.probedDenied, job.unloaded, job.kind, key,
                job.brokenOnly);
    }

    // 人已经下线的不压：下线时撤销栈已经清掉，压回去就是给下线的人重建了一条
    private static void settleUndo(Job job) {
        if (job.kind == Kind.UNDO && job.record != null && job.next < job.total && !job.player.hasDisconnected()) {
            BuilderUndo.putBack(job.owner(), job.record, job.total - job.next, job.stats.undoDepth());
        }
    }

    private static void finish(Job job, StopReason reason) {
        if (job.finished) {
            return;
        }
        job.finished = true;
        job.finishReason = reason;
        endFlights(job);
        UUID id = job.owner();
        if (JOBS.get(id) == job) {
            JOBS.remove(id);
        }
        WAITING.remove(job);
        settleUndo(job);
        RESULTS.put(id, result(job, reason));
        if (job.kind == Kind.BUILD && !job.mode.bottomUp() && job.done > 0) {
            LAST_CLEAR.put(id, now(job.player));
            // 栈顶那次放置之后有了一单清除：两条撤销路都不再撤它（clearedSince）
            BuilderUndo.Record top = BuilderUndo.peek(id);
            if (top != null) {
                top.clearedAfter = true;
            }
        } else if (job.done > 0) {
            LAST_CLEAR.remove(id);
        }
        Component message = finishMessage(job, reason);
        boolean good = reason == StopReason.FINISHED || reason == StopReason.STOPPED;
        job.player.displayClientMessage(message.copy().withStyle(good ? ChatFormatting.DARK_PURPLE : ChatFormatting.RED), false);
        if (job.brokenOnly > 0) {
            job.player.displayClientMessage(brokenOnlyMessage(job.brokenOnly).withStyle(ChatFormatting.GRAY), false);
        }
        if (job.unloaded > 0) {
            job.player.displayClientMessage(Component.translatable("message.essentialcraft5.builder.unloaded", job.unloaded)
                    .withStyle(ChatFormatting.GRAY), false);
        }
    }

    public static MutableComponent brokenOnlyMessage(int count) {
        return Component.translatable("message.essentialcraft5.builder.broken_only", count);
    }

    private static Component finishMessage(Job job, StopReason reason) {
        int deniedAll = job.denied + job.probedDenied;
        Component message;
        if (job.kind == Kind.UNDO && (reason == StopReason.FINISHED || reason == StopReason.STOPPED)) {
            message = Component.translatable("message.essentialcraft5.builder.undone", job.done, job.skipped);
        } else {
            message = switch (reason) {
                case FINISHED -> deniedAll > 0
                        ? (job.skipped > 0
                        ? Component.translatable("message.essentialcraft5.builder.filled_skipped_denied", job.done, job.skipped, deniedAll)
                        : Component.translatable("message.essentialcraft5.builder.filled_denied", job.done, deniedAll))
                        : job.skipped > 0
                        ? Component.translatable("message.essentialcraft5.builder.filled_skipped", job.done, job.skipped)
                        : Component.translatable("message.essentialcraft5.builder.filled", job.done);
                case STOPPED -> Component.translatable("message.essentialcraft5.builder.stopped", job.done);
                case OUT_OF_MATERIAL -> Component.translatable("message.essentialcraft5.builder.out_of_material", materialName(job), job.done);
                case NO_MRU -> Component.translatable("message.essentialcraft5.builder.no_mru", job.needed, job.done);
                case INTERRUPTED -> Component.translatable("message.essentialcraft5.builder.interrupted", job.stats.maxReach(), job.done);
                case DENIED -> job.stoppedByStreak
                        ? Component.translatable("message.essentialcraft5.builder.denied_streak", job.deniedStreak, job.done)
                        : Component.translatable("message.essentialcraft5.builder.denied", deniedAll, job.done);
            };
        }
        return message;
    }

    private static Outcome process(Job job, ServerLevel level, BlockPos pos, List<ItemStack> drops, boolean effect, long now) {
        if (level.isOutsideBuildHeight(pos)) {
            return Outcome.SKIPPED;
        }
        if (!ECLevels.isFullyLoaded(level, pos)) {
            job.unloaded++;
            return Outcome.SKIPPED;
        }
        BlockState state = level.getBlockState(pos);
        BuilderMode.Action action = decide(job, level, pos, state);
        if (action == BuilderMode.Action.SKIP) {
            return Outcome.SKIPPED;
        }
        if (job.probeMode) {
            ECProtection.Verdict verdict = ECProtection.check(job.player, level, pos, job);
            if (verdict == ECProtection.Verdict.UNKNOWN && !probeGaveUp(job, now)) {
                return Outcome.WAIT;
            }
            job.probeWaitSince = -1;
            if (verdict == ECProtection.Verdict.DENY) {
                job.probedDenied++;
                return Outcome.ATTEMPTED;
            }
        }
        return switch (action) {
            case SKIP -> Outcome.SKIPPED;
            case PLACE -> place(job, level, pos, now);
            case BREAK -> breakMainPart(job, level, pos, state, drops, effect);
            case REPLACE -> replace(job, level, pos, state, drops, effect, now);
        };
    }

    // 同一名玩家名下的机器每刻把个人探测预算用完时，魔杖每刻第一格就拿到 UNKNOWN，一直等下去任务不前进、不暂停、不结束，还占着全服名额；
    // 等满 PROBE_WAIT_LIMIT 刻就改走真事件，照样受领地保护。
    private static boolean probeGaveUp(Job job, long now) {
        if (job.probeWaitSince < 0) {
            job.probeWaitSince = now;
            return false;
        }
        if (now - job.probeWaitSince < PROBE_WAIT_LIMIT) {
            return false;
        }
        job.probeMode = false;
        job.probeAbandoned = true;
        job.probeWaitSince = -1;
        return true;
    }

    private static Outcome processUndo(Job job, ServerLevel level, List<ItemStack> drops, boolean effect, long now) {
        BuilderUndo.Record record = Objects.requireNonNull(job.record);
        int index = job.total - 1 - job.next;
        BlockPos pos = record.pos(index);
        if (level.isOutsideBuildHeight(pos)) {
            return Outcome.SKIPPED;
        }
        if (!ECLevels.isFullyLoaded(level, pos)) {
            job.unloaded++;
            return Outcome.SKIPPED;
        }
        BlockState state = level.getBlockState(pos);
        if (!BuilderUndo.unchanged(state, record.states[index])) {
            job.skipped++;
            return Outcome.SKIPPED;
        }
        ServerPlayer player = job.player;
        if (job.probeMode) {
            ECProtection.Verdict verdict = ECProtection.check(player, level, pos, job);
            if (verdict == ECProtection.Verdict.UNKNOWN && !probeGaveUp(job, now)) {
                return Outcome.WAIT;
            }
            job.probeWaitSince = -1;
            if (verdict == ECProtection.Verdict.DENY) {
                job.probedDenied++;
                return Outcome.ATTEMPTED;
            }
        }
        List<ItemStack> harvested = ECProtection.harvestGuarded(player, level, pos, ItemStack.EMPTY, true);
        if (harvested == null) {
            denied(job);
            return Outcome.ATTEMPTED;
        }
        // 发飞回包的撤销不放原版破坏效果：客户端画方块从格子飞回杖尖，碎屑叠在上面看着像拆了两遍；
        // 关了飞行画面的人由客户端收包时自己补放（BuilderFlightClient.undoFallback）
        breakEffect(job, level, pos, state, effect && job.flewBack == null);
        job.done++;
        job.deniedStreak = 0;
        if (job.flewBack != null && job.flewBackStates != null) {
            job.flewBack.add(pos.asLong());
            job.flewBackStates.add(Block.getId(state));
        }
        Item material = record.materials[index];
        if (material != null && !player.getAbilities().instabuild) {
            drops.add(new ItemStack(material));
        }
        return Outcome.ATTEMPTED;
    }

    private static BuilderMode.Action decide(Job job, BlockGetter level, BlockPos pos, BlockState state) {
        return job.mode.decide(classify(level, pos, state), job.matches(state));
    }

    public static BuilderMode.CellKind classify(BlockGetter level, BlockPos pos, BlockState state) {
        if (state.isAir()) {
            return BuilderMode.CellKind.AIR;
        }
        if (state.liquid()) {
            return BuilderMode.CellKind.LIQUID;
        }
        float hardness = state.getDestroySpeed(level, pos);
        if (state.hasBlockEntity() || hardness < 0F || state.is(ECBuilder.BUILDER_BLACKLIST)) {
            return BuilderMode.CellKind.PROTECTED;
        }
        double maxHardness = ECBuilder.Config.maxHardness();
        if (maxHardness >= 0D && hardness > maxHardness) {
            return BuilderMode.CellKind.PROTECTED;
        }
        return BuilderMode.CellKind.OTHER;
    }

    private static void denied(Job job) {
        job.denied++;
        refused(job);
    }

    // 连续计数只在先探后放下才有意义：这时探测放行、真做却被拒，就是只禁止放置的那类领地，每格都会弹一句领地提示。
    // 没在先探后放的任务不数，不然选区里连着 denied_streak_limit 格落在别人领地里就会误停。
    private static void refused(Job job) {
        if (ECBuilder.Config.probeAfterDenied() && !job.probeAbandoned) {
            job.deniedStreak++;
            job.probeMode = true;
        }
    }

    private static void succeeded(Job job) {
        job.done++;
        job.pauseDeadline = -1;
        job.deniedStreak = 0;
    }

    private record Choice(int kind, @Nullable BlockState state) {
    }

    private static final Choice CANNOT_PLACE = new Choice(-1, null);
    private static final Choice NO_MATERIAL_LEFT = new Choice(-2, null);

    private static Choice choose(Job job, BlockPos pos, long now, boolean creative, IntFunction<BlockState> planner) {
        int n = job.blocks.length;
        if (n == 0) {
            return CANNOT_PLACE;
        }
        int first = job.kindAt(pos);
        BlockState planned = planner.apply(first);
        if (planned == null) {
            return CANNOT_PLACE;
        }
        if (creative || hasMaterial(job, first, now)) {
            return new Choice(first, planned);
        }
        boolean any = false;
        for (int step = 1; step < n; step++) {
            int k = (first + step) % n;
            if (!hasMaterial(job, k, now)) {
                continue;
            }
            any = true;
            BlockState state = planner.apply(k);
            if (state != null) {
                return new Choice(k, state);
            }
        }
        return any ? CANNOT_PLACE : NO_MATERIAL_LEFT;
    }

    private static Outcome place(Job job, ServerLevel level, BlockPos pos, long now) {
        ServerPlayer player = job.player;
        boolean creative = player.getAbilities().instabuild;
        Choice choice = choose(job, pos, now, creative, k -> {
            BlockState placed = placementState(player, level, pos, job.blocks[k], job.items[k]);
            return placed != null && canStand(player, level, pos, placed) ? placed : null;
        });
        if (choice == NO_MATERIAL_LEFT) {
            return Outcome.OUT_OF_MATERIAL;
        }
        if (choice == CANNOT_PLACE) {
            job.skipped++;
            return Outcome.ATTEMPTED;
        }
        BlockState state = Objects.requireNonNull(choice.state());
        int cost = job.stats.placeCost();
        if (!MRUDrain.canAfford(player, job.wand, cost)) {
            job.needed = cost;
            return Outcome.NO_MRU;
        }
        PlaceResult result = placeWithMaterial(job, level, pos, state, creative, now, job.items[choice.kind()]);
        if (result == PlaceResult.PLACED) {
            MRUDrain.playerUseMRU(player, job.wand, cost);
            succeeded(job);
        } else if (result == PlaceResult.DENIED) {
            denied(job);
        } else {
            return Outcome.OUT_OF_MATERIAL;
        }
        return Outcome.ATTEMPTED;
    }

    // 直接拆附属的那一半，原版会连带 destroyBlock(主体, true) 把主体拆掉、掉落撒在原地（不进背包，创造模式也掉），这一半自己不掉却照收 250。
    // 原版玩家亲手挖时靠 playerWillDestroy 防这个，这里不走那条路，所以改拆主体，破坏事件按真正掉东西的那格发。
    // 主体那格不在选区里也照拆（原版拆一半也会连带整个）；按这个模式不该拆时，这一格也不动。
    private static Outcome breakMainPart(Job job, ServerLevel level, BlockPos pos, BlockState state, List<ItemStack> drops, boolean effect) {
        BlockPos main = mainPartCandidate(pos, state);
        if (main == null) {
            return harvest(job, level, pos, state, drops, effect);
        }
        if (level.isOutsideBuildHeight(main) || !ECLevels.isFullyLoaded(level, main)) {
            return Outcome.SKIPPED;   // 主体那格没加载：这一半也不拆（拆了主体就掉在地上），也不去触发加载
        }
        BlockState mainState = level.getBlockState(main);
        if (!isMainPart(state, mainState)) {
            return harvest(job, level, pos, state, drops, effect);
        }
        if (decide(job, level, main, mainState) != BuilderMode.Action.BREAK) {
            return Outcome.SKIPPED;
        }
        return harvest(job, level, main, mainState, drops, effect);
    }

    @Nullable
    static BlockPos mainPartCandidate(BlockPos pos, BlockState state) {
        if (state.getBlock() instanceof PistonHeadBlock) {
            return pos.relative(state.getValue(PistonHeadBlock.FACING).getOpposite());
        }
        if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) && state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER) {
            return pos.below();
        }
        return null;
    }

    static boolean isMainPart(BlockState part, BlockState main) {
        if (part.getBlock() instanceof PistonHeadBlock) {
            Block base = part.getValue(PistonHeadBlock.TYPE) == PistonType.DEFAULT ? Blocks.PISTON : Blocks.STICKY_PISTON;
            return main.is(base) && main.getValue(PistonBaseBlock.EXTENDED) && main.getValue(PistonBaseBlock.FACING) == part.getValue(PistonHeadBlock.FACING);
        }
        return main.is(part.getBlock()) && main.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                && main.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER;
    }

    private static Outcome harvest(Job job, ServerLevel level, BlockPos pos, BlockState state, List<ItemStack> drops, boolean effect) {
        ServerPlayer player = job.player;
        if (!MRUDrain.canAfford(player, job.wand, job.stats.breakCost())) {
            job.needed = job.stats.breakCost();
            return Outcome.NO_MRU;
        }
        List<ItemStack> harvested = ECProtection.harvestGuarded(player, level, pos, ItemStack.EMPTY, true);
        if (harvested == null) {
            denied(job);
            return Outcome.ATTEMPTED;
        }
        breakEffect(job, level, pos, state, effect);
        MRUDrain.playerUseMRU(player, job.wand, job.stats.breakCost());
        succeeded(job);
        collect(job, drops, harvested);
        return Outcome.ATTEMPTED;
    }

    // 掉落只来自这一格真实破坏算出的那份，这里只筛、不加
    private static void collect(Job job, List<ItemStack> drops, List<ItemStack> harvested) {
        if (job.player.getAbilities().instabuild) {
            return;
        }
        if (job.salvage) {
            BuilderSalvage.noteRecent(job.owner(), harvested);
        }
        if (job.discard.isEmpty()) {
            drops.addAll(harvested);
            return;
        }
        for (ItemStack stack : harvested) {
            if (!job.discard.contains(stack.getItem())) {
                drops.add(stack);
            }
        }
    }

    private static Outcome replace(Job job, ServerLevel level, BlockPos pos, BlockState state, List<ItemStack> drops, boolean effect, long now) {
        ServerPlayer player = job.player;
        // 门、高花的上半，伸出的活塞头：拆这一半时原版会连带把主体拆掉、掉落撒在地上，主体那格也没以玩家身份发破坏事件。
        // 铺面 / 直线只有一层，压在上半那层时主体不在这一单里；活塞头横着伸出时从下往上的顺序也管不到。这一格跳过，不拆不放
        BlockPos main = mainPartCandidate(pos, state);
        if (main != null && !level.isOutsideBuildHeight(main)
                && (!ECLevels.isFullyLoaded(level, main) || isMainPart(state, level.getBlockState(main)))) {
            job.skipped++;
            return Outcome.SKIPPED;
        }
        // 新方块在这格放不下、立不住、被实体挡着的，连拆都不拆。放置状态按这一格现在的流体算（PrePlaceContext）：
        // 拆完这一格剩下的正好是这份流体，所以和拆完再算的结论一样——海带、海草在干的格子上放不了，就不拆；含水的方块换成海带照常换
        // 混铺时用哪种同 place：选中的那种用完了换下一种身上有、放得下的
        boolean creative = player.getAbilities().instabuild;
        Choice choice = choose(job, pos, now, creative, k -> {
            BlockState planned = job.blocks[k].getStateForPlacement(new PrePlaceContext(level, player, new ItemStack(job.items[k]), pos));
            return planned != null && canStand(player, level, pos, planned) ? planned : null;
        });
        if (choice == NO_MATERIAL_LEFT) {
            return Outcome.OUT_OF_MATERIAL;   // 原作先吃掉方块再看有没有材料，没材料方块就白丢了
        }
        if (choice == CANNOT_PLACE) {
            job.skipped++;
            return Outcome.ATTEMPTED;
        }
        Block newBlock = job.blocks[choice.kind()];
        Item newItem = job.items[choice.kind()];
        if (!MRUDrain.canAfford(player, job.wand, job.stats.replaceCost())) {
            job.needed = job.stats.replaceCost();
            return Outcome.NO_MRU;
        }
        List<ItemStack> harvested = ECProtection.harvestGuarded(player, level, pos, ItemStack.EMPTY, true);
        if (harvested == null) {
            denied(job);
            return Outcome.ATTEMPTED;
        }
        breakEffect(job, level, pos, state, effect);
        collect(job, drops, harvested);
        boolean placed = false;
        boolean placeDenied = false;
        // 拆完照旧重算一次兜底（破坏事件的监听器可能动过周围）
        BlockState placing = placementState(player, level, pos, newBlock, newItem);
        if (placing != null && canStand(player, level, pos, placing)) {
            // 破坏事件的监听器可能动过背包，重新找一次材料
            PlaceResult result = placeWithMaterial(job, level, pos, placing, creative, now, newItem);
            placed = result == PlaceResult.PLACED;
            placeDenied = result == PlaceResult.DENIED;
        }
        // 这名玩家在这格本来就有破坏权：放置被拒时格子留成空气，按「拆」收费
        MRUDrain.playerUseMRU(player, job.wand, placed ? job.stats.replaceCost() : job.stats.breakCost());
        if (placeDenied) {
            // 拆成了、放没成（只禁止放置的领地）：既不算做成也不算「被拒未改动」，单独记「只拆未放」；
            // 连续被拒照数、不清零（不然这种领地里每格都清零，停不下来），暂停计时照常清
            job.brokenOnly++;
            job.pauseDeadline = -1;
            refused(job);
        } else {
            succeeded(job);
        }
        return Outcome.ATTEMPTED;
    }

    // 删本身走的是不出效果的批量写法，效果在这里补发；火不出，同原版
    private static void breakEffect(Job job, ServerLevel level, BlockPos pos, BlockState state, boolean effect) {
        if (effect && !(state.getBlock() instanceof BaseFireBlock)) {
            level.levelEvent(LevelEvent.PARTICLES_DESTROY_BLOCK, pos, Block.getId(state));
            job.effects++;
        }
    }

    private enum PlaceResult {
        PLACED,
        DENIED,
        NO_MATERIAL
    }

    private static PlaceResult placeWithMaterial(Job job, ServerLevel level, BlockPos pos, BlockState state, boolean creative, long now, Item material) {
        if (creative) {
            return placeOne(job, level, pos, state, null, true, material);
        }
        for (int attempt = 0; attempt < 4; attempt++) {
            BuilderMaterials.Location location = BuilderMaterials.find(job.player, material, job.cursor, job.wand, now);
            if (location == null) {
                return PlaceResult.NO_MATERIAL;
            }
            PlaceResult result = placeOne(job, level, pos, state, location, false, material);
            if (result != PlaceResult.NO_MATERIAL) {
                return result;
            }
        }
        return PlaceResult.NO_MATERIAL;
    }

    // 先取后放：放置事件里有监听器动了背包，也不会出现放下了却没扣到材料
    private static PlaceResult placeOne(Job job, ServerLevel level, BlockPos pos, BlockState state, @Nullable BuilderMaterials.Location location, boolean creative,
                                        Item material) {
        ServerPlayer player = job.player;
        ItemStack taken = ItemStack.EMPTY;
        if (!creative) {
            taken = BuilderMaterials.take(player, Objects.requireNonNull(location), material);
            if (taken.isEmpty()) {
                job.cursor.skip(location);
                return PlaceResult.NO_MATERIAL;
            }
        }
        // 报没拿魔杖的那只手：混合端按这只手报放置用的物品（不给手时按主手报，魔杖就成了「放下的东西」）；纯 Forge 不看手
        InteractionHand other = job.hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        boolean placed;
        HandSwap swap = HandSwap.show(player, other, material);
        try {
            placed = ECProtection.placeGuarded(player, level, pos, state, Direction.UP, other, Block.UPDATE_ALL);
        } finally {
            if (swap != null) {
                swap.restore();
            }
        }
        if (placed) {
            // 取出的那份算用掉：容器交出的若是自己格子里那叠的引用（处理器实现有问题时），这里清零才真扣到
            taken.setCount(0);
            if (job.flown == null || !job.flown.remove(pos.asLong())) {
                job.lastPlacedPos = pos;
                job.lastPlacedState = state;
            }
            if (job.record != null) {
                // 记实际放下的那一种：撤销按它 1 比 1 退（混铺时每格可能不同）
                job.record.add(pos, state, creative ? null : material);
                // 放置事件里被踢下线的：下线时撤销栈已经清掉，这里不再给下线的人建一条
                if (!job.recordPushed && !player.hasDisconnected()) {
                    job.recordPushed = true;
                    BuilderUndo.push(job.owner(), job.record, job.stats.undoDepth());
                }
            }
            return PlaceResult.PLACED;
        }
        if (!creative) {
            BuilderMaterials.giveBack(player, location, taken);
        }
        return PlaceResult.DENIED;
    }

    // 混合端按这只手报「放置用的物品」，材料从背包、随身容器来时手里多半是空的或别的东西，按手里物品判断的插件（区块方块数限制、禁用物品）会看错。
    // 手里本来就是这种材料不换；换的是副本，取出来的那 1 个不经手，被拒照旧放回原处。
    // 换回按事先记下的格号写，事件里切了快捷栏也不会写错；换、换回在同一段同步代码里。
    // 事件里被踢下线或死掉时，下线存盘、死亡掉落之前先换回（最高优先级），存档里、地上的是手里原来的东西。
    private static final class HandSwap {
        @Nullable
        private static HandSwap active;

        private final ServerPlayer player;
        private final boolean offhand;
        private final int slot;
        private final ItemStack saved;

        private HandSwap(ServerPlayer player, boolean offhand, int slot, ItemStack saved) {
            this.player = player;
            this.offhand = offhand;
            this.slot = slot;
            this.saved = saved;
        }

        @Nullable
        static HandSwap show(ServerPlayer player, InteractionHand hand, Item material) {
            if (!ECBuilder.Config.showMaterialInHand() || player.getItemInHand(hand).is(material)) {
                return null;
            }
            Inventory inventory = player.getInventory();
            boolean offhand = hand == InteractionHand.OFF_HAND;
            int slot = offhand ? 0 : inventory.selected;
            if (!offhand && !Inventory.isHotbarSlot(slot)) {
                return null;
            }
            if (active != null) {
                // 放置事件里又触发了一次放置（别的监听器调回来）：外层那次还没换回，这一次不再换
                return null;
            }
            NonNullList<ItemStack> list = offhand ? inventory.offhand : inventory.items;
            HandSwap swap = new HandSwap(player, offhand, slot, list.get(slot));
            list.set(slot, new ItemStack(material));
            active = swap;
            return swap;
        }

        void restore() {
            if (active != this) {
                return;
            }
            active = null;
            Inventory inventory = player.getInventory();
            (offhand ? inventory.offhand : inventory.items).set(slot, saved);
        }

        static void restoreFor(Object entity) {
            HandSwap swap = active;
            if (swap != null && swap.player == entity) {
                swap.restore();
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onBuilderHandSwapLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        HandSwap.restoreFor(event.getEntity());
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onBuilderHandSwapDeath(LivingDeathEvent event) {
        HandSwap.restoreFor(event.getEntity());
    }

    // 按物品自己的放置规则、以玩家视线现算，不照抄选定时的状态；客户端虚影也照它算，两端都要能用
    @Nullable
    public static BlockState placementState(Player player, Level level, BlockPos pos, @Nullable Block block, @Nullable Item material) {
        if (block == null || material == null) {
            return null;
        }
        BlockPlaceContext context = new BlockPlaceContext(level, player, InteractionHand.MAIN_HAND, new ItemStack(material),
                new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
        // 这一格本身不可替换时，原版会改成往上一格放（getClickedPos 变成 pos.above()），算出来的状态就不是这一格的了
        if (!context.replacingClickedOnBlock() || !context.canPlace()) {
            return null;
        }
        return block.getStateForPlacement(context);
    }

    // 把 pos 当成点中的、可替换的那一格，不管它现在是什么（原版遇到不可替换的会改往上一格放）；点击位置要和 placementState 一致
    private static final class PrePlaceContext extends BlockPlaceContext {
        /** 父类构造器里会回调 {@link #getClickedPos}（例：藤蔓的 canBeReplaced），那时还没赋值，退回父类的算法 */
        @Nullable
        private final BlockPos target;

        PrePlaceContext(Level level, Player player, ItemStack stack, BlockPos pos) {
            super(level, player, InteractionHand.MAIN_HAND, stack, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
            this.target = pos;
        }

        @Override
        public BlockPos getClickedPos() {
            return target != null ? target : super.getClickedPos();
        }

        @Override
        public boolean canPlace() {
            return true;
        }

        @Override
        public boolean replacingClickedOnBlock() {
            return true;
        }
    }

    // 另查施工的玩家自己：不在实体表里的玩家（GameTest 的测试玩家）原版查不到。
    // 会掉落的方块下面是空的也算立不住，放上去会变成下落实体。
    public static boolean canStand(Player player, Level level, BlockPos pos, BlockState state) {
        if (!state.canSurvive(level, pos)) {
            return false;
        }
        if (state.getBlock() instanceof FallingBlock && FallingBlock.isFree(level.getBlockState(pos.below()))) {
            return false;
        }
        return clearOf(player, level, pos, state);
    }

    private static boolean clearOf(Player player, Level level, BlockPos pos, BlockState state) {
        CollisionContext context = CollisionContext.of(player);
        if (!level.isUnobstructed(state, pos, context)) {
            return false;
        }
        VoxelShape shape = state.getCollisionShape(level, pos, context);
        return shape.isEmpty() || !Shapes.joinIsNotEmpty(shape.move(pos.getX(), pos.getY(), pos.getZ()),
                Shapes.create(player.getBoundingBox()), BooleanOp.AND);
    }

    static boolean isPlainMaterial(ItemStack stack, @Nullable Item material) {
        return BuilderMaterials.isPlainMaterial(stack, material);
    }

    private static void deliver(ServerPlayer player, List<ItemStack> drops) {
        if (drops.isEmpty()) {
            return;
        }
        List<ItemStack> merged = new ArrayList<>();
        for (ItemStack drop : drops) {
            ItemStack rest = drop.copy();
            for (ItemStack stack : merged) {
                if (rest.isEmpty()) {
                    break;
                }
                if (stack.getCount() < stack.getMaxStackSize() && ItemStack.isSameItemSameTags(stack, rest)) {
                    int move = Math.min(rest.getCount(), stack.getMaxStackSize() - stack.getCount());
                    stack.grow(move);
                    rest.shrink(move);
                }
            }
            if (!rest.isEmpty()) {
                merged.add(rest);
            }
        }
        for (ItemStack stack : merged) {
            ECItemEntities.giveOrDrop(player, stack);
        }
    }

    // 每格都放会叠成一片，只在最后一格放一次
    private static void playPlaceSound(Job job, ServerLevel level) {
        BlockState state = job.lastPlacedState;
        BlockPos pos = job.lastPlacedPos;
        job.lastPlacedState = null;
        job.lastPlacedPos = null;
        if (state == null || pos == null) {
            return;
        }
        SoundType sound = state.getSoundType(level, pos, job.player);
        level.playSound(null, pos, sound.getPlaceSound(), SoundSource.BLOCKS, (sound.getVolume() + 1F) / 2F, sound.getPitch() * 0.8F);
    }
}
