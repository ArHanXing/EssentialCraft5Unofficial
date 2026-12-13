package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.data.StackData;
import com.flameforge.essentialcraft5.registry.ECBuilder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.minecraft.core.registries.BuiltInRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

// 掉落只来自那一格真实破坏算出的那份，保护规则不变，这里只换去处。容器和取料同一套，但不受 allow_container_items 管，那一项只管取料。
// 玩家死了、下线了不碰容器，全交给 giveOrDrop；开着别的界面时也不碰。某只容器的处理器抛异常或余量不像话，这一刻不再往它里面塞。
public final class BuilderSalvage {

    public static final String DISCARD_TAG = "builder_salvage_discard";
    // 配置 discard_max 的上限，也是包里能带的上限
    public static final int HARD_MAX_DISCARD = 64;
    public static final int RECENT_LIMIT = 16;

    private static final Map<UUID, Deque<Item>> RECENT = new HashMap<>();

    private BuilderSalvage() {
    }

    // 丢弃清单里的也记，面板上才看得到、能移出清单
    static void noteRecent(UUID player, List<ItemStack> harvested) {
        if (harvested.isEmpty()) {
            return;
        }
        Deque<Item> recent = RECENT.computeIfAbsent(player, id -> new ArrayDeque<>(RECENT_LIMIT + 1));
        for (ItemStack stack : harvested) {
            if (stack.isEmpty()) {
                continue;
            }
            Item item = stack.getItem();
            if (recent.peekFirst() == item) {
                continue;
            }
            recent.remove(item);
            recent.addFirst(item);
            while (recent.size() > RECENT_LIMIT) {
                recent.removeLast();
            }
        }
    }

    public static List<Item> recent(UUID player) {
        Deque<Item> recent = RECENT.get(player);
        return recent == null ? List.of() : List.copyOf(recent);
    }

    static void forget(UUID player) {
        RECENT.remove(player);
    }

    static void clearAll() {
        RECENT.clear();
    }

    public static boolean active(ItemStack wand) {
        return BuilderModules.has(wand, BuilderModules.Kind.SALVAGE);
    }

    public static List<Item> discardList(ItemStack wand) {
        CompoundTag tag = StackData.peekOrNull(wand);
        if (tag == null || !tag.contains(DISCARD_TAG, Tag.TAG_LIST)) {
            return List.of();
        }
        ListTag list = tag.getList(DISCARD_TAG, Tag.TAG_STRING);
        int max = ECBuilder.Config.salvageDiscardMax();
        Set<Item> out = new LinkedHashSet<>();
        int scan = Math.min(list.size(), HARD_MAX_DISCARD * 2);   // 手改 NBT 塞了一长串没用的项时也只看这么多
        for (int i = 0; i < scan && out.size() < max; i++) {
            Item item = knownItem(ResourceLocation.tryParse(list.getString(i)));
            if (item != null) {
                out.add(item);
            }
        }
        return List.copyOf(out);
    }

    public static void writeDiscard(ItemStack wand, List<Item> items) {
        if (items.isEmpty()) {
            StackData.remove(wand, DISCARD_TAG);
            return;
        }
        ListTag list = new ListTag();
        for (Item item : items) {
            list.add(StringTag.valueOf(String.valueOf(BuiltInRegistries.ITEM.getKey(item))));
        }
        StackData.edit(wand, d -> d.put(DISCARD_TAG, list));
    }

    @Nullable
    public static Item knownItem(@Nullable ResourceLocation id) {
        if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) {
            return null;
        }
        Item item = BuiltInRegistries.ITEM.get(id);
        return item == null || item == Items.AIR ? null : item;
    }

    static Set<Item> discardSet(ItemStack wand) {
        if (!active(wand)) {
            return Set.of();
        }
        List<Item> list = discardList(wand);
        return list.isEmpty() ? Set.of() : Collections.unmodifiableSet(new LinkedHashSet<>(list));
    }

    static List<ItemStack> stash(ServerPlayer player, @Nullable ItemStack wand, List<ItemStack> drops) {
        if (drops.isEmpty() || !player.isAlive() || player.isRemoved() || player.hasDisconnected()
                || !BuilderMaterials.containersUsable(player)) {
            return drops;
        }
        List<BuilderMaterials.Container> containers = BuilderMaterials.listContainers(player, wand);
        if (containers.isEmpty()) {
            return drops;
        }
        List<ItemStack> rest = new ArrayList<>();
        Set<IItemHandler> broken = Collections.newSetFromMap(new IdentityHashMap<>());
        for (ItemStack stack : merge(drops)) {
            ItemStack left = stack;
            for (BuilderMaterials.Container container : containers) {
                IItemHandler handler = container.handler();
                if (broken.contains(handler)) {
                    continue;
                }
                ItemStack after = insert(handler, left);
                if (after == null) {
                    broken.add(handler);   // 这只容器不按规矩来：这一刻不再往里塞，left 照旧往下走
                    continue;
                }
                left = after;
                if (left.isEmpty()) {
                    break;
                }
            }
            if (!left.isEmpty()) {
                rest.add(left);
            }
        }
        return rest;
    }

    // 处理器返回的余量不像话或者抛异常时返回 null：宁可让那一份照旧进背包，也不按不守规矩的处理器多算或少算
    @Nullable
    private static ItemStack insert(IItemHandler handler, ItemStack stack) {
        ItemStack returned;
        try {
            returned = ItemHandlerHelper.insertItemStacked(handler, stack.copy(), false);
        } catch (RuntimeException e) {
            return null;
        }
        if (returned.isEmpty()) {
            return ItemStack.EMPTY;
        }
        if (returned.getCount() > stack.getCount() || !ItemStack.isSameItemSameComponents(returned, stack)) {
            return null;
        }
        return returned.copy();
    }

    static List<ItemStack> merge(List<ItemStack> drops) {
        List<ItemStack> merged = new ArrayList<>();
        for (ItemStack drop : drops) {
            ItemStack rest = drop.copy();
            for (ItemStack stack : merged) {
                if (rest.isEmpty()) {
                    break;
                }
                if (stack.getCount() < stack.getMaxStackSize() && ItemStack.isSameItemSameComponents(stack, rest)) {
                    int move = Math.min(rest.getCount(), stack.getMaxStackSize() - stack.getCount());
                    stack.grow(move);
                    rest.shrink(move);
                }
            }
            if (!rest.isEmpty()) {
                merged.add(rest);
            }
        }
        return merged;
    }
}
