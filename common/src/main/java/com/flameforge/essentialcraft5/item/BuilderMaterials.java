package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.compat.CuriosCompat;
import com.flameforge.essentialcraft5.registry.ECBuilder;
import com.flameforge.essentialcraft5.util.ECItemEntities;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

// 副手排在背包后面：副手那叠留着，下一单还按它选材料。随身容器只看一层，只认 Forge 物品处理能力，不认具体模组。
// 只在服务端、同一段同步代码里 find、take、giveBack；上次命中的位置只在同一刻里先看，跨刻重新列容器（容器可能被扔掉、挪走）。
public final class BuilderMaterials {

    private BuilderMaterials() {
    }

    public static boolean isPlainMaterial(ItemStack stack, @Nullable Item material) {
        if (material == null || stack.isEmpty() || !stack.is(material)) {
            return false;
        }
        CompoundTag tag = stack.getTag();
        return tag == null || tag.isEmpty();
    }

    public static final class Location {
        final int slot;
        @Nullable
        final ItemStack container;
        @Nullable
        final IItemHandler handler;
        final int handlerSlot;
        @Nullable
        final ItemStack source;

        private Location(int slot, @Nullable ItemStack container, @Nullable IItemHandler handler, int handlerSlot, @Nullable ItemStack source) {
            this.slot = slot;
            this.container = container;
            this.handler = handler;
            this.handlerSlot = handlerSlot;
            this.source = source;
        }

        public boolean fromContainer() {
            return handler != null;
        }
    }

    public static final class Cursor {
        final Map<Item, Location> recent = new IdentityHashMap<>(4);
        // 混铺时某一种用完后不再每格重扫；同一刻里能让它重新出现的只有事件监听器往背包里塞东西，等下一刻再认
        final Set<Item> missing = Collections.newSetFromMap(new IdentityHashMap<>());
        long tick = Long.MIN_VALUE;
        @Nullable
        List<Container> containers;
        long containersTick = Long.MIN_VALUE;
        final Set<IItemHandler> skipped = Collections.newSetFromMap(new IdentityHashMap<>());

        public void skip(@Nullable Location location) {
            if (location != null && location.handler != null) {
                skipped.add(location.handler);
            }
            recent.clear();
            missing.clear();
        }
    }

    record Container(ItemStack stack, IItemHandler handler) {
    }

    static ItemStack slotStack(Inventory inventory, int slot) {
        return slot < inventory.items.size() ? inventory.items.get(slot) : inventory.offhand.get(0);
    }

    @Nullable
    public static Location find(ServerPlayer player, @Nullable Item material, Cursor cursor, @Nullable ItemStack wand, long tick) {
        if (material == null) {
            return null;
        }
        Inventory inventory = player.getInventory();
        if (cursor.tick != tick) {
            cursor.recent.clear();
            cursor.missing.clear();
            cursor.tick = tick;
        }
        if (cursor.missing.contains(material)) {
            return null;
        }
        Location last = cursor.recent.get(material);
        if (last != null && stillThere(last, inventory, material)) {
            return last;
        }
        for (int slot = 0; slot <= inventory.items.size(); slot++) {
            ItemStack stack = slotStack(inventory, slot);
            if (isPlainMaterial(stack, material)) {
                return remember(cursor, material, new Location(slot, null, null, -1, stack));
            }
        }
        if (!ECBuilder.Config.allowContainerItems() || !containersUsable(player)) {
            cursor.missing.add(material);
            return null;
        }
        for (Container container : containers(player, cursor, wand, tick)) {
            IItemHandler handler = container.handler();
            if (cursor.skipped.contains(handler)) {
                continue;
            }
            int slots = handler.getSlots();
            for (int i = 0; i < slots; i++) {
                if (isPlainMaterial(handler.getStackInSlot(i), material)) {
                    return remember(cursor, material, new Location(-1, container.stack(), handler, i, null));
                }
            }
        }
        cursor.missing.add(material);
        return null;
    }

