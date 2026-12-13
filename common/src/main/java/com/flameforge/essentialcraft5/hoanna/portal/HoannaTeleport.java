package com.flameforge.essentialcraft5.hoanna.portal;

import com.flameforge.essentialcraft5.matrix.MatrixRank;
import com.flameforge.essentialcraft5.registry.ECHoanna;
import com.flameforge.essentialcraft5.registry.ECHoannaPortal;
import net.minecraft.BlockUtil;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.level.portal.PortalShape;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

// 海纳尔之门只能在主世界换出来、在海纳尔补出来：在海纳尔就回主世界，否则去海纳尔，两边同坐标；回主世界只找不建，找不到门落到重生点或世界出生点。
// 落点在 changeDimension 之前全部算好，找门、建门都在这一步，换维度本身只搬人。
// 建门的候选点全被领地拒绝时取消传送、不扣东西，门冷却至少 RETRY_TICKS 刻；EntityTravelToDimensionEvent 被取消时海纳尔那边可能已经建好了门，接受。
// 去海纳尔先问 MatrixRank.mayEnterHoanna，阶不够不传、不建门，等待计时照常走完才判；回主世界不判。
public final class HoannaTeleport {

    public static final int RETRY_TICKS = 100;

    public record Plan(DimensionTransition info, @Nullable BlockUtil.FoundRectangle portal, boolean fellBack) {
    }

    private HoannaTeleport() {
    }

    // 海纳尔被数据包删掉、或测试覆盖成目标就是 from 自己时返回 null
    @Nullable
    public static ServerLevel destination(ServerLevel from) {
        MinecraftServer server = from.getServer();
        ServerLevel dest = ECHoanna.isHoanna(from) ? server.overworld() : ECHoanna.level(server);
        return dest == from ? null : dest;
    }

    public static BlockPos target(ServerLevel dest, Entity entity) {
        return dest.getWorldBorder().clampToBounds(entity.getX(), entity.getY(), entity.getZ());
    }

    // PORTAL 票半径 3、300 刻自动过期，同原版过下界门后的票；区块在等待的 80 刻里异步生成，到点时找门、建门基本不用在主线程同步生成。
    // 每人每冷却周期一次和开关由调用方管。
    public static void preload(ServerPlayer player) {
        ServerLevel dest = destination(player.serverLevel());
        if (dest == null) {
            return;
        }
        BlockPos pos = target(dest, player);
        dest.getChunkSource().addRegionTicket(TicketType.PORTAL, new ChunkPos(pos), HoannaPortalPlacer.TICKET_RADIUS, pos);
    }

    // 只在服务端主线程、玩家自己的刻里调（HoannaPortalTracker 的 PlayerTickEvent.Post）
    public static boolean travel(ServerPlayer player, BlockPos entrance) {
        // 开关关掉只挡从主世界进去：人在海纳尔时照样放行回程（回程只找不建）
        if (!ECHoannaPortal.Config.portalEnabledIn(player.level())) {
            hint(player, "message.essentialcraft5.hoanna.disabled");
            return false;
        }
        if (!player.isAlive() || player.isPassenger() || player.isVehicle()) {
            return false;
        }
        ServerLevel from = player.serverLevel();
        ServerLevel dest = destination(from);
        if (dest == null) {
            hint(player, "message.essentialcraft5.hoanna.disabled");
            return false;
        }
        if (!player.canChangeDimensions(from, dest)) {
            return false;
        }
        boolean toHoanna = !ECHoanna.isHoanna(from);
        if (toHoanna && !MatrixRank.mayEnterHoanna(player)) {
            player.displayClientMessage(MatrixRank.gateMessage(player, MatrixRank.Gate.HOANNA_PORTAL), true);
            return false;
        }
        Plan plan = plan(player, from, entrance, dest, toHoanna);
        if (plan == null) {
            hint(player, "message.essentialcraft5.hoanna.no_arrival_site");
            player.setPortalCooldown(Math.max(player.getPortalCooldown(), RETRY_TICKS));
            return false;
        }
        // 冷却要在 changeDimension 之前设：重生包里带着冷却值，客户端靠它知道这 15 秒里门不会再响应
        player.setPortalCooldown(ECHoannaPortal.Config.cooldownTicks());
        DimensionChange testHook = TEST_DIMENSION_CHANGES.isEmpty() ? null : TEST_DIMENSION_CHANGES.get(player.getUUID());
        boolean moved = testHook != null
                ? testHook.change(player, dest, plan)
                : player.changeDimension(plan.info()) != null;
        if (!moved) {
            return false;
        }
        if (plan.fellBack()) {
            player.displayClientMessage(Component.translatable("message.essentialcraft5.hoanna.returned_to_spawn")
                    .withStyle(ChatFormatting.DARK_AQUA), false);
        }
        return true;
    }

