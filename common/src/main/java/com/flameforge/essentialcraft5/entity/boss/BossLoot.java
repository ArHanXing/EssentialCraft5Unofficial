package com.flameforge.essentialcraft5.entity.boss;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.IPlayerData;
import com.flameforge.essentialcraft5.player.PlayerDataEvents;
import com.flameforge.essentialcraft5.registry.ECBossFramework;
import com.flameforge.essentialcraft5.util.ECItemEntities;
import com.flameforge.essentialcraft5.util.ECProtection;
import com.flameforge.essentialcraft5.util.ECTickPhase;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

// 战利品表给每名分得到的人各掷一次，「最后一下的玩家」填他自己；每个池都带 killed_by_player，/kill 和没有玩家参与的死亡什么都不掉
// 掷出来的直接进背包，不会掉进岩浆、虚空，多人合打不抢；伤害不到最大生命一定比例的（站着不出手的小号）分不到
public final class BossLoot {

    private BossLoot() {
    }

    public static List<ServerPlayer> winners(ECBoss boss) {
        LivingEntity entity = boss.bossEntity();
        if (!(entity.level() instanceof ServerLevel server)) {
            return List.of();
        }
        List<ServerPlayer> out = new ArrayList<>();
        for (UUID id : boss.bossRoster().qualifiers(ECBossFramework.Config.values().lootShare())) {
            ServerPlayer player = ECProtection.onlinePlayer(server.getServer(), id);
            if (player != null) {
                out.add(player);
            }
        }
        return out;
    }

    public static void distribute(ECBoss boss, LootTable table, DamageSource source, boolean byPlayer, List<ServerPlayer> winners) {
        LivingEntity entity = boss.bossEntity();
        if (!(entity.level() instanceof ServerLevel server) || table == LootTable.EMPTY) {
            return;
        }
        for (ServerPlayer player : winners) {
            // 人已经在别的世界时整份（掷表连同交到手里）晚一步做：掷表的条件会记他的击杀台账，东西要进他的背包
            BossHandOver.run(server, player, () -> rollFor(server, entity, table, source, byPlayer, player));
        }
    }

    private static void rollFor(ServerLevel server, LivingEntity entity, LootTable table, DamageSource source, boolean byPlayer, ServerPlayer player) {
        LootParams.Builder builder = new LootParams.Builder(server)
                .withParameter(LootContextParams.THIS_ENTITY, entity)
                .withParameter(LootContextParams.ORIGIN, entity.position())
                .withParameter(LootContextParams.DAMAGE_SOURCE, source)
                .withOptionalParameter(LootContextParams.ATTACKING_ENTITY, source.getEntity())
                .withOptionalParameter(LootContextParams.DIRECT_ATTACKING_ENTITY, source.getDirectEntity());
        if (byPlayer) {
            builder.withParameter(LootContextParams.LAST_DAMAGE_PLAYER, player).withLuck(player.getLuck());
        }
        LootParams params = builder.create(LootContextParamSets.ENTITY);
        for (ItemStack stack : table.getRandomItems(params)) {
            ECItemEntities.giveOrDrop(player, stack);
        }
    }

    public static List<ServerPlayer> recordVictory(ECBoss boss, List<ServerPlayer> winners) {
        LivingEntity entity = boss.bossEntity();
        EntityType<?> type = entity.getType();
        String typeId = EntityType.getKey(type).toString();
        ResourceLocation bestiary = bestiaryAdvancement(type);
        List<ServerPlayer> first = new ArrayList<>();
        for (ServerPlayer player : winners) {
            if (player.level() != entity.level() && ECTickPhase.parallel()) {
                BossHandOver.run(entity.level(), player, () -> recordFor(player, typeId, bestiary));
                continue;
            }
            if (recordFor(player, typeId, bestiary)) {
                first.add(player);
            }
        }
        return first;
    }

    private static boolean recordFor(ServerPlayer player, String typeId, @Nullable ResourceLocation bestiary) {
        IPlayerData data = PlayerDataEvents.get(player);
        boolean first = data != null && data.addBossFirstKill(typeId);
        if (bestiary != null) {
            award(player, bestiary);
        }
        return first;
    }

    @Nullable
    public static ResourceLocation bestiaryAdvancement(EntityType<?> type) {
        ResourceLocation key = EntityType.getKey(type);
        return EssentialCraft5.MODID.equals(key.getNamespace()) ? EssentialCraft5.id("guide/bestiary/" + key.getPath()) : null;
    }

    public static boolean award(ServerPlayer player, ResourceLocation id) {
        AdvancementHolder advancement = player.server.getAdvancements().get(id);
        if (advancement == null) {
            return false;
        }
        AdvancementProgress progress = player.getAdvancements().getOrStartProgress(advancement);
        boolean changed = false;
        for (String criterion : progress.getRemainingCriteria()) {
            changed |= player.getAdvancements().award(advancement, criterion);
        }
        return changed;
    }
}
