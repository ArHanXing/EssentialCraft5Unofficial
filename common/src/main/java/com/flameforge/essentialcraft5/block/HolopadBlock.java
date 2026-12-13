package com.flameforge.essentialcraft5.block;

import com.flameforge.essentialcraft5.entity.HologramEntity;
import com.flameforge.essentialcraft5.matrix.MatrixRank;
import com.flameforge.essentialcraft5.registry.ECHologram;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.ChatFormatting;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

// 右键只在服务端判，全满足才召唤，否则快捷栏写原因、什么都不扣；判定顺序就是 Result 的顺序。
// 露天要查：原作研究书写着「必须放在海纳尔的露天处」，代码没查。
// 先生成后扣：投影加进世界成功（没被别的模组、混合端插件取消）才删方块。
// 原作右键不看游戏模式、难度、头顶、领地，直接删掉自己生成 Boss（可能生成在方块里），客户端也跟着删一次。
public class HolopadBlock extends Block {

    private static final VoxelShape SHAPE = Block.box(0D, 0D, 0D, 16D, 8D, 16D);

    public enum Result {
        OK,
        NOT_REAL_PLAYER,
        GAME_MODE,
        PEACEFUL,
        DIMENSION,
        NO_SKY,
        BLOCKED,
        OCCUPIED,
        DENIED,
        SPAWN_FAILED,
        RANK_TOO_LOW;

        public String messageKey() {
            return "message.essentialcraft5.holopad." + name().toLowerCase(Locale.ROOT);
        }
    }

    public record Outcome(Result result, @Nullable HologramEntity hologram) {
        public boolean ok() {
            return result == Result.OK;
        }
    }

    public HolopadBlock(Properties properties) {
        super(properties);
    }

    @SuppressWarnings("deprecation")
    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @SuppressWarnings("deprecation")
    @Override
    public boolean useShapeForLightOcclusion(BlockState state) {
        return true;
    }

    @SuppressWarnings("deprecation")
    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }
        if (!(level instanceof ServerLevel server) || !(player instanceof ServerPlayer serverPlayer) || !ECProtection.isRealPlayer(serverPlayer)) {
            return InteractionResult.PASS;
        }
        Outcome outcome = summon(serverPlayer, server, pos);
        if (outcome.result() == Result.RANK_TOO_LOW) {
            serverPlayer.displayClientMessage(MatrixRank.gateMessage(serverPlayer, MatrixRank.Gate.HOLOPAD), true);
        } else if (!outcome.ok()) {
            serverPlayer.displayClientMessage(Component.translatable(outcome.result().messageKey()).withStyle(ChatFormatting.RED), true);
        }
        return InteractionResult.CONSUME;
    }

    // 只在服务端调；pos 上不是投影台时按生成失败算
    public static Outcome summon(ServerPlayer player, ServerLevel level, BlockPos pos) {
        if (!ECProtection.isRealPlayer(player)) {
            return fail(Result.NOT_REAL_PLAYER);
        }
        if (player.isCreative() || player.isSpectator()) {
            return fail(Result.GAME_MODE);
        }
        if (level.getDifficulty() == Difficulty.PEACEFUL) {
            return fail(Result.PEACEFUL);
        }
        if (!HologramEntity.dimensionAllowed(level)) {
            return fail(Result.DIMENSION);
        }
        if (!MatrixRank.mayUseHolopad(player)) {
            return fail(Result.RANK_TOO_LOW);
        }
        if (!level.getBlockState(pos).is(ECHologram.HOLOPAD.get())) {
            return fail(Result.SPAWN_FAILED);
        }
        if (!openSky(level, pos)) {
            return fail(Result.NO_SKY);
        }
        Vec3 spawn = spawnPoint(pos);
        AABB box = ECHologram.HOLOGRAM.get().getDimensions().makeBoundingBox(spawn);
        if (!level.noCollision(box)) {
            return fail(Result.BLOCKED);
        }
        if (HologramEntity.anyNearby(level, Vec3.atCenterOf(pos))) {
            return fail(Result.OCCUPIED);
        }
        if (!ECProtection.canEdit(player, level, pos)) {
            return fail(Result.DENIED);
        }
        HologramEntity hologram = ECHologram.HOLOGRAM.get().create(level);
        if (hologram == null) {
            return fail(Result.SPAWN_FAILED);
        }
        float yaw = (float) (Mth.atan2(player.getZ() - spawn.z, player.getX() - spawn.x) * Mth.RAD_TO_DEG) - 90F;
        hologram.moveTo(spawn.x, spawn.y, spawn.z, yaw, 0F);
        hologram.setYHeadRot(yaw);
        hologram.setYBodyRot(yaw);
        hologram.prepareSummon(player, pos);
        // 加入事件被取消时 addFreshEntity 返回 false；有的模组在加入事件里直接 discard 而不取消，返回值仍是 true，一并算失败
        if (!level.addFreshEntity(hologram) || hologram.isRemoved()) {
            return fail(Result.SPAWN_FAILED);
        }
        level.removeBlock(pos, false);
        CriteriaTriggers.SUMMONED_ENTITY.trigger(player, hologram);
        return new Outcome(Result.OK, hologram);
    }

    // 用 MOTION_BLOCKING：挡移动的方块和液体算挡，花草、火把不算
    public static boolean openSky(Level level, BlockPos pos) {
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ()) <= pos.getY() + 1;
    }

    // 同原作：台子上方 5 格的正中
    public static Vec3 spawnPoint(BlockPos pos) {
        return new Vec3(pos.getX() + 0.5D, pos.getY() + HologramEntity.SUMMON_HEIGHT, pos.getZ() + 0.5D);
    }

    private static Outcome fail(Result result) {
        return new Outcome(result, null);
    }
}
