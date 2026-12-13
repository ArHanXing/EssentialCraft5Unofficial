package com.flameforge.essentialcraft5.item.module;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.ECCapabilities;
import com.flameforge.essentialcraft5.api.IMRUHandlerItem;
import com.flameforge.essentialcraft5.mru.MRUDrain;
import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

// 先算后扣：加上这一块还付得起才算进去，记完一次扣清。
// 刚打开的不在当刻补记一次账：相位锚本来就按自己的整秒跑，当刻扣了也不会更早生效，一秒里连着开关、换装还会重复收费。
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class ModuleTicker {

    public static final int INTERVAL = 20;
    // 错开的记账、服务端掉刻不至于让模块闪一下
    public static final int GRACE = 5;
    public static final ResourceLocation GUIDE_MODULES = EssentialCraft5.id("guide/terminal/modules");
    public static final int GUIDE_MODULES_COUNT = 2;

    private record Power(long at, Set<ResourceLocation> paid, Set<ResourceLocation> failed) {
    }

    private static final Map<Player, Power> POWER = Collections.synchronizedMap(new WeakHashMap<>());

    private ModuleTicker() {
    }

    @SubscribeEvent
    public static void onModulePlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player) || player instanceof FakePlayer) {
            return;
        }
        if (Math.floorMod(player.tickCount + player.getId(), INTERVAL) != 0) {
            return;
        }
        tick(player);
    }

    public static void tick(ServerPlayer player) {
        pay(player);
        checkGuide(player);
    }

    public static int pay(ServerPlayer player) {
        ModuleCache.Snapshot snapshot = ModuleCache.get(player);
        long now = player.level().getGameTime();
        if (snapshot.eligible().isEmpty()) {
            POWER.remove(player);
            return 0;
        }
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        Set<ResourceLocation> paid = new HashSet<>();
        Set<ResourceLocation> failed = new HashSet<>();
        long total = 0L;
        for (ModuleType type : snapshot.eligible()) {
            int cost = type.mruPerSecond();
            if (cost <= 0) {
                continue;
            }
            long next = total + cost;
            if (next <= Integer.MAX_VALUE && MRUDrain.canAfford(player, chest, (int) next)) {
                total = next;
                paid.add(type.id());
            } else {
                failed.add(type.id());
            }
        }
        if (total > 0L && !MRUDrain.playerUseMRU(player, chest, (int) total)) {
            // 判得起却扣不成（只会在储存物品和胸甲各付一部分的边界上出现）：这一秒都算付不起
            failed.addAll(paid);
            paid.clear();
            total = 0L;
        }
        POWER.put(player, new Power(now, Set.copyOf(paid), Set.copyOf(failed)));
        return (int) total;
    }

    public static boolean powered(Player player, ModuleType type) {
        Power power = fresh(player);
        return power != null && power.paid().contains(type.id());
    }

    public static boolean unpaid(Player player, ModuleType type) {
        Power power = fresh(player);
        return power != null && power.failed().contains(type.id());
    }

    public static int paidPerSecond(Player player) {
        Power power = fresh(player);
        if (power == null) {
            return 0;
        }
        int sum = 0;
        for (ResourceLocation id : power.paid()) {
            ModuleType type = ArmorModules.get(id);
            if (type != null) {
                sum += type.mruPerSecond();
            }
        }
        return sum;
    }

    @Nullable
    private static Power fresh(Player player) {
        Power power = POWER.get(player);
        if (power == null) {
            return null;
        }
        long age = player.level().getGameTime() - power.at();
        return age >= 0 && age <= INTERVAL + GRACE ? power : null;
    }

    // 口径同 MRUDrain.canAfford：储存物品合计、胸甲自存，取大的那个
    public static long availableMru(Player player) {
        long storages = MRUDrain.availableFromStorages(player);
        if (storages == Long.MAX_VALUE) {
            return Long.MAX_VALUE;
        }
        IMRUHandlerItem own = player.getItemBySlot(EquipmentSlot.CHEST).getCapability(ECCapabilities.MRU_ITEM).orElse(null);
        return Math.max(storages, own != null ? Math.max(0, own.getMRU()) : 0);
    }

    public static void checkGuide(ServerPlayer player) {
        if (ModuleCache.get(player).eligible().size() < GUIDE_MODULES_COUNT || ModuleCache.activeCount(player) < GUIDE_MODULES_COUNT) {
            return;
        }
        Advancement advancement = player.server.getAdvancements().getAdvancement(GUIDE_MODULES);
        if (advancement == null) {
            return;
        }
        AdvancementProgress progress = player.getAdvancements().getOrStartProgress(advancement);
        if (progress.isDone()) {
            return;
        }
        for (String criterion : progress.getRemainingCriteria()) {
            player.getAdvancements().award(advancement, criterion);
        }
    }

    // 换维度不用清：记账按 gameTime，各维度共用一份
    static void forget(Player player) {
        POWER.remove(player);
    }

    static void clear() {
        POWER.clear();
    }

    public static void forgetForTest(Player player) {
        POWER.remove(player);
    }
}
