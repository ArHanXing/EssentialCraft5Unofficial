package com.flameforge.essentialcraft5.shim.fluids;

import com.flameforge.essentialcraft5.shim.core.transfer.TransferScope;
import com.flameforge.essentialcraft5.shim.fluids.capability.IFluidHandler;
import com.flameforge.essentialcraft5.shim.fluids.capability.IFluidHandler.FluidAction;
import net.fabricmc.fabric.api.transfer.v1.context.ContainerItemContext;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.item.base.SingleItemStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.Optional;

public final class FluidUtil {
    public static final long MILLIBUCKET = FluidConstants.BUCKET / 1000;

    private FluidUtil() {
    }

    private static ContainerItemContext singleContainer(ItemStack container) {
        // 熔炉只有一个容器输出位，不能向调用方报告已接收多余的副产物。
        SingleItemStorage slot = new SingleItemStorage() {
            @Override
            protected long getCapacity(ItemVariant variant) {
                return 1;
            }
        };
        slot.variant = ItemVariant.of(container);
        slot.amount = 1;
        return ContainerItemContext.ofSingleSlot(slot);
    }

    public static Optional<FluidStack> getFluidContained(ItemStack container) {
        if (!container.isEmpty()) {
            Storage<FluidVariant> storage = singleContainer(container).find(FluidStorage.ITEM);
            if (storage != null) {
                for (StorageView<FluidVariant> view : storage.nonEmptyViews()) {
                    FluidStack stack = contents(view);
                    if (!stack.isEmpty()) {
                        return Optional.of(stack);
                    }
                }
            }
        }
        return Optional.empty();
    }

    private static FluidStack contents(StorageView<FluidVariant> view) {
        FluidVariant variant = view.getResource();
        int amount = (int) Math.min(Integer.MAX_VALUE, view.getAmount() / MILLIBUCKET);
        return new FluidStack(variant.getFluid(), amount, variant.getComponents());
    }

    public static FluidActionResult tryEmptyContainer(ItemStack container, IFluidHandler tank, int maxAmount,
                                                       Player player, boolean execute) {
        if (container.isEmpty() || maxAmount <= 0) {
            return FluidActionResult.FAILURE;
        }
        // 只操作副本，模拟也要拿到准确的空容器，让机器先检查输出格。
        ContainerItemContext context = singleContainer(container);
        Storage<FluidVariant> storage = context.find(FluidStorage.ITEM);
        if (storage == null) {
            return FluidActionResult.FAILURE;
        }
        for (StorageView<FluidVariant> view : storage.nonEmptyViews()) {
            FluidStack fluid = contents(view);
            int permitted = tank.fill(fluid.withAmount(Math.min(maxAmount, fluid.getAmount())), FluidAction.SIMULATE);
            if (permitted <= 0) {
                continue;
            }
            try (Transaction transaction = Transaction.openNested(Transaction.getCurrentUnsafe())) {
                long drained = view.extract(view.getResource(), permitted * MILLIBUCKET, transaction);
                if (drained == 0 || drained % MILLIBUCKET != 0 || context.getAmount() > 1) {
                    continue;
                }
                int moved = (int) (drained / MILLIBUCKET);
                ItemStack remainder = context.getItemVariant().toStack((int) context.getAmount());
                if (execute) {
                    if (TransferScope.run(transaction, () -> tank.fill(fluid.withAmount(moved), FluidAction.EXECUTE)) != moved) {
                        throw new IllegalStateException("流体罐的模拟与实际接收量不符");
                    }
                    transaction.commit();
                }
                return new FluidActionResult(remainder, true);
            }
        }
        return FluidActionResult.FAILURE;
    }
}
