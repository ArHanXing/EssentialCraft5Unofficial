package com.flameforge.essentialcraft5.hoanna.portal;

import com.flameforge.essentialcraft5.block.HoannaPortalBlock;
import com.flameforge.essentialcraft5.registry.ECHoannaPortal;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.BlockUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiRecord;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.levelgen.Heightmap;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

// 找门照原版 findPortalAround：ensureLoadedAndValid 只把区块读到 EMPTY，按距离、高度取最近的兴趣点；原作每趟逐格扫 ±128 × 全高，约 1 690 万次读方块。
// 建门只在去海纳尔时用，回主世界只找不建；扫法照原版 createPortal 螺旋 33 × 33 列，先露天、再洞里，能放框的好点在前，最后一个是强制平台。
// 每个候选点一次 ECProtection.captureGuarded，被拒换下一个，全被拒返回空、调用方取消传送；有方块实体或挖不动的格子直接跳过。
// 建门时玩家还在主世界，放置事件里的快照和事件的世界都是海纳尔：领地类模组要按事件所在世界查；混合端转换事件时方块也取自快照所在的世界。
public final class HoannaPortalPlacer {

    // 同原版 PortalForcer：33 × 33 列
    public static final int CREATE_RADIUS = 16;
    public static final int TICKET_RADIUS = 3;

    public enum Site {
        OPEN,
        COVERED,
        // 同原版，y 夹在 70 ~ 逻辑高度 − 10
        PLATFORM,
        WATER_PLATFORM
    }

    public record Candidate(BlockPos pos, Site site, boolean good, double distSqr) {

        public boolean platform() {
            return site == Site.PLATFORM || site == Site.WATER_PLATFORM;
        }
    }

    private HoannaPortalPlacer() {
    }

    public static Optional<BlockUtil.FoundRectangle> find(ServerLevel level, BlockPos target, int radius) {
        PoiManager poi = level.getPoiManager();
        poi.ensureLoadedAndValid(level, target, radius);
        WorldBorder border = level.getWorldBorder();
        Optional<PoiRecord> nearest = poi.getInSquare(holder -> holder.is(ECHoannaPortal.PORTAL_POI), target, radius, PoiManager.Occupancy.ANY)
                .filter(record -> border.isWithinBounds(record.getPos()))
                .sorted(Comparator.<PoiRecord>comparingDouble(record -> record.getPos().distSqr(target))
                        .thenComparingInt(record -> record.getPos().getY()))
                .filter(record -> level.getBlockState(record.getPos()).getBlock() instanceof HoannaPortalBlock)
                .findFirst();
        return nearest.map(record -> {
            BlockPos pos = record.getPos();
            level.getChunkSource().addRegionTicket(TicketType.PORTAL, new ChunkPos(pos), TICKET_RADIUS, pos);
            BlockState state = level.getBlockState(pos);
            return BlockUtil.getLargestRectangleAround(pos, state.getValue(HoannaPortalBlock.AXIS), HoannaPortalShape.MAX_WIDTH,
                    Direction.Axis.Y, HoannaPortalShape.MAX_HEIGHT, at -> level.getBlockState(at) == state);
        });
    }

    public static Optional<BlockUtil.FoundRectangle> build(ServerPlayer player, ServerLevel level, BlockPos target, Direction.Axis axis, int attempts) {
        for (Candidate candidate : candidates(level, target, axis, attempts)) {
            ECProtection.CaptureResult result = ECProtection.captureGuarded(player, level, Direction.UP, List.of(), () -> {
                place(level, candidate.pos(), axis, candidate.platform(), false);
                return true;
            });
            boolean placed = result.is(ECProtection.CaptureResult.Outcome.ALLOWED)
                    || result.is(ECProtection.CaptureResult.Outcome.NO_CHANGE) && level.getBlockState(candidate.pos()).getBlock() instanceof HoannaPortalBlock;
            if (placed) {
                stabilize(level, portalCells(candidate.pos(), axis));
                BlockPos pos = candidate.pos();
                level.getChunkSource().addRegionTicket(TicketType.PORTAL, new ChunkPos(pos), TICKET_RADIUS, pos);
                return Optional.of(new BlockUtil.FoundRectangle(pos, 2, 3));
            }
        }
        return Optional.empty();
    }

