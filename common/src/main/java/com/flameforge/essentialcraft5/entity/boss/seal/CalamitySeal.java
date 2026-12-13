package com.flameforge.essentialcraft5.entity.boss.seal;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.compat.CuriosCompat;
import com.flameforge.essentialcraft5.network.S2CCalamitySealPacket;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantedItemInUse;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.enchantment.effects.EnchantmentAttributeEffect;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

// 状态只在内存里、不写进物品：首领不再 tick 时最多 2 秒自己解开，重启、崩服、回档都不会留下被封的物品；时钟用 server.getTickCount，不受 /time 影响。
// 按物品对象认，掉在地上、放进箱子、别人手里的不受影响；单人游戏两端是不同的对象，客户端另建一张表。
// 读整张附魔表那条路在开着铁砧、砂轮这类界面时不去：它们是读出来改完写回去，写回时还要把看不到的那几条补上。
// 表只在各自主线程建，发布后不再改，换新表整个替换；没人被封时钩子只读两个 volatile 引用。
public final class CalamitySeal {

    public static final int HEAD_CHEST = 1;
    public static final int OTHER = 2;
    public static final int MAIN_HAND = 4;
    public static final int LEGS_FEET = 8;
    public static final int ALL = 15;
    public static final int LEASE_TICKS = 40;
    // 客户端 3 秒收不到就当解开
    public static final int HEARTBEAT_TICKS = 20;

    public static final TagKey<Enchantment> EXEMPT = TagKey.create(Registries.ENCHANTMENT, EssentialCraft5.id("calamity_seal_exempt"));

    private static final Logger LOGGER = LoggerFactory.getLogger("essentialcraft5/calamity_seal");

    public record Seat(Player owner, int part, MaskSource source) {
    }

    public interface MaskSource {
        int mask();
    }

    private static final class Sealed implements MaskSource {
        ServerPlayer player;
        final Map<UUID, Lease> leases = new HashMap<>();
        volatile int mask;
        boolean engaged;
        int sentState = -1;
        long lastSent;
        final Map<EquipmentSlot, ItemStack> stopped = new EnumMap<>(EquipmentSlot.class);

        Sealed(ServerPlayer player) {
            this.player = player;
        }

        @Override
        public int mask() {
            return mask;
        }

        boolean recompute(long now) {
            int m = 0;
            Iterator<Lease> it = leases.values().iterator();
            while (it.hasNext()) {
                Lease lease = it.next();
                if (lease.until < now) {
                    it.remove();
                } else {
                    m |= lease.mask;
                }
            }
            mask = m;
            engaged = !leases.isEmpty();
            return engaged;
        }
    }

    private static final class Lease {
        int mask;
        long until;
    }

    private static final Map<UUID, Sealed> HOLDERS = new ConcurrentHashMap<>();
    private static volatile Map<ItemStack, Seat> serverTable = Map.of();
    private static volatile Map<ItemStack, Seat> clientTable = Map.of();
    private static volatile boolean available = true;
    private static volatile boolean eagerForTest;

    private CalamitySeal() {
    }

    public static int part(int aspectOrdinal) {
        return 1 << (aspectOrdinal & 3);
    }

    // 注入点没全到位（别的模组改了同一处之类）时整个停用，免得只封一半
    public static boolean available() {
        return available;
    }

    static void setAvailable(boolean value) {
        available = value;
    }

    // mask 可以是 0：封印全解了还在打，客户端照样显示四个已解的图标
    public static void hold(ServerPlayer player, UUID boss, int mask, long now) {
        if (player instanceof FakePlayer || !available) {
            return;
        }
        Sealed holder = HOLDERS.computeIfAbsent(player.getUUID(), id -> new Sealed(player));
        holder.player = player;
        Lease lease = holder.leases.computeIfAbsent(boss, id -> new Lease());
        lease.mask = mask & ALL;
        lease.until = now + LEASE_TICKS;
        if (eagerForTest) {
            settle(player.server, now);
        }
    }

