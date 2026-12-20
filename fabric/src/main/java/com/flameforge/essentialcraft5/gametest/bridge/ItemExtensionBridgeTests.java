package com.flameforge.essentialcraft5.gametest.bridge;

import com.flameforge.essentialcraft5.gametest.ProtectionFrameworkTests;
import com.flameforge.essentialcraft5.item.EssentialTool;
import com.flameforge.essentialcraft5.item.HomewardCompassItem;
import com.flameforge.essentialcraft5.registry.ECComputer;
import com.flameforge.essentialcraft5.registry.ECDecorations;
import com.flameforge.essentialcraft5.registry.ECEssentialTools;
import com.flameforge.essentialcraft5.registry.ECHomewardCompass;
import com.flameforge.essentialcraft5.shim.core.item.ItemHooks;
import com.flameforge.essentialcraft5.shim.gametest.GameTestHolder;
import com.flameforge.essentialcraft5.shim.gametest.PrefixGameTestTemplate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

@GameTestHolder("essentialcraft5")
@PrefixGameTestTemplate(false)
public final class ItemExtensionBridgeTests {
    private ItemExtensionBridgeTests() {
    }

    @GameTest(template = "empty")
    public static void itemInteractionsHaveConcreteMethods(GameTestHelper helper) {
        // 单独加载时接口默认实现也能调用，必须确认方法由目标类直接声明。
        try {
            Item.class.getDeclaredMethod("onItemUseFirst", ItemStack.class, UseOnContext.class);
            Item.class.getDeclaredMethod("onDroppedByPlayer", ItemStack.class, Player.class);
            ItemStack.class.getDeclaredMethod("onItemUseFirst", UseOnContext.class);
            ItemStack.class.getDeclaredMethod("onDroppedByPlayer", Player.class);
        } catch (NoSuchMethodException e) {
            helper.fail("交互方法缺少类实现：" + e.getMessage());
        }
        var player = ProtectionFrameworkTests.realPlayer(helper);
        var stone = new ItemStack(Items.STONE);
        helper.assertTrue(stone.onDroppedByPlayer(player) && stone.getCount() == 1, "允许丢出普通物品，判定本身不扣数量");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void firstUseChecksPermissionAndCountsOnce(GameTestHelper helper) {
        var player = ProtectionFrameworkTests.realPlayer(helper);
        var compass = new ItemStack(ECHomewardCompass.HOMEWARD_COMPASS.get());
        var stat = Stats.ITEM_USED.get(compass.getItem());
        player.setItemInHand(InteractionHand.MAIN_HAND, compass);
        BlockPos floor = new BlockPos(2, 1, 2);
        helper.setBlock(floor, Blocks.STONE);
        BlockPos pos = helper.absolutePos(floor);
        var context = new UseOnContext(player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos).add(0, 0.5, 0), Direction.UP, pos, false));
        player.setGameMode(GameType.SURVIVAL);
        helper.assertTrue(compass.onItemUseFirst(context) == InteractionResult.PASS
                && player.getStats().getValue(stat) == 0, "未潜行时应放行且不计数");
        player.setShiftKeyDown(true);
        player.setGameMode(GameType.ADVENTURE);
        helper.assertTrue(compass.onItemUseFirst(context) == InteractionResult.PASS
                && HomewardCompassItem.home(compass) == null && player.getStats().getValue(stat) == 0,
                "没有放置权限时不得绑定或计数");
        player.setGameMode(GameType.SURVIVAL);
        helper.assertTrue(compass.onItemUseFirst(context) == InteractionResult.CONSUME, "绑定成功应消费交互");
        var home = HomewardCompassItem.home(compass);
        helper.assertTrue(home != null && pos.equals(home.pos()) && player.getStats().getValue(stat) == 1,
                "应调用物品自己的绑定逻辑，成功只计一次");
        helper.succeed();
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
        protectedHelmet.hurtAndBreak(3, player, ignored -> {});
        ordinary.hurtAndBreak(3, player, ignored -> {});
        helper.assertTrue(protectedHelmet.getDamageValue() == 0 && ordinary.getDamageValue() == 3,
                "玩家穿戴的特殊头盔应免损耗，普通头盔仍按原版扣除");
        helper.succeed();
    }
}