    // 露天、洞里分两档：目标 y 取的是玩家在主世界的 y，海纳尔的地形和主世界没有关系，只按含 y 的距离排常常挑中接近这个 y 的洞，门建进地下。
    // 露天一个都没有、目标这一列又是水面时，水面平台提到最前面：海上附近没有干地时洞里的点多半在海底下面，实测门建进过 y −34 的洞。
    // 判好点只在前面凑不够时才往后判，开销不比原版多。
    // 目标周围的区块没加载时会同步加载，同原版建门；开着预加载时早就好了。
    public static List<Candidate> candidates(ServerLevel level, BlockPos target, Direction.Axis axis, int attempts) {
        int limit = Math.max(1, attempts);
        Direction along = Direction.get(Direction.AxisDirection.POSITIVE, axis == Direction.Axis.Z ? Direction.Axis.Z : Direction.Axis.X);
        Direction.Axis portalAxis = along.getAxis();
        WorldBorder border = level.getWorldBorder();
        int top = Math.min(level.getMaxBuildHeight(), level.getMinBuildHeight() + level.getLogicalHeight()) - 1;
        ensureChunks(level, target);

        List<Candidate> open = new ArrayList<>();
        List<Candidate> covered = new ArrayList<>();
        BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();
        for (BlockPos.MutableBlockPos column : BlockPos.spiralAround(target, CREATE_RADIUS, Direction.EAST, Direction.SOUTH)) {
            int x = column.getX();
            int z = column.getZ();
            if (!border.isWithinBounds(x, z) || !border.isWithinBounds(x + along.getStepX(), z + along.getStepZ())) {
                continue;
            }
            int sky = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
            int surface = Math.min(top, sky);
            for (int y = surface; y >= level.getMinBuildHeight(); --y) {
                probe.set(x, y, z);
                if (!canPortalReplace(level, probe)) {
                    continue;
                }
                int airTop = y;
                while (y > level.getMinBuildHeight() && canPortalReplace(level, probe.move(Direction.DOWN))) {
                    --y;
                }
                if (y + 4 > top) {
                    continue;
                }
                int run = airTop - y;
                if (run > 0 && run < 3) {
                    continue;
                }
                BlockPos pos = new BlockPos(x, y, z);
                if (canHostFrame(level, pos, along, 0) && safeToReplace(level, frameCells(pos, portalAxis))) {
                    // 从高度图那一格开始的那一段就是这一列最上面的空气（高度图被逻辑高度截断时没有这一段）
                    boolean isOpen = airTop == sky;
                    (isOpen ? open : covered).add(new Candidate(pos, isOpen ? Site.OPEN : Site.COVERED, false, target.distSqr(pos)));
                }
            }
        }
        // 稳定排序：同距离保持螺旋顺序
        open.sort(Comparator.comparingDouble(candidate -> horizontalDistSqr(target, candidate.pos())));
        covered.sort(Comparator.comparingDouble(Candidate::distSqr));
        Candidate platform = platform(level, target, along, top, border);

        List<Candidate> result = new ArrayList<>(limit);
        if (open.isEmpty() && platform != null && platform.site() == Site.WATER_PLATFORM) {
            // 附近没有露天的干地、目标在水上：先试水面平台，再试洞里，总数不变
            result.add(platform);
            pick(level, covered, along, limit, result);
            return result;
        }

        // 原版是有好点取最近的好点，否则取最近的次好点
        int normalSlots = limit >= 2 ? limit - 1 : 1;
        pick(level, open, along, normalSlots, result);
        pick(level, covered, along, normalSlots, result);
        if (limit == 1 && !result.isEmpty()) {
            return result;
        }

        if (platform != null) {
            result.add(platform);
        }
        return result;
    }

