package com.flameforge.essentialcraft5.menu;

import com.flameforge.essentialcraft5.blockentity.RedstoneTransmitterBlockEntity;
import com.flameforge.essentialcraft5.registry.ECRedstoneTools;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.items.IItemHandler;
import org.jetbrains.annotations.Nullable;

// 槽位坐标照搬原作 ContainerRedstoneTransmitter
public class RedstoneTransmitterMenu extends MachineMenu {

    public static final int EXTRA_LINK = 0;
    public static final int EXTRA_POWER = 1;
    private static final int EXTRA_COUNT = 2;

    public RedstoneTransmitterMenu(int id, Inventory playerInventory, RedstoneTransmitterBlockEntity be) {
        this(id, playerInventory, be.getBlockPos(), be.getInventory(),
                MachineData.server(be, () -> be.link().ordinal(), be::power), be);
    }

    public RedstoneTransmitterMenu(int id, Inventory playerInventory, FriendlyByteBuf buf) {
        this(id, playerInventory, buf.readBlockPos(),
                clientHandler(RedstoneTransmitterBlockEntity.SLOTS, RedstoneTransmitterBlockEntity::slotRule),
                MachineData.client(EXTRA_COUNT), null);
    }

    private RedstoneTransmitterMenu(int id, Inventory playerInventory, BlockPos pos, IItemHandler handler, MachineData data,
                                    @Nullable RedstoneTransmitterBlockEntity be) {
        super(ECRedstoneTools.REDSTONE_TRANSMITTER_MENU.get(), id, playerInventory, pos, data, ECRedstoneTools.REDSTONE_TRANSMITTER.get(), be);
        addMachineSlot(FilteredSlot.boundGem(handler, RedstoneTransmitterBlockEntity.SLOT_GEM, 29, 32));
        addPlayerInventory(playerInventory);
    }

    public RedstoneTransmitterBlockEntity.Link link() {
        return RedstoneTransmitterBlockEntity.Link.byId(data.extra(EXTRA_LINK));
    }

    public int power() {
        return data.extra(EXTRA_POWER);
    }
}
