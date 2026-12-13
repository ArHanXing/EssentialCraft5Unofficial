package com.flameforge.essentialcraft5.entity.boss;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.CorruptionEffects;
import com.flameforge.essentialcraft5.api.ECCapabilities;
import com.flameforge.essentialcraft5.api.IESPEHandler;
import com.flameforge.essentialcraft5.api.IPlayerData;
import com.flameforge.essentialcraft5.blockentity.PlayerPentacleBlockEntity;
import com.flameforge.essentialcraft5.data.LegacyPos;
import com.flameforge.essentialcraft5.espe.ESPETransfer;
import com.flameforge.essentialcraft5.registry.ECMatrixShade;
import com.flameforge.essentialcraft5.registry.ECPentacle;
import com.flameforge.essentialcraft5.util.ECItemEntities;
import com.flameforge.essentialcraft5.util.ECLevels;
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
import net.minecraft.world.phys.Vec3;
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
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

// 结清、退还都先删契约再做事，同一只不会退两次；损伤按 LEGACY 原数还，转出时没打折、还回来也不打折，满了不超上限
// 玩家对象在（含刚死、正在下线）就直接还到他身上，跟着玩家文件落盘；不在才记进 pendingRefunds 等登录
// 结算过的契约记进召唤者存档的小表：契约表和玩家文件不同时存盘，崩服回档时契约可能回到「还开着」，靠它不退第二次
// ESPE 退不完的（柱子满了、拆了、没加载）挂进 pendingEspe 定时重试，五芒星拆了也留着等装回去
public final class MatrixShadeContracts extends SavedData {

    public static final String NAME = "essentialcraft5_matrix_shade";
    public static final int VERSION = 1;
    public static final int CHECK_INTERVAL = 20;
    public static final int ESPE_RETRY_INTERVAL = 200;
    // 超出丢最早的一条：防止拆了又召刷满存档
    public static final int MAX_PENDING_ESPE = 256;
    // 记在 PERSISTED_NBT_TAG 下：随玩家文件落盘，死亡重生照留
    public static final String PLAYER_KEY = EssentialCraft5.MODID + ":matrix_shade";
    public static final int MAX_SETTLED = 16;
    private static final String TAG_SETTLED = "settled";
    private static final String TAG_HELD = "held_conduits";
    private static final double EPS = 1.0E-6D;

    // 小写名拼进提示文字的键 message.essentialcraft5.matrix_shade.failed.<小写名>，改名要连语言文件一起改
    public enum Failure {
        SUMMONER_DIED,
        SUMMONER_OFFLINE,
        SUMMONER_DIMENSION,
        SUMMONER_AWAY,
        ABANDONED,
        PEACEFUL,
        NO_PLAYER_KILL,
        VANISHED;

        public String messageKey() {
            return "message.essentialcraft5.matrix_shade.failed." + name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static final class Contract {
        private final UUID shade;
        private final UUID summoner;
        private final int absorbed;
        private final ResourceKey<Level> dimension;
        private final BlockPos pentacle;
        private final double espe;
        private int awayTicks;

        public Contract(UUID shade, UUID summoner, int absorbed, ResourceKey<Level> dimension, BlockPos pentacle, double espe) {
            this.shade = shade;
            this.summoner = summoner;
            this.absorbed = Math.max(0, absorbed);
            this.dimension = dimension;
            this.pentacle = pentacle.immutable();
            this.espe = Double.isFinite(espe) ? Math.max(0D, espe) : 0D;
        }

        public UUID shade() {
            return shade;
        }

        public UUID summoner() {
            return summoner;
        }

        public int absorbed() {
            return absorbed;
        }

        public ResourceKey<Level> dimension() {
            return dimension;
        }

        public BlockPos pentacle() {
            return pentacle;
        }

        // 柱子里的单位，三档按两倍算之前的原始量
        public double espe() {
            return espe;
        }

        public int awayTicks() {
            return awayTicks;
        }
    }

    public record PendingEspe(ResourceKey<Level> dimension, BlockPos pentacle, double amount) {
    }

    public record PendingRefund(UUID shade, UUID summoner, int absorbed) {
    }

    public record Settlement(int refunded, boolean conduitNow) {
    }

    // 几个世界的矩阵之影可能同时来查、来删：表都包成同步的，单步操作不用另外持锁，
    // 遍历和「先看再改」的几处自己持表的锁，锁里只动表
    private final Map<UUID, Contract> contracts = Collections.synchronizedMap(new LinkedHashMap<>());
    private final List<PendingRefund> pendingRefunds = Collections.synchronizedList(new ArrayList<>());
    private final List<PendingEspe> pendingEspe = Collections.synchronizedList(new ArrayList<>());

    private record Cached(MinecraftServer server, MatrixShadeContracts data) {
    }

    // 主世界的存档表不能从别的世界的 tick 里现取，开服时先取好
    @Nullable
    private static volatile Cached cached;

    public MatrixShadeContracts() {
    }

    public static MatrixShadeContracts get(MinecraftServer server) {
        Cached known = cached;
        if (known != null && known.server == server) {
            return known.data;
        }
        MatrixShadeContracts data = server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(MatrixShadeContracts::new, (tag, registries) -> load(tag)), NAME);
        cached = new Cached(server, data);
        return data;
    }