    private static void pick(ServerLevel level, List<Candidate> sorted, Direction along, int upTo, List<Candidate> result) {
        int room = upTo - result.size();
        if (room <= 0) {
            return;
        }
        List<Candidate> good = new ArrayList<>();
        List<Candidate> ok = new ArrayList<>();
        for (Candidate candidate : sorted) {
            if (good.size() >= room) {
                break;
            }
            if (canHostFrame(level, candidate.pos(), along, -1) && canHostFrame(level, candidate.pos(), along, 1)) {
                good.add(new Candidate(candidate.pos(), candidate.site(), true, candidate.distSqr()));
            } else {
                ok.add(candidate);
            }
        }
        for (Candidate candidate : good) {
            if (result.size() >= upTo) {
                return;
            }
            result.add(candidate);
        }
        for (Candidate candidate : ok) {
            if (result.size() >= upTo) {
                return;
            }
            result.add(candidate);
        }
    }

    // 水面上铺在水面这一层，否则同原版夹在 [max(最低 + 1, 70), 逻辑顶 − 9]；要动的格子里有方块实体、挖不动的就不要
    @Nullable
    private static Candidate platform(ServerLevel level, BlockPos target, Direction along, int top, WorldBorder border) {
        int x = target.getX();
        int z = target.getZ();
        int sky = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
        if (sky - 1 >= level.getMinBuildHeight() && sky + 4 <= top
                && level.getFluidState(new BlockPos(x, sky - 1, z)).is(FluidTags.WATER)) {
            BlockPos pos = new BlockPos(x, sky, z);
            if (platformFits(level, pos, along, border)) {
                return new Candidate(pos, Site.WATER_PLATFORM, false, target.distSqr(pos));
            }
        }
        int platformMin = Math.max(level.getMinBuildHeight() + 1, 70);
        int platformMax = top - 9;
        if (platformMax < platformMin) {
            return null;
        }
        BlockPos pos = new BlockPos(x, Mth.clamp(target.getY(), platformMin, platformMax), z);
        return platformFits(level, pos, along, border) ? new Candidate(pos, Site.PLATFORM, false, target.distSqr(pos)) : null;
    }

    private static boolean platformFits(ServerLevel level, BlockPos pos, Direction along, WorldBorder border) {
        if (!border.isWithinBounds(pos) || !border.isWithinBounds(pos.relative(along))) {
            return false;
        }
        List<BlockPos> cells = new ArrayList<>(platformCells(pos, along.getAxis()));
        cells.addAll(frameCells(pos, along.getAxis()));
        return safeToReplace(level, cells);
    }

    private static double horizontalDistSqr(BlockPos a, BlockPos b) {
        double dx = a.getX() - b.getX();
        double dz = a.getZ() - b.getZ();
        return dx * dx + dz * dz;
    }

    // 不发任何事件：build 在 captureGuarded 里调它；门用 flag 18，不更新邻居形状
    public static void place(Level level, BlockPos base, Direction.Axis axis, boolean platform, boolean stable) {
        Direction.Axis portalAxis = axis == Direction.Axis.Z ? Direction.Axis.Z : Direction.Axis.X;
        if (platform) {
            Direction along = Direction.get(Direction.AxisDirection.POSITIVE, portalAxis);
            Direction depth = along.getClockWise();
            BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
            for (int d = -1; d < 2; ++d) {
                for (int w = 0; w < 2; ++w) {
                    for (int h = -1; h < 3; ++h) {
                        if (d == 0 && h >= 0) {
                            continue;   // 门格下面直接放门，不先挖成空气（免得同一格在捕获里记两次）
                        }
                        cursor.setWithOffset(base, w * along.getStepX() + d * depth.getStepX(), h, w * along.getStepZ() + d * depth.getStepZ());
                        level.setBlock(cursor, h < 0 ? Blocks.OBSIDIAN.defaultBlockState() : Blocks.AIR.defaultBlockState(), 3);
                    }
                }
            }
        }
        for (BlockPos cell : frameCells(base, portalAxis)) {
            level.setBlock(cell, Blocks.OBSIDIAN.defaultBlockState(), 3);
        }
        BlockState portal = ECHoannaPortal.HOANNA_PORTAL.get().portalState(portalAxis, stable);
        for (BlockPos cell : portalCells(base, portalAxis)) {
            level.setBlock(cell, portal, 18);
        }
    }

    // 在 useOn 的外层放置捕获里调也行：暂停捕获执行，不会再发一次放置事件，权限已在同一次操作的多格放置事件里问过
    public static void stabilize(Level level, Collection<BlockPos> cells) {
        ECProtection.withoutCapture(level, () -> {
            for (BlockPos cell : cells) {
                BlockState state = level.getBlockState(cell);
                if (state.getBlock() instanceof HoannaPortalBlock && !state.getValue(HoannaPortalBlock.STABLE)) {
                    level.setBlock(cell, state.setValue(HoannaPortalBlock.STABLE, true), 18);
                }
            }
        });
    }