    // 开着别的界面时不动随身容器：有的背包类容器的界面拿着内容的一份副本，关界面时整份写回物品，
    // 界面开着时经处理能力取走、塞进的东西会被盖掉（取料变成复制、回收变成丢失）。
    static boolean containersUsable(Player player) {
        return player.containerMenu == player.inventoryMenu;
    }

    private static Location remember(Cursor cursor, Item material, Location location) {
        cursor.recent.put(material, location);
        return location;
    }

    private static boolean stillThere(Location location, Inventory inventory, Item material) {
        if (location.handler == null) {
            ItemStack stack = slotStack(inventory, location.slot);
            return stack == location.source && isPlainMaterial(stack, material);
        }
        return location.container != null && location.container.getCount() == 1
                && location.handlerSlot < location.handler.getSlots()
                && isPlainMaterial(location.handler.getStackInSlot(location.handlerSlot), material);
    }

    public static ItemStack take(ServerPlayer player, Location location, Item material) {
        if (location.handler == null) {
            ItemStack stack = slotStack(player.getInventory(), location.slot);
            if (stack != location.source || !isPlainMaterial(stack, material)) {
                return ItemStack.EMPTY;
            }
            return stack.split(1);
        }
        ItemStack taken = location.handler.extractItem(location.handlerSlot, 1, false);
        if (taken.isEmpty()) {
            return ItemStack.EMPTY;
        }
        if (taken.getCount() != 1 || !isPlainMaterial(taken, material)) {
            giveBack(player, location, taken);
            return ItemStack.EMPTY;
        }
        return taken;
    }

    // 放置事件里玩家被踢下线的，背包已经存过盘，直接掉在原地、不塞回去
    public static void giveBack(ServerPlayer player, Location location, ItemStack taken) {
        if (taken.isEmpty()) {
            return;
        }
        if (player.hasDisconnected() || player.isRemoved()) {
            ECItemEntities.giveOrDrop(player, taken);
            return;
        }
        if (location.handler == null) {
            ItemStack stack = slotStack(player.getInventory(), location.slot);
            if (stack == location.source && !stack.isEmpty() && ItemStack.isSameItemSameTags(stack, taken)
                    && stack.getCount() + taken.getCount() <= stack.getMaxStackSize()) {
                stack.grow(taken.getCount());
                return;
            }
            ECItemEntities.giveOrDrop(player, taken);
            return;
        }
        ItemStack rest = location.handler.insertItem(location.handlerSlot, taken, false);
        if (!rest.isEmpty()) {
            ECItemEntities.giveOrDrop(player, rest);
        }
    }

