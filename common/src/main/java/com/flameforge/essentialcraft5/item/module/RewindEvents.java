package com.flameforge.essentialcraft5.item.module;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.CorruptionEffects;
import com.flameforge.essentialcraft5.api.IPlayerData;
import com.flameforge.essentialcraft5.mru.MRUDrain;
import com.flameforge.essentialcraft5.player.PlayerDataEvents;
import com.flameforge.essentialcraft5.registry.ECSurvivalModules;
import com.flameforge.essentialcraft5.teleport.ECTeleport;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

// LivingDeathEvent LOW、不收已取消的：原版图腾在发死亡事件之前就救了，别的模组的免死多在 HIGH / NORMAL，让它们先救，回溯兜底。
// 冷却存在玩家持久数据里，退出重进、死了都不清，不能靠重生刷新；快照只在内存里，换维度、下线、模块不生效时清空。
// 领地探测每次死亡最多问 MAX_CLAIM_PROBES 个落点：在不让建筑的地方死掉时每个候选都会被拒，逐条问会连发十几个，混合端上就是十几句「没有权限」。
// 混合端上 ServerPlayer.die 先发 LivingDeathEvent、被取消就返回，插件的 PlayerDeathEvent 在后面，救下的这次插件看不到死亡。
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class RewindEvents {

    public static final int INTERVAL = 20;
    // 每个落点探测落脚格和脚下那格，最多 2 个破坏事件
    public static final int MAX_CLAIM_PROBES = 2;
    public static final String KEY_REWOUND = "message.essentialcraft5.rewind_module.rewound";

    // 只往末尾加
    public enum Result {
        REWOUND,
        NOT_ACTIVE,
        KILL_COMMAND,
        VOID,
        COOLDOWN,
        NO_POWER,
        NO_SNAPSHOT,
        TELEPORT_FAILED
    }

    public record Snapshot(ResourceKey<Level> dimension, Vec3 pos, float yRot, float xRot, float health, float absorption, boolean onGround,
                           BlockPos floor, long at) {
    }

    // 只在服务端线程读写
    private static final Map<Player, ArrayDeque<Snapshot>> HISTORY = new WeakHashMap<>();

    private RewindEvents() {
    }

    @SubscribeEvent
    public static void onRewindPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player) || player instanceof FakePlayer) {
            return;
        }
        if (Math.floorMod(player.tickCount + player.getId(), INTERVAL) != 0) {
            return;
        }
        if (!ModuleCache.active(player, ECSurvivalModules.REWIND)) {
            HISTORY.remove(player);
            return;
        }
        record(player, player.level().getGameTime());
    }

    public static void record(ServerPlayer player, long at) {
        if (player.isDeadOrDying() || player.isSpectator()) {
            return;
        }
        add(player, new Snapshot(player.level().dimension(), player.position(), player.getYRot(), player.getXRot(), player.getHealth(),
                player.getAbsorptionAmount(), player.onGround(), player.getOnPos(), at));
    }

    private static void add(Player player, Snapshot snapshot) {
        ArrayDeque<Snapshot> history = HISTORY.computeIfAbsent(player, p -> new ArrayDeque<>());
        Snapshot last = history.peekLast();
        if (last != null && last.dimension() != snapshot.dimension()) {
            history.clear();
        }
        history.addLast(snapshot);
        int keep = keep(SurvivalModuleConfig.rewind());
        while (history.size() > keep) {
            history.removeFirst();
        }
    }

    private static int keep(SurvivalModuleConfig.Rewind cfg) {
        return Math.max(2, cfg.secondsBack() * 2);
    }

    public static List<Snapshot> candidates(ServerPlayer player, long now) {
        ArrayDeque<Snapshot> history = HISTORY.get(player);
        if (history == null || history.isEmpty()) {
            return List.of();
        }
        SurvivalModuleConfig.Rewind cfg = SurvivalModuleConfig.rewind();
        long target = cfg.secondsBack() * 20L;
        long maxAge = (long) (keep(cfg) + 1) * INTERVAL;
        ResourceKey<Level> dimension = player.level().dimension();
        List<Snapshot> older = new ArrayList<>();
        List<Snapshot> newer = new ArrayList<>();
        for (Snapshot snapshot : history) {
            long age = now - snapshot.at();
            if (snapshot.dimension() != dimension || !snapshot.onGround() || age < cfg.minAgeTicks() || age > maxAge) {
                continue;
            }
            (age >= target ? older : newer).add(snapshot);
        }
        // 「seconds_back 秒前及更早」按年龄从小到大；不到 seconds_back 秒的按年龄从大到小，接在后面
        older.sort(Comparator.comparingLong(snapshot -> now - snapshot.at()));
        newer.sort(Comparator.comparingLong((Snapshot snapshot) -> now - snapshot.at()).reversed());
        older.addAll(newer);
        return older;
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onRewindDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && !(player instanceof FakePlayer)
                && attempt(player, event.getSource()) == Result.REWOUND) {
            event.setCanceled(true);
        }
    }

    public static Result attempt(ServerPlayer player, DamageSource source) {
        if (!ModuleCache.active(player, ECSurvivalModules.REWIND)) {
            return Result.NOT_ACTIVE;
        }
        if (source.is(DamageTypes.GENERIC_KILL)) {
            return Result.KILL_COMMAND;
        }
        SurvivalModuleConfig.Rewind cfg = SurvivalModuleConfig.rewind();
        if (source.is(DamageTypes.FELL_OUT_OF_WORLD) && !cfg.rescueVoid()) {
            return Result.VOID;
        }
        if (!ModuleCooldowns.ready(player, ECSurvivalModules.REWIND)) {
            return Result.COOLDOWN;
        }
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        if (!MRUDrain.canAfford(player, chest, cfg.mruCost())) {
            return Result.NO_POWER;
        }
        ServerLevel level = player.serverLevel();
        long now = level.getGameTime();
        for (Snapshot snapshot : safeCandidates(player, level, now)) {
            ECTeleport.Check check = ECTeleport.check(player, level, snapshot.floor(), null);
            if (!check.ok() || check.landing() == null) {
                continue;
            }
            Vec3 from = player.position();
            if (!ECTeleport.teleport(player, level, check.landing(), snapshot.yRot(), snapshot.xRot())) {
                return Result.TELEPORT_FAILED;
            }
            restore(player, snapshot);
            MRUDrain.playerUseMRU(player, chest, cfg.mruCost());
            IPlayerData data = PlayerDataEvents.get(player);
            if (data != null) {
                CorruptionEffects.addMatrixDamage(data, cfg.matrixDamage());
            }
            int setStage = com.flameforge.essentialcraft5.item.ComputerAttunement.fullSetStage(player);
            ModuleCooldowns.start(player, ECSurvivalModules.REWIND, com.flameforge.essentialcraft5.item.attunement.GearCaps.reducedCooldown(cfg.cooldownTicks(),
                    com.flameforge.essentialcraft5.item.attunement.ArmorGrowth.computerCdr(setStage)));
            // 退回去以后旧的位置都作废：下一次（冷却好以后）从新记的开始
            HISTORY.remove(player);
            long seconds = Math.max(1L, Math.round((now - snapshot.at()) / 20.0D));
            player.displayClientMessage(Component.translatable(KEY_REWOUND, seconds), true);
            level.playSound(null, from.x, from.y, from.z, SoundEvents.CHORUS_FRUIT_TELEPORT, SoundSource.PLAYERS, 1F, 1F);
            level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.CHORUS_FRUIT_TELEPORT, SoundSource.PLAYERS, 1F, 1F);
            return Result.REWOUND;
        }
        return Result.NO_SNAPSHOT;
    }

    private static List<Snapshot> safeCandidates(ServerPlayer player, ServerLevel level, long now) {
        List<Snapshot> out = new ArrayList<>(MAX_CLAIM_PROBES);
        Set<Vec3> landings = new HashSet<>();
        for (Snapshot snapshot : candidates(player, now)) {
            ECTeleport.Check safe = ECTeleport.checkSafe(player, level, snapshot.floor());
            if (!safe.ok() || safe.landing() == null || !landings.add(safe.landing())) {
                continue;
            }
            out.add(snapshot);
            if (out.size() >= MAX_CLAIM_PROBES) {
                break;
            }
        }
        return out;
    }

    private static void restore(ServerPlayer player, Snapshot snapshot) {
        player.setHealth(Math.max(1F, snapshot.health()));
        MobEffectInstance absorption = player.getEffect(MobEffects.ABSORPTION);
        if (absorption != null) {
            // 只补回这个效果本身给得起的量（每级 4 点），效果过了期照常消失，不会凭空多出一层吸收
            float cap = 4F * (absorption.getAmplifier() + 1);
            player.setAbsorptionAmount(Math.max(player.getAbsorptionAmount(), Math.min(snapshot.absorption(), cap)));
        }
        player.clearFire();
        player.fallDistance = 0F;
        player.setDeltaMovement(Vec3.ZERO);
        player.hurtMarked = true;
    }

    @SubscribeEvent
    public static void onRewindChangeDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        HISTORY.remove(event.getEntity());
    }

    @SubscribeEvent
    public static void onRewindLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        HISTORY.remove(event.getEntity());
    }

    @SubscribeEvent
    public static void onRewindServerStopped(ServerStoppedEvent event) {
        HISTORY.clear();
    }

    public static void injectForTest(Player player, Snapshot snapshot) {
        add(player, snapshot);
    }

    public static int historySizeForTest(Player player) {
        ArrayDeque<Snapshot> history = HISTORY.get(player);
        return history == null ? 0 : history.size();
    }

    public static void forgetForTest(Player player) {
        HISTORY.remove(player);
    }
}
