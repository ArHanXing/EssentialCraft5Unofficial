package com.flameforge.essentialcraft5.loot;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.IPlayerData;
import com.flameforge.essentialcraft5.player.MobKillLedger;
import com.flameforge.essentialcraft5.player.PlayerDataEvents;
import com.flameforge.essentialcraft5.registry.ECMobFramework;
import com.flameforge.essentialcraft5.util.ECProtection;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParam;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

// 几率 = chance × min(1, F / n)，n 是击杀者最近一小时在线时间里杀过的这组怪数；同一只怪对同一名玩家的同一组只记一次，几个池子共用第一次的 n。
// 写在 fair_kill 后面，不公平的击杀不记数；自带几率，池子里别再叠 random_chance；组名写错读表时就报错。
public final class KillFatigueCondition implements LootItemCondition {

    public static final ResourceLocation ID = EssentialCraft5.id("kill_fatigue");
    public static final MapCodec<KillFatigueCondition> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.STRING.validate(g -> ECMobFramework.Config.fatigueGroups().contains(g) ? DataResult.success(g)
                    : DataResult.error(() -> "kill_fatigue 的 group 只能是 " + ECMobFramework.Config.fatigueGroups() + "，写的是 " + g))
                    .fieldOf("group").forGetter(KillFatigueCondition::group),
            Codec.FLOAT.validate(c -> c >= 0F && c <= 1F ? DataResult.success(c)
                    : DataResult.error(() -> "kill_fatigue 的 chance 要在 0~1 之间，写的是 " + c))
                    .fieldOf("chance").forGetter(KillFatigueCondition::chance)
    ).apply(i, KillFatigueCondition::new));
    public static final LootItemConditionType TYPE = new LootItemConditionType(CODEC);

    // 各个世界掷掉落表时都来记；每只实体那一小张集合只有它所在世界的线程碰。本刻末清
    private static final Map<Entity, Set<String>> COUNTED = new ConcurrentHashMap<>();

    private final String group;
    private final float chance;

    public KillFatigueCondition(String group, float chance) {
        if (!ECMobFramework.Config.fatigueGroups().contains(group)) {
            throw new IllegalArgumentException("kill_fatigue 的 group 只能是 " + ECMobFramework.Config.fatigueGroups() + "，写的是 " + group);
        }
        this.group = group;
        this.chance = Math.max(0F, Math.min(1F, chance));
    }

    public static LootItemCondition.Builder of(String group, float chance) {
        return () -> new KillFatigueCondition(group, chance);
    }

    public String group() {
        return group;
    }

    public float chance() {
        return chance;
    }

    @Override
    public LootItemConditionType getType() {
        return TYPE;
    }

    @Override
    public Set<LootContextParam<?>> getReferencedContextParams() {
        return Set.of(LootContextParams.THIS_ENTITY, LootContextParams.LAST_DAMAGE_PLAYER);
    }

    @Override
    public boolean test(LootContext context) {
        Entity victim = context.getParamOrNull(LootContextParams.THIS_ENTITY);
        Player killer = context.getParamOrNull(LootContextParams.LAST_DAMAGE_PLAYER);
        float pass = passChance(victim, killer);
        return pass > 0F && context.getRandom().nextFloat() < pass;
    }

    // 有副作用：第一次问时往击杀者的台账里记一只
    public float passChance(Entity victim, Player killer) {
        if (!(victim instanceof LivingEntity) || !ECProtection.isRealPlayer(killer)) {
            return 0F;
        }
        IPlayerData data = PlayerDataEvents.get(killer);
        if (data == null) {
            return 0F;
        }
        if (COUNTED.computeIfAbsent(victim, v -> new HashSet<>(2)).add(killer.getUUID() + "|" + group)) {
            MobKillLedger.addKill(data, group);
        }
        return passChance(chance, ECMobFramework.Config.freeKills(group), MobKillLedger.kills(data, group));
    }

    public static float passChance(float chance, int free, int kills) {
        if (free <= 0 || kills <= free) {
            return chance;
        }
        return chance * free / kills;
    }

    public static void forgetCounted() {
        COUNTED.clear();
    }

    @EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD)
    public static final class KillFatigueRegistration {

        private KillFatigueRegistration() {
        }

        @SubscribeEvent
        public static void registerKillFatigue(RegisterEvent event) {
            event.register(Registries.LOOT_CONDITION_TYPE, ID, () -> TYPE);
        }
    }

    @EventBusSubscriber(modid = EssentialCraft5.MODID)
    public static final class KillFatigueTicks {

        private KillFatigueTicks() {
        }

        @SubscribeEvent
        public static void onKillFatigueTick(ServerTickEvent.Post event) {
            if (!COUNTED.isEmpty()) {
                COUNTED.clear();
            }
        }

        @SubscribeEvent
        public static void onKillFatigueStopped(ServerStoppedEvent event) {
            COUNTED.clear();
        }
    }
}