    public static void release(UUID boss, UUID player) {
        Sealed holder = HOLDERS.get(player);
        if (holder != null && holder.leases.remove(boss) != null) {
            refreshNow(holder);
        }
    }

    public static void releaseBoss(UUID boss) {
        for (Sealed holder : HOLDERS.values()) {
            if (holder.leases.remove(boss) != null) {
                refreshNow(holder);
            }
        }
    }

    // 表留到刻末重建，掩码先变，钩子立刻看得到
    private static void refreshNow(Sealed holder) {
        MinecraftServer server = holder.player.server;
        long now = server == null ? 0L : now(server);
        holder.recompute(now);
        send(holder, now);
        if (eagerForTest && server != null) {
            settle(server, now);
        }
    }

    public static long now(MinecraftServer server) {
        return server.getTickCount();
    }

    public static int maskOf(Player player) {
        Sealed holder = HOLDERS.get(player.getUUID());
        return holder == null || holder.player != player ? 0 : holder.mask;
    }

    public static boolean engaged(Player player) {
        Sealed holder = HOLDERS.get(player.getUUID());
        return holder != null && holder.player == player && holder.engaged;
    }

    public static boolean noOne() {
        return serverTable.isEmpty() && clientTable.isEmpty();
    }

    @Nullable
    private static Seat seat(ItemStack stack) {
        Map<ItemStack, Seat> server = serverTable;
        Seat seat = server.isEmpty() ? null : server.get(stack);
        if (seat == null) {
            Map<ItemStack, Seat> client = clientTable;
            seat = client.isEmpty() ? null : client.get(stack);
        }
        return seat;
    }

    public static boolean sealable(Holder<Enchantment> enchantment) {
        return !enchantment.is(EnchantmentTags.CURSE) && !enchantment.is(EXEMPT);
    }

    public static boolean isSealed(ItemStack stack, @Nullable Holder<Enchantment> enchantment, boolean table) {
        if (enchantment == null || noOne()) {
            return false;
        }
        Seat seat = seat(stack);
        if (seat == null || (seat.source().mask() & seat.part()) == 0 || !sealable(enchantment)) {
            return false;
        }
        Player owner = seat.owner();
        if (owner.isRemoved() || owner.isDeadOrDying() || owner.isSpectator() || owner.isCreative()) {
            return false;
        }
        return !table || owner.containerMenu == owner.inventoryMenu;
    }

    public static boolean isSealedStack(ItemStack stack) {
        if (noOne()) {
            return false;
        }
        Seat seat = seat(stack);
        if (seat == null || (seat.source().mask() & seat.part()) == 0) {
            return false;
        }
        Player owner = seat.owner();
        return !owner.isRemoved() && !owner.isDeadOrDying() && !owner.isSpectator() && !owner.isCreative();
    }

    public static int partOf(ItemStack stack) {
        Seat seat = noOne() ? null : seat(stack);
        return seat == null ? 0 : seat.part();
    }

    public static int level(ItemStack stack, Holder<Enchantment> enchantment, int level) {
        if (level <= 0 || noOne()) {
            return level;
        }
        return isSealed(stack, enchantment, false) ? 0 : level;
    }

    public static ItemEnchantments filterEffects(ItemStack stack, ItemEnchantments enchantments) {
        return filter(stack, enchantments, false);
    }

    public static ItemEnchantments filterTable(ItemStack stack, ItemEnchantments enchantments) {
        return filter(stack, enchantments, true);
    }

    private static ItemEnchantments filter(ItemStack stack, ItemEnchantments enchantments, boolean table) {
        if (enchantments == null || enchantments.isEmpty() || noOne() || seat(stack) == null) {
            return enchantments;
        }
        ItemEnchantments.Mutable out = null;
        for (Holder<Enchantment> enchantment : enchantments.keySet()) {
            if (isSealed(stack, enchantment, table)) {
                if (out == null) {
                    out = new ItemEnchantments.Mutable(enchantments);
                }
                out.set(enchantment, 0);
            }
        }
        return out == null ? enchantments : out.toImmutable();
    }