    // 容器里的料要取得出来才算，准星下的「持有」和开工前「料够不够」都按这个数。
    // 只试第一格：各格规则一般一样，逐格试开销要翻几十倍；规则按格不同的以施工时真取为准，取不出时这一单不再看这只容器。
    public static long[] count(Player player, @Nullable Item material, @Nullable ItemStack wand) {
        long[] result = new long[2];
        if (material == null) {
            return result;
        }
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot <= inventory.items.size(); slot++) {
            ItemStack stack = slotStack(inventory, slot);
            if (isPlainMaterial(stack, material)) {
                result[0] += stack.getCount();
            }
        }
        if (ECBuilder.Config.allowContainerItems()) {
            for (Container container : listContainers(player, wand)) {
                result[1] += countTakeable(container.handler(), material);
            }
        }
        return result;
    }

    static long countTakeable(IItemHandler handler, Item material) {
        long sum = 0;
        boolean probed = false;
        int slots = handler.getSlots();
        for (int i = 0; i < slots; i++) {
            ItemStack stack = handler.getStackInSlot(i);
            if (!isPlainMaterial(stack, material)) {
                continue;
            }
            if (!probed) {
                probed = true;
                ItemStack trial = handler.extractItem(i, 1, true);
                if (trial.getCount() != 1 || !isPlainMaterial(trial, material)) {
                    return 0;
                }
            }
            sum += stack.getCount();
        }
        return sum;
    }

    public record Stock(Item item, long body, long box) {
        public long total() {
            return body + box;
        }
    }

    public record Stocks(List<Stock> list, boolean truncated, boolean containersSeen) {
    }

    public static Stocks stocks(Player player, @Nullable ItemStack wand, int limit) {
        Map<Item, long[]> counts = new LinkedHashMap<>();
        Map<Item, Boolean> usable = new IdentityHashMap<>();
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot <= inventory.items.size(); slot++) {
            ItemStack stack = slotStack(inventory, slot);
            if (stockable(stack, usable)) {
                counts.computeIfAbsent(stack.getItem(), item -> new long[2])[0] += stack.getCount();
            }
        }
        boolean seen = ECBuilder.Config.allowContainerItems() && containersUsable(player);
        if (seen) {
            for (Container container : listContainers(player, wand)) {
                IItemHandler handler = container.handler();
                Map<Item, Long> inThis = new IdentityHashMap<>();
                Set<Item> refused = Collections.newSetFromMap(new IdentityHashMap<>());
                int slots = handler.getSlots();
                for (int i = 0; i < slots; i++) {
                    ItemStack stack = handler.getStackInSlot(i);
                    if (!stockable(stack, usable)) {
                        continue;
                    }
                    Item item = stack.getItem();
                    if (refused.contains(item)) {
                        continue;
                    }
                    if (!inThis.containsKey(item)) {
                        ItemStack trial = handler.extractItem(i, 1, true);
                        if (trial.getCount() != 1 || !isPlainMaterial(trial, item)) {
                            refused.add(item);
                            continue;
                        }
                    }
                    inThis.merge(item, (long) stack.getCount(), Long::sum);
                }
                inThis.forEach((item, n) -> counts.computeIfAbsent(item, key -> new long[2])[1] += n);
            }
        }
        List<Stock> list = new ArrayList<>(counts.size());
        counts.forEach((item, n) -> list.add(new Stock(item, n[0], n[1])));
        list.sort(Comparator.comparingLong(Stock::total).reversed()
                .thenComparing(stock -> String.valueOf(ForgeRegistries.ITEMS.getKey(stock.item()))));
        boolean truncated = list.size() > limit;
        return new Stocks(truncated ? List.copyOf(list.subList(0, limit)) : List.copyOf(list), truncated, seen);
    }

    private static boolean stockable(ItemStack stack, Map<Item, Boolean> cache) {
        if (stack.isEmpty() || !(stack.getItem() instanceof BlockItem blockItem)) {
            return false;
        }
        CompoundTag tag = stack.getTag();
        if (tag != null && !tag.isEmpty()) {
            return false;
        }
        return cache.computeIfAbsent(stack.getItem(), item -> {
            Block block = blockItem.getBlock();
            return BuilderMix.usableBlock(ForgeRegistries.BLOCKS.getKey(block)) == block;
        });
    }

    private static List<Container> containers(ServerPlayer player, Cursor cursor, @Nullable ItemStack wand, long tick) {
        if (cursor.containers == null || cursor.containersTick != tick) {
            cursor.containers = listContainers(player, wand);
            cursor.containersTick = tick;
        }
        return cursor.containers;
    }

    static List<Container> listContainers(Player player, @Nullable ItemStack wand) {
        List<Container> list = new ArrayList<>();
        Inventory inventory = player.getInventory();
        for (ItemStack stack : inventory.items) {
            addContainer(list, stack, wand);
        }
        addContainer(list, inventory.offhand.get(0), wand);
        for (ItemStack stack : inventory.armor) {
            addContainer(list, stack, wand);
        }
        CuriosCompat.forEachEquipped(player, stack -> addContainer(list, stack, wand));
        return list;
    }

    private static void addContainer(List<Container> list, ItemStack stack, @Nullable ItemStack wand) {
        if (stack.isEmpty() || stack.getCount() != 1 || stack == wand || stack.getItem() instanceof MagicalBuilderItem
                || stack.is(ECBuilder.BUILDER_CONTAINER_BLACKLIST)) {
            return;
        }
        stack.getCapability(ForgeCapabilities.ITEM_HANDLER).ifPresent(handler -> {
            for (Container existing : list) {
                if (existing.handler() == handler) {
                    return;   // 同一个处理器（有的物品在两处都报同一份内容）只算一次
                }
            }
            list.add(new Container(stack, handler));
        });
    }
}
