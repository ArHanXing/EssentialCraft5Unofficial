package com.flameforge.essentialcraft5.entity;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.item.WindHornItem;
import com.flameforge.essentialcraft5.registry.ECWindMage;
import com.flameforge.essentialcraft5.util.DeathLootEvents;
import com.flameforge.essentialcraft5.util.ECLevels;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import net.minecraftforge.event.entity.living.LivingExperienceDropEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

// 法师赶来那一刻只再看能不能站、不再探测：这几秒里领地不会变，再探测只会让日志插件多记几条
// 赶来途中召唤者下线在 PlayerLoggedOutEvent 里退号角：原版先发这个事件再存盘，这时放进背包的会被存下来，下线取消刷不出东西
// 致命一击没有来源实体时看召唤者是不是在 SELF_KILL_WINDOW 刻内最后打过它：火焰附加、火矢、打下悬崖都算他自己的
// 不会被原版的远距离规则清掉（setPersistenceRequired），收场只听这里
public final class WindMageSummons {

    // 每个都是一次以召唤者身份的破坏事件
    public static final int MAX_PROBES = 16;
    public static final int MAX_ATTEMPTS = 48;
    public static final int MAX_HEIGHT_DIFF = 12;
    // 同原版击杀归属 lastHurtByPlayerTime 的 100 刻
    public static final int SELF_KILL_WINDOW = 100;
    // 比碰撞箱 1.8 高一点，头顶不贴着方块
    private static final float SPACE_WIDTH = 0.6F;
    private static final float SPACE_HEIGHT = 1.95F;

    // 各个世界的法师都往这里登记；一批里的法师都在召唤者那一个世界
    private static final Map<UUID, Batch> BATCHES = new ConcurrentHashMap<>();
    // 死亡事件和掉落事件在同一次 die() 里，tick 结束清空；每只生物掉经验时都来查
    private static final Set<LivingEntity> SUPPRESSED = ConcurrentHashMap.newKeySet();

    private WindMageSummons() {
    }

    public record Plan(ResourceKey<Level> dimension, List<BlockPos> points) {
    }

    private static final class Batch {
        final UUID summoner;
        long due;
        @Nullable
        Plan plan;
        final Set<UUID> mages = new HashSet<>();
        long lastHit;
        boolean announcedGone;

        Batch(UUID summoner, long now) {
            this.summoner = summoner;
            this.lastHit = now;
            this.due = -1L;
        }
    }

