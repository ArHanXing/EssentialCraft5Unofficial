package com.flameforge.essentialcraft5.entity.boss;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.ECCapabilities;
import com.flameforge.essentialcraft5.api.IPlayerData;
import com.flameforge.essentialcraft5.blockentity.PlayerPentacleBlockEntity;
import com.flameforge.essentialcraft5.registry.ECMatrixShade;
import com.flameforge.essentialcraft5.util.ECProtection;
import com.flameforge.essentialcraft5.util.SpawnOrigin;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

// 生成成功以后才扣；从柱子抽 ESPE 和治腐化同一套折算，抽不出来就把刚生成的删掉、按生成失败算
// 点的那一格召唤者要能动（ECProtection.canEdit）；不满足条件时什么都不扣，提示原因
public final class MatrixShadeSummon {

    public static final ResourceLocation CALAMITY_HEART = EssentialCraft5.id("calamity_heart");
    public static final int RING_MIN = 3;
    public static final int RING_MAX = 6;

    public enum Result {
        OK,
        NOT_REAL_PLAYER,
        GAME_MODE,
        PEACEFUL,
        NOT_PENTACLE,
        TIER,
        DENIED,
        NOT_ENOUGH_DAMAGE,
        OCCUPIED,
        NO_ESPE,
        BLOCKED,
        SPAWN_FAILED;

        // 键是 message.essentialcraft5.matrix_conduit.<小写名>，改名要连语言文件一起改；NOT_REAL_PLAYER 不提示
        public String messageKey() {
            return "message.essentialcraft5.matrix_conduit." + name().toLowerCase(Locale.ROOT);
        }
    }

    public record Outcome(Result result, @Nullable MatrixShadeEntity shade, int absorbed, int espeCost, int espeHave) {

        public boolean ok() {
            return result == Result.OK;
        }

        public Component message() {
            ECMatrixShade.Config.Summon summon = ECMatrixShade.Config.values().summon();
            return switch (result) {
                case NOT_ENOUGH_DAMAGE -> Component.translatable(result.messageKey(), absorbed, summon.minDamage());
                case OCCUPIED -> Component.translatable(result.messageKey(), summon.exclusiveRadius());
                case NO_ESPE -> Component.translatable(result.messageKey(), Math.max(0, espeCost - espeHave), espeCost);
                case OK -> Component.translatable(result.messageKey(), absorbed);
                default -> Component.translatable(result.messageKey());
            };
        }
    }

    private MatrixShadeSummon() {
    }

    public static int absorbable(int matrixDamage) {
        return Math.max(0, Math.min(matrixDamage, ECMatrixShade.Config.values().summon().maxAbsorbed()));
    }

    public static int espeCost(int absorbed) {
        double per = ECMatrixShade.Config.values().summon().espePerDamage();
        return (int) Math.min(Integer.MAX_VALUE, Math.ceil(Math.max(0, absorbed) * Math.max(0D, per)));
    }

