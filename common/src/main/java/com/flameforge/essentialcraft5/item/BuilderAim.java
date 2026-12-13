package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.registry.ECBuilder;
import com.flameforge.essentialcraft5.util.ECLevels;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.function.Predicate;

// 远处的方块不在原版交互距离内，右键走的是「对空气用物品」：客户端拦下这一下，先照原版补发一次位置朝向，再发 AIM_START。
// 视线方向两端都按 look 算，不用 getViewVector：服务端生物视线取头部朝向，玩家的头部朝向要下一刻才跟上刚收到的朝向。
// 服务端用自己的位置朝向再做一条射线复核，认了锚点最多比服务端点中的偏一格，挨着的那一格还要过遮挡检查。
// 射线只读已加载区块，经过没加载的就停，不为瞄准加载或生成区块；每个开工包最多两条射线，间隔不够 6 刻的在射线之前就丢掉。
public final class BuilderAim {

    public static final int TOLERANCE = 1;

    private static final AABB FULL_CUBE = new AABB(0D, 0D, 0D, 1D, 1D, 1D);

    public enum Verdict {
        OK,
        BAD_PACKET,
        NOT_WAND,
        WRONG_SHAPE,
        THROTTLED,
        TOO_FAR,
        NOT_LOADED,
        MISMATCH
    }

    public record Outcome(Verdict verdict, @Nullable BuilderJobs.StartResult start) {
        public boolean accepted() {
            return verdict == Verdict.OK;
        }
    }

    public record Trace(@Nullable BuilderShapes.Hit hit, boolean unloaded) {
        static final Trace MISS = new Trace(null, false);
        static final Trace UNLOADED = new Trace(null, true);
    }

    private BuilderAim() {
    }

    public static boolean applies(ItemStack wand) {
        return BuilderMode.of(wand) != null && BuilderSelection.shape(wand).longAim();
    }

    // 开工要求整个范围在施工距离内，瞄得再远也开不了工，所以两者取一样的数：虚影出现的地方就是右键能开工的地方
    public static int distance(ItemStack wand) {
        return Math.max(1, Math.min(BuilderTier.stats(wand).maxReach(), ECBuilder.Config.aimDistance()));
    }

    // 同原版 Item#getPlayerPOVHitResult 的算法，两端用同一张三角函数表，算出来才对得上
    public static Vec3 look(float xRot, float yRot) {
        float yaw = -yRot * Mth.DEG_TO_RAD - Mth.PI;
        float pitch = -xRot * Mth.DEG_TO_RAD;
        float cosPitch = -Mth.cos(pitch);
        return new Vec3(Mth.sin(yaw) * cosPitch, Mth.sin(pitch), Mth.cos(yaw) * cosPitch);
    }

    // 按这一刻的位置和朝向算，和右键前补发给服务端的一致
    public static Trace trace(Player player, ItemStack wand) {
        Vec3 eye = player.getEyePosition();
        Vec3 to = eye.add(look(player.getXRot(), player.getYRot()).scale(distance(wand)));
        Level level = player.level();
        return trace(level, eye, to, CollisionContext.of(player), pos -> ECLevels.isFullyLoaded(level, pos));
    }

    public static Trace trace(BlockGetter level, Vec3 from, Vec3 to, CollisionContext context, Predicate<BlockPos> loaded) {
        BlockGetter view = new LoadedView(level, loaded);
        return BlockGetter.traverseBlocks(from, to, context, (ctx, pos) -> {
            if (level.isOutsideBuildHeight(pos)) {
                return null;
            }
            if (!loaded.test(pos)) {
                return Trace.UNLOADED;
            }
            BlockState state = level.getBlockState(pos);
            VoxelShape shape = state.getShape(view, pos, ctx);
            BlockHitResult hit = view.clipWithInteractionOverride(from, to, pos, shape, state);
            return hit == null ? null : new Trace(new BuilderShapes.Hit(hit.getBlockPos().immutable(), hit.getDirection()), false);
        }, ctx -> Trace.MISS);
    }

    // 方块算轮廓时会读邻格，经过这里读不会加载区块
    private record LoadedView(BlockGetter level, Predicate<BlockPos> loaded) implements BlockGetter {
        @Nullable
        @Override
        public BlockEntity getBlockEntity(BlockPos pos) {
            return loaded.test(pos) ? level.getBlockEntity(pos) : null;
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            return loaded.test(pos) ? level.getBlockState(pos) : Blocks.AIR.defaultBlockState();
        }

        @Override
        public FluidState getFluidState(BlockPos pos) {
            return loaded.test(pos) ? level.getFluidState(pos) : Fluids.EMPTY.defaultFluidState();
        }

        @Override
        public int getHeight() {
            return level.getHeight();
        }

        @Override
        public int getMinBuildHeight() {
            return level.getMinBuildHeight();
        }
    }

    public static Outcome start(ServerPlayer player, InteractionHand hand, BlockPos claimed, int face) {
        Verdict verdict = verify(player, player.getItemInHand(hand), claimed, face, true);
        if (verdict != Verdict.OK) {
            if (verdict == Verdict.MISMATCH) {
                MagicalBuilderItem.tellError(player, Component.translatable("message.essentialcraft5.builder.aim_unclear"));
            } else if (verdict == Verdict.NOT_LOADED) {
                MagicalBuilderItem.tellError(player, Component.translatable("message.essentialcraft5.builder.not_loaded"));
            }
            return new Outcome(verdict, null);
        }
        BuilderJobs.StartResult result = BuilderJobs.request(player, hand, new BuilderShapes.Hit(claimed.immutable(), Direction.from3DDataValue(face)), true);
        return new Outcome(Verdict.OK, result);
    }

