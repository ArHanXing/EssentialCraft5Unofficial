package com.flameforge.essentialcraft5.menu;

import com.flameforge.essentialcraft5.blockentity.UltraHeatGeneratorBlockEntity;
import com.flameforge.essentialcraft5.registry.ECUltraGenerators;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.jetbrains.annotations.Nullable;

// 槽位坐标照搬原作 ContainerUltraHeatGenerator
public class UltraHeatGeneratorMenu extends MachineMenu {

    public static final int EXTRA_BURN = 0;
    public static final int EXTRA_BURN_MAX = 2;
    public static final int EXTRA_GENERATION = 4;
    public static final int EXTRA_HEAT = 6;
    private static final int EXTRA_COUNT = 8;

    public UltraHeatGeneratorMenu(int id, Inventory playerInventory, UltraHeatGeneratorBlockEntity be) {
        this(id, playerInventory, be.getBlockPos(), be.getInventory(), MachineData.server(be, HeatGeneratorMenu.concat(
                MachineData.wide(be::getBurnTime),
                MachineData.wide(be::getMaxBurnTime),
                MachineData.wide(be::getGeneration),
                MachineData.wide(be::getDisplayHeat))), be);
    }

    public UltraHeatGeneratorMenu(int id, Inventory playerInventory, FriendlyByteBuf buf) {
        this(id, playerInventory, buf.readBlockPos(), clientHandler(2, UltraHeatGeneratorBlockEntity::slotRule),
                MachineData.client(EXTRA_COUNT), null);
    }

    private UltraHeatGeneratorMenu(int id, Inventory playerInventory, BlockPos pos, IItemHandler handler, MachineData data,
                                   @Nullable UltraHeatGeneratorBlockEntity be) {
        super(ECUltraGenerators.ULTRA_HEAT_GENERATOR_MENU.get(), id, playerInventory, pos, data,
                ECUltraGenerators.ULTRA_HEAT_GENERATOR.get(), be);
        addMachineSlot(new SlotItemHandler(handler, UltraHeatGeneratorBlockEntity.SLOT_FUEL, 108, 41));
        addMachineSlot(new OutputSlot(handler, UltraHeatGeneratorBlockEntity.SLOT_SLAG, 144, 41));
        addPlayerInventory(playerInventory);
    }

    public int burnTime() {
        return data.extraWide(EXTRA_BURN);
    }

    public int maxBurnTime() {
        return data.extraWide(EXTRA_BURN_MAX);
    }

    public int generation() {
        return data.extraWide(EXTRA_GENERATION);
    }

    public int heat() {
        return data.extraWide(EXTRA_HEAT);
    }
}