    private List<Contract> openContracts() {
        synchronized (contracts) {
            return new ArrayList<>(contracts.values());
        }
    }

    public static MatrixShadeContracts get(ServerLevel level) {
        return get(level.getServer());
    }

    @Nullable
    public Contract contract(UUID shade) {
        return contracts.get(shade);
    }

    public static boolean isOpen(ServerLevel level, UUID shade) {
        return get(level).contracts.containsKey(shade);
    }

    public List<Contract> contractsOf(UUID summoner) {
        List<Contract> out = new ArrayList<>();
        for (Contract contract : openContracts()) {
            if (contract.summoner.equals(summoner)) {
                out.add(contract);
            }
        }
        return out;
    }

    public long pendingDamage(UUID player) {
        long sum = 0L;
        synchronized (pendingRefunds) {
            for (PendingRefund entry : pendingRefunds) {
                if (entry.summoner.equals(player)) {
                    sum += entry.absorbed;
                }
            }
        }
        return sum;
    }

    public int pendingConduits(UUID player) {
        int count = 0;
        synchronized (pendingRefunds) {
            for (PendingRefund entry : pendingRefunds) {
                if (entry.summoner.equals(player)) {
                    count++;
                }
            }
        }
        return count;
    }

    public List<PendingEspe> pendingEspe() {
        return List.copyOf(pendingEspe);
    }

    public int openCount() {
        return contracts.size();
    }

    public static void open(ServerLevel level, MatrixShadeEntity shade, ServerPlayer summoner, int absorbed, BlockPos pentacle, double espe) {
        MatrixShadeContracts data = get(level);
        data.contracts.put(shade.getUUID(), new Contract(shade.getUUID(), summoner.getUUID(), absorbed, level.dimension(), pentacle, espe));
        data.setDirty();
    }

    public static boolean defeated(ServerLevel level, UUID shade) {
        MatrixShadeContracts data = get(level);
        Contract contract = data.contracts.remove(shade);
        if (contract == null) {
            return false;
        }
        data.setDirty();
        ServerPlayer summoner = ECProtection.onlinePlayer(level.getServer(), contract.summoner);
        if (summoner != null) {
            markSettled(summoner, shade);
        }
        return true;
    }

    public static boolean fail(ServerLevel anyLevel, UUID shade, Failure reason) {
        return get(anyLevel.getServer()).failContract(anyLevel.getServer(), shade, reason);
    }

    public boolean failContract(MinecraftServer server, UUID shade, Failure reason) {
        Contract contract = contracts.remove(shade);
        if (contract == null) {
            return false;
        }
        setDirty();
        ServerPlayer summoner = ECProtection.onlinePlayer(server, contract.summoner);
        boolean leaving = reason == Failure.SUMMONER_OFFLINE;
        Settlement settled = null;
        if (summoner != null) {
            settled = settle(summoner, contract.shade, contract.absorbed, leaving);
        } else {
            pendingRefunds.add(new PendingRefund(contract.shade, contract.summoner, contract.absorbed));
        }
        ServerLevel pentacleLevel = server.getLevel(contract.dimension);
        double left = contract.espe;
        if (pentacleLevel != null && left > EPS) {
            left = refundEspe(pentacleLevel, contract.pentacle, left);
        }
        if (left > EPS) {
            addPendingEspe(new PendingEspe(contract.dimension, contract.pentacle, left));
        }
        if (summoner != null && settled != null && !leaving) {
            summoner.displayClientMessage(Component.translatable(reason.messageKey()), false);
            for (Component line : refundMessages(settled, contract.absorbed, left > EPS)) {
                summoner.displayClientMessage(line, false);
            }
        }
        if (pentacleLevel != null) {
            Entity entity = pentacleLevel.getEntity(shade);
            if (entity instanceof MatrixShadeEntity matrixShade && !matrixShade.isRemoved() && !matrixShade.isDeadOrDying()) {
                matrixShade.beginDissipate();
            }
        }
        return true;
    }

