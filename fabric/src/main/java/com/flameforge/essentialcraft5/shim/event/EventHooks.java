package com.flameforge.essentialcraft5.shim.event;

import com.flameforge.essentialcraft5.shim.common.util.BlockSnapshot;
import com.flameforge.essentialcraft5.shim.event.entity.EntityTeleportEvent;
import com.flameforge.essentialcraft5.shim.event.entity.ProjectileImpactEvent;
import com.flameforge.essentialcraft5.shim.event.entity.living.LivingConversionEvent;
import com.flameforge.essentialcraft5.shim.event.entity.living.MobSpawnEvent;
import com.flameforge.essentialcraft5.shim.event.level.BlockEvent;
import com.flameforge.essentialcraft5.shim.event.level.LevelEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.core.Direction;
import com.flameforge.essentialcraft5.shim.event.entity.living.FinalizeSpawnEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.util.random.WeightedRandomList;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ThrownEnderpearl;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;

import java.util.List;

import static com.flameforge.essentialcraft5.shim.core.ShimLoading.GAME_BUS;

public final class EventHooks {
    private EventHooks() {
    }

    public static boolean onBlockPlace(Entity entity, BlockSnapshot snapshot, Direction face) {
        return GAME_BUS.post(new BlockEvent.EntityPlaceEvent(snapshot, against(snapshot, face), entity)).isCanceled();
    }

    public static boolean onMultiBlockPlace(Entity entity, List<BlockSnapshot> snapshots, Direction face) {
        return GAME_BUS.post(new BlockEvent.EntityMultiPlaceEvent(snapshots, against(snapshots.get(0), face), entity)).isCanceled();
    }

    private static BlockState against(BlockSnapshot snapshot, Direction face) {
        return snapshot.getLevel().getBlockState(snapshot.getPos().relative(face.getOpposite()));
    }

    public static boolean checkSpawnPlacements(EntityType<?> type, ServerLevelAccessor level, MobSpawnType reason,
                                               BlockPos pos, RandomSource random, boolean allowed) {
        var event = new MobSpawnEvent.SpawnPlacementCheck(type, level, reason, pos, random, allowed);
        GAME_BUS.post(event);
        return event.getPlacementCheckResult();
    }

    public static boolean checkSpawnPosition(Mob mob, ServerLevelAccessor level, MobSpawnType reason) {
        var event = new MobSpawnEvent.PositionCheck(mob, level, reason, null);
        GAME_BUS.post(event);
        return switch (event.getResult()) {
            case DEFAULT -> mob.checkSpawnRules(level, reason) && mob.checkSpawnObstruction(level);
            case SUCCEED -> true;
            case FAIL -> false;
        };
    }

    public static SpawnGroupData finalizeMobSpawn(Mob mob, ServerLevelAccessor level, DifficultyInstance difficulty,
                                                  MobSpawnType reason, SpawnGroupData group) {
        var event = new FinalizeSpawnEvent(mob, level, mob.getX(), mob.getY(), mob.getZ(),
                difficulty, reason, group, null);
        if (GAME_BUS.post(event).isCanceled()) {
            return null;
        }
        return mob.finalizeSpawn(level, event.getDifficulty(), event.getSpawnType(), event.getSpawnData());
    }

    public static void onLivingConvert(LivingEntity before, LivingEntity after) {
        GAME_BUS.post(new LivingConversionEvent.Post(before, after));
    }

    public static EntityTeleportEvent.EnderEntity onEnderTeleport(LivingEntity entity, double x, double y, double z) {
        var event = new EntityTeleportEvent.EnderEntity(entity, x, y, z);
        GAME_BUS.post(event);
        return event;
    }

    public static EntityTeleportEvent.EnderPearl onEnderPearlLand(ServerPlayer player, double x, double y, double z,
                                                                ThrownEnderpearl pearl, float damage, HitResult hit) {
        var event = new EntityTeleportEvent.EnderPearl(player, x, y, z, pearl, damage, hit);
        GAME_BUS.post(event);
        return event;
    }

    public static boolean onProjectileImpact(Projectile projectile, HitResult hit) {
        return GAME_BUS.post(new ProjectileImpactEvent(projectile, hit)).isCanceled();
    }

    public static WeightedRandomList<MobSpawnSettings.SpawnerData> getPotentialSpawns(
            LevelAccessor level, MobCategory category, BlockPos pos, WeightedRandomList<MobSpawnSettings.SpawnerData> list) {
        var event = new LevelEvent.PotentialSpawns(level, category, pos, list);
        return GAME_BUS.post(event).isCanceled() ? WeightedRandomList.create() : WeightedRandomList.create(event.getSpawnerDataList());
    }

    // 未封印的值直接来自物品，不能再走会应用封印的 ItemStack 查询。
    public static int getEnchantmentLevelSpecific(int level, ItemStack stack, Holder<Enchantment> enchantment) {
        return level;
    }

    public static ItemEnchantments getAllEnchantmentLevels(ItemEnchantments levels, ItemStack stack,
                                                            HolderLookup.RegistryLookup<Enchantment> lookup) {
        return levels;
    }
}
