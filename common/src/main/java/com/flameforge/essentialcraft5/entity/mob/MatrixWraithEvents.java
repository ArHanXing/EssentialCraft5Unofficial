package com.flameforge.essentialcraft5.entity.mob;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.CorruptionEffects;
import com.flameforge.essentialcraft5.api.IPlayerData;
import com.flameforge.essentialcraft5.player.PlayerDataEvents;
import com.flameforge.essentialcraft5.registry.ECWildMobs;
import com.flameforge.essentialcraft5.util.ECLandedHit;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

// 原版刷怪同一格问两次（挑怪、核对），核对按对象比对，追加的这一条要用同一个对象。
// 抽聚集体放在最低优先级、不收被取消的，生成被插件或别的模组取消就什么都不留。
@EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class MatrixWraithEvents {

    private static final Vector3f MATRIX_PURPLE = new Vector3f(0.72F, 0.36F, 1F);

    @Nullable
    private static MobSpawnSettings.SpawnerData spawnerData;

    private MatrixWraithEvents() {
    }

    @Nullable
    public static MobSpawnSettings.SpawnerData spawnerData() {
        int weight = ECWildMobs.Config.wraithSpawnWeight();
        if (weight <= 0) {
            return null;
        }
        MobSpawnSettings.SpawnerData data = spawnerData;
        if (data == null || data.getWeight().asInt() != weight) {
            data = new MobSpawnSettings.SpawnerData(ECWildMobs.MATRIX_WRAITH.get(), weight, 1, 1);
            spawnerData = data;
        }
        return data;
    }

    @SubscribeEvent
    public static void matrixWraithPotentialSpawns(LevelEvent.PotentialSpawns event) {
        if (event.getMobCategory() != MobCategory.MONSTER || !(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        MobSpawnSettings.SpawnerData data = spawnerData();
        if (data == null || event.getSpawnerDataList().contains(data) || MatrixWraithEntity.anchorFor(level, event.getPos()) == null) {
            return;
        }
        event.addSpawnerData(data);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void matrixWraithJoin(EntityJoinLevelEvent event) {
        if (event.getEntity() instanceof MatrixWraithEntity wraith && event.getLevel() instanceof ServerLevel level && !event.loadedFromDisk()) {
            wraith.drainAnchorOnJoin(level);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void matrixWraithHitLanded(LivingDamageEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer) {
            return;
        }
        DamageSource source = event.getSource();
        if (!(source.getEntity() instanceof MatrixWraithEntity wraith) || source.getDirectEntity() != wraith || !ECLandedHit.landed(event)) {
            return;
        }
        int added = addMatrixDamage(player, ECWildMobs.Config.wraithMatrixDamage());
        if (added > 0) {
            player.serverLevel().sendParticles(new DustParticleOptions(MATRIX_PURPLE, 1F), player.getX(), player.getY(0.6D), player.getZ(),
                    8, 0.3D, 0.4D, 0.3D, 0.01D);
        }
    }

    public static int addMatrixDamage(ServerPlayer player, int amount) {
        if (amount <= 0 || player instanceof FakePlayer || !player.gameMode.isSurvival() || player.getAbilities().invulnerable || !player.isAlive()) {
            return 0;
        }
        IPlayerData data = PlayerDataEvents.get(player);
        return data == null ? 0 : CorruptionEffects.addMatrixDamage(data, amount, CorruptionEffects.Source.BATCH13);
    }
}
