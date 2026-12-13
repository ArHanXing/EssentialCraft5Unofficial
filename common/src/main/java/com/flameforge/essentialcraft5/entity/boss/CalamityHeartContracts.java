package com.flameforge.essentialcraft5.entity.boss;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.IPlayerData;
import com.flameforge.essentialcraft5.data.LegacyItems;
import com.flameforge.essentialcraft5.data.LegacyPos;
import com.flameforge.essentialcraft5.data.StackData;
import com.flameforge.essentialcraft5.item.CalamityBeaconItem;
import com.flameforge.essentialcraft5.player.PlayerDataEvents;
import com.flameforge.essentialcraft5.registry.ECBossFramework;
import com.flameforge.essentialcraft5.registry.ECShade;
import com.flameforge.essentialcraft5.util.ECItemEntities;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

// 结清、退还都先删契约再做事，同一只不会结两次
// 玩家对象在（含刚死、正在下线）就交到他身上，当场给不了的记进他自己的存档、跟着玩家文件落盘；玩家对象不在才记进 pendingDeliveries
// 结算过的契约另记在召唤者存档的小表里：崩服回档时契约表可能回到「还开着」，靠它不交第二次
// 失败时首领可能在没加载的区块里，下次加载发现契约没了直接散去
public final class CalamityHeartContracts extends SavedData {

    public static final String NAME = "essentialcraft5_calamity_heart";
    public static final int VERSION = 1;
    public static final int CHECK_INTERVAL = 20;
    public static final String PLAYER_KEY = EssentialCraft5.MODID + ":calamity_heart";
    public static final String DAILY_KEY = EssentialCraft5.MODID + ":calamity_heart_summon";
    public static final int MAX_SETTLED = 16;
    private static final String TAG_SETTLED = "settled";
    private static final String TAG_HELD = "held_items";

    // 小写名拼进提示文字的键 message.essentialcraft5.calamity_heart.failed.<小写名>，改名要连语言文件一起改
    public enum Failure {
        SUMMONER_DIED,
        SUMMONER_OFFLINE,
        SUMMONER_DIMENSION,
        ABANDONED,
        PEACEFUL,
        NO_PLAYER_KILL,
        VANISHED,
        PILLAR_BLOCKED;

        public String messageKey() {
            return "message.essentialcraft5.calamity_heart.failed." + name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public record Contract(UUID heart, UUID summoner, ResourceKey<Level> dimension, BlockPos point, ItemStack beacon, int cores) {

        public Contract {
            point = point.immutable();
            beacon = beacon.copy();
            cores = Math.max(0, cores);
        }

        public List<ItemStack> refund() {
            List<ItemStack> out = new ArrayList<>(2);
            if (!beacon.isEmpty()) {
                out.add(beacon.copy());
            }
            if (cores > 0) {
                out.add(new ItemStack(ECShade.SHADE_CORE.get(), cores));
            }
            return out;
        }

        public ItemStack spentBeacon() {
            ItemStack out = beacon.isEmpty() ? new ItemStack(com.flameforge.essentialcraft5.registry.ECCalamityHeart.CALAMITY_BEACON.get()) : beacon.copy();
            CalamityBeaconItem.setSpent(out, true);
            return out;
        }
    }

    public record PendingDelivery(UUID heart, UUID summoner, List<ItemStack> items, long day) {
    }

    private final Map<UUID, Contract> contracts = new LinkedHashMap<>();
    private final List<PendingDelivery> pendingDeliveries = new ArrayList<>();
    private final Map<UUID, Integer> heartAway = new HashMap<>();

    private record Cached(MinecraftServer server, CalamityHeartContracts data) {
    }

    // 主世界的存档表不能从别的世界的 tick 里现取，开服时先取好
    @Nullable
    private static volatile Cached cached;

    public CalamityHeartContracts() {
    }

    public static CalamityHeartContracts get(MinecraftServer server) {
        Cached known = cached;
        if (known != null && known.server == server) {
            return known.data;
        }
        CalamityHeartContracts data = server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(CalamityHeartContracts::new, CalamityHeartContracts::load), NAME);
        cached = new Cached(server, data);
        return data;
    }

