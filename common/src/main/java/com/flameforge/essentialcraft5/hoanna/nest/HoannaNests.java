package com.flameforge.essentialcraft5.hoanna.nest;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.advancement.ECAdvancements;
import com.flameforge.essentialcraft5.blockentity.NestCoreBlockEntity;
import com.flameforge.essentialcraft5.registry.ECHoannaFramework;
import com.flameforge.essentialcraft5.util.ECItemEntities;
import com.flameforge.essentialcraft5.util.ECLevels;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

// 活动巢穴表只在内存里、关服清空，激活前靠它数附近几个，不扫方块；读档时核心已加载而这只不在它这一波里，就不让它进世界。
// GameTest 造的真玩家不在世界的玩家表里，候选人用 setTestPlayers 换；覆盖值都在同一段同步代码里设、测、置回。
public final class HoannaNests {

    public static final String KEY = EssentialCraft5.MODID + ":nest";
    private static final String TAG_DIM = "dim";
    private static final String TAG_POS = "pos";
    private static final String TAG_LEASH = "leash";

    /** 世界 → 正在 ACTIVE 的核心（每个世界的那一份只有它自己 tick 的线程读写） */
    private static final Map<ResourceKey<Level>, Set<BlockPos>> ACTIVE = new ConcurrentHashMap<>();

    @Nullable
    private static List<? extends Player> testPlayers;
    @Nullable
    private static Boolean testPeaceful;
    @Nullable
    private static Long testTime;
    @Nullable
    private static Map<ResourceLocation, LootTable> testLootTables;

    private HoannaNests() {
    }

    public record Link(ResourceKey<Level> dimension, BlockPos pos, int leash) {
    }

    // 这里不查类型在不在：数据包可能后加载
    public static boolean placeCore(WorldGenLevel level, BlockPos pos, ResourceLocation type) {
        BlockState state = ECHoannaFramework.NEST_CORE.get().defaultBlockState();
        if (!level.setBlock(pos, state, Block.UPDATE_CLIENTS)) {
            return false;
        }
        if (level.getBlockEntity(pos) instanceof NestCoreBlockEntity core) {
            core.setType(type);
            return true;
        }
        return false;
    }

    public static long now(ServerLevel level) {
        Long test = testTime;
        return test != null ? test : level.getServer().overworld().getGameTime();
    }

    public static boolean peaceful(ServerLevel level) {
        Boolean test = testPeaceful;
        return test != null ? test : level.getDifficulty() == Difficulty.PEACEFUL;
    }

    public static List<? extends Player> candidates(ServerLevel level) {
        List<? extends Player> test = testPlayers;
        return test != null ? test : level.players();
    }

    public static boolean isFighter(ServerLevel level, Player player) {
        return ECProtection.isRealPlayer(player) && player.level() == level && player.isAlive() && !player.isSpectator() && !player.isCreative();
    }

    public static List<Player> fighters(ServerLevel level, Vec3 center, double radius) {
        List<Player> out = new ArrayList<>();
        double max = radius * radius;
        for (Player player : candidates(level)) {
            if (isFighter(level, player) && player.position().distanceToSqr(center) <= max) {
                out.add(player);
            }
        }
        return out;
    }

    public static List<ServerPlayer> rewardees(ServerLevel level, Vec3 center, double radius, Map<UUID, Float> credit) {
        List<ServerPlayer> out = new ArrayList<>();
        double max = radius * radius;
        for (Player player : candidates(level)) {
            if (player instanceof ServerPlayer serverPlayer && ECProtection.isRealPlayer(player) && player.level() == level && player.isAlive()
                    && !player.isSpectator() && player.position().distanceToSqr(center) <= max) {
                Float dealt = credit.get(player.getUUID());
                if (dealt != null && dealt > 0F) {
                    out.add(serverPlayer);
                }
            }
        }
        return out;
    }

