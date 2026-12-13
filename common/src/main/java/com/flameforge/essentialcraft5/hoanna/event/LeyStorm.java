package com.flameforge.essentialcraft5.hoanna.event;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.advancement.ECAdvancements;
import com.flameforge.essentialcraft5.entity.LeyStarfallEntity;
import com.flameforge.essentialcraft5.hoanna.HoannaHazards;
import com.flameforge.essentialcraft5.hoanna.HoannaHazardsConfig;
import com.flameforge.essentialcraft5.hoanna.HoannaTide;
import com.flameforge.essentialcraft5.hoanna.Radiation;
import com.flameforge.essentialcraft5.registry.ECHoanna;
import com.flameforge.essentialcraft5.registry.ECHoannaMaterials;
import com.flameforge.essentialcraft5.registry.ECHoannaStorm;
import com.flameforge.essentialcraft5.util.ECItemEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.LogicalSide;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

// 只在大潮夜黄昏、海纳尔里连续有人时单独掷一次，口径同日阵的黎明；不在 rollable() 里。八天三个大潮夜 × 0.3，平均每游戏日约 11%。
// 落晶只落在已加载、能 tick 实体的列上，不加载区块；名额按 UUID 计数表，实体进出世界时登记，不做实体查询。
// 过期的不占名额：落晶停刻时自己删不掉。下落只是客户端的画法，服务端一生成就在悬停高度。
// 惩罚只加剂量、不造成伤害：不带攻击者的伤害要避开。
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class LeyStorm {

    public static final int DUSK = HoannaEvents.SUN_ARRAY_DUSK;
    public static final float STARFALL_CHANCE = 0.6F;
    public static final int STARFALL_MIN_DISTANCE = 12;
    public static final int STARFALL_MAX_DISTANCE = 40;
    public static final int STARFALL_DROP_HEIGHT = 12;
    public static final float RADIATION_FLOOR = 0.5F;
    public static final int CRYSTALS_FULL_MOON = 2;
    public static final int CRYSTALS = 1;
    public static final ResourceLocation GUIDE_STARFALL = EssentialCraft5.id("guide/hoanna_explore/starfall");

    private static final Map<UUID, Map<UUID, Long>> OWNED = new ConcurrentHashMap<>();
    @Nullable
    private static volatile Float testStarfallChance;
    // 测试结构只有自己的区块能 tick 实体
    private static volatile int testMinDistance = -1;
    private static volatile int testMaxDistance = -1;

    private LeyStorm() {
    }

    public static long duskIndex(long dayTime) {
        return Math.floorDiv(dayTime - DUSK, HoannaEvents.DAY_TICKS);
    }

    public static long nextDawn(long dayTime) {
        return (Math.floorDiv(dayTime, HoannaEvents.DAY_TICKS) + 1L) * HoannaEvents.DAY_TICKS;
    }

    public static int ticksToDawn(long dayTime) {
        return (int) (nextDawn(dayTime) - dayTime);
    }

    // 不掷时不用随机数
    public static HoannaEvent rollDusk(RandomSource random, double multiplier, boolean springTide, boolean enabled, double chance) {
        double p = chance * multiplier;
        if (!springTide || !enabled || !(p > 0D)) {
            return HoannaEvent.NONE;
        }
        return random.nextFloat() < p ? HoannaEvent.LEY_STORM : HoannaEvent.NONE;
    }

    public static int owned(UUID owner) {
        Map<UUID, Long> mine = OWNED.get(owner);
        return mine == null ? 0 : mine.size();
    }

    // 过期的顺手摘掉：落晶停刻（区块不 tick 实体、混合端的实体激活距离）时自己删不掉，不能让它占着名额
    public static int owned(UUID owner, long now) {
        Map<UUID, Long> mine = OWNED.get(owner);
        if (mine == null) {
            return 0;
        }
        mine.values().removeIf(expireAt -> now >= expireAt);
        if (mine.isEmpty()) {
            OWNED.remove(owner);
            return 0;
        }
        return mine.size();
    }

    public static void track(UUID owner, UUID starfall, long expireAt) {
        OWNED.computeIfAbsent(owner, id -> new HashMap<>()).put(starfall, expireAt);
    }

    public static void untrack(UUID owner, UUID starfall) {
        Map<UUID, Long> mine = OWNED.get(owner);
        if (mine != null) {
            mine.remove(starfall);
            if (mine.isEmpty()) {
                OWNED.remove(owner);
            }
        }
    }

    public static boolean canReceiveStarfall(ServerPlayer player) {
        if (player instanceof FakePlayer || !player.isAlive() || player.isCreative() || player.isSpectator()) {
            return false;
        }
        ServerLevel level = player.serverLevel();
        return HoannaEvents.isActive(level, HoannaEvent.LEY_STORM) && HoannaHazards.exposedToSky(level, player);
    }

    // 随机数用量：先一次 nextFloat，掷中再两次 nextDouble（方向、距离）
    @Nullable
    public static LeyStarfallEntity trySpawnStarfall(ServerPlayer player, RandomSource random) {
        if (!canReceiveStarfall(player)) {
            return null;
        }
        int cap = HoannaHazardsConfig.starfallPerPlayer();
        if (cap <= 0 || owned(player.getUUID(), LeyStarfallEntity.now(player.serverLevel())) >= cap) {
            return null;
        }
        Float forced = testStarfallChance;
        if (random.nextFloat() >= (forced != null ? forced : STARFALL_CHANCE)) {
            return null;
        }
        double angle = random.nextDouble() * Math.PI * 2D;
        int min = testMinDistance;
        int max = testMaxDistance;
        if (min < 0 || max < min) {
            min = STARFALL_MIN_DISTANCE;
            max = STARFALL_MAX_DISTANCE;
        }
        double distance = min + random.nextDouble() * (max - min);
        int x = Mth.floor(player.getX() + Math.cos(angle) * distance);
        int z = Mth.floor(player.getZ() + Math.sin(angle) * distance);
        ServerLevel level = player.serverLevel();
        BlockPos column = new BlockPos(x, player.getBlockY(), z);
        // 先问区块在不在、能不能 tick 实体，再读高度图：读一个没加载的区块会把它加载出来
        if (!level.hasChunkAt(column) || !level.isPositionEntityTicking(column)) {
            return null;
        }
        int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
        if (ground <= level.getMinBuildHeight() || !level.getFluidState(new BlockPos(x, ground - 1, z)).isEmpty()) {
            return null;
        }
        double hover = ground + LeyStarfallEntity.HOVER;
        double start = Math.min(ground + (double) STARFALL_DROP_HEIGHT, level.getMaxBuildHeight() - 1D);
        LeyStarfallEntity starfall = new LeyStarfallEntity(level, x + 0.5D, Math.max(start, hover), z + 0.5D, hover, player.getUUID());
        if (!level.addFreshEntity(starfall)) {
            return null;
        }
        level.playSound(null, starfall.getX(), starfall.getY(), starfall.getZ(), ECHoannaStorm.STARFALL_SPAWN.get(), SoundSource.AMBIENT, 1F, 1F);
        return starfall;
    }

    public static int crystalsFor(@Nullable Level level) {
        return HoannaTide.value(level) >= 1F ? CRYSTALS_FULL_MOON : CRYSTALS;
    }

    // 先移除落晶再给东西：同一刻两个人碰到只给一份。还没落地、已经过期的不收
    public static boolean collect(LeyStarfallEntity starfall, ServerPlayer player) {
        if (starfall.isRemoved() || player instanceof FakePlayer || player.isSpectator() || !player.isAlive()) {
            return false;
        }
        if (starfall.expired()) {
            starfall.discard();
            return false;
        }
        if (!starfall.landed()) {
            return false;
        }
        int count = crystalsFor(player.level());
        starfall.discard();
        ECItemEntities.giveOrDrop(player, new ItemStack(ECHoannaMaterials.LEY_CRYSTAL.get(), count));
        player.level().playSound(null, starfall.getX(), starfall.getY(), starfall.getZ(), ECHoannaStorm.STARFALL_COLLECT.get(),
                SoundSource.PLAYERS, 0.8F, 1F);
        ECAdvancements.awardIfPresent(player, GUIDE_STARFALL);
        return true;
    }

    public static int exposure(ServerPlayer player, ServerLevel level) {
        int base = HoannaHazardsConfig.leyStormRadiation();
        if (base <= 0 || player instanceof FakePlayer || !player.isAlive() || player.isCreative() || player.isSpectator()
                || !HoannaHazards.exposedToSky(level, player)) {
            return 0;
        }
        int before = Radiation.get(player);
        return Radiation.addFloored(player, base, RADIATION_FLOOR) - before;
    }

    @SubscribeEvent
    public static void onLeyStormPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.side != LogicalSide.SERVER || !(event.player instanceof ServerPlayer player)
                || player instanceof FakePlayer) {
            return;
        }
        if (player.tickCount % HoannaHazardsConfig.starfallInterval() == 0 && ECHoanna.isHoanna(player.serverLevel())) {
            trySpawnStarfall(player, player.getRandom());
        }
    }

    @SubscribeEvent
    public static void onLeyStormServerStopped(ServerStoppedEvent event) {
        OWNED.clear();
    }

    // 覆盖值是全局的，同一段同步代码里设、测、还原
    public static void setTestStarfallChance(@Nullable Float chance) {
        testStarfallChance = chance;
    }

    public static void setTestStarfallDistance(int min, int max) {
        testMinDistance = min;
        testMaxDistance = max;
    }
}
