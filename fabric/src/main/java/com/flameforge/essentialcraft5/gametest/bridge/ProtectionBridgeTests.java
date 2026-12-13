package com.flameforge.essentialcraft5.gametest.bridge;

import com.flameforge.essentialcraft5.blockentity.MRUBlockEntity;
import com.flameforge.essentialcraft5.command.ProtectionCommands;
import com.flameforge.essentialcraft5.gametest.ProtectionFrameworkTests;
import com.flameforge.essentialcraft5.registry.ECBlocks;
import com.flameforge.essentialcraft5.shim.core.ShimLoading;
import com.flameforge.essentialcraft5.shim.gametest.GameTestHolder;
import com.flameforge.essentialcraft5.shim.gametest.PrefixGameTestTemplate;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

import java.util.UUID;
import java.util.function.BiConsumer;

@GameTestHolder(ShimLoading.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ProtectionBridgeTests {
    private static final ThreadLocal<Claim> TEST = new ThreadLocal<>();

    static {
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> {
            Claim claim = TEST.get();
            if (claim == null || player != claim.owner || !pos.equals(claim.pos)) {
                return true;
            }
            claim.probes++;
            return false;
        });
    }

    private static final class Claim {
        final ServerPlayer owner;
        final BlockPos pos;
        int probes;

        Claim(ServerPlayer owner, BlockPos pos) {
            this.owner = owner;
            this.pos = pos;
        }
    }

    private ProtectionBridgeTests() {
    }

    private static void claimed(GameTestHelper helper, BiConsumer<ServerPlayer, BlockPos> action) {
        ServerPlayer owner = ProtectionFrameworkTests.realPlayer(helper, UUID.randomUUID(), "ec5-claims");
        BlockPos relative = new BlockPos(3, 1, 3);
        helper.setBlock(relative, Blocks.DIRT);
        Claim claim = new Claim(owner, helper.absolutePos(relative));
        TEST.set(claim);
        ECProtection.setOnlineOverride(owner);
        try {
            action.accept(owner, claim.pos);
            helper.assertTrue(claim.probes == 1, "一次判定只应请求一次外部保护，实际 " + claim.probes);
            helper.assertTrue(helper.getLevel().getBlockState(claim.pos).is(Blocks.DIRT), "被拒的格子必须保留");
        } finally {
            TEST.remove();
            ECProtection.forget(owner.getUUID());
            ECProtection.clearOnlineOverride(owner.getUUID());
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void deniedToolBreak(GameTestHelper helper) {
        claimed(helper, (owner, pos) -> {
            ItemStack tool = new ItemStack(Items.DIAMOND_SHOVEL);
            owner.getInventory().items.set(owner.getInventory().selected, tool);
            helper.assertFalse(ECProtection.breakGuarded(owner, helper.getLevel(), pos, tool, false), "范围挖掘不应越过保护");
            helper.assertTrue(owner.getMainHandItem() == tool, "询问权限后手里的工具必须原样放回");
        });
    }

    @GameTest(template = "empty")
    public static void deniedMachineEdit(GameTestHelper helper) {
        claimed(helper, (owner, pos) -> {
            var at = new BlockPos(2, 1, 2);
            helper.setBlock(at, ECBlocks.CHARGING_CHAMBER.get());
            var machine = (MRUBlockEntity) helper.getBlockEntity(at);
            ECProtection.recordOwner(machine, owner);
            helper.assertTrue(ECProtection.checkAsOwner(machine, pos) == ECProtection.Verdict.DENY, "应按机器主人询问权限");
            helper.assertTrue(ECProtection.checkAsOwner(machine, pos) == ECProtection.Verdict.DENY, "缓存不能把拒绝改成放行");
        });
    }

    @GameTest(template = "empty")
    public static void deniedClaimReport(GameTestHelper helper) {
        claimed(helper, (owner, pos) -> {
            var report = ProtectionCommands.inspect(helper.getLevel(), owner, pos);
            helper.assertTrue(report.self() == ECProtection.Verdict.DENY
                    && report.machine() == ECProtection.Verdict.DENY, "排查指令应同时报告本人和机器均被拒绝");
        });
    }

    @GameTest(template = "empty")
    public static void deniedPlacementRestoresBlock(GameTestHelper helper) {
        claimed(helper, (owner, pos) -> helper.assertFalse(ECProtection.placeGuarded(owner, helper.getLevel(),
                pos, Blocks.STONE.defaultBlockState(), Direction.UP), "拒绝后应恢复原方块"));
    }
}