    public static List<Component> refundMessages(Settlement settled, int absorbed, boolean espePending) {
        String key;
        if (settled.conduitNow()) {
            key = espePending ? "refunded_espe_pending" : "refunded";
        } else {
            key = espePending ? "refunded_respawn_espe_pending" : "refunded_respawn";
        }
        List<Component> lines = new ArrayList<>(2);
        lines.add(Component.translatable("message.essentialcraft5.matrix_shade." + key, settled.refunded()));
        if (settled.refunded() < absorbed) {
            lines.add(Component.translatable("message.essentialcraft5.matrix_shade.refund_capped", absorbed - settled.refunded()));
        }
        return lines;
    }

    private void addPendingEspe(PendingEspe entry) {
        PendingEspe dropped = null;
        synchronized (pendingEspe) {
            for (int i = 0; i < pendingEspe.size(); i++) {
                PendingEspe old = pendingEspe.get(i);
                if (old.dimension.equals(entry.dimension) && old.pentacle.equals(entry.pentacle)) {
                    pendingEspe.set(i, new PendingEspe(old.dimension, old.pentacle, old.amount + entry.amount));
                    setDirty();
                    return;
                }
            }
            if (pendingEspe.size() >= MAX_PENDING_ESPE) {
                dropped = pendingEspe.remove(0);
            }
            pendingEspe.add(entry);
        }
        if (dropped != null) {
            EssentialCraft5.LOGGER.warn("Matrix Specter ESPE refund list is full ({} entries); dropped {} ESPE owed to the pentacle at {} in {}",
                    MAX_PENDING_ESPE, dropped.amount, dropped.pentacle.toShortString(), dropped.dimension.location());
        }
        setDirty();
    }

    public static int refundDamage(Player player, long amount) {
        IPlayerData data = ECCapabilities.playerData(player).orElse(null);
        if (data == null || amount <= 0L) {
            return 0;
        }
        return CorruptionEffects.addMatrixDamage(data, amount, CorruptionEffects.Source.LEGACY);
    }

    // 三、四档抽的时候按两倍算、抽走的原始量是一半，这里退的就是当时抽走的原始量，和档位无关
    // 4 档预扣可能抽的是暗渎柱，退的时候也要能退进去，不然柱子满着时会退不完、挂成待退
    // 那一格已经不是灵魂五芒星时一点都不退，整笔留着等它回来：柱位上别人后来摆的柱子不该白拿这笔
    public static double refundEspe(ServerLevel level, BlockPos pentacle, double amount) {
        if (!(ECLevels.loadedBlockEntity(level, pentacle) instanceof PlayerPentacleBlockEntity)) {
            return amount;
        }
        double left = amount;
        for (BlockPos offset : ECPentacle.pillarOffsets(ECPentacle.MAX_TIER)) {
            if (left <= EPS) {
                break;
            }
            BlockPos at = pentacle.offset(offset);
            IESPEHandler handler = ESPETransfer.loadedHandler(level, at, ESPETransfer.sideFacing(at, pentacle));
            if (handler != null) {
                left = handler.addESPE(left, true);
            }
        }
        return left <= EPS ? 0D : left;
    }

    public static void deliver(ServerPlayer player) {
        if (player instanceof FakePlayer) {
            return;
        }
        get(player.serverLevel()).deliverTo(player);
    }

