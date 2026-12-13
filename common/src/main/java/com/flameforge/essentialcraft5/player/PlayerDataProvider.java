package com.flameforge.essentialcraft5.player;

import com.flameforge.essentialcraft5.api.ECCapabilities;
import com.flameforge.essentialcraft5.api.IPlayerData;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilitySerializable;
import net.minecraftforge.common.util.LazyOptional;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class PlayerDataProvider implements ICapabilitySerializable<CompoundTag> {

    private final PlayerData data = new PlayerData();
    private LazyOptional<IPlayerData> holder = LazyOptional.of(() -> data);

    // 换维度时原版先 remove(CHANGED_DIMENSION)（Forge 在里面 invalidateCaps），再 revive()，revive 只把分发器标回有效、不通知提供者。
    // 所以作废过的 holder 要在这里重建，不然换过一次维度后 PlayerDataEvents.get 一直是 null，死亡重生时 Clone 也拿不到旧数据。
    // 真正移除的玩家分发器是无效的，走不到这里，重建不会让已作废的玩家复活数据。
    @Override
    public @NotNull <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        if (cap == ECCapabilities.PLAYER_DATA && !holder.isPresent()) {
            holder = LazyOptional.of(() -> data);
        }
        return ECCapabilities.PLAYER_DATA.orEmpty(cap, holder);
    }

    public void invalidate() {
        holder.invalidate();
    }

    @Override
    public CompoundTag serializeNBT() {
        return data.serializeNBT();
    }

    @Override
    public void deserializeNBT(CompoundTag tag) {
        data.deserializeNBT(tag);
    }
}
