package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.mru.MRUDrain;
import com.flameforge.essentialcraft5.registry.ECEssentialTools;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ClientboundLevelEventPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

// 推迟到 ServerTickEvent END 再挖：混合端的破坏事件是全局单槽，在另一次破坏过程里再发会把外层那一下的槽取走，中心那格被删却不掉落。
// 推迟以后每格都是一次独立的玩家破坏，插件按格拦，掉落、时运、经验照原版算；挂在 mineBlock 上，权限探测和代破坏走不到这里。
// 中心那格到 tick 末尾要再看一眼确实没了，混合端的删方块可以被插件取消，没了才扣钱。
// 只在服务端用，不加锁：本刻待办各线程用各的（假玩家在世界 tick 里登记），其余的表只在真玩家动作和每刻末碰；处理器名要带 essentialTool 前缀。
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class EssentialToolEvents {

    // 连带挖自己调 destroyBlock 也会走到 mineBlock，靠它避免连带里再连带
    private static final ThreadLocal<Boolean> TOOL_MINING = ThreadLocal.withInitial(() -> Boolean.FALSE);
    private static final ThreadLocal<DropTarget> FELLING_DROP = new ThreadLocal<>();

    private static final Map<UUID, Hit> LAST_HIT = new HashMap<>();
    private static final PerThreadList<Pending> PENDING = new PerThreadList<>();
    private static final Set<UUID> CHAINED_THIS_TICK = new HashSet<>();
    private static final Map<UUID, FellingJob> JOBS = new LinkedHashMap<>();
    private static int rotation;

    private record Hit(BlockPos pos, Direction face) {
    }

    private record Cell(BlockPos pos, Block block) {
    }

    private record DropTarget(Level level, BlockPos center) {
    }

    private record Pending(ServerPlayer player, ResourceKey<Level> dimension, BlockPos center, Block centerBlock, ItemStack tool,
                           int cost, boolean chain, boolean axe, List<Cell> cells, float centerHardness, List<BlockPos> logs) {
    }

    private record FellingJob(ServerPlayer player, ResourceKey<Level> dimension, BlockPos center, Block block, ItemStack tool,
                              int cost, Deque<BlockPos> logs) {
    }

    private EssentialToolEvents() {
    }

    public static boolean isToolMining() {
        return TOOL_MINING.get();
    }

    static void onToolMined(ItemStack stack, Level level, BlockState state, BlockPos pos, LivingEntity entity) {
        if (level.isClientSide || TOOL_MINING.get() || !(entity instanceof ServerPlayer player) || !(stack.getItem() instanceof EssentialTool tool)
                || !state.is(tool.effectiveBlocks())) {
            return;
        }
        int cost = tool.mruCost();
        if (!MRUDrain.canAfford(player, stack, cost)) {
            return;
        }
        // 假玩家（别的模组的自动化拿着它挖）只当普通工具：它的破坏事件混合端不转给插件，不许替它连带
        boolean chain = !player.isShiftKeyDown() && !player.isCreative() && ECProtection.isRealPlayer(player)
                && !CHAINED_THIS_TICK.contains(player.getUUID());
        boolean axe = tool instanceof EssentialAxeItem;
        List<Cell> cells = List.of();
        List<BlockPos> logs = List.of();
        float hardness = state.getDestroySpeed(level, pos);
        if (chain) {
            CHAINED_THIS_TICK.add(player.getUUID());
            ECEssentialTools.Config.Values cfg = ECEssentialTools.Config.values();
            if (axe) {
                if (state.is(BlockTags.LOGS) && !JOBS.containsKey(player.getUUID())) {
                    logs = planFelling(level, pos, state.getBlock(), cfg);
                }
            } else {
                cells = planArea(level, pos, faceFor(player, pos), stack, hardness + cfg.hardnessMargin());
            }
        }
        PENDING.mine().add(new Pending(player, level.dimension(), pos.immutable(), state.getBlock(), stack, cost, chain, axe, cells, hardness, logs));
    }

    static Direction faceFor(ServerPlayer player, BlockPos center) {
        Hit hit = LAST_HIT.get(player.getUUID());
        if (hit != null && hit.pos().equals(center)) {
            return hit.face();
        }
        HitResult result = player.pick(player.getBlockReach(), 1F, false);
        if (result instanceof BlockHitResult block && result.getType() == HitResult.Type.BLOCK) {
            return block.getDirection();
        }
        return Direction.orderedByNearest(player)[0].getOpposite();
    }

    static List<BlockPos> planeAround(BlockPos center, Direction face) {
        List<BlockPos> cells = new ArrayList<>(8);
        for (int a = -1; a <= 1; a++) {
            for (int b = -1; b <= 1; b++) {
                if (a == 0 && b == 0) {
                    continue;
                }
                cells.add(switch (face.getAxis()) {
                    case X -> center.offset(0, a, b);
                    case Y -> center.offset(a, 0, b);
                    case Z -> center.offset(a, b, 0);
                });
            }
        }
        return cells;
    }

    private static List<Cell> planArea(Level level, BlockPos center, Direction face, ItemStack tool, double maxHardness) {
        List<Cell> cells = new ArrayList<>(8);
        for (BlockPos cell : planeAround(center, face)) {
            if (!level.isLoaded(cell)) {
                continue;
            }
            BlockState state = level.getBlockState(cell);
            if (areaMineable(level, cell, state, tool, maxHardness)) {
                cells.add(new Cell(cell, state.getBlock()));
            }
        }
        return cells;
    }

    static boolean areaMineable(Level level, BlockPos pos, BlockState state, ItemStack tool, double maxHardness) {
        if (state.isAir() || !state.is(BlockTags.MINEABLE_WITH_PICKAXE) || state.is(ECEssentialTools.NO_AREA) || state.hasBlockEntity()
                || !tool.isCorrectToolForDrops(state)) {
            return false;
        }
        float hardness = state.getDestroySpeed(level, pos);
        return hardness >= 0F && hardness <= maxHardness;
    }

    // max_logs 是 1 时不找：下面的循环是收进一根以后才比上限，会多收一根。
    // 只往上和同层找，不碰树桩下面；只读已加载的区块。公开给 GameTest 直接拿不同的数值调。
    public static List<BlockPos> planFelling(Level level, BlockPos center, Block block, ECEssentialTools.Config.Values cfg) {
        if (cfg.maxLogs() <= 1) {
            return List.of();
        }
        List<BlockPos> logs = new ArrayList<>();
        logs.add(center.immutable());
        Set<BlockPos> visited = new HashSet<>();
        visited.add(center.immutable());
        Deque<BlockPos> queue = new ArrayDeque<>();
        queue.add(center.immutable());
        int scanned = 0;
        search:
        while (!queue.isEmpty()) {
            BlockPos at = queue.poll();
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        if (dx == 0 && dy == 0 && dz == 0) {
                            continue;
                        }
                        BlockPos next = at.offset(dx, dy, dz);
                        int rise = next.getY() - center.getY();
                        if (Math.abs(next.getX() - center.getX()) > cfg.fellingRadius() || Math.abs(next.getZ() - center.getZ()) > cfg.fellingRadius()
                                || rise < 0 || rise > cfg.fellingHeight() || !visited.add(next)) {
                            continue;
                        }
                        if (++scanned > cfg.maxScan()) {
                            break search;
                        }
                        if (level.isLoaded(next) && level.getBlockState(next).is(block)) {
                            logs.add(next);
                            if (logs.size() >= cfg.maxLogs()) {
                                break search;
                            }
                            queue.add(next);
                        }
                    }
                }
            }
        }
        if (logs.size() <= 1 || !isNaturalTree(level, logs, cfg.leavesRequired())) {
            return List.of();
        }
        return List.copyOf(logs.subList(1, logs.size()));
    }

    // 没有 persistent 属性的模组树叶也算；巨型菌没有树叶，数下界疣块、诡异疣块
    static boolean isNaturalTree(Level level, List<BlockPos> logs, int required) {
        if (required <= 0) {
            return true;
        }
        Set<BlockPos> counted = new HashSet<>();
        for (BlockPos log : logs) {
            for (Direction direction : Direction.values()) {
                BlockPos next = log.relative(direction);
                if (counted.contains(next) || !level.isLoaded(next)) {
                    continue;
                }
                BlockState state = level.getBlockState(next);
                boolean natural = state.is(BlockTags.LEAVES)
                        ? !state.hasProperty(LeavesBlock.PERSISTENT) || !state.getValue(LeavesBlock.PERSISTENT)
                        : state.is(Blocks.NETHER_WART_BLOCK) || state.is(Blocks.WARPED_WART_BLOCK);
                if (natural && counted.add(next) && counted.size() >= required) {
                    return true;
                }
            }
        }
        return false;
    }

    @SubscribeEvent
    public static void essentialToolLeftClick(PlayerInteractEvent.LeftClickBlock event) {
        if (event.getLevel().isClientSide() || event.getAction() != PlayerInteractEvent.LeftClickBlock.Action.START
                || event.getFace() == null || !(event.getEntity().getMainHandItem().getItem() instanceof EssentialPickaxeItem)) {
            return;
        }
        LAST_HIT.put(event.getEntity().getUUID(), new Hit(event.getPos().immutable(), event.getFace()));
    }

    @SubscribeEvent
    public static void essentialToolServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        CHAINED_THIS_TICK.clear();
        if (!PENDING.isEmpty()) {
            List<Pending> batch = PENDING.drain();
            for (Pending pending : batch) {
                run(event.getServer(), pending);
            }
        }
        if (!JOBS.isEmpty()) {
            runJobs(event.getServer());
        }
    }

    // 速度清零：树冠上的原木不会卡在树叶上、也不会四处飞
    @SubscribeEvent
    public static void essentialToolItemJoin(EntityJoinLevelEvent event) {
        DropTarget target = FELLING_DROP.get();
        if (target == null || event.loadedFromDisk() || event.getLevel() != target.level() || !(event.getEntity() instanceof ItemEntity item)) {
            return;
        }
        BlockPos center = target.center();
        item.setPos(center.getX() + 0.5D, center.getY() + 0.5D, center.getZ() + 0.5D);
        item.setDeltaMovement(Vec3.ZERO);
    }

    @SubscribeEvent
    public static void essentialToolLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        LAST_HIT.remove(id);
        JOBS.remove(id);
        for (List<Pending> pendings : PENDING.all()) {
            pendings.removeIf(pending -> pending.player().getUUID().equals(id));
        }
    }

    @SubscribeEvent
    public static void essentialToolServerStopped(ServerStoppedEvent event) {
        LAST_HIT.clear();
        PENDING.clear();
        CHAINED_THIS_TICK.clear();
        JOBS.clear();
    }

    private static void run(MinecraftServer server, Pending pending) {
        ServerPlayer player = pending.player();
        ServerLevel level = server.getLevel(pending.dimension());
        if (player.hasDisconnected() || level == null || !level.isLoaded(pending.center())
                || level.getBlockState(pending.center()).is(pending.centerBlock())) {
            return;
        }
        if (!MRUDrain.playerUseMRU(player, pending.tool(), pending.cost()) || !pending.chain()
                || !stillHolding(player, pending.tool(), pending.dimension())) {
            return;
        }
        if (pending.axe()) {
            if (!pending.logs().isEmpty() && !JOBS.containsKey(player.getUUID())) {
                JOBS.put(player.getUUID(), new FellingJob(player, pending.dimension(), pending.center(), pending.centerBlock(), pending.tool(),
                        pending.cost(), new ArrayDeque<>(pending.logs())));
            }
            return;
        }
        double maxHardness = pending.centerHardness() + ECEssentialTools.Config.values().hardnessMargin();
        for (Cell cell : pending.cells()) {
            // 挖的过程中玩家死了、主手被别的模组换掉了：停
            if (!stillHolding(player, pending.tool(), pending.dimension())) {
                return;
            }
            BlockPos pos = cell.pos();
            if (!level.isLoaded(pos)) {
                continue;
            }
            BlockState state = level.getBlockState(pos);
            if (!state.is(cell.block()) || !areaMineable(level, pos, state, pending.tool(), maxHardness) || !level.mayInteract(player, pos)) {
                continue;
            }
            if (!MRUDrain.canAfford(player, pending.tool(), pending.cost())) {
                return;
            }
            if (breakAs(player, level, pos, state, null)) {
                MRUDrain.playerUseMRU(player, pending.tool(), pending.cost());
            }
        }
    }

    private static void runJobs(MinecraftServer server) {
        ECEssentialTools.Config.Values cfg = ECEssentialTools.Config.values();
        List<FellingJob> order = new ArrayList<>(JOBS.values());
        int start = Math.floorMod(rotation++, order.size());
        int budget = cfg.logsPerTickTotal();
        for (int i = 0; i < order.size() && budget > 0; i++) {
            budget -= runJob(server, order.get((start + i) % order.size()), Math.min(cfg.logsPerTick(), budget));
        }
    }

    private static int runJob(MinecraftServer server, FellingJob job, int limit) {
        ServerPlayer player = job.player();
        ServerLevel level = server.getLevel(job.dimension());
        int attempts = 0;
        while (attempts < limit) {
            if (level == null || !stillHolding(player, job.tool(), job.dimension())) {
                JOBS.remove(player.getUUID(), job);
                return attempts;
            }
            BlockPos pos = job.logs().poll();
            if (pos == null) {
                break;
            }
            if (!level.isLoaded(pos)) {
                continue;
            }
            BlockState state = level.getBlockState(pos);
            if (!state.is(job.block()) || !level.mayInteract(player, pos)) {
                continue;
            }
            if (!MRUDrain.canAfford(player, job.tool(), job.cost())) {
                JOBS.remove(player.getUUID(), job);
                return attempts;
            }
            attempts++;
            if (breakAs(player, level, pos, state, new DropTarget(level, job.center()))) {
                MRUDrain.playerUseMRU(player, job.tool(), job.cost());
            }
        }
        if (job.logs().isEmpty()) {
            JOBS.remove(player.getUUID(), job);
        }
        return attempts;
    }

    // destroyBlock 在方块没删掉时也可能返回 true（混合端插件取消了删方块），要自己看那一格变没变。
    // 挖的人自己补一次破碎粒子和声音：原版只发给附近的其他人，连带的格子不是他的客户端挖的。
    private static boolean breakAs(ServerPlayer player, ServerLevel level, BlockPos pos, BlockState before, @Nullable DropTarget drops) {
        boolean destroyed;
        TOOL_MINING.set(Boolean.TRUE);
        if (drops != null) {
            FELLING_DROP.set(drops);
        }
        try {
            destroyed = player.gameMode.destroyBlock(pos);
        } finally {
            TOOL_MINING.set(Boolean.FALSE);
            FELLING_DROP.remove();
        }
        if (!destroyed || level.getBlockState(pos).is(before.getBlock())) {
            return false;
        }
        player.connection.send(new ClientboundLevelEventPacket(LevelEvent.PARTICLES_DESTROY_BLOCK, pos, Block.getId(before), false));
        return true;
    }

    private static boolean stillHolding(ServerPlayer player, ItemStack tool, ResourceKey<Level> dimension) {
        return !player.hasDisconnected() && !player.isRemoved() && player.isAlive() && !player.isSpectator()
                && player.level().dimension() == dimension && player.getMainHandItem() == tool;
    }

    public static boolean isFelling(UUID player) {
        return JOBS.containsKey(player);
    }

    // 测试失败时别把任务留给下一条测试
    public static void forgetForTest(UUID player) {
        LAST_HIT.remove(player);
        JOBS.remove(player);
        for (List<Pending> pendings : PENDING.all()) {
            pendings.removeIf(pending -> pending.player().getUUID().equals(player));
        }
        CHAINED_THIS_TICK.remove(player);
    }
}
