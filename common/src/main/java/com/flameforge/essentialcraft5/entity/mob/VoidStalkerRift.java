package com.flameforge.essentialcraft5.entity.mob;

import com.flameforge.essentialcraft5.teleport.ECTeleport;
import com.flameforge.essentialcraft5.util.ECLevels;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.pathfinder.BlockPathTypes;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityTeleportEvent;
import org.jetbrains.annotations.Nullable;

// 落点脚下 FLOOR_DEPTH 格以内要有能站的方块：末地外岛四面是虚空，闪过去的人最多摔三格。
// 从出手一方的眼睛连到落点要看得通，墙后、带顶的封闭房间不会被选上。
// 目标是玩家时落脚那格和脚下那块地都要对他放行、只认 ALLOW：连线能从 1.5 格高的栅栏上越过去，别人圈的畜栏光靠连线拦不住。
// 玩家走 ECTeleport.teleport，混合端插件在 PlayerTeleportEvent 里取消也认；被取消、被改了落点都当没传成。
public final class VoidStalkerRift {

    public static final int FLOOR_DEPTH = 3;
    public static final int BLINK_TRIES = 16;

    private VoidStalkerRift() {
    }

    @Nullable
    public static Vec3 blinkSpot(ServerLevel level, LivingEntity target, RandomSource random, int min, int max, @Nullable Object caller) {
        int near = Math.max(1, Math.min(min, max));
        int far = Math.max(near, Math.max(min, max));
        Vec3 eye = target.getEyePosition();
        for (int i = 0; i < BLINK_TRIES; i++) {
            double angle = random.nextDouble() * Math.PI * 2D;
            double dist = near + random.nextDouble() * (far - near);
            BlockPos feet = BlockPos.containing(target.getX() + Math.cos(angle) * dist, target.getY() + random.nextInt(6) - 2,
                    target.getZ() + Math.sin(angle) * dist);
            Vec3 spot = reachable(level, target, feet, eye, caller);
            if (spot != null) {
                return spot;
            }
        }
        return null;
    }

    @Nullable
    public static Vec3 pullSpot(ServerLevel level, Mob puller, LivingEntity target) {
        Vec3 dir = target.position().subtract(puller.position()).multiply(1D, 0D, 1D);
        if (dir.lengthSqr() < 1.0E-4D) {
            dir = Vec3.directionFromRotation(0F, puller.getYRot());
        }
        dir = dir.normalize();
        Vec3 eye = puller.getEyePosition();
        double[] distances = {2D, 1.5D, 2.5D};
        float[] turns = {0F, 0.5F, -0.5F, 1F, -1F};
        int[] heights = {0, 1, -1};
        for (int dy : heights) {
            for (float turn : turns) {
                Vec3 side = dir.yRot(turn);
                for (double d : distances) {
                    BlockPos feet = BlockPos.containing(puller.getX() + side.x * d, puller.getY() + dy, puller.getZ() + side.z * d);
                    Vec3 spot = reachable(level, target, feet, eye, puller);
                    if (spot != null) {
                        return spot;
                    }
                }
            }
        }
        return null;
    }

    // 先做不花预算的两关，最后才探测领地
    @Nullable
    public static Vec3 reachable(ServerLevel level, LivingEntity target, BlockPos feet, Vec3 from, @Nullable Object caller) {
        BlockPos floor = landingFloor(level, target, feet);
        if (floor == null) {
            return null;
        }
        Vec3 at = feetPosition(feet);
        if (!clearPath(level, from, at.add(0D, eyeHeight(target), 0D))) {
            return null;
        }
        if (target instanceof ServerPlayer player && (ECProtection.check(player, level, feet, caller) != ECProtection.Verdict.ALLOW
                || ECProtection.check(player, level, floor, caller) != ECProtection.Verdict.ALLOW)) {
            return null;
        }
        return at;
    }