    public static CalamityHeartContracts get(ServerLevel level) {
        return get(level.getServer());
    }

    @Nullable
    public Contract contract(UUID heart) {
        return contracts.get(heart);
    }

    public static boolean isOpen(ServerLevel level, UUID heart) {
        return get(level).contracts.containsKey(heart);
    }

    public List<Contract> contractsOf(UUID summoner) {
        List<Contract> out = new ArrayList<>();
        for (Contract contract : contracts.values()) {
            if (contract.summoner.equals(summoner)) {
                out.add(contract);
            }
        }
        return out;
    }

    public int pendingFor(UUID player) {
        int count = 0;
        for (PendingDelivery entry : pendingDeliveries) {
            if (entry.summoner.equals(player)) {
                count++;
            }
        }
        return count;
    }

    public int openCount() {
        return contracts.size();
    }

    public static boolean defeatedToday(Player player, MinecraftServer server) {
        IPlayerData data = PlayerDataEvents.get(player);
        return data != null && BossDaily.usedToday(data.getBossDaily(), DAILY_KEY, BossDaily.now(server));
    }

    // gameTime 记成交到他手上的那一刻，等上线补交的从补交时算起
    public static void markDaily(Player player, long day) {
        IPlayerData data = PlayerDataEvents.get(player);
        if (data == null || day < 0L || player.getServer() == null) {
            return;
        }
        BossDaily.Stamp now = BossDaily.now(player.getServer());
        BossDaily.mark(data.getBossDaily(), DAILY_KEY, new BossDaily.Stamp(Math.max(day, now.day()), now.gameTime()));
    }

    public static void open(ServerLevel level, CalamityHeartEntity heart, ServerPlayer summoner, BlockPos point, ItemStack beacon, int cores) {
        CalamityHeartContracts data = get(level);
        data.contracts.put(heart.getUUID(), new Contract(heart.getUUID(), summoner.getUUID(), level.dimension(), point, beacon, cores));
        data.setDirty();
    }

    public static boolean defeated(ServerLevel level, UUID heart) {
        return get(level).defeatContract(level.getServer(), heart);
    }

    public boolean defeatContract(MinecraftServer server, UUID heart) {
        Contract contract = contracts.remove(heart);
        if (contract == null) {
            return false;
        }
        setDirty();
        long day = BossDaily.dayIndex(server);
        List<ItemStack> items = List.of(contract.spentBeacon());
        ServerPlayer summoner = ECProtection.onlinePlayer(server, contract.summoner);
        if (summoner == null) {
            pendingDeliveries.add(new PendingDelivery(heart, contract.summoner, items, day));
            return true;
        }
        Boolean now = settle(summoner, heart, items, day, false);
        if (now != null) {
            summoner.displayClientMessage(Component.translatable(now ? "message.essentialcraft5.calamity_heart.beacon_returned"
                    : "message.essentialcraft5.calamity_heart.beacon_returned_later"), false);
        }
        return true;
    }

    public static boolean fail(ServerLevel anyLevel, UUID heart, Failure reason) {
        return get(anyLevel.getServer()).failContract(anyLevel.getServer(), heart, reason);
    }

    public boolean failContract(MinecraftServer server, UUID heart, Failure reason) {
        Contract contract = contracts.remove(heart);
        if (contract == null) {
            return false;
        }
        setDirty();
        List<ItemStack> items = contract.refund();
        ServerPlayer summoner = ECProtection.onlinePlayer(server, contract.summoner);
        boolean leaving = reason == Failure.SUMMONER_OFFLINE;
        if (summoner == null) {
            pendingDeliveries.add(new PendingDelivery(heart, contract.summoner, items, -1L));
        } else {
            Boolean now = settle(summoner, heart, items, -1L, leaving);
            if (now != null && !leaving) {
                summoner.displayClientMessage(Component.translatable(reason.messageKey()), false);
                summoner.displayClientMessage(Component.translatable(now ? "message.essentialcraft5.calamity_heart.refunded"
                        : "message.essentialcraft5.calamity_heart.refunded_respawn", contract.cores), false);
            }
        }
        ServerLevel level = server.getLevel(contract.dimension);
        if (level != null) {
            Entity entity = level.getEntity(heart);
            if (entity instanceof CalamityHeartEntity calamity && !calamity.isRemoved() && !calamity.isDeadOrDying()) {
                calamity.beginDissipate();
            }
        }
        return true;
    }

