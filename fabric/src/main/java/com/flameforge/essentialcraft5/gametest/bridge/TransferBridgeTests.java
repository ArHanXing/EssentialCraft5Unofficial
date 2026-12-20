package com.flameforge.essentialcraft5.gametest.bridge;

import com.flameforge.essentialcraft5.blockentity.CrafterBlockEntity;
import com.flameforge.essentialcraft5.blockentity.MRUConverterBlockEntity;
import com.flameforge.essentialcraft5.blockentity.MagmaticSmelteryBlockEntity;
import com.flameforge.essentialcraft5.registry.ECConverters;
import com.flameforge.essentialcraft5.registry.ECCrafter;
import com.flameforge.essentialcraft5.registry.ECMagmatic;
import com.flameforge.essentialcraft5.registry.ECStorage;
import com.flameforge.essentialcraft5.shim.common.capabilities.ForgeCapabilities;
import com.flameforge.essentialcraft5.shim.core.transfer.ExternalItems;
import com.flameforge.essentialcraft5.shim.core.transfer.TransferScope;
import com.flameforge.essentialcraft5.shim.fluids.FluidStack;
import com.flameforge.essentialcraft5.shim.fluids.FluidUtil;
import com.flameforge.essentialcraft5.shim.fluids.capability.templates.FluidTank;
import com.flameforge.essentialcraft5.shim.gametest.GameTestHolder;
import com.flameforge.essentialcraft5.shim.gametest.PrefixGameTestTemplate;
import com.flameforge.essentialcraft5.shim.items.ItemHandlerHelper;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.item.base.SingleItemStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.SlottedStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.base.CombinedStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.material.Fluids;
import team.reborn.energy.api.EnergyStorage;

import java.util.List;
import java.util.UUID;

@GameTestHolder("essentialcraft5")
@PrefixGameTestTemplate(false)
public final class TransferBridgeTests {
    private static final BlockPos POS = new BlockPos(2, 1, 2);

    private TransferBridgeTests() {
    }

    @GameTest(template = "empty")
    public static void chestLifecycleHasConcreteMethods(GameTestHelper helper) {
        try {
            BlockEntity.class.getDeclaredMethod("onLoad");
            BlockEntity.class.getDeclaredMethod("invalidateCaps");
        } catch (NoSuchMethodException e) {
            helper.fail("方块实体缺少类实现：" + e.getMessage());
        }
        var chest = new ChestBlockEntity(BlockPos.ZERO, Blocks.CHEST.defaultBlockState());
        chest.setItem(0, new ItemStack(Items.STONE, 7));
        chest.onLoad();
        chest.onChunkUnloaded();
        chest.invalidateCaps();
        chest.onLoad();
        helper.assertTrue(chest.getItem(0).is(Items.STONE) && chest.getItem(0).getCount() == 7,
                "箱子卸载再加载不应丢失物品");
        helper.succeed();
    }

    private static Storage<ItemVariant> storage(GameTestHelper helper) {
        var found = ItemStorage.SIDED.find(helper.getLevel(), helper.absolutePos(POS), Direction.UP);
        helper.assertTrue(found != null, "找不到机器的物品接口");
        return found;
    }

