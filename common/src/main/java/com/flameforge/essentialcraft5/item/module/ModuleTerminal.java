package com.flameforge.essentialcraft5.item.module;

import com.flameforge.essentialcraft5.item.ComputerSealField;
import com.flameforge.essentialcraft5.item.armor.ArmorParts;
import com.flameforge.essentialcraft5.network.C2SComputerTerminalPacket;
import com.flameforge.essentialcraft5.network.S2CComputerTerminalPacket.ModulePanel;
import com.flameforge.essentialcraft5.network.S2CComputerTerminalPacket.ModuleRow;
import com.flameforge.essentialcraft5.util.ECItemEntities;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

// 不信包里的任何东西：part、slot、能不能开关都在服务端重新核；两种动作同一人 ACTION_MIN_INTERVAL 刻内只认一次，做成了才记时间。
// 包里带着界面上那一行的注册名，这一格现在装的不是它（拆掉一块后面的往前挪、新名单还没到）就什么都不改，回一份新名单，不然拆掉的不是玩家点的那块。
// 拆是先删 NBT 再同一刻给模块物品，模块只在 NBT 里存一份，不会复制；认不出的只删、不给。
public final class ModuleTerminal {

    public static final int ACTION_MIN_INTERVAL = 5;

    public enum Result {
        OK,
        SPECTATOR,
        TOO_FAST,
        BAD_PART,
        NOT_WORN,
        EMPTY_SLOT,
        NOT_TOGGLEABLE,
        STALE
    }

    private static final Map<Player, Long> LAST_ACTION = new WeakHashMap<>();
    // 限频：免得一直发过期的包换终端数据
    private static final Map<Player, Long> LAST_STALE_REPLY = new WeakHashMap<>();

    private ModuleTerminal() {
    }

    @Nullable
    public static ArmorItem.Type part(int index) {
        ArmorItem.Type[] types = ArmorParts.player();
        return index >= 0 && index < types.length ? types[index] : null;
    }

    @Nullable
    public static Result handle(ServerPlayer player, C2SComputerTerminalPacket packet) {
        if (packet.action() == C2SComputerTerminalPacket.MODULE_TOGGLE) {
            return toggle(player, packet.part(), packet.slot(), packet.module());
        }
        if (packet.action() == C2SComputerTerminalPacket.MODULE_REMOVE) {
            return remove(player, packet.part(), packet.slot(), packet.module());
        }
        return null;
    }

    public static Result toggle(ServerPlayer player, int partIndex, int slot) {
        return toggle(player, partIndex, slot, null);
    }

    public static Result toggle(ServerPlayer player, int partIndex, int slot, @Nullable String expected) {
        Target target = target(player, partIndex, slot, expected);
        if (target.result != null) {
            return target.result;
        }
        ArmorModules.Installed installed = installedAt(target.armor, slot);
        ModuleType type = installed == null ? null : installed.type();
        if (type == null || !type.toggleable()) {
            return Result.NOT_TOGGLEABLE;
        }
        if (!ArmorModules.setOn(target.armor, slot, !installed.on())) {
            return Result.NOT_TOGGLEABLE;
        }
        done(player);
        return Result.OK;
    }

    public static Result remove(ServerPlayer player, int partIndex, int slot) {
        return remove(player, partIndex, slot, null);
    }

    public static Result remove(ServerPlayer player, int partIndex, int slot, @Nullable String expected) {
        Target target = target(player, partIndex, slot, expected);
        if (target.result != null) {
            return target.result;
        }
        ResourceLocation id = ArmorModules.remove(target.armor, slot);
        if (id != null) {
            ModuleType type = ArmorModules.get(id);
            Item item = type != null ? type.item() : Items.AIR;
            if (item != Items.AIR) {
                ECItemEntities.giveOrDrop(player, new ItemStack(item));
            }
        }
        done(player);
        return Result.OK;
    }

    private record Target(@Nullable Result result, ItemStack armor) {
    }