    public void deliverTo(ServerPlayer player) {
        long damage = 0L;
        int refunded = 0;
        int count = 0;
        boolean changed = false;
        // 先把他名下的整批摘出来，再逐笔结算：结算要动玩家，不放在表的锁里
        List<PendingRefund> mine = new ArrayList<>();
        synchronized (pendingRefunds) {
            for (Iterator<PendingRefund> it = pendingRefunds.iterator(); it.hasNext(); ) {
                PendingRefund entry = it.next();
                if (entry.summoner.equals(player.getUUID())) {
                    it.remove();
                    mine.add(entry);
                }
            }
        }
        for (PendingRefund entry : mine) {
            changed = true;
            Settlement settled = settle(player, entry.shade, entry.absorbed, false);
            if (settled != null) {
                damage += entry.absorbed;
                refunded += settled.refunded();
                count++;
            }
        }
        if (changed) {
            setDirty();
        }
        if (count > 0) {
            player.displayClientMessage(Component.translatable("message.essentialcraft5.matrix_shade.refunded_later", refunded, count), false);
            if (refunded < damage) {
                EssentialCraft5.LOGGER.debug("Matrix specter refund for {} capped: {} of {}", player.getGameProfile().getName(), refunded, damage);
            }
        }
        if (player.isAlive() && !player.isRemoved()) {
            int held = takeHeldConduits(player);
            if (held > 0) {
                ECItemEntities.giveOrDrop(player, new ItemStack(ECMatrixShade.MATRIX_CONDUIT.get(), held));
                player.displayClientMessage(Component.translatable("message.essentialcraft5.matrix_shade.conduit_returned", held), false);
            }
        }
    }

    // 刚死的也直接写进玩家数据：重生时整份复制过去
    @Nullable
    public static Settlement settle(ServerPlayer player, UUID shade, int absorbed, boolean leaving) {
        if (isSettled(player, shade)) {
            return null;
        }
        markSettled(player, shade);
        int refunded = refundDamage(player, absorbed);
        boolean now = !leaving && player.isAlive() && !player.isRemoved();
        if (now) {
            ECItemEntities.giveOrDrop(player, new ItemStack(ECMatrixShade.MATRIX_CONDUIT.get()));
        } else {
            CompoundTag record = playerRecord(player);
            record.putInt(TAG_HELD, Math.max(0, record.getInt(TAG_HELD)) + 1);
        }
        return new Settlement(refunded, now);
    }

    public static boolean isSettled(Player player, UUID shade) {
        for (Tag entry : playerRecord(player).getList(TAG_SETTLED, Tag.TAG_INT_ARRAY)) {
            try {
                if (shade.equals(NbtUtils.loadUUID(entry))) {
                    return true;
                }
            } catch (IllegalArgumentException ignored) {
            }
        }
        return false;
    }

    private static void markSettled(Player player, UUID shade) {
        if (isSettled(player, shade)) {
            return;
        }
        CompoundTag record = playerRecord(player);
        ListTag list = record.getList(TAG_SETTLED, Tag.TAG_INT_ARRAY);
        list.add(NbtUtils.createUUID(shade));
        while (list.size() > MAX_SETTLED) {
            list.remove(0);
        }
        record.put(TAG_SETTLED, list);
    }

    public static int heldConduits(Player player) {
        return Math.max(0, playerRecord(player).getInt(TAG_HELD));
    }

    private static int takeHeldConduits(Player player) {
        CompoundTag record = playerRecord(player);
        int held = Math.max(0, record.getInt(TAG_HELD));
        record.remove(TAG_HELD);
        return held;
    }

    // getCompound 在没有时返回的新标签没挂上去，要 put 回去
    private static CompoundTag playerRecord(Player player) {
        CompoundTag data = player.getPersistentData();
        CompoundTag persisted = data.getCompound(Player.PERSISTED_NBT_TAG);
        CompoundTag record = persisted.getCompound(PLAYER_KEY);
        persisted.put(PLAYER_KEY, record);
        data.put(Player.PERSISTED_NBT_TAG, persisted);
        return record;
    }

    // 测试结构清掉后这些不能留：同一处坐标会被别的测试重新摆上柱子
    public static void forgetForTest(ServerLevel level, @Nullable UUID shade, @Nullable UUID summoner, @Nullable BlockPos pentacle) {
        MatrixShadeContracts data = get(level);
        if (shade != null) {
            data.contracts.remove(shade);
        }
        if (summoner != null) {
            data.pendingRefunds.removeIf(entry -> entry.summoner.equals(summoner));
            data.contracts.values().removeIf(contract -> contract.summoner.equals(summoner));
        }
        if (pentacle != null) {
            data.pendingEspe.removeIf(entry -> entry.pentacle.equals(pentacle));
        }
        data.setDirty();
    }

