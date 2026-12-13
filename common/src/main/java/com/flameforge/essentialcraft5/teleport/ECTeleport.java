package com.flameforge.essentialcraft5.teleport;

import com.flameforge.essentialcraft5.util.ECLevels;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

// 落点按顺序查：出界、区块没加载（getChunkNow，绝不同步加载）、脚下没碰撞、被挡、会伤人、权限；权限给不出结论是 PENDING，下一刻再试，不当成拒绝。
// 落脚格和脚下那格都要问 ECProtection.check（有的保护模组对空气格不处理）；安全检查不花探测预算，放在权限前面，checkSafe 只做前五项，挑候选时先筛。
// 同维度先发 EntityTeleportEvent 再 teleportTo，事后核对人在落点 1 格内：混合端的传送事件被插件取消时原版方法没有返回值。
// 跨维度用 changeDimension，不用 teleportTo(别的世界, …)：后者原因是 UNKNOWN 时混合端不发传送事件、插件拦不住；两条路原因都是 UNKNOWN，主防线是三态权限。
public final class ECTeleport {

    // 界面状态按序号同步，只往后加
    public enum Result {
        OK,
        UNLOADED,
        BLOCKED,
        NO_FLOOR,
        HAZARD,
        DENIED,
        PENDING,
        OUT_OF_WORLD;

        private static final Result[] VALUES = values();

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }

