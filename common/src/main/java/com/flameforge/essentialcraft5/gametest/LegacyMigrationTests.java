package com.flameforge.essentialcraft5.gametest;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.IPlayerData;
import com.flameforge.essentialcraft5.data.ECModifierIds;
import com.flameforge.essentialcraft5.data.LegacyEntityData;
import com.flameforge.essentialcraft5.data.LegacyEntityTypes;
import com.flameforge.essentialcraft5.data.LegacyItems;
import com.flameforge.essentialcraft5.data.StackData;
import com.flameforge.essentialcraft5.item.WindToolForms;
import com.flameforge.essentialcraft5.menu.GhostSlots;
import com.flameforge.essentialcraft5.player.PlayerDataEvents;
import com.flameforge.essentialcraft5.registry.ECItems;
import com.flameforge.essentialcraft5.registry.ECWindGear;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Arrays;
import java.util.Set;
import java.util.TreeSet;

@GameTestHolder(EssentialCraft5.MODID)
@PrefixGameTestTemplate(false)
public final class LegacyMigrationTests {

    private static final String EMPTY = "empty";
    private static final String ELITE_HEALTH_UUID = "7c1f6a52-2d3e-4b8a-9a1e-1e5c0d13c001";

    private LegacyMigrationTests() {
    }