    public static Outcome summon(ServerPlayer player, ServerLevel level, BlockPos pos, ItemStack conduit) {
        if (!ECProtection.isRealPlayer(player)) {
            return fail(Result.NOT_REAL_PLAYER);
        }
        if (player.isCreative() || player.isSpectator()) {
            return fail(Result.GAME_MODE);
        }
        if (level.getDifficulty() == Difficulty.PEACEFUL) {
            return fail(Result.PEACEFUL);
        }
        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (!(blockEntity instanceof PlayerPentacleBlockEntity pentacle)) {
            return fail(Result.NOT_PENTACLE);
        }
        int tier = pentacle.recheckTier();
        if (tier < 1) {
            return fail(Result.TIER);
        }
        if (!ECProtection.canEdit(player, level, pos)) {
            return fail(Result.DENIED);
        }
        IPlayerData data = player.getCapability(ECCapabilities.PLAYER_DATA).orElse(null);
        if (data == null) {
            return fail(Result.SPAWN_FAILED);
        }
        ECMatrixShade.Config.Summon config = ECMatrixShade.Config.values().summon();
        int damage = data.getMatrixDamage();
        if (damage < config.minDamage()) {
            return new Outcome(Result.NOT_ENOUGH_DAMAGE, null, damage, 0, 0);
        }
        int absorbed = absorbable(damage);
        if (occupied(level, Vec3.atCenterOf(pos), config.exclusiveRadius())) {
            return new Outcome(Result.OCCUPIED, null, absorbed, 0, 0);
        }
        int cost = espeCost(absorbed);
        int have = pentacle.effectiveESPE();
        if (have < cost) {
            return new Outcome(Result.NO_ESPE, null, absorbed, cost, have);
        }
        MatrixShadeEntity shade = ECMatrixShade.MATRIX_SHADE.get().create(level);
        if (shade == null) {
            return fail(Result.SPAWN_FAILED);
        }
        Vec3 spawn = spawnPoint(level, shade, pos);
        if (spawn == null) {
            return new Outcome(Result.BLOCKED, null, absorbed, cost, have);
        }
        float yaw = (float) (Mth.atan2(player.getZ() - spawn.z, player.getX() - spawn.x) * Mth.RAD_TO_DEG) - 90F;
        shade.moveTo(spawn.x, spawn.y, spawn.z, yaw, 0F);
        shade.setYHeadRot(yaw);
        shade.setYBodyRot(yaw);
        shade.prepareSummon(player, pos, absorbed);
        SpawnOrigin.set(shade, SpawnOrigin.Origin.BOSS);
        // 加入事件被取消时 addFreshEntity 返回 false；有的模组在加入事件里直接 discard 而不取消，返回值仍是 true，一并算失败
        if (!level.addFreshEntity(shade) || shade.isRemoved()) {
            return new Outcome(Result.SPAWN_FAILED, null, absorbed, cost, have);
        }
        int mult = PlayerPentacleBlockEntity.multiplier(tier);
        if (!pentacle.consumeESPE(cost)) {
            shade.discard();
            return new Outcome(Result.SPAWN_FAILED, null, absorbed, cost, have);
        }
        double rawEspe = PlayerPentacleBlockEntity.rawCost(cost) / (double) mult;
        data.setMatrixDamage(Math.max(0, data.getMatrixDamage() - absorbed));
        conduit.shrink(1);
        shade.bossRoster().add(player);
        shade.setTarget(player);
        MatrixShadeContracts.open(level, shade, player, absorbed, pos, rawEspe);
        level.playSound(null, spawn.x, spawn.y, spawn.z, ECMatrixShade.SOUND_SUMMON.get(), SoundSource.HOSTILE, 2F, 1F);
        CriteriaTriggers.SUMMONED_ENTITY.trigger(player, shade);
        return new Outcome(Result.OK, shade, absorbed, cost, have);
    }

    public static boolean occupied(ServerLevel level, Vec3 center, double radius) {
        if (radius <= 0D) {
            return false;
        }
        EntityType<?> heart = ForgeRegistries.ENTITY_TYPES.getValue(CALAMITY_HEART);
        boolean heartRegistered = heart != null && CALAMITY_HEART.equals(ForgeRegistries.ENTITY_TYPES.getKey(heart));
        AABB box = new AABB(center, center).inflate(radius);
        double max = radius * radius;
        List<Entity> found = level.getEntities((Entity) null, box, entity -> entity.isAlive()
                && entity.distanceToSqr(center) <= max
                && (entity instanceof MatrixShadeEntity || heartRegistered && entity.getType() == heart));
        return !found.isEmpty();
    }

    @Nullable
    public static Vec3 spawnPoint(ServerLevel level, MatrixShadeEntity shade, BlockPos pentacle) {
        List<Vec3> candidates = new ArrayList<>();
        candidates.add(new Vec3(pentacle.getX() + 0.5D, pentacle.getY() + 0.0625D, pentacle.getZ() + 0.5D));
        for (int r = RING_MIN; r <= RING_MAX; r++) {
            for (int i = 0; i < 8; i++) {
                double angle = Math.PI / 4D * i;
                candidates.add(new Vec3(pentacle.getX() + 0.5D + Math.round(Math.cos(angle) * r), pentacle.getY(),
                        pentacle.getZ() + 0.5D + Math.round(Math.sin(angle) * r)));
            }
        }
        for (Vec3 at : candidates) {
            AABB box = shade.getType().getDimensions().makeBoundingBox(at);
            if (!level.noCollision(box)) {
                continue;
            }
            BlockPos below = BlockPos.containing(at.x, at.y - 0.01D, at.z);
            if (level.getBlockState(below).getCollisionShape(level, below).isEmpty()) {
                continue;
            }
            return at;
        }
        return null;
    }

    private static Outcome fail(Result result) {
        return new Outcome(result, null, 0, 0, 0);
    }
}
