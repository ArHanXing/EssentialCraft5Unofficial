package com.flameforge.essentialcraft5.gametest.bridge;

import java.util.List;

import com.flameforge.essentialcraft5.gametest.ProtectionFrameworkTests;
import com.flameforge.essentialcraft5.registry.ECBaubles;
import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.flameforge.essentialcraft5.shim.core.trinkets.migration.TrinketMigration;
import com.flameforge.essentialcraft5.shim.event.entity.player.PlayerEvent;
import com.flameforge.essentialcraft5.shim.gametest.GameTestHolder;
import com.flameforge.essentialcraft5.shim.gametest.PrefixGameTestTemplate;
import dev.emi.trinkets.api.TrinketInventory;
import dev.emi.trinkets.api.TrinketsApi;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

@GameTestHolder("essentialcraft5")
@PrefixGameTestTemplate(false)
public final class TrinketMigrationTests {
    private static final String ROOT = "neoforge:attachments";
    private static final String CURIOS = "curios:inventory";
    private static final String OTHER = "other:retained";

    private TrinketMigrationTests() {
    }

    private static CompoundTag save(ServerPlayer player) {
        return player.saveWithoutId(new CompoundTag());
    }

    private static CompoundTag item(ServerPlayer player, int slot, ItemStack stack) {
        CompoundTag raw = (CompoundTag) stack.save(player.registryAccess());
        raw.putInt("Slot", slot);
        return raw;
    }

    private static CompoundTag storage(CompoundTag... entries) {
        CompoundTag storage = new CompoundTag();
        ListTag items = new ListTag();
        for (CompoundTag entry : entries) {
            items.add(entry);
        }
        storage.put("Items", items);
        storage.putInt("Size", 8);
        return storage;
    }

    private static CompoundTag group(String name, CompoundTag... items) {
        CompoundTag row = new CompoundTag();
        row.putString("Identifier", name);
        CompoundTag handler = new CompoundTag();
        handler.put("Stacks", storage(items));
        handler.put("Cosmetics", storage());
        row.put("StacksHandler", handler);
        return row;
    }

    private static CompoundTag source(CompoundTag... rows) {
        CompoundTag source = new CompoundTag();
        ListTag groups = new ListTag();
        for (CompoundTag row : rows) {
            groups.add(row);
        }
        source.put("Curios", groups);
        return source;
    }

    private static void attach(CompoundTag data, String root, CompoundTag source) {
        CompoundTag container = data.getCompound(root);
        container.put(CURIOS, source.copy());
        CompoundTag other = new CompoundTag();
        other.putInt("value", 23);
        container.put(OTHER, other);
        data.put(root, container);
    }

    private static void load(ServerPlayer player, CompoundTag source) {
        CompoundTag data = save(player);
        attach(data, ROOT, source);
        player.load(data);
    }

    private static TrinketInventory slots(ServerPlayer player, String group, String type) {
        return TrinketsApi.getTrinketComponent(player).orElseThrow().getInventory().get(group).get(type);
    }

    private static ItemStack slot(ServerPlayer player, String group, String type) {
        return slots(player, group, type).getItem(0);
    }

    private static int count(ServerPlayer player, Item item) {
        return player.getInventory().items.stream().filter(s -> s.is(item)).mapToInt(ItemStack::getCount).sum();
    }

