package com.flameforge.essentialcraft5.menu;

import com.flameforge.essentialcraft5.blockentity.RayTowerBlockEntity;
import com.flameforge.essentialcraft5.registry.ECGenerators;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.items.IItemHandler;
import org.jetbrains.annotations.Nullable;

// 槽位坐标照搬原作 ContainerRayTower
public class RayTowerMenu extends MachineMenu {

    public RayTowerMenu(int id, Inventory playerInventory, RayTowerBlockEntity be) {
        this(id, playerInventory, be.getBlockPos(), be.getInventory(), MachineData.server(be), be);
    }

    public RayTowerMenu(int id, Inventory playerInventory, FriendlyByteBuf buf) {
        this(id, playerInventory, buf.readBlockPos(), clientHandler(1, RayTowerBlockEntity::slotRule), MachineData.client(0), null);
    }

    private RayTowerMenu(int id, Inventory playerInventory, BlockPos pos, IItemHandler handler, MachineData data,
                         @Nullable RayTowerBlockEntity be) {
        super(ECGenerators.RAY_TOWER_MENU.get(), id, playerInventory, pos, data, ECGenerators.RAY_TOWER.get(), be);
        addMachineSlot(FilteredSlot.boundGem(handler, RayTowerBlockEntity.SLOT_GEM, 108, 23));
        addPlayerInventory(playerInventory);
    }
}
