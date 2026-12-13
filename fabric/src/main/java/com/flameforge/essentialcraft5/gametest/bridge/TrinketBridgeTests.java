package com.flameforge.essentialcraft5.gametest.bridge;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import com.flameforge.essentialcraft5.compat.CuriosCompat;
import com.flameforge.essentialcraft5.compat.curio.CurioSeal;
import com.flameforge.essentialcraft5.compat.curio.CurioSealConfig;
import com.flameforge.essentialcraft5.compat.curio.CurioSealMixinStatus;
import com.flameforge.essentialcraft5.compat.curio.SealedCuriosView;
import com.flameforge.essentialcraft5.gametest.ProtectionFrameworkTests;
import com.flameforge.essentialcraft5.item.MagicalWingsItem;
import com.flameforge.essentialcraft5.registry.ECBaubles;
import com.flameforge.essentialcraft5.registry.ECCharms;
import com.flameforge.essentialcraft5.shim.bus.api.EventPriority;
import com.flameforge.essentialcraft5.shim.common.util.TriState;
import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.flameforge.essentialcraft5.shim.curios.api.CuriosApi;
import com.flameforge.essentialcraft5.shim.curios.api.SlotContext;
import com.flameforge.essentialcraft5.shim.curios.api.event.CurioCanEquipEvent;
import com.flameforge.essentialcraft5.shim.curios.api.event.CurioChangeEvent;
import com.flameforge.essentialcraft5.shim.curios.api.type.capability.ICurioItem;
import com.flameforge.essentialcraft5.shim.curios.api.type.capability.ICuriosItemHandler;
import com.flameforge.essentialcraft5.shim.gametest.GameTestHolder;
import com.flameforge.essentialcraft5.shim.gametest.PrefixGameTestTemplate;
import com.google.common.collect.HashMultimap;
import com.google.common.collect.Multimap;
import dev.emi.trinkets.SurvivalTrinketSlot;
import dev.emi.trinkets.TrinketPlayerScreenHandler;
import dev.emi.trinkets.api.SlotAttributes;
import dev.emi.trinkets.api.SlotReference;
import dev.emi.trinkets.api.Trinket;
import dev.emi.trinkets.api.TrinketInventory;
import dev.emi.trinkets.api.TrinketItem;
import dev.emi.trinkets.api.TrinketsApi;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.Holder;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;

@GameTestHolder("essentialcraft5")
@PrefixGameTestTemplate(false)
public final class TrinketBridgeTests {
    private TrinketBridgeTests() {
    }

    private static ICuriosItemHandler inventory(Player player) {
        return CuriosApi.getCuriosInventory(player).orElseThrow();
    }

    private static TrinketInventory nativeSlots(Player player, String group, String type) {
        return TrinketsApi.getTrinketComponent(player).orElseThrow().getInventory().get(group).get(type);
    }