    // 没加载的区块当挡住，不触发加载
    public static boolean clearPath(ServerLevel level, Vec3 from, Vec3 to) {
        Boolean blocked = BlockGetter.traverseBlocks(from, to, level, (lvl, pos) -> {
            LevelChunk chunk = lvl.getChunkSource().getChunkNow(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()));
            if (chunk == null) {
                return Boolean.TRUE;
            }
            BlockState state = chunk.getBlockState(pos);
            if (state.isAir()) {
                return null;
            }
            VoxelShape shape = state.getCollisionShape(lvl, pos, CollisionContext.empty());
            return !shape.isEmpty() && shape.clip(from, to, pos) != null ? Boolean.TRUE : null;
        }, lvl -> Boolean.FALSE);
        return !Boolean.TRUE.equals(blocked);
    }

    private static double eyeHeight(LivingEntity entity) {
        return entity instanceof ServerPlayer player ? player.getEyeHeight(Pose.STANDING) : entity.getEyeHeight();
    }

    @Nullable
    public static Vec3 landing(ServerLevel level, LivingEntity entity, BlockPos feet) {
        return landingFloor(level, entity, feet) == null ? null : feetPosition(feet);
    }

    private static Vec3 feetPosition(BlockPos feet) {
        return new Vec3(feet.getX() + 0.5D, feet.getY(), feet.getZ() + 0.5D);
    }

    @Nullable
    private static BlockPos landingFloor(ServerLevel level, LivingEntity entity, BlockPos feet) {
        if (!level.isInWorldBounds(feet) || !ECLevels.isFullyLoaded(level, feet)) {
            return null;
        }
        Vec3 at = feetPosition(feet);
        AABB box = entity instanceof ServerPlayer player ? ECTeleport.standingBox(player, at)
                : entity.getDimensions(entity.getPose()).makeBoundingBox(at);
        if (!level.getWorldBorder().isWithinBounds(box) || !level.noCollision(entity, box) || level.containsAnyLiquid(box)
                || hazardInside(level, box)) {
            return null;
        }
        for (int k = 1; k <= FLOOR_DEPTH; k++) {
            BlockPos below = feet.below(k);
            if (!level.isInWorldBounds(below)) {
                return null;
            }
            BlockState state = level.getBlockState(below);
            if (!state.getCollisionShape(level, below).isEmpty()) {
                return hurts(level, below, state) ? null : below.immutable();
            }
            // 落下去要穿过的空格：有液体、或者火、浆果丛这类没碰撞却伤人的东西就不算落点
            if (!state.getFluidState().isEmpty() || hurts(level, below, state)) {
                return null;
            }
        }
        return null;
    }

    // 火、凋灵玫瑰、甜浆果丛这类没碰撞，noCollision 拦不住，要另查；往里收一点，贴着的邻格不算
    private static boolean hazardInside(ServerLevel level, AABB box) {
        AABB inner = box.deflate(1.0E-7D);
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(inner.minX, inner.minY, inner.minZ),
                BlockPos.containing(inner.maxX, inner.maxY, inner.maxZ))) {
            if (hurts(level, pos, level.getBlockState(pos))) {
                return true;
            }
        }
        return false;
    }

    // 只看这一格本身，不读邻格，免得在区块边上同步加载隔壁区块
    private static boolean hurts(ServerLevel level, BlockPos pos, BlockState state) {
        if (state.getFluidState().is(FluidTags.LAVA) || WalkNodeEvaluator.isBurningBlock(state) || state.is(Blocks.CACTUS)
                || state.is(Blocks.SWEET_BERRY_BUSH) || state.is(Blocks.WITHER_ROSE) || state.is(Blocks.POWDER_SNOW)) {
            return true;
        }
        BlockPathTypes type = state.getBlockPathType(level, pos, null);
        return type == BlockPathTypes.LAVA || type == BlockPathTypes.DAMAGE_FIRE || type == BlockPathTypes.DAMAGE_OTHER
                || type == BlockPathTypes.DAMAGE_CAUTIOUS;
    }

    public static boolean displace(LivingEntity target, Vec3 at) {
        if (!(target.level() instanceof ServerLevel level)) {
            return false;
        }
        boolean moved;
        if (target instanceof ServerPlayer player) {
            moved = ECTeleport.teleport(player, level, at, player.getYRot(), player.getXRot());
        } else {
            EntityTeleportEvent event = new EntityTeleportEvent(target, at.x, at.y, at.z);
            if (MinecraftForge.EVENT_BUS.post(event) || event.getTargetX() != at.x || event.getTargetY() != at.y || event.getTargetZ() != at.z) {
                return false;
            }
            target.teleportTo(at.x, at.y, at.z);
            moved = target.position().distanceToSqr(at) <= 1D;
        }
        if (moved) {
            target.resetFallDistance();
        }
        return moved;
    }

    public static double horizontalDistance(Vec3 a, Vec3 b) {
        double dx = a.x - b.x;
        double dz = a.z - b.z;
        return Math.sqrt(dx * dx + dz * dz);
    }
}