    @GameTest(template = "empty", batch = "trinket_migration")
    public static void fabricTrinketMigrationLogin(GameTestHelper helper) {
        ServerPlayer player = ProtectionFrameworkTests.realPlayer(helper);
        ItemStack first = new ItemStack(ECBaubles.OMEGA_RING.get());
        first.set(DataComponents.CUSTOM_NAME, Component.literal("命名戒指"));
        ItemStack extra = new ItemStack(ECBaubles.SIGMA_RING.get());
        CompoundTag rings = group("ring", item(player, 7, extra), item(player, 0, first));
        for (String key : List.of("PersistentModifiers", "CachedModifiers")) {
            ListTag modifiers = new ListTag();
            CompoundTag modifier = new CompoundTag();
            modifier.putString("Name", "legacy");
            modifier.putDouble("Amount", 1D);
            modifiers.add(modifier);
            rings.getCompound("StacksHandler").put(key, modifiers);
        }
        CompoundTag old = source(rings);
        load(player, old);
        helper.assertTrue(old.equals(save(player).getCompound(ROOT).get(CURIOS)), "登录前保存不能丢旧档");
        ShimLoading.GAME_BUS.post(new PlayerEvent.PlayerLoggedInEvent(player));
        helper.assertTrue(ItemStack.matches(slot(player, "hand", "ring"), first)
                && ItemStack.matches(slot(player, "offhand", "ring"), extra), "缩容后原格优先，高编号戒指应进副手");
        TrinketMigration.migrate(player);
        helper.assertFalse(save(player).getCompound(ROOT).contains(CURIOS), "搬完应移除旧键");
        CompoundTag saved = save(player);
        helper.assertTrue(!saved.getCompound(ROOT).contains(CURIOS)
                && saved.getCompound(ROOT).getCompound(OTHER).getInt("value") == 23, "再次保存不能复活旧键或丢掉同级数据");
        ServerPlayer again = ProtectionFrameworkTests.realPlayer(helper);
        again.load(saved);
        TrinketMigration.migrate(again);
        helper.assertTrue(ItemStack.matches(slot(again, "hand", "ring"), first)
                && ItemStack.matches(slot(again, "offhand", "ring"), extra)
                && count(again, first.getItem()) == 0 && count(again, extra.getItem()) == 0, "重新登录后应只剩一套原物品");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "trinket_migration")
    public static void fabricTrinketMigrationOccupied(GameTestHelper helper) {
        ServerPlayer player = ProtectionFrameworkTests.realPlayer(helper);
        CompoundTag belt = group("belt");
        belt.getCompound("StacksHandler").put("Cosmetics", storage(item(player, 0, new ItemStack(ECBaubles.THETA_BELT.get()))));
        CompoundTag amulet = group("necklace", item(player, 0, new ItemStack(ECBaubles.ZETA_AMULET.get())));
        CompoundTag flag = new CompoundTag();
        flag.putInt("Slot", 0);
        flag.putBoolean("ActiveState", false);
        ListTag flags = new ListTag();
        flags.add(flag);
        CompoundTag states = new CompoundTag();
        states.putInt("Size", 1);
        states.put("ActiveStates", flags);
        amulet.getCompound("StacksHandler").put("ActiveStates", states);
        load(player, source(group("ring", item(player, 1, new ItemStack(ECBaubles.OMEGA_RING.get()))), belt, amulet));
        slots(player, "hand", "ring").setItem(0, new ItemStack(ECBaubles.TAU_RING.get()));
        slots(player, "offhand", "ring").setItem(0, new ItemStack(ECBaubles.PSI_RING.get()));
        TrinketMigration.migrate(player);
        helper.assertTrue(slot(player, "hand", "ring").is(ECBaubles.TAU_RING.get())
                && slot(player, "offhand", "ring").is(ECBaubles.PSI_RING.get())
                && count(player, ECBaubles.OMEGA_RING.get()) == 1, "不能覆盖原有戒指，放不下的应进背包");
        helper.assertTrue(slot(player, "legs", "belt").isEmpty() && count(player, ECBaubles.THETA_BELT.get()) == 1,
                "装饰腰带不能在功能格里生效");
        helper.assertTrue(slot(player, "chest", "necklace").isEmpty() && count(player, ECBaubles.ZETA_AMULET.get()) == 1,
                "停用的项链只能进入背包");
        helper.assertFalse(save(player).getCompound(ROOT).contains(CURIOS), "全部送达后应移除旧键");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "trinket_migration")
    public static void fabricTrinketMigrationPartial(GameTestHelper helper) {
        ServerPlayer player = ProtectionFrameworkTests.realPlayer(helper);
        CompoundTag known = item(player, 0, new ItemStack(Items.EMERALD, 3));
        CompoundTag unknown = item(player, 1, new ItemStack(Items.QUARTZ));
        unknown.putString("id", "missing:item");
        CompoundTag extra = item(player, 2, new ItemStack(Items.DIAMOND));
        extra.put("opaque", new CompoundTag());
        CompoundTag malformed = item(player, 3, new ItemStack(Items.STICK));
        malformed.putString("Slot", "invalid");
        CompoundTag conflict = item(player, 4, new ItemStack(Items.STICK));
        CompoundTag old = source(group("other", known, unknown, extra, malformed, conflict, conflict.copy()));
        CompoundTag expected = source(group("other", unknown, extra, malformed, conflict, conflict.copy()));
        old.putLong("opaque", 191);
        expected.putLong("opaque", 191);
        load(player, old);
        TrinketMigration.migrate(player);
        CompoundTag saved = save(player);
        helper.assertTrue(count(player, Items.EMERALD) == 3 && count(player, Items.DIAMOND) == 0
                && count(player, Items.STICK) == 0 && expected.equals(saved.getCompound(ROOT).get(CURIOS)),
                "未知物品、无法无损写回的物品和损坏条目应原样保留");
        ServerPlayer again = ProtectionFrameworkTests.realPlayer(helper);
        again.load(saved);
        TrinketMigration.migrate(again);
        helper.assertTrue(count(again, Items.EMERALD) == 3 && expected.equals(save(again).getCompound(ROOT).get(CURIOS)),
                "部分迁移后重进不能再次发放已搬物品");
        ServerPlayer clone = ProtectionFrameworkTests.realPlayer(helper);
        ServerPlayerEvents.COPY_FROM.invoker().copyFromPlayer(again, clone, true);
        helper.assertTrue(expected.equals(save(clone).getCompound(ROOT).get(CURIOS)), "复制玩家后仍要保留未处理的原件");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "trinket_migration")
    public static void fabricTrinketMigrationOverflow(GameTestHelper helper) {
        ServerPlayer player = ProtectionFrameworkTests.realPlayer(helper);
        load(player, source(group("other", item(player, 0, new ItemStack(Items.DIAMOND, 4)))));
        player.getAbilities().instabuild = true;
        for (int i = 0; i < player.getInventory().items.size(); i++) {
            player.getInventory().setItem(i, new ItemStack(Items.STONE, 64));
        }
        player.getInventory().setItem(0, new ItemStack(Items.DIAMOND, 63));
        var area = player.getBoundingBox().inflate(1.5);
        List<ItemEntity> before = helper.getLevel().getEntitiesOfClass(ItemEntity.class, area);
        TrinketMigration.migrate(player);
        TrinketMigration.migrate(player);
        List<ItemEntity> drops = helper.getLevel().getEntitiesOfClass(ItemEntity.class, area,
                e -> !before.contains(e) && e.getItem().is(Items.DIAMOND));
        try {
            helper.assertTrue(count(player, Items.DIAMOND) == 64 && drops.size() == 1 && drops.get(0).getItem().getCount() == 3,
                    "创造模式背包只能合并一颗，余下三颗应在脚下且只生成一次");
            helper.assertFalse(save(player).getCompound(ROOT).contains(CURIOS), "物品实体生成成功后才算迁完");
        } finally {
            drops.forEach(ItemEntity::discard);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "trinket_migration")
    public static void fabricTrinketLegacyConflict(GameTestHelper helper) {
        ServerPlayer player = ProtectionFrameworkTests.realPlayer(helper);
        CompoundTag ring = new CompoundTag();
        ring.putString("id", "essentialcraft5:omega_ring");
        ring.putByte("Count", (byte) 1);
        ring.putInt("Slot", 0);
        CompoundTag display = new CompoundTag();
        display.putString("Name", "{\"text\":\"命名戒指\"}");
        CompoundTag tag = new CompoundTag();
        tag.put("display", display);
        ring.put("tag", tag);
        CompoundTag missing = ring.copy();
        missing.putString("id", "missing:ring");
        missing.putInt("Slot", 1);
        CompoundTag old = source(group("ring", ring, missing));
        CompoundTag data = save(player);
        attach(data, "ForgeCaps", old);
        CompoundTag both = data.copy();
        CompoundTag modern = source(group("ring", item(player, 0, new ItemStack(ECBaubles.OMEGA_RING.get()))));
        attach(both, ROOT, modern);
        player.load(both);
        TrinketMigration.migrate(player);
        CompoundTag kept = save(player);
        helper.assertTrue(old.equals(kept.getCompound("ForgeCaps").get(CURIOS))
                && modern.equals(kept.getCompound(ROOT).get(CURIOS)) && slot(player, "hand", "ring").isEmpty()
                && count(player, ECBaubles.OMEGA_RING.get()) == 0, "两个来源不明时不能选错档或搬出两份");

        ServerPlayer legacy = ProtectionFrameworkTests.realPlayer(helper);
        legacy.load(data);
        TrinketMigration.migrate(legacy);
        ItemStack equipped = slot(legacy, "hand", "ring");
        CompoundTag caps = save(legacy).getCompound("ForgeCaps");
        helper.assertTrue(equipped.is(ECBaubles.OMEGA_RING.get()) && "命名戒指".equals(equipped.getHoverName().getString()),
                "1.20.1 的自定义名称应随物品一起升级");
        helper.assertTrue(caps.contains(OTHER) && source(group("ring", missing)).equals(caps.get(CURIOS)),
                "未注册物品应保持升级前的原始数据，不能丢失同级能力");
        helper.succeed();
    }
}