    public static List<BlockPos> portalCells(BlockPos base, Direction.Axis axis) {
        Direction along = Direction.get(Direction.AxisDirection.POSITIVE, axis == Direction.Axis.Z ? Direction.Axis.Z : Direction.Axis.X);
        List<BlockPos> cells = new ArrayList<>(6);
        for (int w = 0; w < 2; ++w) {
            for (int h = 0; h < 3; ++h) {
                cells.add(base.relative(along, w).above(h));
            }
        }
        return cells;
    }

    public static List<BlockPos> frameCells(BlockPos base, Direction.Axis axis) {
        Direction along = Direction.get(Direction.AxisDirection.POSITIVE, axis == Direction.Axis.Z ? Direction.Axis.Z : Direction.Axis.X);
        List<BlockPos> cells = new ArrayList<>(14);
        for (int w = -1; w < 3; ++w) {
            for (int h = -1; h < 4; ++h) {
                if (w == -1 || w == 2 || h == -1 || h == 3) {
                    cells.add(base.relative(along, w).above(h));
                }
            }
        }
        return cells;
    }

    public static List<BlockPos> platformCells(BlockPos base, Direction.Axis axis) {
        Direction along = Direction.get(Direction.AxisDirection.POSITIVE, axis == Direction.Axis.Z ? Direction.Axis.Z : Direction.Axis.X);
        Direction depth = along.getClockWise();
        List<BlockPos> cells = new ArrayList<>(24);
        for (int d = -1; d < 2; ++d) {
            for (int w = 0; w < 2; ++w) {
                for (int h = -1; h < 3; ++h) {
                    cells.add(base.relative(along, w).relative(depth, d).above(h));
                }
            }
        }
        return cells;
    }

    public static List<BlockPos> footprint(Candidate candidate, Direction.Axis axis) {
        List<BlockPos> cells = new ArrayList<>();
        if (candidate.platform()) {
            cells.addAll(platformCells(candidate.pos(), axis));
        }
        cells.addAll(frameCells(candidate.pos(), axis));
        cells.addAll(portalCells(candidate.pos(), axis));
        return cells;
    }

    private static boolean canPortalReplace(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.canBeReplaced() && state.getFluidState().isEmpty();
    }

    private static boolean canHostFrame(ServerLevel level, BlockPos base, Direction along, int offset) {
        Direction depth = along.getClockWise();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int w = -1; w < 3; ++w) {
            for (int h = -1; h < 4; ++h) {
                cursor.setWithOffset(base, along.getStepX() * w + depth.getStepX() * offset, h, along.getStepZ() * w + depth.getStepZ() * offset);
                if (h < 0 && !level.getBlockState(cursor).isSolid()) {
                    return false;
                }
                if (h >= 0 && !canPortalReplace(level, cursor)) {
                    return false;
                }
            }
        }
        return true;
    }

    // 不去替换箱子、基岩；原版建门不查这个
    private static boolean safeToReplace(ServerLevel level, Collection<BlockPos> cells) {
        for (BlockPos cell : cells) {
            BlockState state = level.getBlockState(cell);
            if (state.isAir()) {
                continue;
            }
            if (state.hasBlockEntity() || state.getDestroySpeed(level, cell) < 0F) {
                return false;
            }
        }
        return true;
    }

    // 高度图要用：没加载时 Level.getHeight 会返回最低高度
    private static void ensureChunks(ServerLevel level, BlockPos target) {
        int minX = (target.getX() - CREATE_RADIUS) >> 4;
        int maxX = (target.getX() + CREATE_RADIUS) >> 4;
        int minZ = (target.getZ() - CREATE_RADIUS) >> 4;
        int maxZ = (target.getZ() + CREATE_RADIUS) >> 4;
        for (int cx = minX; cx <= maxX; cx++) {
            for (int cz = minZ; cz <= maxZ; cz++) {
                level.getChunk(cx, cz);
            }
        }
    }
}