    public static void deliver(ServerPlayer player) {
        if (player instanceof FakePlayer) {
            return;
        }
        get(player.serverLevel()).deliverTo(player);
    }

    public void deliverTo(ServerPlayer player) {
        int count = 0;
        boolean changed = false;
        for (Iterator<PendingDelivery> it = pendingDeliveries.iterator(); it.hasNext(); ) {
            PendingDelivery entry = it.next();
            if (!entry.summoner.equals(player.getUUID())) {
                continue;
            }
            it.remove();
            changed = true;
            if (settle(player, entry.heart, entry.items, entry.day, false) != null) {
                count++;
            }
        }
        if (changed) {
            setDirty();
        }
        if (count > 0) {
            player.displayClientMessage(Component.translatable("message.essentialcraft5.calamity_heart.delivered_later", count), false);
        }
        if (player.isAlive() && !player.isRemoved()) {
            List<ItemStack> held = takeHeld(player);
            for (ItemStack stack : held) {
                ECItemEntities.giveOrDrop(player, stack);
            }
            if (!held.isEmpty()) {
                player.displayClientMessage(Component.translatable("message.essentialcraft5.calamity_heart.held_returned"), false);
            }
        }
    }

    @Nullable
    public static Boolean settle(ServerPlayer player, UUID heart, List<ItemStack> items, long day, boolean leaving) {
        if (isSettled(player, heart)) {
            return null;
        }
        markSettled(player, heart);
        markDaily(player, day);
        boolean now = !leaving && player.isAlive() && !player.isRemoved();
        if (now) {
            for (ItemStack stack : items) {
                ECItemEntities.giveOrDrop(player, stack.copy());
            }
        } else {
            CompoundTag record = playerRecord(player);
            ListTag held = record.getList(TAG_HELD, Tag.TAG_COMPOUND);
            for (ItemStack stack : items) {
                if (!stack.isEmpty()) {
                    held.add(StackData.save(stack, player.registryAccess()));
                }
            }
            record.put(TAG_HELD, held);
        }
        return now;
    }

    public static boolean isSettled(Player player, UUID heart) {
        for (Tag entry : playerRecord(player).getList(TAG_SETTLED, Tag.TAG_INT_ARRAY)) {
            try {
                if (heart.equals(NbtUtils.loadUUID(entry))) {
                    return true;
                }
            } catch (IllegalArgumentException ignored) {
            }
        }
        return false;
    }

    private static void markSettled(Player player, UUID heart) {
        if (isSettled(player, heart)) {
            return;
        }
        CompoundTag record = playerRecord(player);
        ListTag list = record.getList(TAG_SETTLED, Tag.TAG_INT_ARRAY);
        list.add(NbtUtils.createUUID(heart));
        while (list.size() > MAX_SETTLED) {
            list.remove(0);
        }
        record.put(TAG_SETTLED, list);
    }

    public static List<ItemStack> held(Player player) {
        List<ItemStack> out = new ArrayList<>();
        for (Tag entry : playerRecord(player).getList(TAG_HELD, Tag.TAG_COMPOUND)) {
            ItemStack stack = LegacyItems.parse(player.registryAccess(), (CompoundTag) entry);
            if (!stack.isEmpty()) {
                out.add(stack);
            }
        }
        return out;
    }