    public static void giveReward(ServerLevel level, HoannaNestType type, LivingEntity lastKilled, ServerPlayer player) {
        Map<ResourceLocation, LootTable> test = testLootTables;
        LootTable table = test != null && test.containsKey(type.lootTable()) ? test.get(type.lootTable())
                : level.getServer().reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, type.lootTable()));
        LootParams params = new LootParams.Builder(level)
                .withParameter(LootContextParams.THIS_ENTITY, lastKilled)
                .withParameter(LootContextParams.ORIGIN, lastKilled.position())
                .withParameter(LootContextParams.DAMAGE_SOURCE, level.damageSources().playerAttack(player))
                .withParameter(LootContextParams.ATTACKING_ENTITY, player)
                .withParameter(LootContextParams.DIRECT_ATTACKING_ENTITY, player)
                .withParameter(LootContextParams.LAST_DAMAGE_PLAYER, player)
                .withLuck(player.getLuck())
                .create(LootContextParamSets.ENTITY);
        table.getRandomItems(params, stack -> ECItemEntities.giveOrDrop(player, stack));
        ECAdvancements.awardIfPresent(player, NestCoreBlockEntity.ADVANCEMENT);
    }

    public static void setActive(ServerLevel level, BlockPos pos, boolean active) {
        if (active) {
            ACTIVE.computeIfAbsent(level.dimension(), key -> new HashSet<>()).add(pos.immutable());
        } else {
            Set<BlockPos> set = ACTIVE.get(level.dimension());
            if (set != null && set.remove(pos) && set.isEmpty()) {
                ACTIVE.remove(level.dimension());
            }
        }
    }

    public static int activeNear(ServerLevel level, Vec3 center, double radius, @Nullable BlockPos except) {
        Set<BlockPos> set = ACTIVE.get(level.dimension());
        if (set == null) {
            return 0;
        }
        double max = radius * radius;
        int count = 0;
        for (BlockPos pos : set) {
            if (!pos.equals(except) && Vec3.atCenterOf(pos).distanceToSqr(center) <= max) {
                count++;
            }
        }
        return count;
    }

    public static int activeCount(ServerLevel level) {
        Set<BlockPos> set = ACTIVE.get(level.dimension());
        return set == null ? 0 : set.size();
    }

    public static void tagMember(Mob mob, ServerLevel level, BlockPos core, int leash) {
        CompoundTag tag = new CompoundTag();
        tag.putString(TAG_DIM, level.dimension().location().toString());
        tag.putLong(TAG_POS, core.asLong());
        tag.putInt(TAG_LEASH, leash);
        mob.getPersistentData().put(KEY, tag);
    }

    @Nullable
    public static Link linkOf(Entity entity) {
        CompoundTag data = entity.getPersistentData();
        if (!data.contains(KEY, Tag.TAG_COMPOUND)) {
            return null;
        }
        CompoundTag tag = data.getCompound(KEY);
        ResourceLocation dim = ResourceLocation.tryParse(tag.getString(TAG_DIM));
        if (dim == null || !tag.contains(TAG_POS, Tag.TAG_LONG)) {
            return null;
        }
        return new Link(ResourceKey.create(Registries.DIMENSION, dim), BlockPos.of(tag.getLong(TAG_POS)), Math.max(1, tag.getInt(TAG_LEASH)));
    }

    // 拴绳不随实体存盘，读档时 HoannaNestEvents 重新拴
    public static void leash(Mob mob, BlockPos core, int radius) {
        if (mob instanceof PathfinderMob pathfinder) {
            pathfinder.restrictTo(core, radius);
        }
    }

    public static void setTestPlayers(@Nullable List<? extends Player> players) {
        testPlayers = players == null ? null : List.copyOf(players);
    }

    public static void setTestPeaceful(@Nullable Boolean peaceful) {
        testPeaceful = peaceful;
    }

    public static void setTestTime(@Nullable Long time) {
        testTime = time;
    }

    public static void setTestLootTables(@Nullable Map<ResourceLocation, LootTable> tables) {
        testLootTables = tables == null ? null : Map.copyOf(tables);
    }

    public static void clearTestOverrides() {
        testPlayers = null;
        testPeaceful = null;
        testTime = null;
        testLootTables = null;
    }

    @EventBusSubscriber(modid = EssentialCraft5.MODID)
    public static final class HoannaNestEvents {

        private HoannaNestEvents() {
        }

        // 核心没加载就算了，那时也没人在旁边分奖励
        @SubscribeEvent(priority = EventPriority.LOWEST)
        public static void hoannaNestMemberDeath(LivingDeathEvent event) {
            LivingEntity entity = event.getEntity();
            if (!(entity.level() instanceof ServerLevel level)) {
                return;
            }
            Link link = linkOf(entity);
            if (link == null || !link.dimension().equals(level.dimension())) {
                return;
            }
            if (ECLevels.loadedBlockEntity(level, link.pos()) instanceof NestCoreBlockEntity core) {
                core.onMemberDied(level, entity);
            }
        }

        @SubscribeEvent
        public static void hoannaNestMemberLoad(EntityJoinLevelEvent event) {
            if (!event.loadedFromDisk() || !(event.getEntity() instanceof Mob mob) || !(event.getLevel() instanceof ServerLevel level)) {
                return;
            }
            Link link = linkOf(mob);
            if (link == null) {
                return;
            }
            leash(mob, link.pos(), link.leash());
            if (!link.dimension().equals(level.dimension()) || !ECLevels.isFullyLoaded(level, link.pos())) {
                return;
            }
            if (!(ECLevels.loadedBlockEntity(level, link.pos()) instanceof NestCoreBlockEntity core) || !core.waveIds().contains(mob.getUUID())) {
                event.setCanceled(true);
            }
        }

        @SubscribeEvent
        public static void hoannaNestServerStopped(ServerStoppedEvent event) {
            ACTIVE.clear();
            clearTestOverrides();
        }
    }
}
