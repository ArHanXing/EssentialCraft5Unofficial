package com.flameforge.essentialcraft5.gametest.bridge;

import com.flameforge.essentialcraft5.gametest.ProtectionFrameworkTests;
import com.flameforge.essentialcraft5.item.EssentialTool;
import com.flameforge.essentialcraft5.registry.ECComputer;
import com.flameforge.essentialcraft5.registry.ECDecorations;
import com.flameforge.essentialcraft5.registry.ECEssentialTools;
import com.flameforge.essentialcraft5.shim.core.item.ItemHooks;
import com.flameforge.essentialcraft5.shim.gametest.GameTestHolder;
import com.flameforge.essentialcraft5.shim.gametest.PrefixGameTestTemplate;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;

@GameTestHolder("essentialcraft5")
@PrefixGameTestTemplate(false)
public final class ItemExtensionBridgeTests {
    private ItemExtensionBridgeTests() {
    }

    @GameTest(template = "empty")
    public static void recipeRemaindersAndFuelUseTheStack(GameTestHelper helper) {
        ItemStack chisel = new ItemStack(ECDecorations.MAGICAL_CHISEL.get());
        chisel.setDamageValue(chisel.getMaxDamage() - 2);
        ItemStack next = chisel.getRecipeRemainder();
        helper.assertTrue(!next.isEmpty() && next.getDamageValue() == chisel.getMaxDamage() - 1
                && ItemStack.matches(next, chisel.getCraftingRemainingItem()), "配方和机器应退回同一损耗的凿子");
        helper.assertTrue(chisel.getDamageValue() == chisel.getMaxDamage() - 2 && next.getRecipeRemainder().isEmpty(),
                "查询不能修改输入，用完也不能多退一件");
        var fuel = new ItemStack(Items.LAVA_BUCKET);
        helper.assertTrue(fuel.getBurnTime(null) == 20000 && fuel.getCraftingRemainingItem().is(Items.BUCKET),
                "岩浆桶应保持原版燃烧时间并退回空桶");
        helper.assertTrue(ItemStack.EMPTY.getBurnTime(null) == 0 && new ItemStack(Items.STONE).getBurnTime(null) == 0,
                "空物品与石头不能当燃料");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void toolChargeAndHotbarChangesAreDistinct(GameTestHelper helper) {
        var tool = ECEssentialTools.ESSENTIAL_PICKAXE.get();
        var full = EssentialTool.full(tool);
        var used = EssentialTool.withMRU(tool, EssentialTool.capacity() - 1);
        var empty = EssentialTool.withMRU(tool, 0);
        helper.assertTrue(!ItemStack.matches(full, used) && ItemHooks.keepInHand(full, used, false, false),
                "只消耗少量 MRU 时不应重新抬手");
        helper.assertFalse(ItemHooks.keepInHand(full, used, true, false), "更换快捷栏槽位时应更新手部动画");
        helper.assertTrue(!full.shouldCauseBlockBreakReset(used) && full.shouldCauseBlockBreakReset(empty),
                "只有失去供能才重置挖掘进度");
        helper.assertTrue(full.shouldCauseBlockBreakReset(new ItemStack(Items.DIAMOND_PICKAXE)),
                "换成其他工具应重新挖掘");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void playerArmorDurabilityPreservesVanillaItems(GameTestHelper helper) {
        var player = ProtectionFrameworkTests.realPlayer(helper);
        player.setGameMode(GameType.SURVIVAL);
        ItemStack protectedHelmet = new ItemStack(ECComputer.COMPUTER_HELMET.get());
        ItemStack ordinary = new ItemStack(Items.DIAMOND_HELMET);
        protectedHelmet.hurtAndBreak(3, player, EquipmentSlot.HEAD);
        ordinary.hurtAndBreak(3, player, EquipmentSlot.HEAD);
        helper.assertTrue(protectedHelmet.getDamageValue() == 0 && ordinary.getDamageValue() == 3,
                "玩家穿戴的特殊头盔应免损耗，普通头盔仍按原版扣除");
        helper.succeed();
    }
}
