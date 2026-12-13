package com.flameforge.essentialcraft5.shim.core.trinkets.migration;

import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

import com.flameforge.essentialcraft5.shim.curios.api.CuriosApi;
import com.flameforge.essentialcraft5.shim.curios.api.type.inventory.IDynamicStackHandler;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

final class CuriosTransfer {
    private static final Logger LOGGER = LoggerFactory.getLogger("essentialcraft5/trinkets");
    private static final Set<String> ROW_KEYS = Set.of("Identifier", "StacksHandler");
    private static final Set<String> HANDLER_KEYS = Set.of("SavedBaseSize", "Stacks", "Cosmetics", "Renders",
            "HasCosmetic", "Visible", "RenderToggle", "DropRule", "ActiveStates", "PersistentModifiers", "CachedModifiers");
    private static final Set<String> STORAGE_KEYS = Set.of("Size", "Items");

    private CuriosTransfer() {
    }

    static boolean move(ServerPlayer player, Tag source) {
        if (!(source instanceof CompoundTag root) || !(root.get("Curios") instanceof ListTag groups)) {
            return false;
        }
        boolean finished = root.size() == 1;
        Set<String> names = new HashSet<>();
        Set<String> conflicts = new HashSet<>();
        for (Tag value : groups) {
            if (value instanceof CompoundTag row && !names.add(row.getString("Identifier"))) {
                conflicts.add(row.getString("Identifier"));
            }
        }
        for (Tag value : groups) {
            if (!(value instanceof CompoundTag row) || row.getString("Identifier").isBlank()
                    || conflicts.contains(row.getString("Identifier"))
                    || !(row.get("StacksHandler") instanceof CompoundTag handler)) {
                finished = false;
                continue;
            }
            Set<Integer> disabled = new HashSet<>();
            if (!readFlags(handler, "ActiveStates", "ActiveState", disabled)) {
                finished = false;
                continue;
            }
            String identifier = row.getString("Identifier");
            IDynamicStackHandler slots = CuriosApi.getCuriosInventory(player).resolve()
                    .flatMap(inventory -> inventory.getStacksHandler(identifier))
                    .map(group -> group.getStacks()).orElse(null);
            boolean worn = transfer(player, identifier, handler.get("Stacks"), slots, disabled);
            // Trinkets 没有装饰栏，不能把装饰物和停用格意外变成生效的饰品。
            boolean cosmetic = !handler.contains("Cosmetics") || transfer(player, identifier, handler.get("Cosmetics"), null, Set.of());
            finished &= worn && cosmetic && ROW_KEYS.containsAll(row.getAllKeys())
                    && HANDLER_KEYS.containsAll(handler.getAllKeys()) && readFlags(handler, "Renders", "Render", null);
        }
        return finished;
    }

    private static boolean readFlags(CompoundTag handler, String key, String flag, Set<Integer> disabled) {
        if (!handler.contains(key)) {
            return true;
        }
        if (!(handler.get(key) instanceof CompoundTag flags) || !(flags.get(key) instanceof ListTag list)
                || !Set.of("Size", key).containsAll(flags.getAllKeys())) {
            return false;
        }
        for (Tag value : list) {
            if (!(value instanceof CompoundTag entry) || entry.size() != 2 || !entry.contains("Slot", Tag.TAG_INT)
                    || !entry.contains(flag, Tag.TAG_BYTE) || entry.getInt("Slot") < 0) {
                return false;
            }
            if (disabled != null && !entry.getBoolean(flag)) {
                disabled.add(entry.getInt("Slot"));
            }
        }
        return true;
    }

    private static boolean transfer(ServerPlayer player, String identifier, Tag storage, IDynamicStackHandler slots,
                                    Set<Integer> disabled) {
        if (!(storage instanceof CompoundTag contents)) {
            return false;
        }
        if (contents.isEmpty()) {
            return true;
        }
        if (!(contents.get("Items") instanceof ListTag items)) {
            return false;
        }
        // 旧物品栏一个位置只能有一份。重复记录无法确定哪份有效，全部留在原处。
        Set<Integer> seen = new HashSet<>();
        Set<Integer> conflicts = new HashSet<>();
        for (Tag value : items) {
            if (value instanceof CompoundTag raw && raw.contains("Slot", Tag.TAG_INT) && !seen.add(raw.getInt("Slot"))) {
                conflicts.add(raw.getInt("Slot"));
            }
        }
        Map<CompoundTag, ItemStack> decoded = new IdentityHashMap<>();
        // 先给能回原位的物品留位，再处理缩容留下的高编号格。
        for (int pass = slots == null ? 1 : 0; pass < 2; pass++) {
            for (int i = 0; i < items.size();) {
                if (items.get(i) instanceof CompoundTag raw && !conflicts.contains(raw.getInt("Slot"))) {
                    try {
                        ItemStack stack = decoded.computeIfAbsent(raw, tag -> read(player, identifier, tag));
                        if (deliver(player, raw, stack, slots, disabled, pass == 0)) {
                            items.remove(i);
                            continue;
                        }
                    } catch (RuntimeException error) {
                        decoded.put(raw, ItemStack.EMPTY);
                        LOGGER.warn("Kept unreadable Curios item {} at slot {} for {}",
                                raw.getString("id"), raw.getInt("Slot"), player.getUUID(), error);
                    }
                }
                i++;
            }
        }
        return items.isEmpty() && STORAGE_KEYS.containsAll(contents.getAllKeys());
    }