    // 离开按召唤者离五芒星中心的距离算，不看首领名单：
    // 首领所在区块不 tick、拉回点被堵拉不回来时名单不动，这里照样计时
    public void checkSummoners(MinecraftServer server, int elapsed) {
        if (contracts.isEmpty()) {
            return;
        }
        ECMatrixShade.Config.Values values = ECMatrixShade.Config.values();
        double away = BossRoster.Settings.arena(values.fight().pullRange(), values.fight().escapeRange()).awayRange();
        int limit = values.summon().summonerAwayTicks();
        for (Contract contract : openContracts()) {
            ServerPlayer player = ECProtection.onlinePlayer(server, contract.summoner);
            if (player == null) {
                failContract(server, contract.shade, Failure.SUMMONER_OFFLINE);
                continue;
            }
            if (!player.isAlive()) {
                failContract(server, contract.shade, Failure.SUMMONER_DIED);
                continue;
            }
            if (!player.level().dimension().equals(contract.dimension)) {
                failContract(server, contract.shade, Failure.SUMMONER_DIMENSION);
                continue;
            }
            Vec3 center = Vec3.atBottomCenterOf(contract.pentacle.above());
            if (player.position().distanceTo(center) > away) {
                contract.awayTicks += elapsed;
                setDirty();
                if (limit >= 0 && contract.awayTicks >= limit) {
                    failContract(server, contract.shade, Failure.SUMMONER_AWAY);
                } else if (contract.awayTicks == elapsed) {
                    player.displayClientMessage(Component.translatable("message.essentialcraft5.matrix_shade.summoner_away",
                            Math.max(1, (limit - contract.awayTicks) / 20)), true);
                }
            } else if (contract.awayTicks != 0) {
                contract.awayTicks = 0;
                setDirty();
            }
        }
    }

    public void retryEspe(MinecraftServer server) {
        if (pendingEspe.isEmpty()) {
            return;
        }
        boolean changed = false;
        for (int i = pendingEspe.size() - 1; i >= 0; i--) {
            PendingEspe entry = pendingEspe.get(i);
            ServerLevel level = server.getLevel(entry.dimension);
            if (level == null || !ECLevels.isFullyLoaded(level, entry.pentacle)) {
                continue;
            }
            double left = refundEspe(level, entry.pentacle, entry.amount);
            if (Math.abs(left - entry.amount) > EPS) {
                changed = true;
                if (left <= EPS) {
                    pendingEspe.remove(i);
                } else {
                    pendingEspe.set(i, new PendingEspe(entry.dimension, entry.pentacle, left));
                }
            }
        }
        if (changed) {
            setDirty();
        }
    }

