package com.flameforge.essentialcraft5.menu;

import com.flameforge.essentialcraft5.blockentity.IntersectorBlockEntity;
import com.flameforge.essentialcraft5.mru.MRULink;
import com.flameforge.essentialcraft5.registry.ECEnrichment;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.items.IItemHandler;
import org.jetbrains.annotations.Nullable;

// 槽位坐标照搬原作 ContainerMRUIntersector
public class IntersectorMenu extends MachineMenu {

    public IntersectorMenu(int id, Inventory playerInventory, IntersectorBlockEntity be) {
        this(id, playerInventory, be.getBlockPos(), be.getInventory(),
                MachineData.server(be, () -> be.getSecondLinkStatus().ordinal()), be);
    }

    public IntersectorMenu(int id, Inventory playerInventory, FriendlyByteBuf buf) {
        this(id, playerInventory, buf.readBlockPos(), clientHandler(2, IntersectorBlockEntity::slotRule), MachineData.client(1), null);
    }

    private IntersectorMenu(int id, Inventory playerInventory, BlockPos pos, IItemHandler handler, MachineData data,
                            @Nullable IntersectorBlockEntity be) {
        super(ECEnrichment.INTERSECTOR_MENU.get(), id, playerInventory, pos, data, ECEnrichment.INTERSECTOR.get(), be);
        addMachineSlot(FilteredSlot.boundGem(handler, IntersectorBlockEntity.SLOT_GEM, 108, 23));
        addMachineSlot(FilteredSlot.boundGem(handler, IntersectorBlockEntity.SLOT_GEM_2, 108, 41));
        addPlayerInventory(playerInventory);
    }

    public MRULink.Status secondLinkStatus() {
        return MRULink.Status.byId(data.extra(0));
    }
}