    private static List<ItemStack> takeHeld(Player player) {
        List<ItemStack> out = held(player);
        playerRecord(player).remove(TAG_HELD);
        return out;
    }

    private static CompoundTag playerRecord(Player player) {
        CompoundTag data = player.getPersistentData();
        CompoundTag persisted = data.getCompound(Player.PERSISTED_NBT_TAG);
        CompoundTag record = persisted.getCompound(PLAYER_KEY);
        persisted.put(PLAYER_KEY, record);
        data.put(Player.PERSISTED_NBT_TAG, persisted);
        return record;
    }

    public static void forgetForTest(ServerLevel level, @Nullable UUID heart, @Nullable UUID summoner) {
        CalamityHeartContracts data = get(level);
        if (heart != null) {
            data.contracts.remove(heart);
            data.pendingDeliveries.removeIf(entry -> entry.heart.equals(heart));
        }
        if (summoner != null) {
            data.pendingDeliveries.removeIf(entry -> entry.summoner.equals(summoner));
            data.contracts.values().removeIf(contract -> contract.summoner.equals(summoner));
        }
        data.setDirty();
    }

    // 首领连着 abandon_ticks 刻不在也判失败：它不 tick 时名单空了散去那条走不到，召唤者又一直在线、在同一维度，
    // 信标和暗影核心会一直锁在契约里
    public void checkSummoners(MinecraftServer server) {
        if (contracts.isEmpty()) {
            heartAway.clear();
            return;
        }
        heartAway.keySet().retainAll(contracts.keySet());
        int limit = ECBossFramework.Config.values().abandonTicks();
        for (Contract contract : List.copyOf(contracts.values())) {
            ServerPlayer player = ECProtection.onlinePlayer(server, contract.summoner);
            if (player == null) {
                failContract(server, contract.heart, Failure.SUMMONER_OFFLINE);
            } else if (!player.isAlive()) {
                failContract(server, contract.heart, Failure.SUMMONER_DIED);
            } else if (!player.level().dimension().equals(contract.dimension)) {
                failContract(server, contract.heart, Failure.SUMMONER_DIMENSION);
            } else if (heartTicking(server, contract)) {
                heartAway.remove(contract.heart);
            } else if (heartAway.merge(contract.heart, CHECK_INTERVAL, Integer::sum) >= limit) {
                heartAway.remove(contract.heart);
                failContract(server, contract.heart, Failure.ABANDONED);
            }
        }
    }

    // 只查实体表，不加载区块
    private static boolean heartTicking(MinecraftServer server, Contract contract) {
        ServerLevel level = server.getLevel(contract.dimension);
        if (level == null) {
            return false;
        }
        Entity entity = level.getEntity(contract.heart);
        return entity instanceof CalamityHeartEntity heart && !heart.isRemoved() && level.isPositionEntityTicking(heart.blockPosition());
    }

    public int heartAwayTicks(UUID heart) {
        return heartAway.getOrDefault(heart, 0);
    }

