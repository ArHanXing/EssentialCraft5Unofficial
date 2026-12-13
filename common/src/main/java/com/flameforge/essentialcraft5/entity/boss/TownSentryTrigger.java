package com.flameforge.essentialcraft5.entity.boss;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.entity.mob.MRUGolemTrigger;
import com.flameforge.essentialcraft5.registry.ECHoanna;
import com.flameforge.essentialcraft5.registry.ECTownSentry;
import com.flameforge.essentialcraft5.util.ECProtection;
import com.flameforge.essentialcraft5.util.SpawnOrigin;
import com.flameforge.essentialcraft5.worldgen.hoanna.town.HoannaTownPieces;
import com.flameforge.essentialcraft5.worldgen.hoanna.town.HoannaTownStructure;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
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
import java.util.function.Predicate;

// 读玩家所在区块的结构引用表找城镇，不用 StructureManager.getStructureWithPieceAt：后者按引用逐个 getChunk，可能同步加载区块。
// 老存档里更新前生成的城镇照样守，所以不给拼件加字段；只在触发的人能动的城里醒，别人圈起来的城不会被路人吵醒。
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class TownSentryTrigger {

    public static final int CHECK_INTERVAL = 40;
    // 城里的塔有二十几格高
    public static final int VERTICAL_REACH = 32;
    public static final int SPOT_RADIUS = 8;
    // 再远就是房顶、塔顶上了
    public static final int SPOT_HEIGHT = 6;
    public static final int MAX_LANDING_PROBES = 8;
    // 同 PresenceClaimMemory.REMEMBER_TICKS
    public static final int CLAIM_REMEMBER_TICKS = 6000;
    public static final int NO_ROOM_NOTICE_TICKS = 200;
    private static final int LIMIT = 16384;

    public static final String MSG_AWAKENED = "message.essentialcraft5.town_sentry.awakened";
    public static final String MSG_NO_ROOM = "message.essentialcraft5.town_sentry.no_room";

    private static final Map<TownGuardians.Town, Long> RETRY = new HashMap<>();
    private static final Map<TownGuardians.Town, Long> NO_ROOM_NOTICE = new HashMap<>();
    private static final Map<ClaimKey, Verdict> CLAIMS = new HashMap<>();
    private static final Map<LandingKey, Verdict> LANDING = new HashMap<>();
    @Nullable
    private static Boolean testPeaceful;

    private TownSentryTrigger() {
    }

    public record Found(TownGuardians.Town town, BlockPos origin) {
    }

    private record ClaimKey(UUID player, TownGuardians.Town town) {
    }

    private record LandingKey(UUID player, TownGuardians.Town town, long cell) {
    }

    private record Verdict(boolean allowed, int until) {
    }

    @SubscribeEvent
    public static void townSentryPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) {
            return;
        }
        if ((player.level().getGameTime() + player.getId()) % CHECK_INTERVAL != 0) {
            return;
        }
        check(player);
    }

    @SubscribeEvent
    public static void townSentryServerStopped(ServerStoppedEvent event) {
        RETRY.clear();
        NO_ROOM_NOTICE.clear();
        CLAIMS.clear();
        LANDING.clear();
        testPeaceful = null;
    }

    @SubscribeEvent
    public static void townSentryLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!event.getEntity().level().isClientSide) {
            forgetPlayer(event.getEntity().getUUID());
        }
    }

    public static List<TownSentryEntity> check(ServerPlayer player) {
        List<TownSentryEntity> spawned = new ArrayList<>();
        ECTownSentry.Config.Trigger config = ECTownSentry.Config.values().trigger();
        if (config.radius() <= 0 || !ECProtection.isRealPlayer(player) || !player.isAlive() || player.isSpectator() || player.isCreative()) {
            return spawned;
        }
        ServerLevel level = player.serverLevel();
        if (!ECHoanna.isHoanna(level) || peaceful(level)) {
            return spawned;
        }
        List<Found> towns = townsAt(level, player.blockPosition());
        if (towns.isEmpty()) {
            return spawned;
        }
        TownGuardians guardians = TownGuardians.get(level.getServer());
        long now = level.getGameTime();
        for (Found found : towns) {
            if (!near(player.position(), found.origin(), config.radius()) || guardians.state(found.town()) != null) {
                continue;
            }
            Long next = RETRY.get(found.town());
            if (next != null && now < next) {
                continue;
            }
            if (claim(player, level, found) != ECProtection.Verdict.ALLOW) {
                continue;
            }
            remember(RETRY, found.town(), now + config.retryTicks(), now);
            TownSentryEntity sentry = spawn(level, found, player);
            if (sentry != null) {
                RETRY.remove(found.town());
                NO_ROOM_NOTICE.remove(found.town());
                spawned.add(sentry);
            }
        }
        return spawned;
    }

    public static boolean near(Vec3 pos, BlockPos origin, double radius) {
        double dx = pos.x - (origin.getX() + 0.5D);
        double dz = pos.z - (origin.getZ() + 0.5D);
        return dx * dx + dz * dz <= radius * radius && Math.abs(pos.y - origin.getY()) <= VERTICAL_REACH;
    }

    public static List<Found> townsAt(ServerLevel level, BlockPos pos) {
        LevelChunk chunk = level.getChunkSource().getChunkNow(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()));
        if (chunk == null) {
            return List.of();
        }
        List<Found> out = new ArrayList<>(1);
        for (Map.Entry<Structure, LongSet> entry : chunk.getAllReferences().entrySet()) {
            if (!(entry.getKey() instanceof HoannaTownStructure) || entry.getValue().isEmpty()) {
                continue;
            }
            for (long ref : entry.getValue()) {
                ChunkPos startChunk = new ChunkPos(ref);
                LevelChunk owner = level.getChunkSource().getChunkNow(startChunk.x, startChunk.z);
                if (owner == null) {
                    continue;
                }
                StructureStart start = owner.getStartForStructure(entry.getKey());
                BlockPos origin = start == null || !start.isValid() ? null : origin(start);
                if (origin != null) {
                    out.add(new Found(new TownGuardians.Town(level.dimension(), ref), origin));
                }
            }
        }
        return out;
    }

    // 没记 groundY 的取包围盒底 + 3：包围盒是起点地面 ±3
    @Nullable
    public static BlockPos origin(StructureStart start) {
        List<StructurePiece> pieces = start.getPieces();
        if (pieces.isEmpty()) {
            return null;
        }
        StructurePiece pick = pieces.get(0);
        for (StructurePiece piece : pieces) {
            if (piece instanceof HoannaTownPieces.Start) {
                pick = piece;
                break;
            }
        }
        BoundingBox box = pick.getBoundingBox();
        BlockPos center = box.getCenter();
        int y = pick instanceof HoannaTownPieces.Start town && town.hasGround() ? town.groundY() : box.minY() + HoannaTownStructure.ROAD_HALF_HEIGHT;
        return new BlockPos(center.getX(), y, center.getZ());
    }

    private static ECProtection.Verdict claim(ServerPlayer player, ServerLevel level, Found found) {
        int now = level.getServer().getTickCount();
        ClaimKey key = new ClaimKey(player.getUUID(), found.town());
        Verdict known = CLAIMS.get(key);
        if (known != null && known.until() - now > 0) {
            return known.allowed() ? ECProtection.Verdict.ALLOW : ECProtection.Verdict.DENY;
        }
        ECProtection.Verdict verdict = ECProtection.check(player, level, found.origin(), found.town());
        if (verdict != ECProtection.Verdict.UNKNOWN) {
            trim(CLAIMS, now);
            CLAIMS.put(key, new Verdict(verdict == ECProtection.Verdict.ALLOW, now + CLAIM_REMEMBER_TICKS));
        }
        return verdict;
    }

    @Nullable
    public static TownSentryEntity spawn(ServerLevel level, Found found, @Nullable ServerPlayer trigger) {
        EntityType<TownSentryEntity> type = ECTownSentry.TOWN_SENTRY.get();
        LandingPermit permit = trigger == null ? null : new LandingPermit(level, trigger, found.town());
        BlockPos spot = findSpot(level, found.origin(), type, permit == null ? pos -> true : permit);
        if (spot == null) {
            if (permit != null && trigger != null && !permit.unsettled()) {
                noRoom(level, found.town(), trigger);
            }
            return null;
        }
        TownSentryEntity sentry = type.create(level);
        if (sentry == null) {
            return null;
        }
        Vec3 at = Vec3.atBottomCenterOf(spot);
        float yaw = level.random.nextFloat() * 360F;
        if (trigger != null) {
            yaw = (float) (Mth.atan2(trigger.getZ() - at.z, trigger.getX() - at.x) * Mth.RAD_TO_DEG) - 90F;
        }
        sentry.moveTo(at.x, at.y, at.z, yaw, 0F);
        sentry.setYHeadRot(yaw);
        sentry.setYBodyRot(yaw);
        sentry.guardTown(found.town());
        SpawnOrigin.set(sentry, SpawnOrigin.Origin.STRUCTURE);
        sentry.applyConfiguredStats();
        ForgeEventFactory.onFinalizeSpawn(sentry, level, level.getCurrentDifficultyAt(sentry.blockPosition()), MobSpawnType.STRUCTURE, null, null);
        if (sentry.isSpawnCancelled()) {
            return null;
        }
        sentry.setPersistenceRequired();
        if (!level.addFreshEntity(sentry)) {
            return null;
        }
        TownGuardians.get(level.getServer()).set(found.town(), TownGuardians.State.SPAWNED);
        level.playSound(null, at.x, at.y + 1.5D, at.z, ECTownSentry.SOUND_AWAKEN.get(), SoundSource.HOSTILE, 2.5F, 1F);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y + 1.5D, at.z, 30, 0.8D, 1.2D, 0.8D, 0.02D);
        if (trigger != null) {
            sentry.bossRoster().add(trigger);
            trigger.displayClientMessage(Component.translatable(MSG_AWAKENED).withStyle(ChatFormatting.GOLD), true);
        }
        return sentry;
    }

    @Nullable
    public static BlockPos findSpot(ServerLevel level, BlockPos origin, EntityType<?> type, Predicate<BlockPos> allowed) {
        List<int[]> columns = new ArrayList<>();
        for (int dx = -SPOT_RADIUS; dx <= SPOT_RADIUS; dx++) {
            for (int dz = -SPOT_RADIUS; dz <= SPOT_RADIUS; dz++) {
                if (dx * dx + dz * dz <= SPOT_RADIUS * SPOT_RADIUS) {
                    columns.add(new int[]{dx, dz});
                }
            }
        }
        columns.sort((a, b) -> Integer.compare(a[0] * a[0] + a[1] * a[1], b[0] * b[0] + b[1] * b[1]));
        for (int[] column : columns) {
            int x = origin.getX() + column[0];
            int z = origin.getZ() + column[1];
            if (!level.hasChunk(SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(z))) {
                continue;
            }
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            if (Math.abs(y - origin.getY()) > SPOT_HEIGHT) {
                continue;
            }
            BlockPos pos = new BlockPos(x, y, z);
            if (MRUGolemTrigger.standable(level, pos, type) && allowed.test(pos)) {
                return pos;
            }
        }
        return null;
    }

    private static void noRoom(ServerLevel level, TownGuardians.Town town, ServerPlayer trigger) {
        long now = level.getGameTime();
        Long next = NO_ROOM_NOTICE.get(town);
        if (next != null && now < next) {
            return;
        }
        remember(NO_ROOM_NOTICE, town, now + NO_ROOM_NOTICE_TICKS, now);
        trigger.displayClientMessage(Component.translatable(MSG_NO_ROOM).withStyle(ChatFormatting.GOLD), true);
    }

    private static boolean peaceful(ServerLevel level) {
        Boolean override = testPeaceful;
        return override != null ? override : level.getDifficulty() == Difficulty.PEACEFUL;
    }

    private static void remember(Map<TownGuardians.Town, Long> table, TownGuardians.Town town, long next, long now) {
        if (table.size() >= LIMIT) {
            table.values().removeIf(at -> at <= now);
            if (table.size() >= LIMIT) {
                table.clear();
            }
        }
        table.put(town, next);
    }

    private static <K> void trim(Map<K, Verdict> table, int now) {
        if (table.size() >= LIMIT) {
            table.values().removeIf(entry -> entry.until() - now <= 0);
            if (table.size() >= LIMIT) {
                table.clear();
            }
        }
    }

    public static void forgetPlayer(UUID player) {
        CLAIMS.keySet().removeIf(key -> key.player().equals(player));
        LANDING.keySet().removeIf(key -> key.player().equals(player));
    }

    public static void forgetTown(TownGuardians.Town town) {
        RETRY.remove(town);
        NO_ROOM_NOTICE.remove(town);
        CLAIMS.keySet().removeIf(key -> key.town().equals(town));
        LANDING.keySet().removeIf(key -> key.town().equals(town));
    }

    public static void setTestPeaceful(@Nullable Boolean peaceful) {
        testPeaceful = peaceful;
    }

    // 起点能动不等于旁边几格也能动（城里有人圈了一栋房子），守望者不散去，会一直守着打回家的主人。
    // 探测是真的破坏事件，领地、日志、挂机插件都看得到，结论要记着，不能每次重问。
    private static final class LandingPermit implements Predicate<BlockPos> {

        private final ServerLevel level;
        private final ServerPlayer player;
        private final TownGuardians.Town town;
        private int probes;
        private boolean unsettled;

        LandingPermit(ServerLevel level, ServerPlayer player, TownGuardians.Town town) {
            this.level = level;
            this.player = player;
            this.town = town;
        }

        @Override
        public boolean test(BlockPos pos) {
            int now = level.getServer().getTickCount();
            LandingKey key = new LandingKey(player.getUUID(), town, pos.asLong());
            Verdict known = LANDING.get(key);
            if (known != null && known.until() - now > 0) {
                return known.allowed();
            }
            if (probes >= MAX_LANDING_PROBES) {
                unsettled = true;
                return false;
            }
            probes++;
            ECProtection.Verdict verdict = ECProtection.check(player, level, pos, town);
            if (verdict == ECProtection.Verdict.UNKNOWN) {
                unsettled = true;
                return false;
            }
            trim(LANDING, now);
            boolean allowed = verdict == ECProtection.Verdict.ALLOW;
            LANDING.put(key, new Verdict(allowed, now + CLAIM_REMEMBER_TICKS));
            return allowed;
        }

        boolean unsettled() {
            return unsettled;
        }
    }
}