    private static ItemStack read(ServerPlayer player, String identifier, CompoundTag raw) {
        ItemStack stack = StoredStack.read(player, raw);
        if (stack.isEmpty() || stack.getCount() > stack.getMaxStackSize()) {
            LOGGER.warn("Kept unrecognized Curios item {} in {} slot {} for {} ({}); it stays in the old data",
                    raw.getString("id"), identifier, raw.get("Slot"), player.getGameProfile().getName(), player.getUUID());
        }
        return stack;
    }

    private static boolean deliver(ServerPlayer player, CompoundTag raw, ItemStack stack, IDynamicStackHandler slots,
                                   Set<Integer> disabled, boolean originalOnly) {
        int original = raw.getInt("Slot");
        boolean wearable = slots != null && !disabled.contains(original);
        if (originalOnly && (!wearable || original < 0 || original >= slots.getSlots())) {
            return false;
        }
        if (stack.isEmpty() || stack.getCount() > stack.getMaxStackSize()) {
            return false;
        }
        if (originalOnly) {
            return stack.getCount() == 1 && equip(slots, original, stack);
        }
        if (wearable && stack.getCount() == 1) {
            for (int i = 0; i < slots.getSlots(); i++) {
                if (i != original && equip(slots, i, stack)) {
                    return true;
                }
            }
        }
        return storeOrDrop(player, raw, stack);
    }

    private static boolean equip(IDynamicStackHandler slots, int index, ItemStack stack) {
        if (!slots.getStackInSlot(index).isEmpty() || !slots.isItemValid(index, stack)) {
            return false;
        }
        // 校验事件也可能更改格子，不能覆盖它新放进去的物品。
        if (index >= slots.getSlots() || !slots.getStackInSlot(index).isEmpty()) {
            return false;
        }
        slots.setStackInSlot(index, stack);
        if (ItemStack.matches(slots.getStackInSlot(index), stack)) {
            return true;
        }
        // 接下来会把同一个栈送进背包，格子里不能留着它的引用。
        slots.setStackInSlot(index, ItemStack.EMPTY);
        return false;
    }

    private static boolean storeOrDrop(ServerPlayer player, CompoundTag raw, ItemStack stack) {
        Inventory inventory = player.getInventory();
        // 创造玩家的 Inventory.add 会把放不下的余量当成已接收。
        for (int pass = 0; pass < 2; pass++) {
            for (int slot = 0; slot < inventory.items.size(); slot++) {
                ItemStack present = inventory.items.get(slot);
                if (present.isEmpty() != (pass == 1)
                        || !present.isEmpty() && !ItemStack.isSameItemSameTags(present, stack)) {
                    continue;
                }
                int space = Math.min(inventory.getMaxStackSize(), stack.getMaxStackSize()) - present.getCount();
                int moved = Math.min(space, stack.getCount());
                if (moved <= 0) {
                    continue;
                }
                if (present.isEmpty()) {
                    inventory.setItem(slot, stack.copyWithCount(moved));
                } else {
                    present.grow(moved);
                }
                stack.shrink(moved);
                StoredStack.count(raw, stack.getCount());
                inventory.setChanged();
                if (stack.isEmpty()) {
                    return true;
                }
            }
        }
        ItemEntity drop = new ItemEntity(player.serverLevel(), player.getX(), player.getY(), player.getZ(), stack);
        drop.setDefaultPickUpDelay();
        drop.setTarget(player.getUUID());
        // 生成可能被其他模组取消。此时旧档中只保留还没送到的余量。
        return player.serverLevel().addFreshEntity(drop);
    }
}