        /** 越界的序号（客户端拿到的旧数据）按 OK */
        public static Result byId(int id) {
            return id >= 0 && id < VALUES.length ? VALUES[id] : OK;
        }
    }

    public record Check(Result result, @Nullable Vec3 landing) {

        static Check fail(Result result) {
            return new Check(result, null);
        }

        public boolean ok() {
            return result == Result.OK;
        }
    }

    private ECTeleport() {
    }

    // 只在服务端主线程调，不加载区块。player 为 null 时只看落点安全、不查权限；caller 为 null 时探测预算按玩家算
    public static Check check(@Nullable ServerPlayer player, ServerLevel dest, BlockPos target, @Nullable Object caller) {
        return check(player, dest, target, caller, true);
    }

    // 不发权限探测、不花预算；结论是 OK 再用 check 问权限，安全检查会再做一遍，都是只读的
    public static Check checkSafe(@Nullable ServerPlayer player, ServerLevel dest, BlockPos target) {
        return check(player, dest, target, null, false);
    }

    private static Check check(@Nullable ServerPlayer player, ServerLevel dest, BlockPos target, @Nullable Object caller, boolean probeClaims) {
        if (!dest.isInWorldBounds(target)) {
            return Check.fail(Result.OUT_OF_WORLD);
        }
        if (!ECLevels.isFullyLoaded(dest, target)) {
            return Check.fail(Result.UNLOADED);
        }
        BlockPos floor = target;
        BlockState floorState = dest.getBlockState(floor);
        VoxelShape shape = floorState.getCollisionShape(dest, floor, CollisionContext.empty());
        if (shape.isEmpty() && isThinCover(floorState) && dest.isInWorldBounds(floor.below())) {
            // 点在草、一层雪上：落在下面那块地上（只往下找一格；同一列，区块已经确认加载了）
            floor = floor.below();
            floorState = dest.getBlockState(floor);
            shape = floorState.getCollisionShape(dest, floor, CollisionContext.empty());
        }
        if (shape.isEmpty()) {
            return Check.fail(Result.NO_FLOOR);
        }
        Vec3 landing = new Vec3(floor.getX() + 0.5D, floor.getY() + shape.max(Direction.Axis.Y), floor.getZ() + 0.5D);
        AABB box = standingBox(player, landing);
        if (!dest.getWorldBorder().isWithinBounds(box)) {
            return Check.fail(Result.OUT_OF_WORLD);
        }
        BlockPos feet = BlockPos.containing(landing);
        if (aboveCeiling(dest, feet)) {
            return Check.fail(Result.OUT_OF_WORLD);
        }
        // 不传实体：带实体的碰撞上下文会按玩家「现在」的高度判断脚手架、细雪这类方块，人还在别处（甚至别的维度），结论没有意义
        if (!dest.noCollision(null, box)) {
            return Check.fail(Result.BLOCKED);
        }
        // 岩浆块顶面正好在 1.0，碰撞箱从它上面一格算起，所以脚下那格单独看一次
        if (hazardous(dest, box) || hurts(dest, floor, floorState)) {
            return Check.fail(Result.HAZARD);
        }
        if (probeClaims && player != null) {
            // 站在最高那层方块上时落脚格在建筑高度以外：那一格什么都放不了，只看脚下那格
            ECProtection.Verdict feetVerdict = dest.isOutsideBuildHeight(feet) ? ECProtection.Verdict.ALLOW
                    : ECProtection.check(player, dest, feet, caller);
            if (feetVerdict == ECProtection.Verdict.DENY) {
                return Check.fail(Result.DENIED);
            }
            ECProtection.Verdict floorVerdict = feet.equals(floor) ? feetVerdict : ECProtection.check(player, dest, floor, caller);
            if (floorVerdict == ECProtection.Verdict.DENY) {
                return Check.fail(Result.DENIED);
            }
            if (feetVerdict == ECProtection.Verdict.UNKNOWN || floorVerdict == ECProtection.Verdict.UNKNOWN) {
                return Check.fail(Result.PENDING);
            }
        }
        return new Check(Result.OK, landing);
    }

    private static boolean isThinCover(BlockState state) {
        return !state.isAir() && state.getFluidState().isEmpty() && state.canBeReplaced();
    }

    // 同原版紫颂果：落点夹在 minBuildHeight + logicalHeight - 1 以下，下界门也只在逻辑高度以内找位置
    private static boolean aboveCeiling(ServerLevel level, BlockPos feet) {
        return level.dimensionType().hasCeiling() && feet.getY() >= level.getMinBuildHeight() + level.getLogicalHeight();
    }

    public static AABB standingBox(@Nullable ServerPlayer player, Vec3 feet) {
        EntityDimensions dimensions = player != null ? player.getDimensions(Pose.STANDING) : EntityType.PLAYER.getDimensions();
        return dimensions.makeBoundingBox(feet);
    }

    private static boolean hazardous(ServerLevel level, AABB box) {
        AABB inner = box.deflate(1.0E-7D);
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(inner.minX, inner.minY, inner.minZ),
                BlockPos.containing(inner.maxX, inner.maxY, inner.maxZ))) {
            if (hurts(level, pos, level.getBlockState(pos))) {
                return true;
            }
        }
        return false;
    }

    // 只读这一格：getBlockPathTypeStatic 会再读周围 26 格，落点在区块边上时会同步加载隔壁区块，旁边有朵凋灵玫瑰也判成危险。
    // 模组方块问 NeoForge 的寻路钩子，恐惧仙人掌靠覆盖它标成伤害。
    private static boolean hurts(ServerLevel level, BlockPos pos, BlockState state) {
        if (state.getFluidState().is(FluidTags.LAVA) || WalkNodeEvaluator.isBurningBlock(state) || state.is(Blocks.CACTUS)
                || state.is(Blocks.SWEET_BERRY_BUSH) || state.is(Blocks.WITHER_ROSE) || state.is(Blocks.POWDER_SNOW)) {
            return true;
        }
        PathType type = state.getBlockPathType(level, pos, null);
        return type == PathType.LAVA || type == PathType.DAMAGE_FIRE || type == PathType.DAMAGE_OTHER
                || type == PathType.DAMAGE_CAUTIOUS || type == PathType.POWDER_SNOW;
    }

    // 只在服务端主线程调。传成以后摔落距离由调用方清；失败时什么都没变（跨维度被取消时 NeoForge 在移除玩家之前就返回了）
    public static boolean teleport(ServerPlayer player, ServerLevel dest, Vec3 at, float yRot, float xRot) {
        if (player.level() == dest) {
            EntityTeleportEvent event = new EntityTeleportEvent(player, at.x, at.y, at.z);
            if (NeoForge.EVENT_BUS.post(event).isCanceled()
                    || event.getTargetX() != at.x || event.getTargetY() != at.y || event.getTargetZ() != at.z) {
                return false;
            }
            player.teleportTo(dest, at.x, at.y, at.z, yRot, xRot);
            return player.level() == dest && player.position().distanceToSqr(at) <= 1.0D;
        }
        DimensionTransition transition = new DimensionTransition(dest, at, Vec3.ZERO, yRot, xRot, DimensionTransition.DO_NOTHING);
        DimensionChange hook = TEST_DIMENSION_CHANGES.isEmpty() ? null : TEST_DIMENSION_CHANGES.get(player.getUUID());
        if (hook != null) {
            return hook.change(player, dest, transition);
        }
        return player.changeDimension(transition) != null && player.level() == dest;
    }

    @FunctionalInterface
    public interface DimensionChange {
        boolean change(ServerPlayer player, ServerLevel dest, DimensionTransition info);
    }

    private static final Map<UUID, DimensionChange> TEST_DIMENSION_CHANGES = new HashMap<>();

    // 只给 GameTest：测试玩家不在世界里、不在玩家列表里，真换维度会被加进目标世界。
    // 同 HoannaTeleport.setTestDimensionChange。
    public static void setTestDimensionChange(UUID player, @Nullable DimensionChange hook) {
        if (hook == null) {
            TEST_DIMENSION_CHANGES.remove(player);
        } else {
            TEST_DIMENSION_CHANGES.put(player, hook);
        }
    }
}
