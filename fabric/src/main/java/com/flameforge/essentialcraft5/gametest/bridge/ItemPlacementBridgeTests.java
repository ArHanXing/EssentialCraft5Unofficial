package com.flameforge.essentialcraft5.gametest.bridge;

import com.flameforge.essentialcraft5.block.FancyMaterial;
import com.flameforge.essentialcraft5.block.FancyPattern;
import com.flameforge.essentialcraft5.gametest.ProtectionFrameworkTests;
import com.flameforge.essentialcraft5.registry.ECDecorations;
import com.flameforge.essentialcraft5.registry.ECWindGear;
import com.flameforge.essentialcraft5.shim.common.util.BlockCapture;
import com.flameforge.essentialcraft5.shim.gametest.GameTestHolder;
import com.flameforge.essentialcraft5.shim.gametest.PrefixGameTestTemplate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

@GameTestHolder("essentialcraft5")
@PrefixGameTestTemplate(false)
public final class ItemPlacementBridgeTests {
    private ItemPlacementBridgeTests() {
    }

    @GameTest(template = "empty")
    public static void deniedRootedDirtTillingRestoresToolAndDrops(GameTestHelper helper) {
        BlockPos pos = new BlockPos(2, 1, 2);
        helper.setBlock(pos, Blocks.ROOTED_DIRT);
        ServerPlayer player = ProtectionFrameworkTests.realPlayer(helper);
        ItemStack tool = new ItemStack(ECWindGear.WIND_ELEMENTAL_PICKAXE.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        ItemStack initial = tool.copy();
        BlockHitResult hit = top(helper.absolutePos(pos));

        try (var claims = ProtectionFrameworkTests.Claims.open(helper).denyPlace(pos)) {
            InteractionResult result = tool.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
            helper.assertTrue(result == InteractionResult.FAIL && claims.placesBy(pos, player.getUUID()) == 1,
                    "锄缠根泥土被拒时应以使用者身份只问一次");
            helper.assertBlockPresent(Blocks.ROOTED_DIRT, pos);
            helper.assertItemEntityNotPresent(Items.HANGING_ROOTS, pos, 2D);
            helper.assertTrue(ItemStack.matches(initial, tool), "拒绝后要还原手上工具的全部数据");
        }
        InteractionResult accepted = tool.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        helper.assertTrue(accepted.consumesAction() && tool.getDamageValue() == 1, "放行后只损耗一次");
        helper.assertBlockPresent(Blocks.DIRT, pos);
        helper.assertItemEntityCountIs(Items.HANGING_ROOTS, pos, 2D, 1);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void deniedLastOffhandBlockRemainsUsable(GameTestHelper helper) {
        BlockPos base = new BlockPos(2, 1, 2);
        helper.setBlock(base, Blocks.STONE);
        ServerPlayer player = ProtectionFrameworkTests.realPlayer(helper);
        var block = ECDecorations.fancy(FancyMaterial.MAGIC_PLATING, FancyPattern.FANCY_TILE).get();
        ItemStack held = new ItemStack(block);
        held.set(DataComponents.CUSTOM_NAME, Blocks.STONE.getName());
        player.setItemInHand(InteractionHand.OFF_HAND, held);
        ItemStack initial = held.copy();
        BlockHitResult hit = top(helper.absolutePos(base));
        try (var claims = ProtectionFrameworkTests.Claims.open(helper).denyPlace(base.above())) {
            InteractionResult result = player.gameMode.useItemOn(player, helper.getLevel(), held, InteractionHand.OFF_HAND, hit);
            helper.assertTrue(result == InteractionResult.FAIL && claims.placesBy(base.above(), player.getUUID()) == 1,
                    "放置被拒时应按目标格触发一次保护检查");
            helper.assertBlockPresent(Blocks.AIR, base.above());
            helper.assertTrue(player.getOffhandItem() == held && ItemStack.matches(initial, held), "副手的最后一件应原样留在手里");
            helper.assertItemEntityNotPresent(block.asItem(), base.above(), 2D);
        }
        InteractionResult result = player.gameMode.useItemOn(player, helper.getLevel(), held, InteractionHand.OFF_HAND, hit);
        helper.assertTrue(result.consumesAction() && player.getOffhandItem().isEmpty(), "放行后应能使用刚还原的方块");
        helper.assertBlockPresent(block, base.above());
        var capture = BlockCapture.of(helper.getLevel());
        helper.assertTrue(!capture.captureBlockSnapshots && !capture.restoringBlockSnapshots && capture.capturedBlockSnapshots.isEmpty(),
                "正常放置和拒绝放置后都不能留下快照");
        helper.succeed();
    }

    private static BlockHitResult top(BlockPos pos) {
        return new BlockHitResult(Vec3.atCenterOf(pos).add(0D, 0.5D, 0D), Direction.UP, pos, false);
    }
}
