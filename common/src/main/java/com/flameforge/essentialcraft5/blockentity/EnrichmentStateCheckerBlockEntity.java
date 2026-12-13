package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.api.ECCapabilities;
import com.flameforge.essentialcraft5.enrichment.EnrichmentLink;
import com.flameforge.essentialcraft5.enrichment.EnrichmentPart;
import com.flameforge.essentialcraft5.menu.EnrichmentStateCheckerMenu;
import com.flameforge.essentialcraft5.mru.MRUStorage;
import com.flameforge.essentialcraft5.registry.ECEnrichment;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.util.LazyOptional;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

// 继承 MRUBlockEntity 只为用机器界面框架：存储上限 0、没有物品槽、不 tick，连着仓时 getMRUStorage() 返回控制器的。
// 平衡值是真实值，原作包装类少写 return，恒显示 1.0
public class EnrichmentStateCheckerBlockEntity extends MRUBlockEntity implements EnrichmentPart {

    private final EnrichmentLink link = new EnrichmentLink(this);

    public EnrichmentStateCheckerBlockEntity(BlockPos pos, BlockState state) {
        super(ECEnrichment.EC_STATE_CHECKER_BE.get(), pos, state, () -> 0, 0);
    }

    @Override
    public EnrichmentLink enrichmentLink() {
        return link;
    }

    public boolean isLinked() {
        return link.isLinked();
    }

    @Nullable
    public EnrichmentControllerBlockEntity controller() {
        return link.controller();
    }

    public double resistance() {
        EnrichmentControllerBlockEntity controller = link.controller();
        return controller == null ? 0D : controller.resistance();
    }

    @Override
    public MRUStorage getMRUStorage() {
        EnrichmentControllerBlockEntity controller = link.controller();
        return controller != null ? controller.storage() : super.getMRUStorage();
    }

    @Override
    public @NotNull <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        if (cap == ECCapabilities.MRU) {
            return LazyOptional.empty();
        }
        return super.getCapability(cap, side);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        link.save(tag);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        link.load(tag);
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new EnrichmentStateCheckerMenu(id, inventory, this);
    }
}