    public static List<BlockPos> candidates(ServerPlayer summoner) {
        ServerLevel level = summoner.serverLevel();
        RandomSource random = summoner.getRandom();
        int min = WindHornItem.Config.summonMin();
        int max = WindHornItem.Config.summonMax();
        List<BlockPos> points = new ArrayList<>(MAX_ATTEMPTS);
        for (int i = 0; i < MAX_ATTEMPTS; i++) {
            double angle = random.nextDouble() * Math.PI * 2D;
            double distance = min + random.nextDouble() * (max - min);
            int x = Mth.floor(summoner.getX() + Math.cos(angle) * distance);
            int z = Mth.floor(summoner.getZ() + Math.sin(angle) * distance);
            if (!level.hasChunkAt(new BlockPos(x, summoner.getBlockY(), z))) {
                continue;
            }
            points.add(new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), z));
        }
        return points;
    }

    @Nullable
    public static Plan plan(ServerPlayer summoner, List<BlockPos> candidates) {
        ServerLevel level = summoner.serverLevel();
        int want = 1 + WindHornItem.Config.escorts();
        List<BlockPos> chosen = new ArrayList<>(want);
        int probes = 0;
        for (BlockPos pos : candidates) {
            if (chosen.size() >= want || probes >= MAX_PROBES) {
                break;
            }
            if (Math.abs(pos.getY() - summoner.getBlockY()) > MAX_HEIGHT_DIFF || !standable(level, pos) || chosen.contains(pos)) {
                continue;
            }
            probes++;
            if (ECProtection.check(summoner, level, pos, summoner).allowed()) {
                chosen.add(pos.immutable());
            }
        }
        return chosen.isEmpty() ? null : new Plan(level.dimension(), List.copyOf(chosen));
    }

    public static boolean standable(ServerLevel level, BlockPos pos) {
        // 头顶露天按高度图判：刚放下的方块立刻算数，按天空光照判要等光照引擎
        if (!ECLevels.isFullyLoaded(level, pos) || !level.getFluidState(pos).isEmpty()
                || pos.getY() < level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ())) {
            return false;
        }
        BlockPos below = pos.below();
        BlockState ground = level.getBlockState(below);
        if (!ground.isValidSpawn(level, below, ECWindMage.WIND_MAGE.get())) {
            return false;
        }
        double half = SPACE_WIDTH / 2D;
        AABB space = new AABB(pos.getX() + 0.5D - half, pos.getY(), pos.getZ() + 0.5D - half,
                pos.getX() + 0.5D + half, pos.getY() + SPACE_HEIGHT, pos.getZ() + 0.5D + half);
        return level.noCollision(space);
    }

    public static boolean hasBatch(UUID summoner) {
        return BATCHES.containsKey(summoner);
    }

    public static void schedule(ServerPlayer summoner, Plan plan, long due) {
        Batch batch = new Batch(summoner.getUUID(), summoner.level().getGameTime());
        batch.plan = plan;
        batch.due = due;
        BATCHES.put(summoner.getUUID(), batch);
    }

    public static List<WindMageEntity> spawn(ServerPlayer summoner, Plan plan) {
        ServerLevel level = summoner.serverLevel();
        List<BlockPos> free = new ArrayList<>(plan.points().size());
        for (BlockPos pos : plan.points()) {
            if (standable(level, pos)) {
                free.add(pos);
            }
        }
        if (free.isEmpty() || !level.dimension().equals(plan.dimension())) {
            return List.of();
        }
        List<WindMageEntity> mages = new ArrayList<>();
        int count = 1 + WindHornItem.Config.escorts();
        RandomSource random = summoner.getRandom();
        for (int i = 0; i < count; i++) {
            BlockPos pos = free.get(i % free.size());
            int type = i == 0 ? WindMageEntity.ARCHMAGE : random.nextInt(WindMageEntity.ARCHMAGE);
            WindMageEntity mage = create(level, pos, type, summoner);
            if (mage != null) {
                mages.add(mage);
            } else if (i == 0) {
                return List.of();
            }
        }
        Batch batch = BATCHES.computeIfAbsent(summoner.getUUID(), id -> new Batch(id, level.getGameTime()));
        batch.due = -1L;
        batch.plan = null;
        batch.lastHit = level.getGameTime();
        for (WindMageEntity mage : mages) {
            batch.mages.add(mage.getUUID());
        }
        level.playSound(null, summoner.getX(), summoner.getY(), summoner.getZ(), SoundEvents.PHANTOM_FLAP, SoundSource.HOSTILE, 1.5F, 0.6F);
        summoner.sendSystemMessage(Component.translatable("message.essentialcraft5.wind_horn.arrived")
                .withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.ITALIC));
        return mages;
    }

    @Nullable
    private static WindMageEntity create(ServerLevel level, BlockPos pos, int type, ServerPlayer summoner) {
        WindMageEntity mage = ECWindMage.WIND_MAGE.get().create(level);
        if (mage == null) {
            return null;
        }
        mage.moveTo(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, level.random.nextFloat() * 360F, 0F);
        ForgeEventFactory.onFinalizeSpawn(mage, level, level.getCurrentDifficultyAt(pos), MobSpawnType.MOB_SUMMONED, null, null);
        if (mage.isSpawnCancelled()) {
            return null;
        }
        mage.setMageType(type);
        mage.setSummonedBy(summoner.getUUID());
        mage.setPersistenceRequired();
        if (!level.addFreshEntity(mage)) {
            return null;
        }
        mage.setTarget(summoner);
        level.sendParticles(ParticleTypes.CLOUD, pos.getX() + 0.5D, pos.getY() + 1D, pos.getZ() + 0.5D, 24, 0.5D, 0.8D, 0.5D, 0.05D);
        return mage;
    }

    public static void tickPending(MinecraftServer server) {
        if (BATCHES.isEmpty()) {
            return;
        }
        long now = server.overworld().getGameTime();
        List<Batch> due = null;
        for (Batch batch : BATCHES.values()) {
            if (batch.due >= 0L && now >= batch.due) {
                if (due == null) {
                    due = new ArrayList<>(2);
                }
                due.add(batch);
            }
        }
        if (due == null) {
            return;
        }
        for (Batch batch : due) {
            BATCHES.remove(batch.summoner);
            ServerPlayer summoner = ECProtection.onlinePlayer(server, batch.summoner);
            Plan plan = batch.plan;
            if (summoner == null) {
                continue;
            }
            // 这几秒里召唤者死了又重生、被传走了：生成出来也会立刻随风散去，不如把号角还他
            int leash = WindHornItem.Config.leashRange();
            if (plan == null || !summoner.isAlive() || !summoner.level().dimension().equals(plan.dimension())
                    || summoner.distanceToSqr(plan.points().get(0).getCenter()) > (double) leash * leash
                    || spawn(summoner, plan).isEmpty()) {
                WindHornItem.refund(summoner);
            }
        }
    }

    public static void track(WindMageEntity mage) {
        UUID summoner = mage.getSummonedBy();
        if (summoner == null || mage.level().isClientSide) {
            return;
        }
        Batch batch = BATCHES.computeIfAbsent(summoner, id -> new Batch(id, mage.level().getGameTime()));
        batch.mages.add(mage.getUUID());
    }

    public static void forget(WindMageEntity mage) {
        UUID summoner = mage.getSummonedBy();
        if (summoner == null) {
            return;
        }
        Batch batch = BATCHES.get(summoner);
        if (batch != null && batch.due < 0L) {
            batch.mages.remove(mage.getUUID());
            if (batch.mages.isEmpty()) {
                BATCHES.remove(summoner, batch);
            }
        }
    }

    public static boolean checkMage(WindMageEntity mage) {
        UUID id = mage.getSummonedBy();
        if (id == null || mage.isRemoved() || !(mage.level() instanceof ServerLevel level)) {
            return false;
        }
        ServerPlayer summoner = ECProtection.onlinePlayer(level.getServer(), id);
        Batch batch = BATCHES.get(id);
        if (batch == null) {
            track(mage);
            batch = BATCHES.get(id);
        }
        int leash = WindHornItem.Config.leashRange();
        boolean gone = summoner == null || !summoner.isAlive() || summoner.level() != level
                || summoner.distanceToSqr(mage) > (double) leash * leash
                || batch != null && level.getGameTime() - batch.lastHit > WindHornItem.Config.despawnTicks();
        if (!gone) {
            return false;
        }
        vanish(mage, level);
        if (summoner != null && batch != null && !batch.announcedGone) {
            batch.announcedGone = true;
            summoner.displayClientMessage(Component.translatable("message.essentialcraft5.wind_horn.gone").withStyle(ChatFormatting.DARK_AQUA), true);
        }
        return true;
    }

    private static void vanish(WindMageEntity mage, ServerLevel level) {
        level.sendParticles(ParticleTypes.CLOUD, mage.getX(), mage.getY() + 1D, mage.getZ(), 20, 0.4D, 0.8D, 0.4D, 0.08D);
        level.playSound(null, mage.getX(), mage.getY(), mage.getZ(), SoundEvents.PHANTOM_FLAP, SoundSource.HOSTILE, 1F, 1.4F);
        mage.discard();
    }

    @Nullable
    private static UUID summonerOf(@Nullable Entity entity) {
        return entity instanceof WindMageEntity mage ? mage.getSummonedBy() : null;
    }

    // 死亡事件、掉落事件都在 die() 里，这时 lastHurtByMob 还没被清掉
    public static boolean killedBySummoner(LivingEntity victim, DamageSource source) {
        UUID summoner = summonerOf(victim);
        if (summoner == null) {
            return true;
        }
        Entity killer = source.getEntity();
        if (killer != null) {
            return summoner.equals(killer.getUUID());
        }
        LivingEntity last = victim.getLastHurtByMob();
        return last != null && summoner.equals(last.getUUID())
                && victim.tickCount - victim.getLastHurtByMobTimestamp() <= SELF_KILL_WINDOW;
    }

    // 类名带模块前缀：同包里撞名的监听会静默失效
    @Mod.EventBusSubscriber(modid = EssentialCraft5.MODID)
    public static final class WindMageSummonEvents {

        private WindMageSummonEvents() {
        }

        @SubscribeEvent
        public static void windSummonTick(TickEvent.ServerTickEvent event) {
            if (event.phase != TickEvent.Phase.END) {
                return;
            }
            tickPending(event.getServer());
            if (!SUPPRESSED.isEmpty()) {
                SUPPRESSED.clear();
            }
        }

        @SubscribeEvent
        public static void windSummonTarget(LivingChangeTargetEvent event) {
            UUID summoner = summonerOf(event.getEntity());
            LivingEntity target = event.getNewTarget();
            if (summoner != null && target != null && !summoner.equals(target.getUUID())) {
                event.setCanceled(true);
            }
        }

        // HIGHEST：在别的模组、混合端插件之前
        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public static void windSummonAttack(LivingAttackEvent event) {
            UUID summoner = summonerOf(event.getSource().getEntity());
            if (summoner != null && !summoner.equals(event.getEntity().getUUID())) {
                event.setCanceled(true);
            }
        }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public static void windSummonHit(LivingDamageEvent event) {
            UUID summoner = summonerOf(event.getEntity());
            if (summoner != null && event.getAmount() > 0F) {
                Batch batch = BATCHES.get(summoner);
                if (batch != null) {
                    batch.lastHit = event.getEntity().level().getGameTime();
                }
            }
        }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public static void windSummonDeath(LivingDeathEvent event) {
            LivingEntity victim = event.getEntity();
            if (!victim.level().isClientSide && !killedBySummoner(victim, event.getSource())) {
                SUPPRESSED.add(victim);
            }
        }

        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public static void windSummonExperience(LivingExperienceDropEvent event) {
            if (SUPPRESSED.contains(event.getEntity())) {
                event.setCanceled(true);
            }
        }

        // 掉落表删两遍：HIGHEST 先删，LOWEST 再清别的模组中途加的
        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public static void windSummonDrops(LivingDropsEvent event) {
            strip(event);
        }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public static void windSummonDropsLate(LivingDropsEvent event) {
            strip(event);
        }

        private static void strip(LivingDropsEvent event) {
            LivingEntity victim = event.getEntity();
            if (victim.level().isClientSide) {
                return;
            }
            if (SUPPRESSED.contains(victim) || !killedBySummoner(victim, event.getSource())) {
                DeathLootEvents.keepGuaranteedEquipment(victim, event.getDrops());
            }
        }

        @SubscribeEvent
        public static void windSummonLogout(PlayerEvent.PlayerLoggedOutEvent event) {
            if (!(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer) {
                return;
            }
            Batch batch = BATCHES.get(player.getUUID());
            if (batch != null && batch.due >= 0L) {
                BATCHES.remove(player.getUUID());
                WindHornItem.refund(player);
            }
        }

        @SubscribeEvent
        public static void windSummonServerStopped(ServerStoppedEvent event) {
            BATCHES.clear();
            SUPPRESSED.clear();
        }
    }

    public static int batchSize(UUID summoner) {
        Batch batch = BATCHES.get(summoner);
        return batch == null ? -1 : batch.mages.size();
    }

    public static List<WindMageEntity> spawnPending(ServerPlayer summoner) {
        Batch batch = BATCHES.get(summoner.getUUID());
        if (batch == null || batch.due < 0L || batch.plan == null) {
            return List.of();
        }
        Plan plan = batch.plan;
        BATCHES.remove(summoner.getUUID());
        return spawn(summoner, plan);
    }

    public static void clear(UUID summoner) {
        BATCHES.remove(summoner);
    }
}
