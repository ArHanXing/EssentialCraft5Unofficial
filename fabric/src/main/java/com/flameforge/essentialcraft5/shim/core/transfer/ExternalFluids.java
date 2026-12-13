package com.flameforge.essentialcraft5.shim.core.transfer;

import com.flameforge.essentialcraft5.shim.fluids.FluidStack;
import com.flameforge.essentialcraft5.shim.fluids.FluidUtil;
import com.flameforge.essentialcraft5.shim.fluids.capability.IFluidHandler;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

public final class ExternalFluids implements IFluidHandler {
    private final Storage<FluidVariant> storage;
    private final BooleanSupplier available;

    public ExternalFluids(Storage<FluidVariant> storage, BooleanSupplier available) {
        this.storage = storage;
        this.available = available;
    }

    private List<StorageView<FluidVariant>> tanks() {
        List<StorageView<FluidVariant>> result = new ArrayList<>();
        if (available.getAsBoolean()) {
            storage.forEach(result::add);
        }
        return result;
    }

    private static int units(long amount) {
        return (int) Math.min(Integer.MAX_VALUE, amount / FluidUtil.MILLIBUCKET);
    }

    @Override
    public int getTanks() {
        return tanks().size();
    }

    @Override
    public FluidStack getFluidInTank(int tank) {
        var views = tanks();
        if (tank < 0 || tank >= views.size()) {
            return FluidStack.EMPTY;
        }
        var view = views.get(tank);
        var variant = view.getResource();
        int amount = units(view.getAmount());
        return amount == 0 ? FluidStack.EMPTY : new FluidStack(variant.getFluid(), amount, variant.getComponents());
    }

    @Override
    public int getTankCapacity(int tank) {
        var views = tanks();
        return tank >= 0 && tank < views.size() ? units(views.get(tank).getCapacity()) : 0;
    }

    @Override
    public boolean isFluidValid(int tank, FluidStack resource) {
        var views = tanks();
        if (resource.isEmpty() || tank < 0 || tank >= views.size() || !storage.supportsInsertion()) {
            return false;
        }
        var view = views.get(tank);
        FluidVariant variant = FluidVariant.of(resource.getFluid(), resource.getComponentsPatch());
        return !view.isResourceBlank() ? view.getResource().equals(variant) : fill(resource, FluidAction.SIMULATE) > 0;
    }

    @Override
    public int fill(FluidStack resource, FluidAction action) {
        return transfer(resource, action, true);
    }

    @Override
    public FluidStack drain(FluidStack resource, FluidAction action) {
        return resource.withAmount(transfer(resource, action, false));
    }

    @Override
    public FluidStack drain(int amount, FluidAction action) {
        if (amount > 0 && available.getAsBoolean()) {
            for (var view : storage.nonEmptyViews()) {
                var variant = view.getResource();
                var result = drain(new FluidStack(variant.getFluid(), amount, variant.getComponents()), action);
                if (!result.isEmpty()) {
                    return result;
                }
            }
        }
        return FluidStack.EMPTY;
    }

    private int transfer(FluidStack resource, FluidAction action, boolean insert) {
        if (resource.isEmpty() || !available.getAsBoolean()) {
            return 0;
        }
        FluidVariant variant = FluidVariant.of(resource.getFluid(), resource.getComponentsPatch());
        long requested = resource.getAmount() * FluidUtil.MILLIBUCKET;
        // 对方若只接收了零头，先撤销，再按整毫桶尝试一次。
        for (int attempt = 0; attempt < 2 && requested > 0; attempt++) {
            try (Transaction tx = Transaction.openNested(Transaction.getCurrentUnsafe())) {
                long actual = insert ? storage.insert(variant, requested, tx) : storage.extract(variant, requested, tx);
                if (actual < 0 || actual > requested) {
                    throw new IllegalStateException("流体量超出请求范围");
                }
                if (actual % FluidUtil.MILLIBUCKET != 0) {
                    requested = units(actual) * FluidUtil.MILLIBUCKET;
                    continue;
                }
                if (action.execute() && actual > 0) {
                    tx.commit();
                }
                return units(actual);
            }
        }
        return 0;
    }
}