    public static CalamityHeartContracts load(CompoundTag tag, HolderLookup.Provider registries) {
        CalamityHeartContracts data = new CalamityHeartContracts();
        for (Tag entry : tag.getList("contracts", Tag.TAG_COMPOUND)) {
            CompoundTag row = (CompoundTag) entry;
            ResourceLocation dim = ResourceLocation.tryParse(row.getString("dimension"));
            if (!row.hasUUID("heart") || !row.hasUUID("summoner") || dim == null) {
                continue;
            }
            Contract contract = new Contract(row.getUUID("heart"), row.getUUID("summoner"), ResourceKey.create(Registries.DIMENSION, dim),
                    LegacyPos.readOrOrigin(row, "point"), LegacyItems.parse(registries, row.getCompound("beacon")), row.getInt("cores"));
            data.contracts.put(contract.heart, contract);
        }
        for (Tag entry : tag.getList("pending", Tag.TAG_COMPOUND)) {
            CompoundTag row = (CompoundTag) entry;
            if (!row.hasUUID("heart") || !row.hasUUID("player")) {
                continue;
            }
            List<ItemStack> items = new ArrayList<>();
            for (Tag item : row.getList("items", Tag.TAG_COMPOUND)) {
                ItemStack stack = LegacyItems.parse(registries, (CompoundTag) item);
                if (!stack.isEmpty()) {
                    items.add(stack);
                }
            }
            data.pendingDeliveries.add(new PendingDelivery(row.getUUID("heart"), row.getUUID("player"), items,
                    row.contains("day", Tag.TAG_LONG) ? row.getLong("day") : -1L));
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("version", VERSION);
        ListTag list = new ListTag();
        for (Contract contract : contracts.values()) {
            CompoundTag row = new CompoundTag();
            row.putUUID("heart", contract.heart);
            row.putUUID("summoner", contract.summoner);
            row.putString("dimension", contract.dimension.location().toString());
            row.put("point", NbtUtils.writeBlockPos(contract.point));
            row.put("beacon", StackData.save(contract.beacon, registries));
            row.putInt("cores", contract.cores);
            list.add(row);
        }
        tag.put("contracts", list);
        ListTag pending = new ListTag();
        for (PendingDelivery entry : pendingDeliveries) {
            CompoundTag row = new CompoundTag();
            row.putUUID("heart", entry.heart);
            row.putUUID("player", entry.summoner);
            ListTag items = new ListTag();
            for (ItemStack stack : entry.items) {
                items.add(StackData.save(stack, registries));
            }
            row.put("items", items);
            if (entry.day >= 0L) {
                row.putLong("day", entry.day);
            }
            pending.add(row);
        }
        tag.put("pending", pending);
        return tag;
    }

    @EventBusSubscriber(modid = EssentialCraft5.MODID)
    public static final class CalamityHeartContractEvents {

        private static int clock;

        private CalamityHeartContractEvents() {
        }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public static void calamityHeartSummonerDeath(LivingDeathEvent event) {
            if (event.isCanceled() || !(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer) {
                return;
            }
            failAllOf(player, Failure.SUMMONER_DIED);
        }

        // 这个事件发在玩家存盘之前，退的东西留在他存档里，跟着玩家文件一起落盘
        @SubscribeEvent
        public static void calamityHeartSummonerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
            if (event.getEntity() instanceof ServerPlayer player && !(player instanceof FakePlayer)) {
                failAllOf(player, Failure.SUMMONER_OFFLINE);
            }
        }

        @SubscribeEvent
        public static void calamityHeartSummonerDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
            if (event.getEntity() instanceof ServerPlayer player && !(player instanceof FakePlayer)) {
                failAllOf(player, Failure.SUMMONER_DIMENSION);
            }
        }

        @SubscribeEvent
        public static void calamityHeartLogin(PlayerEvent.PlayerLoggedInEvent event) {
            if (event.getEntity() instanceof ServerPlayer player) {
                deliver(player);
            }
        }

        @SubscribeEvent
        public static void calamityHeartRespawn(PlayerEvent.PlayerRespawnEvent event) {
            if (event.getEntity() instanceof ServerPlayer player) {
                deliver(player);
            }
        }

        @SubscribeEvent
        public static void calamityHeartServerStarted(ServerStartedEvent event) {
            get(event.getServer());
        }

        @SubscribeEvent
        public static void calamityHeartServerStopped(ServerStoppedEvent event) {
            cached = null;
        }

        @SubscribeEvent
        public static void calamityHeartServerTick(ServerTickEvent.Post event) {
            clock++;
            if (clock % CHECK_INTERVAL != 0) {
                return;
            }
            MinecraftServer server = event.getServer();
            if (server != null) {
                get(server).checkSummoners(server);
            }
        }

        private static void failAllOf(ServerPlayer player, Failure reason) {
            CalamityHeartContracts data = get(player.serverLevel());
            for (Contract contract : data.contractsOf(player.getUUID())) {
                data.failContract(player.server, contract.heart, reason);
            }
        }
    }
}