    // 先做便宜的检查，再看间隔、区块，射线放最后；GameTest 测各种拒的情形时 throttle 传 false，不占开工间隔
    public static Verdict verify(ServerPlayer player, ItemStack wand, BlockPos claimed, int face, boolean throttle) {
        if (!ECProtection.isRealPlayer(player) || !player.isAlive() || player.isSpectator()) {
            return Verdict.BAD_PACKET;
        }
        ServerLevel level = player.serverLevel();
        if (face < 0 || face > 5 || level.isOutsideBuildHeight(claimed) || !level.getWorldBorder().isWithinBounds(claimed)) {
            return Verdict.BAD_PACKET;
        }
        if (BuilderMode.of(wand) == null) {
            return Verdict.NOT_WAND;
        }
        if (!BuilderSelection.shape(wand).longAim()) {
            return Verdict.WRONG_SHAPE;
        }
        Vec3 eye = player.getEyePosition();
        double limit = distance(wand) + 2D;   // 格子中心到点中处最多差半个对角线，再加 1 格容差
        if (eye.distanceToSqr(Vec3.atCenterOf(claimed)) > limit * limit) {
            return Verdict.TOO_FAR;
        }
        if (throttle && BuilderJobs.requestThrottled(player)) {
            return Verdict.THROTTLED;
        }
        if (!ECLevels.isFullyLoaded(level, claimed)) {
            return Verdict.NOT_LOADED;
        }
        Predicate<BlockPos> loaded = pos -> ECLevels.isFullyLoaded(level, pos);
        CollisionContext context = CollisionContext.of(player);
        Vec3 to = eye.add(look(player.getXRot(), player.getYRot()).scale(distance(wand)));
        Trace server = trace(level, eye, to, context, loaded);
        if (server.unloaded()) {
            return Verdict.NOT_LOADED;
        }
        Direction side = Direction.from3DDataValue(face);
        VoxelShape shape = level.getBlockState(claimed).getShape(new LoadedView(level, loaded), claimed, context);
        AABB bounds = shape.isEmpty() ? null : shape.bounds();
        Verdict verdict = judge(server.hit(), claimed, side, eye, bounds);
        if (verdict != Verdict.OK || server.hit() == null || server.hit().pos().equals(claimed)) {
            return verdict;
        }
        // 报的是挨着的一格：从眼睛看那一面的中心，最先碰到的要是这一格的这一面（墙后那一格、被盖住的面不认）
        Trace sight = trace(level, eye, faceTarget(claimed, side, bounds), context, loaded);
        if (sight.unloaded()) {
            return Verdict.NOT_LOADED;
        }
        BuilderShapes.Hit seen = sight.hit();
        return seen != null && seen.pos().equals(claimed) && seen.face() == side ? Verdict.OK : Verdict.MISMATCH;
    }

    public static Verdict judge(@Nullable BuilderShapes.Hit server, BlockPos claimed, Direction face, Vec3 eye, @Nullable AABB bounds) {
        if (server == null || bounds == null) {
            return Verdict.MISMATCH;
        }
        if (server.pos().equals(claimed)) {
            return server.face() == face ? Verdict.OK : Verdict.MISMATCH;
        }
        return near(server.pos(), claimed) && faces(eye, claimed, face, bounds) ? Verdict.OK : Verdict.MISMATCH;
    }

    public static boolean near(BlockPos a, BlockPos b) {
        return Math.abs(a.getX() - b.getX()) <= TOLERANCE && Math.abs(a.getY() - b.getY()) <= TOLERANCE
                && Math.abs(a.getZ() - b.getZ()) <= TOLERANCE;
    }

    public static boolean faces(Vec3 eye, BlockPos pos, Direction face) {
        return faces(eye, pos, face, FULL_CUBE);
    }

    // 地毯、半砖这类薄方块按它自己轮廓的那一面算，不按整格
    public static boolean faces(Vec3 eye, BlockPos pos, Direction face, AABB bounds) {
        Direction.Axis axis = face.getAxis();
        boolean positive = face.getAxisDirection() == Direction.AxisDirection.POSITIVE;
        double plane = pos.get(axis) + (positive ? bounds.max(axis) : bounds.min(axis));
        double outward = (eye.get(axis) - plane) * (positive ? 1D : -1D);
        return outward > 1.0E-6D;
    }

    // 按轮廓外框算，薄方块也落在轮廓里
    static Vec3 faceTarget(BlockPos pos, Direction face, @Nullable AABB bounds) {
        AABB box = bounds == null ? FULL_CUBE : bounds;
        Direction.Axis axis = face.getAxis();
        boolean positive = face.getAxisDirection() == Direction.AxisDirection.POSITIVE;
        double inset = Math.min(0.01D, (box.max(axis) - box.min(axis)) / 2D);
        double onAxis = positive ? box.max(axis) - inset : box.min(axis) + inset;
        double x = axis == Direction.Axis.X ? onAxis : (box.minX + box.maxX) / 2D;
        double y = axis == Direction.Axis.Y ? onAxis : (box.minY + box.maxY) / 2D;
        double z = axis == Direction.Axis.Z ? onAxis : (box.minZ + box.maxZ) / 2D;
        return new Vec3(pos.getX() + x, pos.getY() + y, pos.getZ() + z);
    }
}
