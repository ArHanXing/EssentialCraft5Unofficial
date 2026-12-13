package com.flameforge.essentialcraft5.gametest.bridge;

import java.util.function.Consumer;

import com.flameforge.essentialcraft5.gametest.ProtectionFrameworkTests;
import com.flameforge.essentialcraft5.shim.bus.api.EventPriority;
import com.flameforge.essentialcraft5.shim.common.util.TriState;
import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.flameforge.essentialcraft5.shim.event.AnvilUpdateEvent;
import com.flameforge.essentialcraft5.shim.event.ItemAttributeModifierEvent;
import com.flameforge.essentialcraft5.shim.event.entity.player.AnvilRepairEvent;
import com.flameforge.essentialcraft5.shim.event.entity.player.BonemealEvent;
import com.flameforge.essentialcraft5.shim.event.entity.player.PlayerInteractEvent;
import com.flameforge.essentialcraft5.shim.event.entity.player.PlayerXpEvent;
import com.flameforge.essentialcraft5.shim.event.level.BlockDropsEvent;
import com.flameforge.essentialcraft5.shim.event.level.BlockEvent;
import com.flameforge.essentialcraft5.shim.event.level.block.CropGrowEvent;
import com.flameforge.essentialcraft5.shim.gametest.GameTestHolder;
import com.flameforge.essentialcraft5.shim.gametest.PrefixGameTestTemplate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CactusBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import static com.flameforge.essentialcraft5.shim.core.ShimLoading.GAME_BUS;

@GameTestHolder(ShimLoading.MOD_ID)
@PrefixGameTestTemplate(false)
public final class WorldInteractionTests {
    private WorldInteractionTests() {
    }

