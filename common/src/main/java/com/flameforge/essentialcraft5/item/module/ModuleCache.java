package com.flameforge.essentialcraft5.item.module;

import com.flameforge.essentialcraft5.item.armor.ArmorParts;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

// 两端各一份 WeakHashMap，热事件里只问 active；终端开关、拆模块是就地改 NBT、物品对象不变，要由 ModuleTerminal 当场作废。
// 冷却不在这里看，冷却中的模块照样算生效，触发前由模块自己问 ModuleCooldowns；客户端不知道电扣没扣成，按格子状态算。
public final class ModuleCache {

    public static final int MAX_AGE = 20;

    // 终端包按序号传，只往末尾加
    public enum Status {
        ACTIVE,
        OFF,
        NO_POWER,
        COOLDOWN,
        INCOMPLETE,
        DISABLED,
        DUPLICATE,
        OVERFLOW,
        UNKNOWN,
        PENDING;

        public static Status of(byte b) {
            Status[] values = values();
            return b >= 0 && b < values.length ? values[b] : UNKNOWN;
        }
    }

    public record Slot(ArmorItem.Type part, int index, ResourceLocation id, @Nullable ModuleType type, boolean on, Status status) {
    }

    public record Snapshot(long builtAt, int generation, ItemStack[] pieces, boolean fullSet, boolean requireFullSet, int[] slotCounts,
                           List<Slot> slots, Set<ModuleType> eligible) {

        public boolean worn(ArmorItem.Type part) {
            return slotCounts[part.ordinal()] >= 0;
        }

        public int slotCount(ArmorItem.Type part) {
            return slotCounts[part.ordinal()];
        }

        public boolean isEmpty() {
            return slots.isEmpty();
        }
    }

    // 两端各一份不共享（单人游戏两边同时在跑）；服务端那份几个维度的线程都会查，带同步
    private static final Map<Player, Snapshot> SERVER_CACHE = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Player, Snapshot> CLIENT_CACHE = new WeakHashMap<>();

    private ModuleCache() {
    }

    public static boolean active(Player player, ModuleType type) {
        if (!get(player).eligible().contains(type)) {
            return false;
        }
        if (player.level().isClientSide || type.mruPerSecond() <= 0) {
            return true;
        }
        return ModuleTicker.powered(player, type);
    }

    public static boolean eligible(Player player, ModuleType type) {
        return get(player).eligible().contains(type);
    }

    public static int activeCount(Player player) {
        int n = 0;
        for (ModuleType type : get(player).eligible()) {
            if (active(player, type)) {
                n++;
            }
        }
        return n;
    }

    public static Snapshot get(Player player) {
        Map<Player, Snapshot> cache = player.level().isClientSide ? CLIENT_CACHE : SERVER_CACHE;
        long now = player.level().getGameTime();
        Snapshot snapshot = cache.get(player);
        if (snapshot == null || !valid(snapshot, player, now)) {
            snapshot = build(player, now);
            cache.put(player, snapshot);
        }
        return snapshot;
    }

    public static void invalidate(Player player) {
        (player.level().isClientSide ? CLIENT_CACHE : SERVER_CACHE).remove(player);
    }

    static void clearServer() {
        SERVER_CACHE.clear();
    }

    private static boolean valid(Snapshot snapshot, Player player, long now) {
        if (snapshot.generation() != ModuleConfig.generation() || now < snapshot.builtAt() || now - snapshot.builtAt() > MAX_AGE) {
            return false;
        }
        ArmorItem.Type[] parts = ArmorParts.player();
        for (int i = 0; i < parts.length; i++) {
            if (snapshot.pieces()[i] != player.getItemBySlot(parts[i].getSlot())) {
                return false;
            }
        }
        return true;
    }

    public static Snapshot build(Player player, long now) {
        ModuleConfig.Values cfg = ModuleConfig.values();
        int generation = ModuleConfig.generation();
        ArmorItem.Type[] parts = ArmorParts.player();
        ItemStack[] pieces = new ItemStack[parts.length];
        int[] counts = new int[parts.length];
        Arrays.fill(counts, -1);
        boolean fullSet = true;
        boolean any = false;
        for (int i = 0; i < parts.length; i++) {
            ItemStack stack = player.getItemBySlot(parts[i].getSlot());
            pieces[i] = stack;
            if (isModularPiece(stack, parts[i])) {
                counts[i] = ArmorModules.slots(stack);
                any |= ArmorModules.count(stack) > 0;
            } else {
                fullSet = false;
            }
        }
        if (!any) {
            return new Snapshot(now, generation, pieces, fullSet, cfg.requireFullSet(), counts, List.of(), Set.of());
        }
        List<Slot> slots = new ArrayList<>();
        Set<ModuleType> eligible = new LinkedHashSet<>();
        for (int i = 0; i < parts.length; i++) {
            if (counts[i] < 0) {
                continue;
            }
            ArmorItem.Type part = parts[i];
            for (ArmorModules.Installed installed : ArmorModules.installed(pieces[i])) {
                ModuleType type = installed.type();
                Status status;
                if (type == null || !type.fits(part)) {
                    status = Status.UNKNOWN;
                } else if (installed.slot() >= counts[i]) {
                    status = Status.OVERFLOW;
                } else if (cfg.isDisabled(type.id())) {
                    status = Status.DISABLED;
                } else if (!installed.on()) {
                    status = Status.OFF;
                } else if (cfg.requireFullSet() && !fullSet) {
                    status = Status.INCOMPLETE;
                } else if (eligible.contains(type)) {
                    status = Status.DUPLICATE;
                } else {
                    status = Status.ACTIVE;
                    eligible.add(type);
                }
                slots.add(new Slot(part, installed.slot(), installed.id(), type, installed.on(), status));
            }
        }
        return new Snapshot(now, generation, pieces, fullSet, cfg.requireFullSet(), counts, Collections.unmodifiableList(slots),
                Collections.unmodifiableSet(eligible));
    }

    public static boolean isModularPiece(ItemStack stack, ArmorItem.Type part) {
        return stack.getItem() instanceof IModularArmor && stack.getItem() instanceof ArmorItem armor && armor.getType() == part;
    }
}
