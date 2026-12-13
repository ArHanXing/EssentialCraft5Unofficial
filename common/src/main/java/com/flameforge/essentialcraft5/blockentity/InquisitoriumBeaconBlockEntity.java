package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.item.InquisitoriumCoordinatesItem;
import com.flameforge.essentialcraft5.registry.ECInquisitorium;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

// 挖下来经掉落表的 copy_nbt 带回物品，键同坐标物品；不 tick、不同步给客户端
public class InquisitoriumBeaconBlockEntity extends BlockEntity {

    @Nullable
    private InquisitoriumCoordinatesItem.Target target;

    public InquisitoriumBeaconBlockEntity(BlockPos pos, BlockState state) {
        super(ECInquisitorium.INQUISITORIUM_BEACON_BE.get(), pos, state);
    }

    @Nullable
    public InquisitoriumCoordinatesItem.Target target() {
        return target;
    }

    public void setTarget(@Nullable InquisitoriumCoordinatesItem.Target target) {
        this.target = target;
        setChanged();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (target != null) {
            target.write(tag);
        }
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        target = InquisitoriumCoordinatesItem.Target.read(tag);
    }
}
