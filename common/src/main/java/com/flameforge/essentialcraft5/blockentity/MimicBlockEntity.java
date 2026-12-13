package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.block.camo.Camo;
import com.flameforge.essentialcraft5.registry.ECRedstoneTools;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

// 不 tick：原作每 60 tick 把整份 NBT 写两遍比对、发给 32 格内所有人，这里只在伪装变了时存盘、发一次更新包。
// 更新包里总带 has_camo：清掉伪装后标签要是空的，原版当成 null，客户端不 load，一直画着旧伪装。
public class MimicBlockEntity extends BlockEntity {

    public static final String TAG_CAMO = "camo";
    private static final String TAG_HAS_CAMO = "has_camo";

    @Nullable
    private BlockState camo;

    public MimicBlockEntity(BlockPos pos, BlockState state) {
        this(ECRedstoneTools.MIMIC_BE.get(), pos, state);
    }

    protected MimicBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Nullable
    public BlockState camo() {
        return camo;
    }

    // 只在服务端调，调用方先用 MimicBlock.acceptsCamo 判断能不能当伪装
    public boolean setCamo(@Nullable BlockState newCamo) {
        if (Objects.equals(camo, newCamo)) {
            return false;
        }
        camo = newCamo;
        setChanged();
        if (level != null && !level.isClientSide) {
            BlockState state = getBlockState();
            level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
        }
        return true;
    }

    @Override
    public @NotNull ModelData getModelData() {
        return Camo.modelData(camo);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        Camo.write(tag, TAG_CAMO, camo);
    }

    @Override
    public void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        camo = Camo.read(tag, TAG_CAMO);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        Camo.write(tag, TAG_CAMO, camo);
        tag.putBoolean(TAG_HAS_CAMO, camo != null);
        return tag;
    }

    @Override
    public @Nullable Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void onDataPacket(Connection net, ClientboundBlockEntityDataPacket pkt, HolderLookup.Provider registries) {
        BlockState old = camo;
        CompoundTag tag = pkt.getTag();
        // 防御：标签为空的包（理论上不会有，见类注释）当成「没伪装」
        loadWithComponents(tag == null ? new CompoundTag() : tag, registries);
        if (!Objects.equals(old, camo)) {
            Camo.clientChanged(this);
        }
    }

    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
        BlockState old = camo;
        super.handleUpdateTag(tag, registries);
        if (!Objects.equals(old, camo)) {
            Camo.clientChanged(this);
        }
    }
}