    @GameTest(template = "empty")
    public static void miningUsesTheApprovedExperience(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = ProtectionFrameworkTests.realPlayer(helper);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_PICKAXE));
        BlockPos iron = new BlockPos(2, 1, 2);
        BlockPos diamond = new BlockPos(4, 1, 2);
        helper.setBlock(iron, Blocks.IRON_ORE);
        helper.setBlock(diamond, Blocks.DIAMOND_ORE);
        BlockPos first = helper.absolutePos(iron);
        BlockPos second = helper.absolutePos(diamond);
        int[] calls = {0};
        int[] dropCount = {0};
        Consumer<BlockEvent.BreakEvent> listener = event -> {
            if (event.getPlayer() == player && ++calls[0] == 1) {
                event.setCanceled(true);
            }
        };
        Consumer<BlockDropsEvent> drops = event -> {
            if (event.getBreaker() == player) {
                dropCount[0]++;
                helper.assertFalse(event.getDrops().isEmpty(), "采收时应先拿到矿石的掉落物");
                event.setDroppedExperience(event.getPos().equals(first) ? 5 : 0);
            }
        };
        GAME_BUS.addListener(EventPriority.HIGHEST, false, BlockEvent.BreakEvent.class, listener);
        GAME_BUS.addListener(EventPriority.NORMAL, false, BlockDropsEvent.class, drops);
        try {
            helper.assertFalse(player.gameMode.destroyBlock(first), "被拒后不能挖掉方块");
            helper.assertBlockPresent(Blocks.IRON_ORE, iron);
            helper.assertTrue(player.gameMode.destroyBlock(first), "放行后应挖掉铁矿");
            helper.assertTrue(player.gameMode.destroyBlock(second), "放行后应挖掉钻石矿");
            int experience = level.getEntitiesOfClass(ExperienceOrb.class, new AABB(first).minmax(new AABB(second)).inflate(0.5))
                    .stream().mapToInt(ExperienceOrb::getValue).sum();
            helper.assertTrue(dropCount[0] == 2, "只应为两次真正采收发掉落事件");
            helper.assertTrue(calls[0] == 3 && experience == 5, "三次判定，只有铁矿掉 5 点，实际 " + calls[0] + " 次、" + experience + " 点");
        } finally {
            GAME_BUS.unregister(drops);
            GAME_BUS.unregister(listener);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void useBlockAndItemIndependently(GameTestHelper helper) {
        ServerPlayer player = ProtectionFrameworkTests.realPlayer(helper);
        BlockPos rel = new BlockPos(2, 1, 2);
        BlockPos pos = helper.absolutePos(rel);
        helper.setBlock(rel, Blocks.OAK_TRAPDOOR);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        int[] calls = {0};
        Consumer<PlayerInteractEvent.RightClickBlock> listener = event -> {
            if (event.getEntity() == player) {
                int click = ++calls[0];
                event.setUseBlock(click == 1 ? TriState.TRUE : TriState.FALSE);
                event.setUseItem(click == 3 ? TriState.TRUE : TriState.FALSE);
            }
        };
        GAME_BUS.addListener(EventPriority.NORMAL, false, PlayerInteractEvent.RightClickBlock.class, listener);
        try {
            player.setShiftKeyDown(true);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
            click(player, hit);
            helper.assertBlockProperty(rel, TrapDoorBlock.OPEN, true);
            player.setShiftKeyDown(false);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.COBBLESTONE, 2));
            click(player, hit);
            helper.assertBlockProperty(rel, TrapDoorBlock.OPEN, true);
            helper.assertTrue(helper.getLevel().isEmptyBlock(pos.above()), "物品被拒时不能放方块");
            click(player, hit);
            helper.assertBlockProperty(rel, TrapDoorBlock.OPEN, true);
            helper.assertBlockPresent(Blocks.COBBLESTONE, rel.above());
            helper.assertTrue(calls[0] == 3, "每次只发一次右键事件，实际 " + calls[0]);
        } finally {
            GAME_BUS.unregister(listener);
        }
        helper.succeed();
    }

    private static void click(ServerPlayer player, BlockHitResult hit) {
        player.gameMode.useItemOn(player, player.serverLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
    }

    @GameTest(template = "empty")
    public static void anvilUpdatesAndChargesOnTake(GameTestHelper helper) {
        ServerPlayer player = ProtectionFrameworkTests.realPlayer(helper);
        player.giveExperienceLevels(10);
        AnvilMenu menu = new AnvilMenu(1, player.getInventory());
        int[] repairCount = {0};
        Consumer<AnvilUpdateEvent> update = event -> {
            if (event.getPlayer() == player && event.getLeft().is(Items.IRON_INGOT) && event.getRight().is(Items.GOLD_INGOT)) {
                event.setCost(2);
                event.setMaterialCost(1);
                event.setOutput(new ItemStack(Items.CLOCK));
            }
        };
        Consumer<AnvilRepairEvent> repair = event -> {
            if (event.getEntity() == player && event.getLeft().is(Items.IRON_INGOT)
                    && event.getRight().is(Items.GOLD_INGOT) && event.getOutput().is(Items.CLOCK)) {
                repairCount[0]++;
            }
        };
        GAME_BUS.addListener(EventPriority.NORMAL, false, AnvilUpdateEvent.class, update);
        GAME_BUS.addListener(EventPriority.NORMAL, false, AnvilRepairEvent.class, repair);
        try {
            menu.getSlot(0).set(new ItemStack(Items.IRON_INGOT));
            menu.getSlot(1).set(new ItemStack(Items.GOLD_INGOT, 2));
            helper.assertTrue(menu.getCost() == 2 && menu.getSlot(2).getItem().is(Items.CLOCK), "铁砧应采纳事件产物和费用");
            ItemStack result = menu.getSlot(2).remove(1);
            menu.getSlot(2).onTake(player, result);
            checkAttributeRead(helper, result);
            helper.assertTrue(repairCount[0] == 1 && player.experienceLevel == 8, "取出时发一次修理事件并扣两级");
            helper.assertTrue(menu.getSlot(0).getItem().isEmpty() && menu.getSlot(1).getItem().getCount() == 1, "右槽只该扣一个");
        } finally {
            GAME_BUS.unregister(repair);
            GAME_BUS.unregister(update);
        }
        helper.succeed();
    }

    private static void checkAttributeRead(GameTestHelper helper, ItemStack result) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(ShimLoading.MOD_ID, "test/anvil_result");
        int[] calls = {0};
        Consumer<ItemAttributeModifierEvent> listener = event -> {
            if (event.getItemStack() == result) {
                calls[0]++;
                event.replaceModifier(Attributes.ATTACK_DAMAGE,
                        new AttributeModifier(id, 3, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND);
            }
        };
        GAME_BUS.addListener(EventPriority.NORMAL, false, ItemAttributeModifierEvent.class, listener);
        try {
            double[] amount = {0};
            result.forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) -> {
                if (modifier.id().equals(id)) {
                    amount[0] += modifier.amount();
                }
            });
            helper.assertTrue(calls[0] == 1 && amount[0] == 3, "物品动态属性只应计算一次");
        } finally {
            GAME_BUS.unregister(listener);
        }
    }

    @GameTest(template = "empty")
    public static void canceledXpCanBePickedUpLater(GameTestHelper helper) {
        ServerPlayer player = ProtectionFrameworkTests.realPlayer(helper);
        ExperienceOrb orb = new ExperienceOrb(helper.getLevel(), player.getX(), player.getY(), player.getZ(), 7);
        int before = player.totalExperience;
        Consumer<PlayerXpEvent.PickupXp> deny = event -> {
            if (event.getOrb() == orb && event.getEntity() == player) {
                event.setCanceled(true);
            }
        };
        GAME_BUS.addListener(EventPriority.HIGHEST, false, PlayerXpEvent.PickupXp.class, deny);
        try {
            orb.playerTouch(player);
            helper.assertTrue(!orb.isRemoved() && player.takeXpDelay == 0 && player.totalExperience == before,
                    "拒绝拾取不能消耗经验球或触发拾取冷却");
        } finally {
            GAME_BUS.unregister(deny);
        }
        orb.playerTouch(player);
        helper.assertTrue(orb.isRemoved() && player.totalExperience == before + 7, "解除拒绝后应收到全部经验");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void cactusAndBonemealRespectGrowthDenial(GameTestHelper helper) {
        BlockPos rel = new BlockPos(2, 2, 2);
        BlockPos pos = helper.absolutePos(rel);
        ServerLevel level = helper.getLevel();
        helper.setBlock(rel.below(), Blocks.SAND);
        helper.setBlock(rel, Blocks.CACTUS.defaultBlockState().setValue(CactusBlock.AGE, 15));
        Consumer<CropGrowEvent.Pre> deny = event -> {
            if (event.getLevel() == level && event.getPos().equals(pos.above())) {
                event.setResult(CropGrowEvent.Pre.Result.DO_NOT_GROW);
            }
        };
        GAME_BUS.addListener(EventPriority.NORMAL, false, CropGrowEvent.Pre.class, deny);
        try {
            level.getBlockState(pos).randomTick(level, pos, level.random);
            helper.assertBlockProperty(rel, CactusBlock.AGE, 15);
            helper.assertTrue(level.isEmptyBlock(pos.above()), "拒绝时不能长出第二节");
        } finally {
            GAME_BUS.unregister(deny);
        }
        level.getBlockState(pos).randomTick(level, pos, level.random);
        helper.assertBlockPresent(Blocks.CACTUS, rel.above());
        helper.assertBlockProperty(rel, CactusBlock.AGE, 0);

        BlockPos crop = new BlockPos(4, 2, 4);
        BlockPos wheat = helper.absolutePos(crop);
        helper.setBlock(crop.below(), Blocks.FARMLAND);
        helper.setBlock(crop, Blocks.WHEAT);
        ServerPlayer player = ProtectionFrameworkTests.realPlayer(helper);
        ItemStack meal = new ItemStack(Items.BONE_MEAL, 2);
        player.setItemInHand(InteractionHand.MAIN_HAND, meal);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(wheat), Direction.UP, wheat, false);
        int[] calls = {0};
        Consumer<BonemealEvent> cancelFirst = event -> {
            if (event.getPlayer() == player && event.getPos().equals(wheat) && ++calls[0] == 1) {
                event.setCanceled(true);
            }
        };
        GAME_BUS.addListener(EventPriority.NORMAL, false, BonemealEvent.class, cancelFirst);
        try {
            click(player, hit);
            helper.assertBlockProperty(crop, CropBlock.AGE, 0);
            helper.assertTrue(meal.getCount() == 2 && calls[0] == 1, "拒绝时骨粉不消耗，事件只发一次");
            click(player, hit);
            helper.assertTrue(level.getBlockState(wheat).getValue(CropBlock.AGE) > 0 && meal.getCount() == 1
                    && calls[0] == 2, "放行后只催生一次、扣一个骨粉");
        } finally {
            GAME_BUS.unregister(cancelFirst);
        }
        helper.succeed();
    }
}
