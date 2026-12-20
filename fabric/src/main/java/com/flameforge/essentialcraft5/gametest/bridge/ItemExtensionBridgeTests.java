package com.flameforge.essentialcraft5.gametest.bridge;

import com.flameforge.essentialcraft5.gametest.ProtectionFrameworkTests;
import com.flameforge.essentialcraft5.item.EssentialTool;
import com.flameforge.essentialcraft5.registry.ECComputer;
import com.flameforge.essentialcraft5.registry.ECDecorations;
import com.flameforge.essentialcraft5.registry.ECEssentialTools;
import com.flameforge.essentialcraft5.registry.ECHomewardCompass;
import com.flameforge.essentialcraft5.shim.core.item.ItemHooks;
import com.flameforge.essentialcraft5.shim.gametest.GameTestHolder;
import com.flameforge.essentialcraft5.shim.gametest.PrefixGameTestTemplate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

@GameTestHolder("essentialcraft5")
@PrefixGameTestTemplate(false)
public final class ItemExtensionBridgeTests {
    private ItemExtensionBridgeTests() {
    }

    @GameTest(template = "empty")
    public static void overlappingExtensionsHaveConcreteMethods(GameTestHelper helper) {
        // 只调用一次无法发现退回接口默认实现的情况，单模组环境下它仍然能运行。
        try {
            Item.class.getDeclaredMethod("shouldCauseReequipAnimation", ItemStack.class, ItemStack.class, boolean.class);
            Item.class.getDeclaredMethod("getEnchantmentLevel", ItemStack.class, Holder.class);
            Item.class.getDeclaredMethod("getBurnTime", ItemStack.class, RecipeType.class);
            Item.class.getDeclaredMethod("onItemUseFirst", ItemStack.class, UseOnContext.class);
            Item.class.getDeclaredMethod("getFoodProperties", ItemStack.class, LivingEntity.class);
            Item.class.getDeclaredMethod("onDroppedByPlayer", ItemStack.class, Player.class);
            ItemStack.class.getDeclaredMethod("getBurnTime", RecipeType.class);
            ItemStack.class.getDeclaredMethod("onItemUseFirst", UseOnContext.class);
            ItemStack.class.getDeclaredMethod("onDroppedByPlayer", Player.class);
            ItemStack.class.getDeclaredMethod("getEnchantmentLevel", Holder.class);
        } catch (NoSuchMethodException e) {
            helper.fail("扩展方法缺少类实现：" + e.getMessage());
        }
        ItemStack apple = new ItemStack(Items.APPLE);
        helper.assertTrue(!Items.APPLE.shouldCauseReequipAnimation(apple, apple, false)
                && Items.APPLE.shouldCauseReequipAnimation(apple, apple.copy(), false), "普通物品应沿用原有抬手判定");
        helper.assertTrue(apple.getFoodProperties(null) == apple.get(DataComponents.FOOD)
                && apple.onDroppedByPlayer(null), "普通食物仍可食用和丢弃");
        var sharpness = helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
                .getOrThrow(Enchantments.SHARPNESS);
        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        sword.enchant(sharpness, 2);
        helper.assertTrue(sword.getEnchantmentLevel(sharpness) == 2, "未封印的剑应保留附魔等级");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void negativeBurnTimeIsRejected(GameTestHelper helper) {
        // 注册表会把负值当成移除，仅在本次同步调用期间模拟异常燃料值。
        var fuels = AbstractFurnaceBlockEntity.getFuel();
        Integer previous = fuels.put(Items.BARRIER, -1);
        try {
            new ItemStack(Items.BARRIER).getBurnTime(RecipeType.SMELTING);
            helper.fail("燃烧时间为负时应拒绝该燃料");
        } catch (IllegalStateException e) {
            helper.assertTrue(e.getMessage().contains("minecraft:barrier"), "燃料错误应标明物品");
        } finally {
            if (previous == null) {
                fuels.remove(Items.BARRIER);
            } else {
                fuels.put(Items.BARRIER, previous);
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void firstUseCountsOnlyOnceAfterPermissionCheck(GameTestHelper helper) {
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
                && player.getStats().getValue(stat) == 0, "未潜行时应放行且不计使用次数");
        player.setShiftKeyDown(true);
        player.setGameMode(GameType.ADVENTURE);
        helper.assertTrue(compass.onItemUseFirst(context) == InteractionResult.PASS
                && player.getStats().getValue(stat) == 0, "冒险模式下无权绑定时不应计数");
        player.setGameMode(GameType.SURVIVAL);
        helper.assertTrue(compass.onItemUseFirst(context) == InteractionResult.CONSUME
                && player.getStats().getValue(stat) == 1, "服务端绑定成功应只计一次");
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
        protectedHelmet.hurtAndBreak(3, player, EquipmentSlot.HEAD);
        ordinary.hurtAndBreak(3, player, EquipmentSlot.HEAD);
        helper.assertTrue(protectedHelmet.getDamageValue() == 0 && ordinary.getDamageValue() == 3,
                "玩家穿戴的特殊头盔应免损耗，普通头盔仍按原版扣除");
        helper.succeed();
    }
}