    // 返回 null 表示要建门但候选点全被拒，世界没有变化
    @Nullable
    public static Plan plan(ServerPlayer player, ServerLevel from, BlockPos entrance, ServerLevel dest, boolean build) {
        BlockState entranceState = from.getBlockState(entrance);
        Direction.Axis axis;
        Vec3 relative;
        if (entranceState.hasProperty(BlockStateProperties.HORIZONTAL_AXIS)) {
            axis = entranceState.getValue(BlockStateProperties.HORIZONTAL_AXIS);
            BlockUtil.FoundRectangle entry = BlockUtil.getLargestRectangleAround(entrance, axis, HoannaPortalShape.MAX_WIDTH,
                    Direction.Axis.Y, HoannaPortalShape.MAX_HEIGHT, at -> from.getBlockState(at) == entranceState);
            Vec3 inside = PortalShape.getRelativePosition(entry, axis, player.position(), player.getDimensions(player.getPose()));
            // 同 LivingEntity.getRelativePortalPosition：活体落地时纵深归零，站在门的正中面上
            relative = new Vec3(inside.x, inside.y, 0.0D);
        } else {
            axis = Direction.Axis.X;
            relative = new Vec3(0.5D, 0.0D, 0.0D);
        }
        BlockPos target = target(dest, player);
        Optional<BlockUtil.FoundRectangle> portal = HoannaPortalPlacer.find(dest, target, ECHoannaPortal.Config.searchRadius());
        if (portal.isEmpty() && build) {
            portal = HoannaPortalPlacer.build(player, dest, target, axis, ECHoannaPortal.Config.buildAttempts());
        }
        if (portal.isPresent()) {
            return new Plan(exitTransition(dest, portal.get(), axis, relative, player), portal.get(), false);
        }
        if (build) {
            return null;
        }
        return new Plan(fallbackArrival(player, dest), null, true);
    }

    // 照抄原版 NetherPortalBlock.createDimensionTransition：那个方法是私有的
    static DimensionTransition exitTransition(ServerLevel dest, BlockUtil.FoundRectangle portal, Direction.Axis entryAxis, Vec3 relative,
            Entity entity) {
        BlockPos corner = portal.minCorner;
        Direction.Axis axis = dest.getBlockState(corner).getOptionalValue(BlockStateProperties.HORIZONTAL_AXIS).orElse(Direction.Axis.X);
        EntityDimensions dimensions = entity.getDimensions(entity.getPose());
        boolean same = entryAxis == axis;
        Vec3 motion = entity.getDeltaMovement();
        Vec3 speed = same ? motion : new Vec3(motion.z, motion.y, -motion.x);
        double along = dimensions.width() / 2.0D + (portal.axis1Size - dimensions.width()) * relative.x();
        double up = (portal.axis2Size - dimensions.height()) * relative.y();
        double depth = 0.5D + relative.z();
        boolean alongX = axis == Direction.Axis.X;
        Vec3 raw = new Vec3(corner.getX() + (alongX ? along : depth), corner.getY() + up, corner.getZ() + (alongX ? depth : along));
        Vec3 pos = PortalShape.findCollisionFreePosition(raw, dest, entity, dimensions);
        return new DimensionTransition(dest, pos, speed, entity.getYRot() + (same ? 0 : 90), entity.getXRot(),
                DimensionTransition.PLAY_PORTAL_SOUND);
    }

    // 往返不许在主世界自动放方块，所以回主世界找不到门时不建门。
    // 重生点只在重生维度就是 dest 时用（传 true，不扣重生锚充能）：在海纳尔睡过床、或重生锚在下界时，重生坐标属于别的维度，拿到主世界去查会落错地方。
    // 床没了、不在这个维度就落到世界出生点的地表。
    public static DimensionTransition fallbackArrival(ServerPlayer player, ServerLevel dest) {
        BlockPos respawn = player.getRespawnPosition();
        if (respawn != null && dest.dimension().equals(player.getRespawnDimension())) {
            DimensionTransition stand = player.findRespawnPositionAndUseSpawnBlock(true, DimensionTransition.DO_NOTHING);
            if (!stand.missingRespawnBlock() && stand.newLevel() == dest) {
                return new DimensionTransition(dest, stand.pos(), Vec3.ZERO, player.getYRot(), player.getXRot(),
                        DimensionTransition.PLAY_PORTAL_SOUND);
            }
        }
        return new DimensionTransition(dest, surfaceArrival(dest, dest.getSharedSpawnPos()), Vec3.ZERO, player.getYRot(), player.getXRot(),
                DimensionTransition.PLAY_PORTAL_SOUND);
    }

    // 先同步把这一列的区块加载到 FULL 再读高度图：出生点区块不常驻时，Level.getHeight 对没加载的区块直接返回最低高度，人会落进 y = −64 的基岩里窒息。
    // 读完加一张 PORTAL 票撑到玩家到达；只在服务端主线程调。
    public static Vec3 surfaceArrival(ServerLevel dest, BlockPos xz) {
        LevelChunk chunk = dest.getChunk(SectionPos.blockToSectionCoord(xz.getX()), SectionPos.blockToSectionCoord(xz.getZ()));
        // ChunkAccess.getHeight 返回最高那格（首个可用高度 − 1），+1 即站立高度，同 Level.getHeight
        int y = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, xz.getX(), xz.getZ()) + 1;
        BlockPos at = new BlockPos(xz.getX(), y, xz.getZ());
        dest.getChunkSource().addRegionTicket(TicketType.PORTAL, chunk.getPos(), HoannaPortalPlacer.TICKET_RADIUS, at);
        return new Vec3(at.getX() + 0.5D, at.getY(), at.getZ() + 0.5D);
    }

    @FunctionalInterface
    public interface DimensionChange {
        boolean change(ServerPlayer player, ServerLevel dest, Plan plan);
    }

    private static final Map<UUID, DimensionChange> TEST_DIMENSION_CHANGES = new HashMap<>();

    // GameTest 的测试玩家不在世界里、也不在玩家列表里，不能真换维度。
    // 按 UUID 登记，测试中途失败没摘掉也只影响那个随机 UUID。
    public static void setTestDimensionChange(UUID player, @Nullable DimensionChange hook) {
        if (hook == null) {
            TEST_DIMENSION_CHANGES.remove(player);
        } else {
            TEST_DIMENSION_CHANGES.put(player, hook);
        }
    }

    static void hint(Player player, String key, Object... args) {
        player.displayClientMessage(Component.translatable(key, args).withStyle(ChatFormatting.DARK_AQUA), true);
    }
}