    private static Target target(ServerPlayer player, int partIndex, int slot, @Nullable String expected) {
        if (player.isSpectator()) {
            return new Target(Result.SPECTATOR, ItemStack.EMPTY);
        }
        long time = player.level().getGameTime();
        Long last = LAST_ACTION.get(player);
        if (last != null && time - last >= 0 && time - last < ACTION_MIN_INTERVAL) {
            return new Target(Result.TOO_FAST, ItemStack.EMPTY);
        }
        ArmorItem.Type part = part(partIndex);
        if (part == null) {
            return new Target(Result.BAD_PART, ItemStack.EMPTY);
        }
        ItemStack armor = player.getItemBySlot(part.getSlot());
        if (!ModuleCache.isModularPiece(armor, part)) {
            return new Target(Result.NOT_WORN, ItemStack.EMPTY);
        }
        if (!ArmorModules.hasSlot(armor, slot)) {
            return new Target(Result.EMPTY_SLOT, ItemStack.EMPTY);
        }
        if (expected != null) {
            ArmorModules.Installed installed = installedAt(armor, slot);
            if (installed == null || !installed.id().toString().equals(expected)) {
                staleReply(player, time);
                return new Target(Result.STALE, ItemStack.EMPTY);
            }
        }
        return new Target(null, armor);
    }

    private static void staleReply(ServerPlayer player, long time) {
        Long last = LAST_STALE_REPLY.get(player);
        if (last != null && time - last >= 0 && time - last < ACTION_MIN_INTERVAL) {
            return;
        }
        LAST_STALE_REPLY.put(player, time);
        ComputerSealField.sendTerminal(player);
    }

    @Nullable
    private static ArmorModules.Installed installedAt(ItemStack armor, int slot) {
        for (ArmorModules.Installed installed : ArmorModules.installed(armor)) {
            if (installed.slot() == slot) {
                return installed;
            }
        }
        return null;
    }

    private static void done(ServerPlayer player) {
        LAST_ACTION.put(player, player.level().getGameTime());
        ModuleCache.invalidate(player);
        ComputerSealField.sendTerminal(player);
    }

    public static ModulePanel panel(ServerPlayer player) {
        ModuleCache.Snapshot snapshot = ModuleCache.get(player);
        byte[] slots = new byte[4];
        for (ArmorItem.Type part : ArmorParts.player()) {
            slots[part.ordinal()] = (byte) snapshot.slotCount(part);
        }
        List<ModuleRow> rows = new ArrayList<>();
        long available = -1L;
        for (ModuleCache.Slot slot : snapshot.slots()) {
            ModuleCache.Status status = slot.status();
            ModuleType type = slot.type();
            int cooldown = 0;
            if (status == ModuleCache.Status.ACTIVE && type != null) {
                cooldown = ModuleCooldowns.remaining(player, type);
                if (type.mruPerSecond() > 0 && !ModuleTicker.powered(player, type)) {
                    status = ModuleTicker.unpaid(player, type) ? ModuleCache.Status.NO_POWER : ModuleCache.Status.PENDING;
                } else if (cooldown > 0) {
                    status = ModuleCache.Status.COOLDOWN;
                } else if (type.mruPerUse() > 0) {
                    if (available < 0L) {
                        available = ModuleTicker.availableMru(player);
                    }
                    if (available < type.mruPerUse()) {
                        status = ModuleCache.Status.NO_POWER;
                    }
                }
            } else if (type != null) {
                cooldown = ModuleCooldowns.remaining(player, type);
            }
            rows.add(new ModuleRow((byte) slot.part().ordinal(), (byte) slot.index(), slot.id(), (byte) status.ordinal(), slot.on(), cooldown));
        }
        return new ModulePanel(snapshot.fullSet(), snapshot.requireFullSet(), slots, ModuleTicker.paidPerSecond(player), rows);
    }

    public static void forgetForTest(Player player) {
        LAST_ACTION.remove(player);
        LAST_STALE_REPLY.remove(player);
    }

    static void clear() {
        LAST_ACTION.clear();
        LAST_STALE_REPLY.clear();
    }
}
