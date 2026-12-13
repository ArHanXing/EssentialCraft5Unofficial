package com.flameforge.essentialcraft5.hoanna.portal;

import com.flameforge.essentialcraft5.block.HoannaPortalBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

// 照原版 PortalShape 写，区别是「空」和「门」同时认 nether_portal 和 hoanna_portal：石板换门被领地拒绝时 captureGuarded 按快照倒序还原，
// 还原一格就触发邻格的 updateShape，两种门格会短暂混在一起；只认下界门的话还没还原的格子会被当成框坏了，连锁塌成空气。
public final class HoannaPortalShape {

    public static final int MIN_WIDTH = 2;
    public static final int MAX_WIDTH = 21;
    public static final int MIN_HEIGHT = 3;
    public static final int MAX_HEIGHT = 21;

    private final LevelAccessor level;
    private final Direction.Axis axis;
    private final Direction rightDir;
    @Nullable
    private BlockPos bottomLeft;
    private int height;
    private final int width;
    private int portalCells;
    private int netherCells;
    private int hoannaCells;

    public HoannaPortalShape(LevelAccessor level, BlockPos pos, Direction.Axis axis) {
        this.level = level;
        this.axis = axis;
        this.rightDir = axis == Direction.Axis.X ? Direction.WEST : Direction.SOUTH;
        this.bottomLeft = calculateBottomLeft(pos);
        if (this.bottomLeft == null) {
            this.bottomLeft = pos;
            this.width = 1;
            this.height = 1;
        } else {
            this.width = calculateWidth();
            if (this.width > 0) {
                this.height = calculateHeight();
            }
        }
    }

    public static Optional<HoannaPortalShape> find(LevelAccessor level, BlockPos pos, Predicate<HoannaPortalShape> accept, Direction.Axis preferred) {
        Direction.Axis first = preferred.isHorizontal() ? preferred : Direction.Axis.X;
        HoannaPortalShape shape = new HoannaPortalShape(level, pos, first);
        if (accept.test(shape)) {
            return Optional.of(shape);
        }
        HoannaPortalShape other = new HoannaPortalShape(level, pos, first == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X);
        return accept.test(other) ? Optional.of(other) : Optional.empty();
    }

    public static Optional<HoannaPortalShape> findEmptyShape(LevelAccessor level, BlockPos pos, Direction.Axis preferred) {
        return find(level, pos, HoannaPortalShape::isEmptyFrame, preferred);
    }

    public static Optional<HoannaPortalShape> findNetherPortal(LevelAccessor level, BlockPos pos, Direction.Axis axis) {
        HoannaPortalShape shape = new HoannaPortalShape(level, pos, axis);
        return shape.isFullNetherPortal() ? Optional.of(shape) : Optional.empty();
    }

    public static boolean isPortal(BlockState state) {
        return state.is(Blocks.NETHER_PORTAL) || state.getBlock() instanceof HoannaPortalBlock;
    }

    public static boolean isEmpty(BlockState state) {
        return state.isAir() || state.is(BlockTags.FIRE) || isPortal(state);
    }

    public boolean isValid() {
        return bottomLeft != null && width >= MIN_WIDTH && width <= MAX_WIDTH && height >= MIN_HEIGHT && height <= MAX_HEIGHT;
    }

    public boolean isComplete() {
        return isValid() && portalCells == width * height;
    }

    public boolean isFullNetherPortal() {
        return isValid() && netherCells == width * height;
    }

    public boolean isEmptyFrame() {
        return isValid() && portalCells == 0;
    }

    public Direction.Axis axis() {
        return axis;
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    public int netherCells() {
        return netherCells;
    }

    public int hoannaCells() {
        return hoannaCells;
    }

    public BlockPos bottomLeft() {
        return bottomLeft;
    }

    public List<BlockPos> cells() {
        List<BlockPos> cells = new ArrayList<>(Math.max(0, width * height));
        if (!isValid()) {
            return cells;
        }
        for (int i = 0; i < width; i++) {
            for (int j = 0; j < height; j++) {
                cells.add(bottomLeft.relative(rightDir, i).above(j));
            }
        }
        return cells;
    }

    private boolean isFrame(BlockState state, BlockPos pos) {
        return state.isPortalFrame(level, pos);
    }

    @Nullable
    private BlockPos calculateBottomLeft(BlockPos pos) {
        int floor = Math.max(level.getMinBuildHeight(), pos.getY() - MAX_HEIGHT);
        while (pos.getY() > floor && isEmpty(level.getBlockState(pos.below()))) {
            pos = pos.below();
        }
        Direction left = rightDir.getOpposite();
        int distance = getDistanceUntilEdgeAboveFrame(pos, left) - 1;
        return distance < 0 ? null : pos.relative(left, distance);
    }

    private int calculateWidth() {
        int distance = getDistanceUntilEdgeAboveFrame(bottomLeft, rightDir);
        return distance >= MIN_WIDTH && distance <= MAX_WIDTH ? distance : 0;
    }

    private int getDistanceUntilEdgeAboveFrame(BlockPos from, Direction direction) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int i = 0; i <= MAX_WIDTH; i++) {
            cursor.set(from).move(direction, i);
            BlockState state = level.getBlockState(cursor);
            if (!isEmpty(state)) {
                if (isFrame(state, cursor)) {
                    return i;
                }
                break;
            }
            BlockState below = level.getBlockState(cursor.move(Direction.DOWN));
            if (!isFrame(below, cursor)) {
                break;
            }
        }
        return 0;
    }

    private int calculateHeight() {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        int distance = getDistanceUntilTop(cursor);
        return distance >= MIN_HEIGHT && distance <= MAX_HEIGHT && hasTopFrame(cursor, distance) ? distance : 0;
    }

    private boolean hasTopFrame(BlockPos.MutableBlockPos cursor, int distance) {
        for (int i = 0; i < width; i++) {
            cursor.set(bottomLeft).move(Direction.UP, distance).move(rightDir, i);
            if (!isFrame(level.getBlockState(cursor), cursor)) {
                return false;
            }
        }
        return true;
    }

    private int getDistanceUntilTop(BlockPos.MutableBlockPos cursor) {
        for (int i = 0; i < MAX_HEIGHT; i++) {
            cursor.set(bottomLeft).move(Direction.UP, i).move(rightDir, -1);
            if (!isFrame(level.getBlockState(cursor), cursor)) {
                return i;
            }
            cursor.set(bottomLeft).move(Direction.UP, i).move(rightDir, width);
            if (!isFrame(level.getBlockState(cursor), cursor)) {
                return i;
            }
            for (int j = 0; j < width; j++) {
                cursor.set(bottomLeft).move(Direction.UP, i).move(rightDir, j);
                BlockState state = level.getBlockState(cursor);
                if (!isEmpty(state)) {
                    return i;
                }
                if (state.is(Blocks.NETHER_PORTAL)) {
                    portalCells++;
                    netherCells++;
                } else if (state.getBlock() instanceof HoannaPortalBlock) {
                    portalCells++;
                    hoannaCells++;
                }
            }
        }
        return MAX_HEIGHT;
    }
}
