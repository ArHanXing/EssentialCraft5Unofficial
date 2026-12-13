package com.flameforge.essentialcraft5.entity.mob;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.corruption.PresenceClaimMemory;
import com.flameforge.essentialcraft5.entity.MRUPresenceEntity;
import com.flameforge.essentialcraft5.entity.MRUPresenceIndex;
import com.flameforge.essentialcraft5.registry.ECHoanna;
import com.flameforge.essentialcraft5.registry.ECMRUGolem;
import com.flameforge.essentialcraft5.util.ECProtection;
import com.flameforge.essentialcraft5.util.SpawnOrigin;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

// 海纳尔的遗迹按世界种子和原位算有没有守护：同一个种子同一座遗迹结果不变，也不动特征自己的随机数，遗迹长相不变；老存档里的遗迹不补。
// 落点也要触发的人能动：聚集体那一格能动不等于正上方几十格的地面也能动。
// addFreshEntity 返回 true 才记成已触发，被插件、FinalizeSpawn 取消或者站不下都保持等着触发，过 retry_ticks 再试。
// 找不到地方站时要说一句，不然埋在岩层里、海底的遗迹每 40 刻静默重试，走近的人会以为这座遗迹没有魔像。
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class MRUGolemTrigger {

    public static final int CHECK_INTERVAL = 40;
    public static final int BESIDE_RADIUS = 4;
    public static final int BESIDE_HEIGHT = 4;
    private static final int RETRY_LIMIT = 4096;

    public static final String MSG_AWAKENED = "message.essentialcraft5.mru_golem.awakened";
    public static final String MSG_AWAKENED_ABOVE = "message.essentialcraft5.mru_golem.awakened_above";
    public static final int ABOVE_HINT = 4;
    public static final String MSG_NO_ROOM = "message.essentialcraft5.mru_golem.no_room";
    public static final int NO_ROOM_NOTICE_TICKS = 200;
    public static final int MAX_LANDING_PROBES = 8;
    // 同 PresenceClaimMemory.REMEMBER_TICKS
    public static final int LANDING_REMEMBER_TICKS = PresenceClaimMemory.REMEMBER_TICKS;
    private static final int LANDING_LIMIT = 16384;

    private static final Map<UUID, Long> RETRY = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> NO_ROOM_NOTICE = new HashMap<>();
    private static final Map<LandingKey, Landing> LANDING = new HashMap<>();
    @Nullable
    private static Boolean testPeaceful;

    private MRUGolemTrigger() {
    }

    // 不能动特征的随机数，动了遗迹长相就变了
    public static MRUGolemGuardian ruinGuardian(WorldGenLevel level, BlockPos origin) {
        if (!ECHoanna.isHoanna(level.getLevel().dimension())) {
            return MRUGolemGuardian.pending(origin);
        }
        return hoannaGuarded(level.getSeed(), origin, ECMRUGolem.Config.values().trigger().hoannaChance())
                ? MRUGolemGuardian.pending(origin) : MRUGolemGuardian.NONE;
    }

    public static boolean hoannaGuarded(long seed, BlockPos origin, double chance) {
        if (chance <= 0D) {
            return false;
        }
        if (chance >= 1D) {
            return true;
        }
        long h = seed ^ (origin.asLong() * 0x9E3779B97F4A7C15L) ^ 0x4D52_5547_4F4C_454DL;
        h = (h ^ (h >>> 30)) * 0xBF58476D1CE4E5B9L;
        h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
        h ^= h >>> 31;
        return (h >>> 11) * 0x1.0p-53 < chance;
    }

    @SubscribeEvent
    public static void mruGolemPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) {
            return;
        }
        if ((player.tickCount + player.getId()) % CHECK_INTERVAL != 0) {
            return;
        }
        check(player);
    }

    @SubscribeEvent
    public static void mruGolemServerStopped(ServerStoppedEvent event) {
        RETRY.clear();
        NO_ROOM_NOTICE.clear();
        LANDING.clear();
        testPeaceful = null;
    }

    @SubscribeEvent
    public static void mruGolemLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!event.getEntity().level().isClientSide) {
            UUID player = event.getEntity().getUUID();
            LANDING.keySet().removeIf(key -> key.player().equals(player));
        }
    }

    public static List<MRUGolemEntity> check(ServerPlayer player) {
        List<MRUGolemEntity> spawned = new ArrayList<>();
        ECMRUGolem.Config.Trigger config = ECMRUGolem.Config.values().trigger();
        if (config.radius() <= 0 || !ECProtection.isRealPlayer(player) || !player.isAlive() || player.isSpectator() || player.isCreative()) {
            return spawned;
        }
        ServerLevel level = player.serverLevel();
        if (peaceful(level)) {
            return spawned;
        }
        for (MRUPresenceEntity presence : MRUPresenceIndex.within(level, player.position(), config.radius(), 0, false)) {
            if (!presence.getGuardian().pending() || checkDrift(presence)) {
                continue;
            }
            long now = level.getGameTime();
            Long next = RETRY.get(presence.getUUID());
            if (next != null && now < next) {
                continue;
            }
            if (PresenceClaimMemory.check(player, presence) != ECProtection.Verdict.ALLOW) {
                continue;
            }
            remember(RETRY, presence.getUUID(), now + config.retryTicks(), now);
            MRUGolemEntity golem = spawn(level, presence, player);
            if (golem != null) {
                RETRY.remove(presence.getUUID());
                NO_ROOM_NOTICE.remove(presence.getUUID());
                spawned.add(golem);
            }
        }
        return spawned;
    }

    public static boolean checkDrift(MRUPresenceEntity presence) {
        MRUGolemGuardian guardian = presence.getGuardian();
        BlockPos origin = guardian.origin();
        if (!guardian.pending() || origin == null) {
            return false;
        }
        int limit = ECMRUGolem.Config.values().trigger().abandonDistance();
        if (presence.blockPosition().distSqr(origin) > (double) limit * limit) {
            presence.setGuardian(guardian.with(MRUGolemGuardian.State.ABANDONED));
            RETRY.remove(presence.getUUID());
            return true;
        }
        return false;
    }

    @Nullable
    public static MRUGolemEntity spawn(ServerLevel level, MRUPresenceEntity presence, @Nullable ServerPlayer trigger) {
        EntityType<MRUGolemEntity> type = ECMRUGolem.MRU_GOLEM.get();
        LandingPermit permit = trigger == null ? null : new LandingPermit(level, trigger, presence);
        Spot spot = findSpot(level, presence.blockPosition(), type, permit == null ? pos -> true : permit);
        if (spot == null) {
            if (permit != null && !permit.unsettled()) {
                noRoom(level, presence, trigger);
            }
            return null;
        }
        Vec3 at = spot.at();
        MRUGolemEntity golem = type.create(level);
        if (golem == null) {
            return null;
        }
        float yaw = level.random.nextFloat() * 360F;
        if (trigger != null) {
            yaw = (float) (Mth.atan2(trigger.getZ() - at.z, trigger.getX() - at.x) * Mth.RAD_TO_DEG) - 90F;
        }
        golem.moveTo(at.x, at.y, at.z, yaw, 0F);
        golem.setYHeadRot(yaw);
        golem.guard(presence);
        SpawnOrigin.set(golem, SpawnOrigin.Origin.STRUCTURE);
        golem.applyConfiguredStats();
        ForgeEventFactory.onFinalizeSpawn(golem, level, level.getCurrentDifficultyAt(golem.blockPosition()), MobSpawnType.STRUCTURE, null, null);
        if (golem.isSpawnCancelled()) {
            return null;
        }
        golem.setPersistenceRequired();
        if (!level.addFreshEntity(golem)) {
            return null;
        }
        presence.setGuardian(presence.getGuardian().with(MRUGolemGuardian.State.SPAWNED));
        golem.refreshGuard();
        level.playSound(null, at.x, at.y + 1D, at.z, ECMRUGolem.SOUND_AWAKEN.get(), SoundSource.HOSTILE, 2F, 1F);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y + 1.3D, at.z, 40, 0.7D, 1D, 0.7D, 0.15D);
        if (trigger != null) {
            golem.bossRoster().add(trigger);
            trigger.displayClientMessage(awakenedMessage(trigger.blockPosition().getY(), golem.blockPosition().getY(), spot.overhead()), true);
        }
        return golem;
    }

    // 说高出几格是让他知道要回地面去打；在聚集体旁边找的站位不在地面上，只说醒了
    public static Component awakenedMessage(int triggerY, int golemY, boolean overhead) {
        int up = golemY - triggerY;
        Component line = overhead && up >= ABOVE_HINT ? Component.translatable(MSG_AWAKENED_ABOVE, up) : Component.translatable(MSG_AWAKENED);
        return line.copy().withStyle(ChatFormatting.AQUA);
    }

    private static void noRoom(ServerLevel level, MRUPresenceEntity presence, ServerPlayer trigger) {
        long now = level.getGameTime();
        Long next = NO_ROOM_NOTICE.get(presence.getUUID());
        if (next != null && now < next) {
            return;
        }
        remember(NO_ROOM_NOTICE, presence.getUUID(), now + NO_ROOM_NOTICE_TICKS, now);
        trigger.displayClientMessage(Component.translatable(MSG_NO_ROOM).withStyle(ChatFormatting.AQUA), true);
    }

    public record Spot(Vec3 at, boolean overhead) {
    }

    @Nullable
    public static Spot findSpot(ServerLevel level, BlockPos base, EntityType<?> type, Predicate<BlockPos> allowed) {
        int height = ECMRUGolem.Config.values().trigger().searchHeight();
        if (level.isLoaded(base)) {
            int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, base.getX(), base.getZ());
            int top = Math.min(base.getY() + height, level.getMaxBuildHeight() - 1);
            for (int y = Math.max(base.getY(), surface); y <= top; y++) {
                BlockPos pos = new BlockPos(base.getX(), y, base.getZ());
                if (standable(level, pos, type) && allowed.test(pos)) {
                    return new Spot(Vec3.atBottomCenterOf(pos), true);
                }
            }
        }
        List<BlockPos> beside = new ArrayList<>();
        for (int dx = -BESIDE_RADIUS; dx <= BESIDE_RADIUS; dx++) {
            for (int dz = -BESIDE_RADIUS; dz <= BESIDE_RADIUS; dz++) {
                if (dx * dx + dz * dz <= BESIDE_RADIUS * BESIDE_RADIUS) {
                    beside.add(new BlockPos(dx, 0, dz));
                }
            }
        }
        beside.sort((a, b) -> Integer.compare(a.getX() * a.getX() + a.getZ() * a.getZ(), b.getX() * b.getX() + b.getZ() * b.getZ()));
        for (BlockPos offset : beside) {
            for (int i = 0; i <= BESIDE_HEIGHT * 2; i++) {
                // 先贴着聚集体那一层找
                int dy = (i & 1) == 0 ? -(i >> 1) : (i + 1) >> 1;
                BlockPos pos = base.offset(offset.getX(), dy, offset.getZ());
                if (standable(level, pos, type) && allowed.test(pos)) {
                    return new Spot(Vec3.atBottomCenterOf(pos), false);
                }
            }
        }
        return null;
    }

    public static boolean standable(ServerLevel level, BlockPos pos, EntityType<?> type) {
        if (!level.isLoaded(pos) || !level.isLoaded(pos.above(2)) || !level.getWorldBorder().isWithinBounds(pos)
                || pos.getY() <= level.getMinBuildHeight() || pos.getY() + 3 >= level.getMaxBuildHeight()) {
            return false;
        }
        BlockPos below = pos.below();
        if (!level.getBlockState(below).isFaceSturdy(level, below, Direction.UP)) {
            return false;
        }
        AABB box = type.getDimensions().makeBoundingBox(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D);
        return level.noCollision(box) && !level.containsAnyLiquid(box);
    }

    private static boolean peaceful(ServerLevel level) {
        Boolean override = testPeaceful;
        return override != null ? override : level.getDifficulty() == Difficulty.PEACEFUL;
    }

    private static void remember(Map<UUID, Long> table, UUID presence, long next, long now) {
        if (table.size() >= RETRY_LIMIT) {
            table.values().removeIf(at -> at <= now);
            if (table.size() >= RETRY_LIMIT) {
                table.clear();
            }
        }
        table.put(presence, next);
    }

    public static void forgetRetry(UUID presence) {
        RETRY.remove(presence);
        NO_ROOM_NOTICE.remove(presence);
    }

    public static void forgetLanding(UUID presence) {
        LANDING.keySet().removeIf(key -> key.presence().equals(presence));
    }

    private record LandingKey(UUID player, UUID presence, long cell) {
    }

    private record Landing(boolean allowed, int until) {
    }

    // 聚集体那一格能动，不等于正上方几十格的地面也能动：有的领地默认只往地下伸几格，埋在别人房子底下的遗迹会把魔像放进人家院子。
    // 站不下时每 retry_ticks 就要重试，探测是真的破坏事件，领地、日志、挂机插件都看得到，结论要记着，不能每次重问。
    private static final class LandingPermit implements Predicate<BlockPos> {

        private final ServerLevel level;
        private final ServerPlayer player;
        private final MRUPresenceEntity presence;
        private int probes;
        private boolean unsettled;

        LandingPermit(ServerLevel level, ServerPlayer player, MRUPresenceEntity presence) {
            this.level = level;
            this.player = player;
            this.presence = presence;
        }

        @Override
        public boolean test(BlockPos pos) {
            int now = level.getServer().getTickCount();
            LandingKey key = new LandingKey(player.getUUID(), presence.getUUID(), pos.asLong());
            Landing known = LANDING.get(key);
            if (known != null && known.until() - now > 0) {
                return known.allowed();
            }
            if (probes >= MAX_LANDING_PROBES) {
                unsettled = true;
                return false;
            }
            probes++;
            ECProtection.Verdict verdict = ECProtection.check(player, level, pos, presence);
            if (verdict == ECProtection.Verdict.UNKNOWN) {
                unsettled = true;
                return false;
            }
            if (LANDING.size() >= LANDING_LIMIT) {
                LANDING.values().removeIf(entry -> entry.until() - now <= 0);
                if (LANDING.size() >= LANDING_LIMIT) {
                    LANDING.clear();
                }
            }
            boolean allowed = verdict == ECProtection.Verdict.ALLOW;
            LANDING.put(key, new Landing(allowed, now + LANDING_REMEMBER_TICKS));
            return allowed;
        }

        boolean unsettled() {
            return unsettled;
        }
    }

    public static void setTestPeaceful(@Nullable Boolean peaceful) {
        testPeaceful = peaceful;
    }
}