    // 调用方是读出来、改完、写回去，没看见的那几条不能因为封印丢掉
    public static ItemEnchantments restoreHidden(ItemStack stack, ItemEnchantments enchantments) {
        if (enchantments == null || noOne() || seat(stack) == null) {
            return enchantments;
        }
        ItemEnchantments real = stack.getOrDefault(EnchantmentHelper.getComponentType(stack), ItemEnchantments.EMPTY);
        ItemEnchantments.Mutable out = null;
        for (Object2IntMap.Entry<Holder<Enchantment>> entry : real.entrySet()) {
            Holder<Enchantment> enchantment = entry.getKey();
            if (enchantments.getLevel(enchantment) <= 0 && isSealed(stack, enchantment, true)) {
                if (out == null) {
                    out = new ItemEnchantments.Mutable(enchantments);
                }
                out.set(enchantment, entry.getIntValue());
            }
        }
        return out == null ? enchantments : out.toImmutable();
    }

    // 同 NeoForge 扩展接口的默认实现：物品自己给的加上附魔等级事件改过的
    public static int unsealedLevel(ItemStack stack, Holder<Enchantment> enchantment) {
        int level = stack.getItem().getEnchantmentLevel(stack, enchantment);
        return EventHooks.getEnchantmentLevelSpecific(level, stack, enchantment);
    }

    public static ItemEnchantments unsealedEnchantments(ItemStack stack, HolderLookup.RegistryLookup<Enchantment> lookup) {
        return EventHooks.getAllEnchantmentLevels(stack.getItem().getAllEnchantments(stack, lookup), stack, lookup);
    }