    @GameTest(template = "empty")
    public static void chestRollbackRestoresBothSlots(GameTestHelper helper) {
        helper.setBlock(POS, ECStorage.MAGICAL_CHEST.get());
        Storage<ItemVariant> chest = storage(helper);
        ItemVariant stone = ItemVariant.of(Items.COBBLESTONE);
        try (Transaction outer = Transaction.openOuter()) {
            helper.assertTrue(chest.insert(stone, 65, outer) == 65, "应跨格放入 65 个");
            try (Transaction inner = outer.openNested()) {
                helper.assertTrue(chest.extract(stone, 64, inner) == 64, "内层应能取走一组");
                inner.commit();
            }
        }
        try (Transaction transaction = Transaction.openOuter()) {
            helper.assertTrue(chest.extract(stone, 65, transaction) == 0, "外层撤销后两格都应为空");
            helper.assertTrue(chest.insert(stone, 65, transaction) == 65, "再次放入应成功");
            transaction.commit();
        }
        try (Transaction transaction = Transaction.openOuter()) {
            helper.assertTrue(chest.extract(stone, 100, transaction) == 65, "一次提交只能取回 65 个");
            transaction.commit();
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void crafterRespectsSlotsAndRollback(GameTestHelper helper) {
        helper.setBlock(POS, ECCrafter.CRAFTER.get());
        CrafterBlockEntity machine = (CrafterBlockEntity) helper.getBlockEntity(POS);
        SlottedStorage<ItemVariant> port = (SlottedStorage<ItemVariant>) storage(helper);
        ItemVariant planks = ItemVariant.of(Items.OAK_PLANKS);
        try (Transaction tx = Transaction.openOuter()) {
            helper.assertTrue(port.insert(planks, 1, tx) == 0, "没有框架时不能给空格送料");
        }
        machine.getInventory().setStackInSlot(0, planks.toStack());
        try (Transaction tx = Transaction.openOuter()) {
            helper.assertTrue(port.getSlot(CrafterBlockEntity.SLOT_OUTPUT).insert(planks, 1, tx) == 0, "禁止向产物格送料");
            helper.assertTrue(port.getSlot(0).insert(planks, 1, tx) == 1, "应能给合成格送料");
            helper.assertTrue(port.getSlot(0).extract(planks, 1, tx) == 0, "不许从原料格抽回");
        }
        helper.assertTrue(machine.getInventory().getStackInSlot(0).getCount() == 1 && machine.manualCount(0) == 0,
                "撤销只能留下原样品，不能提前结算手投计数");
        try (Transaction tx = Transaction.openOuter()) {
            helper.assertTrue(port.getSlot(0).insert(planks, 1, tx) == 1, "撤销后应能重试");
            try (Transaction inner = tx.openNested()) {
                helper.assertTrue(port.getSlot(0).insert(planks, 3, inner) == 3, "内层应能继续送入");
            }
            try (Transaction inner = tx.openNested()) {
                helper.assertTrue(port.getSlot(0).insert(planks, 2, inner) == 2, "第二次送入失败");
                inner.commit();
            }
            helper.assertTrue(machine.manualCount(0) == 0, "最外层提交前不能结算");
            tx.commit();
        }
        helper.assertTrue(machine.getInventory().getStackInSlot(0).getCount() == 4 && machine.manualCount(0) == 1,
                "同槽分两次送入仍只有最初的一个是手投");
        machine.getInventory().setStackInSlot(CrafterBlockEntity.SLOT_OUTPUT, new ItemStack(Items.STICK, 2));
        try (Transaction tx = Transaction.openOuter()) {
            helper.assertTrue(port.extract(ItemVariant.of(Items.STICK), 8, tx) == 2, "产物只取实际数量");
            tx.commit();
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void barrelPartialInsertPreservesRemainder(GameTestHelper helper) {
        helper.setBlock(POS, Blocks.BARREL);
        var barrel = helper.getBlockEntity(POS);
        Container inventory = (Container) barrel;
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            inventory.setItem(slot, new ItemStack(Items.STONE, slot == 0 ? 63 : 64));
        }
        var port = barrel.getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.UP).orElseThrow(AssertionError::new);
        ItemStack offered = new ItemStack(Items.STONE, 5);
        helper.assertTrue(ItemHandlerHelper.insertItemStacked(port, offered, true).getCount() == 4
                && inventory.getItem(0).getCount() == 63, "模拟不得真放入或重复计算余量");
        ItemStack left = ItemHandlerHelper.insertItemStacked(port, offered, false);
        helper.assertTrue(left.getCount() == 4 && inventory.getItem(0).getCount() == 64, "只应存进一个");
        helper.assertTrue(ItemHandlerHelper.insertItemStacked(port, left, false).getCount() == 4, "放不下的仍归调用方");
        helper.assertTrue(port.extractItem(0, 1, true).getCount() == 1 && inventory.getItem(0).getCount() == 64, "模拟抽取不得改变物品栏");
        helper.assertTrue(port.extractItem(0, 1, false).getCount() == 1 && inventory.getItem(0).getCount() == 63, "实际抽取只能减少一件");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void lavaBucketNeedsRoomForTheWholeBucket(GameTestHelper helper) {
        ItemStack bucket = new ItemStack(Items.LAVA_BUCKET);
        FluidTank tank = new FluidTank(1000, fluid -> fluid.getFluid() == Fluids.LAVA);
        helper.assertTrue(FluidUtil.getFluidContained(bucket).orElseThrow().getAmount() == 1000, "应读到一整桶岩浆");
        tank.setFluid(new FluidStack(Fluids.LAVA, 1));
        helper.assertFalse(FluidUtil.tryEmptyContainer(bucket, tank, 1000, null, true).isSuccess(), "不足一桶的空间不能灌入");
        helper.assertTrue(tank.getFluidAmount() == 1 && bucket.is(Items.LAVA_BUCKET), "放不下时不能改变任一容器");
        tank.setFluid(FluidStack.EMPTY);
        var simulated = FluidUtil.tryEmptyContainer(bucket, tank, 1000, null, false);
        helper.assertTrue(simulated.isSuccess() && simulated.getResult().is(Items.BUCKET) && tank.isEmpty(), "模拟必须返回空桶且不写入");
        var result = FluidUtil.tryEmptyContainer(bucket, tank, 1000, null, true);
        helper.assertTrue(result.isSuccess() && result.getResult().is(Items.BUCKET)
                && result.getResult().getCount() == 1 && tank.getFluidAmount() == 1000, "执行后应接收一整桶，退一个空桶");
        helper.assertTrue(bucket.is(Items.LAVA_BUCKET), "由机器消耗输入，不能在装填时重复扣除");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void lavaUsesWholeMillibuckets(GameTestHelper helper) {
        helper.setBlock(POS, ECMagmatic.MAGMATIC_SMELTERY.get());
        var machine = (MagmaticSmelteryBlockEntity) helper.getBlockEntity(POS);
        var lava = FluidVariant.of(Fluids.LAVA);
        var tank = FluidStorage.SIDED.find(helper.getLevel(), helper.absolutePos(POS), Direction.UP);
        helper.assertTrue(tank != null, "找不到岩浆罐");
        try (Transaction tx = Transaction.openOuter()) {
            helper.assertTrue(tank.insert(FluidVariant.of(Fluids.WATER), FluidConstants.BUCKET, tx) == 0, "不能收水");
            helper.assertTrue(tank.insert(lava, FluidUtil.MILLIBUCKET - 1, tx) == 0, "不吞掉零头");
            helper.assertTrue(tank.insert(lava, FluidConstants.BUCKET, tx) == FluidConstants.BUCKET, "应收一桶岩浆");
        }
        helper.assertTrue(machine.getLavaAmount() == 0, "撤销后岩浆应为空");
        machine.getTank().setFluid(new FluidStack(Fluids.LAVA, 7500));
        try (Transaction tx = Transaction.openOuter()) {
            helper.assertTrue(tank.insert(lava, FluidConstants.BUCKET, tx) == FluidConstants.BUCKET / 2, "最多只剩半桶空间");
            helper.assertTrue(tank.extract(lava, FluidConstants.BUCKET, tx) == 0, "只许灌入");
            tx.commit();
        }
        helper.assertTrue(machine.getLavaAmount() == 8000, "罐内应为 8000 mB");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void energyRollbackRestoresQuotaAndCounters(GameTestHelper helper) {
        helper.setBlock(POS, ECConverters.MRU_CONVERTER.get());
        var machine = (MRUConverterBlockEntity) helper.getBlockEntity(POS);
        machine.setOwner(UUID.randomUUID(), "energy");
        machine.markPlaced(0L);
        helper.onEachTick(() -> machine.getMRUStorage().setMRU(machine.getMRUStorage().getMaxMRU()));
        helper.startSequence().thenExecuteAfter(25, () -> {
            var storage = EnergyStorage.SIDED.find(helper.getLevel(), helper.absolutePos(POS), Direction.UP);
            helper.assertTrue(storage != null, "找不到能量接口");
            int before = machine.buffer();
            long sent = machine.totalOutput();
            try (Transaction tx = Transaction.openOuter()) {
                helper.assertTrue(storage.extract(1000, tx) == 80, "每刻最多 80");
            }
            helper.assertTrue(machine.buffer() == before && machine.totalOutput() == sent, "撤销应归还缓存和累计值");
            try (Transaction tx = Transaction.openOuter()) {
                helper.assertTrue(storage.extract(1000, tx) == 80 && storage.extract(1, tx) == 0, "撤销后额度应只恢复一次");
                tx.commit();
            }
            helper.assertTrue(machine.buffer() == before - 80 && machine.totalOutput() == sent + 80, "实际只输出一次");
        }).thenSucceed();
    }

    @GameTest(template = "empty")
    public static void shulkerHandlerRereadsChangedContents(GameTestHelper helper) {
        ItemStack box = new ItemStack(Items.BLUE_SHULKER_BOX);
        box.setHoverName(Component.literal("材料"));
        var handler = box.getCapability(ForgeCapabilities.ITEM_HANDLER).orElseThrow(IllegalStateException::new);
        helper.assertTrue(handler.getSlots() == 27, "潜影盒应有 27 个槽");
        helper.assertTrue(handler.insertItem(0, new ItemStack(Items.SHULKER_BOX), false).getCount() == 1,
                "潜影盒不能互相套入");
        helper.assertTrue(handler.insertItem(0, new ItemStack(Items.COBBLESTONE, 3), false).isEmpty(), "存入潜影盒失败");
        NonNullList<ItemStack> outside = NonNullList.withSize(27, ItemStack.EMPTY);
        outside.set(1, new ItemStack(Items.DIRT, 5));
        ContainerHelper.saveAllItems(BlockItem.getBlockEntityData(box), outside);
        var again = box.getCapability(ForgeCapabilities.ITEM_HANDLER).orElseThrow(IllegalStateException::new);
        helper.assertTrue(again.getStackInSlot(0).isEmpty() && again.getStackInSlot(1).getCount() == 5,
                "应读到盒内被别处改过的内容");
        helper.assertTrue(again.extractItem(0, 1, false).isEmpty(), "已被别处拿走的圆石不能再取出");
        helper.assertTrue(again.insertItem(2, new ItemStack(Items.STONE, 2), false).isEmpty(), "存入石头失败");
        NonNullList<ItemStack> written = NonNullList.withSize(27, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(BlockItem.getBlockEntityData(box), written);
        helper.assertTrue(written.get(0).isEmpty() && written.get(1).is(Items.DIRT) && written.get(1).getCount() == 5
                && written.get(2).is(Items.STONE) && written.get(2).getCount() == 2, "写回时不能用旧内容覆盖");
        ItemStack before = box.copy();
        try (Transaction tx = Transaction.openOuter()) {
            TransferScope.run(tx, () -> {
                helper.assertTrue(again.extractItem(1, 2, false).getCount() == 2, "取出数量不符");
                var inside = box.getCapability(ForgeCapabilities.ITEM_HANDLER).orElseThrow(IllegalStateException::new);
                helper.assertTrue(inside.getStackInSlot(1).getCount() == 3, "同一事务内重查应看到剩余数量");
                helper.assertTrue(ItemStack.matches(before, box), "事务提交前不应写回物品数据");
                return 0;
            });
        }
        helper.assertTrue(ItemStack.matches(before, box) && again.getStackInSlot(1).getCount() == 5, "撤销后应还原");
        try (Transaction tx = Transaction.openOuter()) {
            TransferScope.run(tx, () -> again.extractItem(1, 2, false).getCount());
            tx.commit();
        }
        NonNullList<ItemStack> committed = NonNullList.withSize(27, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(BlockItem.getBlockEntityData(box), committed);
        helper.assertTrue(committed.get(1).getCount() == 3, "提交后应写回剩余数量");
        ItemStack moved = box.split(1);
        helper.assertTrue(again.insertItem(3, new ItemStack(Items.STONE), false).getCount() == 1
                && again.getStackInSlot(1).isEmpty(), "拆走后的空栈不能再存取");
        helper.assertTrue(moved.getCapability(ForgeCapabilities.ITEM_HANDLER).orElseThrow(IllegalStateException::new)
                .getStackInSlot(1).getCount() == 3, "拆出的盒子应带着原内容");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void externalItemsCountSpaceOnceAndExpire(GameTestHelper helper) {
        List<SingleItemStorage> parts = List.of(stoneBin(), stoneBin());
        boolean[] alive = {true};
        var bridge = new ExternalItems(new CombinedStorage<>(parts), () -> alive[0]);
        ItemStack rest = new ItemStack(Items.STONE, 20);
        for (int i = 0; i < bridge.getSlots(); i++) {
            rest = bridge.insertItem(i, rest, true);
        }
        helper.assertTrue(rest.getCount() == 10, "模拟放入只能把剩余空间算一次，实际剩 " + rest.getCount());
        helper.assertTrue(bridge.getStackInSlot(9).isEmpty() && bridge.extractItem(-1, 1, false).isEmpty()
                && bridge.insertItem(9, new ItemStack(Items.STONE), false).getCount() == 1, "越界下标应当无效");
        alive[0] = false;
        helper.assertTrue(bridge.getSlots() == 0 && bridge.extractItem(0, 1, false).isEmpty()
                && bridge.insertItem(0, new ItemStack(Items.STONE), false).getCount() == 1, "失效后旧接口不能再用");
        helper.assertTrue(parts.get(0).getAmount() == 5 && parts.get(1).getAmount() == 5, "仓库内容不该变");

        helper.setBlock(POS, Blocks.CHEST);
        var chest = helper.getBlockEntity(POS);
        var handler = chest.getCapability(ForgeCapabilities.ITEM_HANDLER, Direction.UP).orElseThrow(IllegalStateException::new);
        helper.assertTrue(handler.getStackInSlot(99).isEmpty(), "越界格子应为空");
        helper.assertTrue(handler.insertItem(0, new ItemStack(Items.STONE, 3), false).isEmpty(), "放入箱子失败");
        helper.setBlock(POS, Blocks.AIR);
        helper.assertTrue(handler.getSlots() == 0 && handler.extractItem(0, 1, false).isEmpty()
                && handler.insertItem(0, new ItemStack(Items.STONE), false).getCount() == 1, "方块移除后旧接口不能再用");
        helper.succeed();
    }

    private static SingleItemStorage stoneBin() {
        SingleItemStorage bin = new SingleItemStorage() {
            @Override
            protected long getCapacity(ItemVariant variant) {
                return 10;
            }
        };
        try (Transaction tx = Transaction.openOuter()) {
            bin.insert(ItemVariant.of(Items.STONE), 5, tx);
            tx.commit();
        }
        return bin;
    }
}