    /** 加了实体没登记进升级器的话，同一实体区块里的东西全都不升级 */
    @GameTest(template = EMPTY)
    public static void legacyEntityIdsMatchRegistry(GameTestHelper helper) {
        Set<String> registered = new TreeSet<>();
        for (ResourceLocation id : BuiltInRegistries.ENTITY_TYPE.keySet()) {
            if (EssentialCraft5.MODID.equals(id.getNamespace())) {
                registered.add(id.toString());
            }
        }
        Set<String> listed = new TreeSet<>(LegacyEntityTypes.IDS);
        helper.assertTrue(listed.size() == LegacyEntityTypes.IDS.size(), "LegacyEntityTypes.IDS 有重复");
        Set<String> missing = new TreeSet<>(registered);
        missing.removeAll(listed);
        Set<String> extra = new TreeSet<>(listed);
        extra.removeAll(registered);
        helper.assertTrue(missing.isEmpty() && extra.isEmpty(), "没登记：" + missing + "，多出来：" + extra);
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void legacyEntityDataMoves(GameTestHelper helper) {
        CompoundTag tag = new CompoundTag();
        CompoundTag forgeData = new CompoundTag();
        forgeData.putInt("old_only", 1);
        forgeData.putInt("both", 2);
        CompoundTag oldPersisted = new CompoundTag();
        oldPersisted.putBoolean("gift", true);
        oldPersisted.putInt("kept", 5);
        forgeData.put(Player.PERSISTED_NBT_TAG, oldPersisted);
        tag.put("ForgeData", forgeData);
        CompoundTag neoData = new CompoundTag();
        neoData.putInt("both", 9);
        CompoundTag newPersisted = new CompoundTag();
        newPersisted.putInt("kept", 7);
        neoData.put(Player.PERSISTED_NBT_TAG, newPersisted);
        tag.put("NeoForgeData", neoData);

        CompoundTag caps = new CompoundTag();
        CompoundTag playerData = new CompoundTag();
        playerData.putInt("wind_points", 123);
        caps.put(LegacyEntityData.PLAYER_DATA, playerData);
        caps.put(LegacyEntityData.CURIOS, curios());
        tag.put("ForgeCaps", caps);

        ListTag attributes = new ListTag();
        CompoundTag attribute = new CompoundTag();
        attribute.putString("id", "minecraft:generic.max_health");
        ListTag modifiers = new ListTag();
        CompoundTag modifier = new CompoundTag();
        modifier.putString("id", "minecraft:" + ELITE_HEALTH_UUID);
        modifier.putDouble("amount", 30D);
        modifiers.add(modifier);
        CompoundTag foreign = new CompoundTag();
        foreign.putString("id", "minecraft:00000000-0000-0000-0000-000000000001");
        modifiers.add(foreign);
        attribute.put("modifiers", modifiers);
        attributes.add(attribute);
        tag.put("attributes", attributes);

        LegacyEntityData.migrate(tag);

        helper.assertFalse(tag.contains("ForgeData") || tag.contains("ForgeCaps"), "旧键没去掉");
        CompoundTag merged = tag.getCompound("NeoForgeData");
        helper.assertTrue(merged.getInt("old_only") == 1 && merged.getInt("both") == 9, "持久数据合并不对：" + merged);
        CompoundTag persisted = merged.getCompound(Player.PERSISTED_NBT_TAG);
        helper.assertTrue(persisted.getBoolean("gift") && persisted.getInt("kept") == 7, "PlayerPersisted 合并不对：" + persisted);

        CompoundTag attachments = tag.getCompound("neoforge:attachments");
        helper.assertTrue(attachments.getCompound(LegacyEntityData.PLAYER_DATA).getInt("wind_points") == 123, "玩家数据没挪过去");
        CompoundTag stack = attachments.getCompound(LegacyEntityData.CURIOS).getList("Curios", Tag.TAG_COMPOUND).getCompound(0)
                .getCompound("StacksHandler").getCompound("Stacks").getList("Items", Tag.TAG_COMPOUND).getCompound(0);
        helper.assertTrue(stack.getInt("count") == 3 && !stack.contains("Count") && stack.getInt("Slot") == 0, "饰品栏物品没升级：" + stack);

        ListTag renamed = tag.getList("attributes", Tag.TAG_COMPOUND).getCompound(0).getList("modifiers", Tag.TAG_COMPOUND);
        helper.assertTrue(ECModifierIds.ELITE_HEALTH.toString().equals(renamed.getCompound(0).getString("id")),
                "精英修饰没改名：" + renamed.getCompound(0));
        helper.assertTrue(("minecraft:00000000-0000-0000-0000-000000000001").equals(renamed.getCompound(1).getString("id")),
                "表外的修饰不该动");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void legacyEntityDataKeepsNewer(GameTestHelper helper) {
        CompoundTag tag = new CompoundTag();
        CompoundTag attachments = new CompoundTag();
        CompoundTag current = new CompoundTag();
        current.putInt("wind_points", 5);
        attachments.put(LegacyEntityData.PLAYER_DATA, current);
        tag.put("neoforge:attachments", attachments);
        CompoundTag snapshot = tag.copy();
        LegacyEntityData.migrate(tag);
        helper.assertTrue(snapshot.equals(tag), "没有旧键时不该改动：" + tag);

        CompoundTag caps = new CompoundTag();
        CompoundTag stale = new CompoundTag();
        stale.putInt("wind_points", 99);
        caps.put(LegacyEntityData.PLAYER_DATA, stale);
        tag.put("ForgeCaps", caps);
        LegacyEntityData.migrate(tag);
        helper.assertTrue(tag.getCompound("neoforge:attachments").getCompound(LegacyEntityData.PLAYER_DATA).getInt("wind_points") == 5,
                "附件里已有的被旧数据盖掉了");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void legacyPlayerDataLoads(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        CompoundTag tag = player.saveWithoutId(new CompoundTag());
        tag.remove("neoforge:attachments");
        CompoundTag caps = new CompoundTag();
        CompoundTag playerData = new CompoundTag();
        playerData.putInt("wind_points", 321);
        caps.put(LegacyEntityData.PLAYER_DATA, playerData);
        tag.put("ForgeCaps", caps);

        Player loaded = helper.makeMockPlayer(GameType.SURVIVAL);
        loaded.load(tag);
        IPlayerData data = PlayerDataEvents.get(loaded);
        helper.assertTrue(data != null && data.getWindPoints() == 321, "旧档玩家数据没读进附件");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void legacyCrystalComponent(GameTestHelper helper) {
        CompoundTag crystalTag = new CompoundTag();
        crystalTag.putDouble("size", 75D);
        crystalTag.putDouble("fire", 10D);
        crystalTag.putDouble("water", 20D);
        crystalTag.putDouble("earth", 30D);
        crystalTag.putDouble("air", 40D);
        CompoundTag inner = new CompoundTag();
        inner.put("BlockEntityTag", crystalTag);
        CompoundTag old = new CompoundTag();
        old.putString("id", "essentialcraft5:elemental_crystal");
        old.putByte("Count", (byte) 1);
        old.put("tag", inner);

        CompoundTag upgraded = LegacyItems.upgrade(old);
        CompoundTag components = upgraded.getCompound("components");
        helper.assertTrue(!components.contains("minecraft:block_entity_data"), "BlockEntityTag 还留在 block_entity_data：" + upgraded);
        CompoundTag crystal = components.getCompound("essentialcraft5:crystal");
        helper.assertTrue(crystal.getDouble("size") == 75D && crystal.getDouble("air") == 40D, "水晶组件不对：" + upgraded);
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void legacyGhostSamplesLoad(GameTestHelper helper) {
        HolderLookup.Provider registries = helper.getLevel().registryAccess();
        CompoundTag gemData = new CompoundTag();
        gemData.putBoolean("created", true);
        gemData.putString("dim", "minecraft:the_nether");
        gemData.putIntArray("pos", new int[]{123, 64, -456});
        CompoundTag gem = new CompoundTag();
        gem.putString("id", "essentialcraft5:bound_gem");
        gem.putByte("Count", (byte) 1);
        gem.put("tag", gemData);
        CompoundTag full = new CompoundTag();
        full.putByte("Slot", (byte) 1);
        full.put("item", gem);

        ItemStack loaded = GhostSlots.load(full, registries);
        CompoundTag data = StackData.peekOrNull(loaded);
        helper.assertTrue(loaded.is(ECItems.BOUND_GEM.get()) && data != null
                        && Arrays.equals(data.getIntArray("pos"), new int[]{123, 64, -456})
                        && "minecraft:the_nether".equals(data.getString("dim")),
                "整件样本没读回来：" + loaded + " " + data);

        CompoundTag hashed = new CompoundTag();
        hashed.putByte("Slot", (byte) 0);
        hashed.putInt("damage", 17);
        hashed.putLong("hash", 3258369847194346993L);
        hashed.putString("id", "minecraft:diamond_sword");
        ItemStack sample = GhostSlots.load(hashed, registries);
        helper.assertTrue(sample.is(Items.DIAMOND_SWORD) && GhostSlots.isHashed(sample), "哈希样本没读回来：" + sample);
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void legacyWindFormEnchantments(GameTestHelper helper) {
        HolderLookup.Provider registries = helper.getLevel().registryAccess();
        CompoundTag efficiency = new CompoundTag();
        efficiency.putString("id", "minecraft:efficiency");
        efficiency.putShort("lvl", (short) 5);
        CompoundTag fortune = new CompoundTag();
        fortune.putString("id", "minecraft:fortune");
        fortune.putShort("lvl", (short) 3);
        ListTag enchantments = new ListTag();
        enchantments.add(efficiency);
        enchantments.add(fortune);
        CompoundTag pickaxe = new CompoundTag();
        pickaxe.put("Enchantments", enchantments);
        pickaxe.putInt("RepairCost", 7);

        ItemStack axe = new ItemStack(ECWindGear.WIND_ELEMENTAL_AXE.get());
        StackData.edit(axe, WindToolForms.FORMS_KEY, forms -> forms.put(WindToolForms.Form.PICKAXE.key(), pickaxe));

        ItemEnchantments stored = WindToolForms.storedEnchantments(axe, WindToolForms.Form.PICKAXE, registries);
        HolderLookup.RegistryLookup<Enchantment> lookup = registries.lookupOrThrow(Registries.ENCHANTMENT);
        int eff = stored.getLevel(lookup.getOrThrow(Enchantments.EFFICIENCY));
        int fort = stored.getLevel(lookup.getOrThrow(Enchantments.FORTUNE));
        helper.assertTrue(eff == 5 && fort == 3, "收起的附魔不对：" + stored);
        helper.assertTrue(WindToolForms.storedRepairCost(axe, WindToolForms.Form.PICKAXE) == 7, "收起的铁砧惩罚不对");

        ItemStack pick = WindToolForms.transform(axe, WindToolForms.Form.PICKAXE, registries);
        helper.assertTrue(pick.is(ECWindGear.WIND_ELEMENTAL_PICKAXE.get())
                        && pick.getEnchantments().getLevel(lookup.getOrThrow(Enchantments.EFFICIENCY)) == 5
                        && pick.getOrDefault(DataComponents.REPAIR_COST, 0) == 7,
                "变回镐以后附魔、铁砧惩罚不对：" + pick);
        helper.succeed();
    }

    private static CompoundTag curios() {
        CompoundTag item = new CompoundTag();
        item.putString("id", "minecraft:diamond");
        item.putByte("Count", (byte) 3);
        item.putInt("Slot", 0);
        ListTag items = new ListTag();
        items.add(item);
        CompoundTag stacks = new CompoundTag();
        stacks.put("Items", items);
        stacks.putInt("Size", 1);
        CompoundTag handler = new CompoundTag();
        handler.put("Stacks", stacks);
        handler.put("Cosmetics", new CompoundTag());
        CompoundTag entry = new CompoundTag();
        entry.putString("Identifier", "ring");
        entry.put("StacksHandler", handler);
        ListTag list = new ListTag();
        list.add(entry);
        CompoundTag curios = new CompoundTag();
        curios.put("Curios", list);
        return curios;
    }
}