    // 挂属性的附魔只在换装备时重算，位置效果只在换装备、走到新方块时重算，封印落下时装备没变，挂着的不会自己掉。
    // 所以直接摘属性、调 stopLocationBasedEffects：走 EnchantmentHelper 会被封印过滤掉，一条也停不了
    private static void syncLocationEffects(Sealed holder, boolean releaseAll) {
        ServerPlayer player = holder.player;
        if (player.isRemoved() || !player.isAlive() || !(player.level() instanceof ServerLevel level)) {
            holder.stopped.clear();
            return;
        }
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack stack = player.getItemBySlot(slot);
            boolean sealed = !releaseAll && !stack.isEmpty() && sealedOnServer(stack, player);
            ItemStack stopped = holder.stopped.get(slot);
            if (sealed) {
                if (stopped != stack) {
                    stopSealedEffects(stack, slot, player);
                    holder.stopped.put(slot, stack);
                }
            } else if (stopped != null) {
                holder.stopped.remove(slot);
                if (stopped == stack) {
                    restoreSealedAttributes(stack, slot, player);
                    EnchantmentHelper.runLocationChangedEffects(level, stack, player, slot);
                }
            }
        }
    }

    private static boolean sealedOnServer(ItemStack stack, Player player) {
        Map<ItemStack, Seat> table = serverTable;
        Seat seat = table.isEmpty() ? null : table.get(stack);
        return seat != null && seat.owner() == player && (seat.source().mask() & seat.part()) != 0
                && !player.isSpectator() && !player.isCreative();
    }

    private static void stopSealedEffects(ItemStack stack, EquipmentSlot slot, ServerPlayer player) {
        ItemEnchantments all = unsealedEnchantments(stack, player.registryAccess().lookupOrThrow(Registries.ENCHANTMENT));
        if (all.isEmpty()) {
            return;
        }
        EnchantedItemInUse use = new EnchantedItemInUse(stack, slot, player);
        for (Object2IntMap.Entry<Holder<Enchantment>> entry : all.entrySet()) {
            Holder<Enchantment> enchantment = entry.getKey();
            if (sealable(enchantment) && enchantment.value().matchingSlot(slot)) {
                for (EnchantmentAttributeEffect effect : enchantment.value().getEffects(EnchantmentEffectComponents.ATTRIBUTES)) {
                    AttributeInstance instance = player.getAttribute(effect.attribute());
                    if (instance != null) {
                        instance.removeModifier(effect.getModifier(entry.getIntValue(), slot).id());
                    }
                }
                enchantment.value().stopLocationBasedEffects(entry.getIntValue(), use, player);
            }
        }
    }

    private static void restoreSealedAttributes(ItemStack stack, EquipmentSlot slot, ServerPlayer player) {
        ItemEnchantments all = unsealedEnchantments(stack, player.registryAccess().lookupOrThrow(Registries.ENCHANTMENT));
        for (Object2IntMap.Entry<Holder<Enchantment>> entry : all.entrySet()) {
            Holder<Enchantment> enchantment = entry.getKey();
            if (sealable(enchantment) && enchantment.value().matchingSlot(slot)) {
                for (EnchantmentAttributeEffect effect : enchantment.value().getEffects(EnchantmentEffectComponents.ATTRIBUTES)) {
                    AttributeInstance instance = player.getAttribute(effect.attribute());
                    if (instance != null) {
                        instance.addOrUpdateTransientModifier(effect.getModifier(entry.getIntValue(), slot));
                    }
                }
            }
        }
    }

    public static void collect(Player player, MaskSource source, Map<ItemStack, Seat> into) {
        Inventory inventory = player.getInventory();
        put(into, inventory.armor.get(3), player, HEAD_CHEST, source);
        put(into, inventory.armor.get(2), player, HEAD_CHEST, source);
        put(into, inventory.armor.get(1), player, LEGS_FEET, source);
        put(into, inventory.armor.get(0), player, LEGS_FEET, source);
        for (ItemStack stack : inventory.offhand) {
            put(into, stack, player, OTHER, source);
        }
        for (int i = 0; i < inventory.items.size(); i++) {
            put(into, inventory.items.get(i), player, i == inventory.selected ? MAIN_HAND : OTHER, source);
        }
        CuriosCompat.forEachEquipped(player, stack -> put(into, stack, player, OTHER, source));
    }

    private static void put(Map<ItemStack, Seat> into, ItemStack stack, Player owner, int part, MaskSource source) {
        if (!stack.isEmpty() && !stack.is(Items.ENCHANTED_BOOK) && !into.containsKey(stack)) {
            into.put(stack, new Seat(owner, part, source));
        }
    }

    public static void publishClient(Map<ItemStack, Seat> table) {
        clientTable = table.isEmpty() ? Map.of() : table;
    }

    static void settle(MinecraftServer server, long now) {
        if (HOLDERS.isEmpty()) {
            if (!serverTable.isEmpty()) {
                serverTable = Map.of();
            }
            return;
        }
        Map<ItemStack, Seat> table = null;
        List<Sealed> seen = new ArrayList<>(HOLDERS.size());
        Iterator<Sealed> it = HOLDERS.values().iterator();
        while (it.hasNext()) {
            Sealed holder = it.next();
            seen.add(holder);
            boolean engaged = holder.recompute(now);
            if (holder.player.isRemoved() && !holder.player.hasDisconnected()) {
                // 重生 / 换维度以后旧对象被删：新对象还没被首领续上，先当解开
                holder.mask = 0;
            }
            send(holder, now);
            if (!engaged) {
                it.remove();
                continue;
            }
            if (holder.mask != 0) {
                if (table == null) {
                    table = new IdentityHashMap<>();
                }
                collect(holder.player, holder, table);
            }
        }
        serverTable = table == null ? Map.of() : table;
        for (Sealed holder : seen) {
            syncLocationEffects(holder, !holder.engaged);
        }
    }

    private static void send(Sealed holder, long now) {
        int state = (holder.engaged ? S2CCalamitySealPacket.ENGAGED : 0) | (holder.mask & ALL);
        boolean beat = holder.engaged && now - holder.lastSent >= HEARTBEAT_TICKS;
        if (state == holder.sentState && !beat) {
            return;
        }
        holder.sentState = state;
        holder.lastSent = now;
        ServerPlayer player = holder.player;
        if (player.connection != null && !player.hasDisconnected()) {
            S2CCalamitySealPacket.send(player, state);
        }
    }

    private static void drop(UUID player, boolean tell) {
        Sealed holder = HOLDERS.remove(player);
        if (holder == null) {
            return;
        }
        holder.leases.clear();
        holder.mask = 0;
        holder.engaged = false;
        if (tell && holder.player.connection != null && !holder.player.hasDisconnected()) {
            S2CCalamitySealPacket.send(holder.player, 0);
        }
        Map<ItemStack, Seat> table = serverTable;
        if (!table.isEmpty()) {
            Map<ItemStack, Seat> next = new IdentityHashMap<>();
            for (Map.Entry<ItemStack, Seat> entry : table.entrySet()) {
                if (!entry.getValue().owner().getUUID().equals(player)) {
                    next.put(entry.getKey(), entry.getValue());
                }
            }
            serverTable = next.isEmpty() ? Map.of() : next;
        }
        syncLocationEffects(holder, true);
    }

    public static void clearAll() {
        HOLDERS.clear();
        serverTable = Map.of();
        clientTable = Map.of();
    }

    public static void setEagerForTest(boolean eager) {
        eagerForTest = eager;
    }

    public static void settleForTest(MinecraftServer server, long now) {
        settle(server, now);
    }

    // 类名、方法名带模块前缀：同一个包里撞名的事件监听器只有一个会被调用
    @EventBusSubscriber(modid = EssentialCraft5.MODID)
    public static final class CalamitySealEvents {

        private CalamitySealEvents() {
        }

        @SubscribeEvent
        public static void calamitySealServerTick(ServerTickEvent.Post event) {
            if ((!HOLDERS.isEmpty() || !serverTable.isEmpty())) {
                settle(event.getServer(), now(event.getServer()));
            }
        }

        @SubscribeEvent
        public static void calamitySealLogout(PlayerEvent.PlayerLoggedOutEvent event) {
            drop(event.getEntity().getUUID(), false);
        }

        @SubscribeEvent
        public static void calamitySealRespawn(PlayerEvent.PlayerRespawnEvent event) {
            drop(event.getEntity().getUUID(), true);
        }

        @SubscribeEvent
        public static void calamitySealDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
            drop(event.getEntity().getUUID(), true);
        }

        // 要先于别的监听器：掉落、不死图腾、保留物品的附魔都按没封算
        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public static void calamitySealDeath(LivingDeathEvent event) {
            if (event.getEntity() instanceof ServerPlayer player && HOLDERS.containsKey(player.getUUID())) {
                drop(player.getUUID(), true);
            }
        }

        @SubscribeEvent
        public static void calamitySealStopped(ServerStoppedEvent event) {
            HOLDERS.clear();
            serverTable = Map.of();
        }
    }

    // 核对前先把两个目标类加载出来，混入插件才有结果
    @EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD)
    public static final class CalamitySealSetup {

        private CalamitySealSetup() {
        }

        @SubscribeEvent
        public static void calamitySealLoadComplete(FMLLoadCompleteEvent event) {
            LOGGER.debug("Calamity Seal hooks: {} / {}", ItemStack.class.getName(), EnchantmentHelper.class.getName());
            boolean complete = CalamitySealMixinStatus.complete();
            setAvailable(complete);
            if (!complete) {
                LOGGER.warn("Calamity Seal is disabled: the enchantment hooks did not all apply ({}).", CalamitySealMixinStatus.describe());
            }
        }
    }
}