    @GameTest(template = "empty")
    public static void fabricTrinketHandSlots(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        var rings = inventory(player).getStacksHandler("ring").orElseThrow();
        var main = nativeSlots(player, "hand", "ring");
        var off = nativeSlots(player, "offhand", "ring");
        ItemStack first = new ItemStack(ECBaubles.TAU_RING.get());
        ItemStack second = new ItemStack(ECBaubles.PSI_RING.get());
        int base = rings.getSlots();
        helper.assertTrue(base == main.getContainerSize() + off.getContainerSize() && base >= 2, "两只手的戒指格应合计");
        helper.assertTrue(rings.getStacks().insertItem(0, first, true).isEmpty() && main.getItem(0).isEmpty(), "模拟放入不能改动主手戒指格");
        helper.assertTrue(rings.getStacks().insertItem(0, first, false).isEmpty() && main.getItem(0).is(first.getItem()), "第一格应落在主手");
        off.setItem(0, second);
        helper.assertTrue(rings.getStacks().getStackInSlot(1) == second, "第二格应直接读到副手里的物品");
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("essentialcraft5", "extra_rings");
        rings.addTransientModifier(new AttributeModifier(id, 2.0, AttributeModifier.Operation.ADD_VALUE));
        helper.assertTrue(rings.getSlots() == base + 2 && rings.getStacks().getStackInSlot(1) == second, "主手扩容不能挪动副手戒指");
        ItemStack extra = new ItemStack(Items.QUARTZ);
        rings.getStacks().setStackInSlot(2, extra);
        helper.assertTrue(main.getItem(1) == extra && inventory(player).findCurio("ring", 2).orElseThrow().stack() == extra,
                "新增格应对应主手扩出的第一格");
        helper.assertTrue(rings.getStacks().extractItem(2, 1, false).is(Items.QUARTZ) && main.getItem(1).isEmpty(), "取出只能扣掉一份");
        rings.removeModifier(id);
        helper.assertTrue(rings.getSlots() == base && off.getItem(0) == second, "撤掉扩容不影响副手");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void fabricTrinketEquipFromUse(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        Item ring = ECBaubles.SIGMA_RING.get();
        ItemStack held = new ItemStack(ring);
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        Consumer<CurioCanEquipEvent> deny = event -> {
            if (event.getEntity() == player) {
                event.setEquipResult(TriState.FALSE);
            }
        };
        ShimLoading.GAME_BUS.addListener(EventPriority.HIGHEST, false, CurioCanEquipEvent.class, deny);
        try {
            UseItemCallback.EVENT.invoker().interact(player, player.level(), InteractionHand.MAIN_HAND);
            helper.assertTrue(held.getCount() == 1 && !inventory(player).isEquipped(ring), "拒绝装备时手中物品应保留");
        } finally {
            ShimLoading.GAME_BUS.unregister(deny);
        }
        UseItemCallback.EVENT.invoker().interact(player, player.level(), InteractionHand.MAIN_HAND);
        helper.assertTrue(held.isEmpty() && inventory(player).findCurios(ring).size() == 1, "右键应戴上一件戒指");
        ItemStack duplicate = new ItemStack(ring);
        player.setItemInHand(InteractionHand.MAIN_HAND, duplicate);
        UseItemCallback.EVENT.invoker().interact(player, player.level(), InteractionHand.MAIN_HAND);
        helper.assertTrue(!duplicate.isEmpty() && inventory(player).findCurios(ring).size() == 1, "两个戒指格仍应共用唯一装备限制");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "trinket_bridge")
    public static void fabricTrinketTickAndSwap(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        var inventory = inventory(player);
        var rings = inventory.getStacksHandler("ring").orElseThrow();
        int base = rings.getSlots();
        TrinketInventory belt = nativeSlots(player, "legs", "belt");
        Probe probe = new Probe();
        Item first = Items.AMETHYST_SHARD;
        Item second = Items.RABBIT_FOOT;
        Trinket oldFirst = TrinketsApi.getTrinket(first);
        Trinket oldSecond = TrinketsApi.getTrinket(second);
        List<CurioChangeEvent> changes = new ArrayList<>();
        Consumer<CurioChangeEvent> watch = event -> {
            if (event.getEntity() == player && event.getIdentifier().equals("belt") && event.getSlotIndex() == 0) {
                changes.add(event);
            }
        };
        ShimLoading.GAME_BUS.addListener(EventPriority.NORMAL, false, CurioChangeEvent.class, watch);
        try {
            CuriosApi.registerCurio(first, probe);
            CuriosApi.registerCurio(second, probe);
            helper.assertFalse(CuriosCompat.has(player, first), "换装前缓存里不应有探针");
            belt.setItem(0, new ItemStack(first));
            player.tick();
            player.tick();
            helper.assertTrue(probe.ticks == 2 && probe.previous.equals(List.of(Items.AIR)), "连续两刻应只装上一次，逐刻回调两次");
            helper.assertTrue(rings.getSlots() == base + 1, "饰品的扩容修饰应进入真实戒指栏");
            helper.assertTrue(CuriosCompat.find(player, first) == belt.getItem(0), "换装事件应让缓存重新读取真实物品");
            belt.setItem(0, new ItemStack(second));
            player.tick();
            helper.assertTrue(probe.ticks == 3 && probe.previous.equals(List.of(Items.AIR, first))
                    && probe.replacements.equals(List.of(second)), "交换时装卸回调应看见对方物品");
            helper.assertTrue(rings.getSlots() == base + 1, "同格换装不能叠加扩容");
            helper.assertTrue(!CuriosCompat.has(player, first) && CuriosCompat.has(player, second), "交换后缓存不能保留旧物品");
            belt.setItem(0, ItemStack.EMPTY);
            player.tick();
            helper.assertTrue(probe.ticks == 3 && probe.replacements.equals(List.of(second, Items.AIR)), "卸下后停刻，卸下只回调一次");
            helper.assertTrue(rings.getSlots() == base, "卸下应撤销扩容");
            helper.assertFalse(CuriosCompat.has(player, second), "卸下后缓存也应移除物品");
            helper.assertTrue(changes.size() == 3 && changes.get(1).getFrom().is(first) && changes.get(1).getTo().is(second),
                    "戴上、换装、摘下各发一次变化通知");
        } finally {
            ShimLoading.GAME_BUS.unregister(watch);
            TrinketsApi.registerTrinket(first, oldFirst);
            TrinketsApi.registerTrinket(second, oldSecond);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void fabricTrinketWingsSpeed(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        var speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        TrinketInventory belt = nativeSlots(player, "legs", "belt");
        SlotContext context = new SlotContext("belt", player, 0, false, true);
        ResourceLocation slotId = CuriosApi.getSlotId(context);
        ResourceLocation id = MagicalWingsItem.speedModifierId(slotId);
        helper.assertTrue(slotId.equals(SlotAttributes.getIdentifier(new SlotReference(belt, 0))), "翅膀对账和饰品栏应使用同一个槽位标识");
        ItemStack wings = new ItemStack(ECCharms.MAGICAL_WINGS.get());
        inventory(player).setEquippedCurio("belt", 0, wings);
        helper.assertTrue(inventory(player).writeTag().toString().contains("essentialcraft5:magical_wings"), "存档应包含腰带栏里的翅膀");
        player.tick();
        player.tick();
        AttributeModifier bonus = speed.getModifier(id);
        helper.assertTrue(bonus != null && Math.abs(bonus.amount() - MagicalWingsItem.SPEED_BONUS) < 1e-6,
                "真实翅膀应该提供一份移速加成");
        belt.setItem(0, ItemStack.EMPTY);
        player.tick();
        helper.assertTrue(speed.getModifier(id) == null, "摘下翅膀后不能留下移速修饰");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "trinket_bridge")
    public static void fabricTrinketMaskedStorage(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        var raw = inventory(player);
        var view = new SealedCuriosView(raw);
        ItemStack wings = new ItemStack(ECCharms.MAGICAL_WINGS.get());
        raw.setEquippedCurio("belt", 0, wings);
        var belt = view.getStacksHandler("belt").orElseThrow().getStacks();
        helper.assertTrue(belt.getStackInSlot(0).isEmpty() && !view.isEquipped(wings.getItem()), "受压制的功能槽不能被读到");
        helper.assertTrue(belt.extractItem(0, 1, false).isEmpty(), "隐藏物品不能被抽走");
        belt.setStackInSlot(0, ItemStack.EMPTY);
        helper.assertTrue(nativeSlots(player, "legs", "belt").getItem(0) == wings, "遮罩中的空写入不能清空真实物品");
        helper.assertTrue(view.writeTag().toString().contains("essentialcraft5:magical_wings"), "遮罩不能抹掉存档里的物品");
        try {
            CurioSeal.setExemptForTest(wings.getItem());
            helper.assertTrue(view.findCurio("belt", 0).orElseThrow().stack() == wings, "豁免后同一视图应立即看得到真实物品");
        } finally {
            CurioSeal.clearTestOverrides();
        }
        helper.succeed();
    }

    private static long seal(GameTestHelper helper, ServerPlayer player) {
        helper.assertTrue(CurioSeal.availability() == CurioSeal.Availability.AVAILABLE,
                "封禁场不可用 " + CurioSeal.availability() + " " + CurioSealMixinStatus.problems());
        long now = CurioSeal.now(player.server);
        CurioSeal.hold(player, player, now + 1000);
        CurioSeal.resolveForTest(now, player);
        helper.assertTrue(CurioSeal.isSealed(player), "结算后玩家应已被封禁");
        return now;
    }

    private static void release(GameTestHelper helper, ServerPlayer player, long start) {
        CurioSeal.drop(player, player.getUUID());
        CurioSeal.resolveForTest(start + CurioSealConfig.values().minHoldTicks(), player);
        helper.assertFalse(CurioSeal.isSealed(player), "过最少保持时间后应解封");
    }

    @GameTest(template = "empty", batch = "trinket_bridge")
    public static void fabricTrinketSealedSlotsAndSpeed(GameTestHelper helper) {
        ServerPlayer player = ProtectionFrameworkTests.realPlayer(helper);
        ICuriosItemHandler held = inventory(player);
        Item wings = ECCharms.MAGICAL_WINGS.get();
        var speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        SlotContext belt = new SlotContext("belt", player, 0, false, true);
        ResourceLocation id = MagicalWingsItem.speedModifierId(CuriosApi.getSlotId(belt));
        try {
            held.setEquippedCurio("belt", 0, new ItemStack(wings));
            player.doTick();
            helper.assertTrue(speed.getModifier(id) != null && CuriosCompat.has(player, wings), "封禁前翅膀必须已经生效");
            long now = seal(helper, player);
            helper.assertTrue(!held.isEquipped(wings) && !CuriosCompat.has(player, wings), "缓存和原先拿到的物品栏都应立刻过滤");
            helper.assertFalse(TrinketsApi.getTrinketComponent(player).orElseThrow().isEquipped(wings), "公开组件仍能读到被封的翅膀");
            player.doTick();
            helper.assertTrue(speed.getModifier(id) == null, "封禁第一刻应清除移速修饰");
            nativeSlots(player, "legs", "belt").setItem(0, ItemStack.EMPTY);
            ((TrinketPlayerScreenHandler) player.inventoryMenu).trinkets$updateTrinketSlots(true);
            Slot slot = player.inventoryMenu.slots.stream().filter(s -> s instanceof SurvivalTrinketSlot t
                    && t.getType().getName().equals("belt") && s.getContainerSlot() == 0).findFirst().orElseThrow();
            helper.assertTrue(slot.getItem().is(wings) && !slot.mayPickup(player) && !slot.mayPlace(new ItemStack(wings)),
                    "重建菜单后应看得见翅膀，但不能放取");
            player.inventoryMenu.clicked(slot.index, 0, ClickType.PICKUP, player);
            player.inventoryMenu.clicked(slot.index, 0, ClickType.QUICK_MOVE, player);
            slot.setByPlayer(ItemStack.EMPTY);
            slot.setByPlayer(ItemStack.EMPTY, slot.getItem());
            helper.assertTrue(player.inventoryMenu.getCarried().isEmpty() && slot.getItem().is(wings), "点击、快捷移动和整格写入都不能清空封禁槽");
            ItemStack ring = new ItemStack(ECBaubles.TAU_RING.get());
            helper.assertTrue(!TrinketItem.equipItem(player, ring) && ring.getCount() == 1, "封禁中右键不能装备或消耗物品");
            helper.assertTrue(held.writeTag().toString().contains("essentialcraft5:magical_wings"), "封禁时存档应使用真实装备");
            release(helper, player, now);
            player.doTick();
            helper.assertTrue(held.isEquipped(wings) && slot.mayPickup(player) && speed.getModifier(id) != null,
                    "解封后物品、界面和移速修饰都要恢复");
        } finally {
            CurioSeal.releaseForTest(player);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "trinket_bridge")
    public static void fabricTrinketSealedExtraRings(GameTestHelper helper) {
        ServerPlayer player = ProtectionFrameworkTests.realPlayer(helper);
        ICuriosItemHandler inventory = inventory(player);
        var rings = inventory.getStacksHandler("ring").orElseThrow();
        int base = rings.getSlots();
        Item item = Items.AMETHYST_SHARD;
        Trinket old = TrinketsApi.getTrinket(item);
        Probe probe = new Probe();
        try {
            CuriosApi.registerCurio(item, probe);
            inventory.setEquippedCurio("belt", 0, new ItemStack(item));
            player.doTick();
            helper.assertTrue(rings.getSlots() == base + 1, "封禁前应有一个额外戒指格");
            ItemStack extra = new ItemStack(ECBaubles.PSI_RING.get());
            rings.getStacks().setStackInSlot(2, extra);
            player.doTick();
            for (int i = 0; i < 2; i++) {
                long now = seal(helper, player);
                int ticks = probe.ticks;
                player.doTick();
                player.doTick();
                helper.assertTrue(probe.ticks == ticks && probe.replacements.size() == i + 1, "封禁中应停刻并且只卸下一次");
                helper.assertTrue(rings.getSlots() == base + 1 && rings.getStacks().getStackInSlot(2).is(extra.getItem()),
                        "封禁不能缩掉已经装有戒指的扩展格");
                release(helper, player, now);
                player.doTick();
                helper.assertTrue(probe.ticks == ticks + 1 && probe.previous.size() == i + 2 && rings.getSlots() == base + 1,
                        "解封后只恢复一次效果，扩展格不能重复累计");
            }
            rings.getStacks().setStackInSlot(2, ItemStack.EMPTY);
            long now = seal(helper, player);
            player.doTick();
            inventory.setEquippedCurio("belt", 0, ItemStack.EMPTY);
            player.doTick();
            helper.assertTrue(rings.getSlots() == base, "封禁期间实际取走了扩容物品，应撤销对应格数");
            release(helper, player, now);
            player.doTick();
            helper.assertTrue(rings.getSlots() == base, "解封不能留下额外格");
        } finally {
            CurioSeal.releaseForTest(player);
            TrinketsApi.registerTrinket(item, old);
        }
        helper.succeed();
    }

    private static final class Probe implements ICurioItem {
        private final List<Item> previous = new ArrayList<>();
        private final List<Item> replacements = new ArrayList<>();
        private int ticks;

        @Override
        public void onEquip(SlotContext context, ItemStack from, ItemStack stack) {
            previous.add(from.getItem());
        }

        @Override
        public void onUnequip(SlotContext context, ItemStack to, ItemStack stack) {
            replacements.add(to.getItem());
        }

        @Override
        public void curioTick(SlotContext context, ItemStack stack) {
            ticks++;
        }

        @Override
        public Multimap<Holder<Attribute>, AttributeModifier> getAttributeModifiers(SlotContext context, ResourceLocation id, ItemStack stack) {
            Multimap<Holder<Attribute>, AttributeModifier> result = HashMultimap.create();
            CuriosApi.addSlotModifier(result, "ring", id, 1.0, AttributeModifier.Operation.ADD_VALUE);
            return result;
        }
    }
}