    public static MatrixShadeContracts load(CompoundTag tag) {
        MatrixShadeContracts data = new MatrixShadeContracts();
        for (Tag entry : tag.getList("contracts", Tag.TAG_COMPOUND)) {
            CompoundTag row = (CompoundTag) entry;
            if (!row.hasUUID("shade") || !row.hasUUID("summoner")) {
                continue;
            }
            ResourceLocation dim = ResourceLocation.tryParse(row.getString("dimension"));
            if (dim == null) {
                continue;
            }
            Contract contract = new Contract(row.getUUID("shade"), row.getUUID("summoner"), row.getInt("absorbed"),
                    ResourceKey.create(Registries.DIMENSION, dim), LegacyPos.readOrOrigin(row, "pentacle"), row.getDouble("espe"));
            contract.awayTicks = Math.max(0, row.getInt("away"));
            data.contracts.put(contract.shade, contract);
        }
        for (Tag entry : tag.getList("pending_refunds", Tag.TAG_COMPOUND)) {
            CompoundTag row = (CompoundTag) entry;
            if (row.hasUUID("shade") && row.hasUUID("player")) {
                data.pendingRefunds.add(new PendingRefund(row.getUUID("shade"), row.getUUID("player"), Math.max(0, row.getInt("absorbed"))));
            }
        }
        int droppedEspe = 0;
        for (Tag entry : tag.getList("pending_espe", Tag.TAG_COMPOUND)) {
            CompoundTag row = (CompoundTag) entry;
            ResourceLocation dim = ResourceLocation.tryParse(row.getString("dimension"));
            double amount = row.getDouble("amount");
            if (dim != null && Double.isFinite(amount) && amount > EPS) {
                if (data.pendingEspe.size() < MAX_PENDING_ESPE) {
                    data.pendingEspe.add(new PendingEspe(ResourceKey.create(Registries.DIMENSION, dim),
                            LegacyPos.readOrOrigin(row, "pentacle"), amount));
                } else {
                    droppedEspe++;
                }
            }
        }
        if (droppedEspe > 0) {
            EssentialCraft5.LOGGER.warn("Matrix Specter ESPE refund list holds more than {} entries; {} were dropped on load",
                    MAX_PENDING_ESPE, droppedEspe);
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("version", VERSION);
        ListTag list = new ListTag();
        for (Contract contract : openContracts()) {
            CompoundTag row = new CompoundTag();
            row.putUUID("shade", contract.shade);
            row.putUUID("summoner", contract.summoner);
            row.putInt("absorbed", contract.absorbed);
            row.putString("dimension", contract.dimension.location().toString());
            row.put("pentacle", NbtUtils.writeBlockPos(contract.pentacle));
            row.putDouble("espe", contract.espe);
            row.putInt("away", contract.awayTicks);
            list.add(row);
        }
        tag.put("contracts", list);
        ListTag refunds = new ListTag();
        synchronized (pendingRefunds) {
            for (PendingRefund entry : pendingRefunds) {
                CompoundTag row = new CompoundTag();
                row.putUUID("shade", entry.shade);
                row.putUUID("player", entry.summoner);
                row.putInt("absorbed", entry.absorbed);
                refunds.add(row);
            }
        }
        tag.put("pending_refunds", refunds);
        ListTag espe = new ListTag();
        for (PendingEspe entry : pendingEspe()) {
            CompoundTag row = new CompoundTag();
            row.putString("dimension", entry.dimension.location().toString());
            row.put("pentacle", NbtUtils.writeBlockPos(entry.pentacle));
            row.putDouble("amount", entry.amount);
            espe.add(row);
        }
        tag.put("pending_espe", espe);
        return tag;
    }

    @EventBusSubscriber(modid = EssentialCraft5.MODID)
    public static final class MatrixShadeContractEvents {

        private static int clock;

        private MatrixShadeContractEvents() {
        }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public static void matrixShadeSummonerDeath(LivingDeathEvent event) {
            if (event.isCanceled() || !(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer) {
                return;
            }
            failAllOf(player, Failure.SUMMONER_DIED);
        }

        // 这个事件发在玩家存盘之前，退还跟着他的玩家文件一起落盘；
        // 记进契约表的话两份存档不同时落盘，崩服回档会出现「损伤转走了、契约却没了」
        @SubscribeEvent
        public static void matrixShadeSummonerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
            if (event.getEntity() instanceof ServerPlayer player && !(player instanceof FakePlayer)) {
                failAllOf(player, Failure.SUMMONER_OFFLINE);
            }
        }

        @SubscribeEvent
        public static void matrixShadeSummonerDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
            if (event.getEntity() instanceof ServerPlayer player && !(player instanceof FakePlayer)) {
                failAllOf(player, Failure.SUMMONER_DIMENSION);
            }
        }

        @SubscribeEvent
        public static void matrixShadeLogin(PlayerEvent.PlayerLoggedInEvent event) {
            if (event.getEntity() instanceof ServerPlayer player) {
                deliver(player);
            }
        }

        @SubscribeEvent
        public static void matrixShadeRespawn(PlayerEvent.PlayerRespawnEvent event) {
            if (event.getEntity() instanceof ServerPlayer player) {
                deliver(player);
            }
        }

        @SubscribeEvent
        public static void matrixShadeServerStarted(ServerStartedEvent event) {
            get(event.getServer());
        }

        @SubscribeEvent
        public static void matrixShadeServerStopped(ServerStoppedEvent event) {
            cached = null;
        }

        @SubscribeEvent
        public static void matrixShadeServerTick(ServerTickEvent.Post event) {
            clock++;
            if (clock % CHECK_INTERVAL != 0) {
                return;
            }
            MinecraftServer server = event.getServer();
            if (server == null) {
                return;
            }
            MatrixShadeContracts data = get(server);
            data.checkSummoners(server, CHECK_INTERVAL);
            if (clock % ESPE_RETRY_INTERVAL == 0) {
                data.retryEspe(server);
            }
        }

        private static void failAllOf(ServerPlayer player, Failure reason) {
            MatrixShadeContracts data = get(player.serverLevel());
            for (Contract contract : data.contractsOf(player.getUUID())) {
                data.failContract(player.server, Objects.requireNonNull(contract.shade), reason);
            }
        }
    }
}
