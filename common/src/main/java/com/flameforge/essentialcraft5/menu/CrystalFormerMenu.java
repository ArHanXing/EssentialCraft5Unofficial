package com.flameforge.essentialcraft5.menu;

import com.flameforge.essentialcraft5.blockentity.CrystalFormerBlockEntity;
import com.flameforge.essentialcraft5.registry.ECCrystal;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.IntSupplier;

// 槽位坐标和添加顺序照搬原作 ContainerCrystalFormer。
// 原作产物格是普通槽，能放东西进去把机器堵死，这里改成只能取
public class CrystalFormerMenu extends MachineMenu {

    public static final int EXTRA_PROGRESS = 0;
    public static final int EXTRA_REQUIRED = 2;
    public static final int EXTRA_STATUS = 4;
    public static final int EXTRA_COST = 5;
    public static final int EXTRA_COUNT = 7;

    public CrystalFormerMenu(int id, Inventory playerInventory, CrystalFormerBlockEntity be) {
        this(id, playerInventory, be.getBlockPos(), be.getInventory(), MachineData.server(be, extras(be)), be);
    }

    public CrystalFormerMenu(int id, Inventory playerInventory, FriendlyByteBuf buf) {
        this(id, playerInventory, buf.readBlockPos(),
                clientHandler(CrystalFormerBlockEntity.SLOTS, CrystalFormerBlockEntity::slotRule),
                MachineData.client(EXTRA_COUNT), null);
    }

    private CrystalFormerMenu(int id, Inventory playerInventory, BlockPos pos, IItemHandler handler, MachineData data,
                              @Nullable CrystalFormerBlockEntity be) {
        super(ECCrystal.CRYSTAL_FORMER_MENU.get(), id, playerInventory, pos, data, ECCrystal.CRYSTAL_FORMER.get(), be);
        addMachineSlot(FilteredSlot.boundGem(handler, CrystalFormerBlockEntity.SLOT_GEM, 26, 5));
        addMachineSlot(new SlotItemHandler(handler, 2, 108, 41));
        addMachineSlot(new SlotItemHandler(handler, 3, 126, 41));
        addMachineSlot(new SlotItemHandler(handler, 4, 144, 41));
        addMachineSlot(new SlotItemHandler(handler, 5, 108, 23));
        addMachineSlot(new SlotItemHandler(handler, 6, 144, 23));
        addMachineSlot(new SlotItemHandler(handler, CrystalFormerBlockEntity.SLOT_DIAMOND, 126, 5));
        addMachineSlot(new OutputSlot(handler, CrystalFormerBlockEntity.SLOT_OUTPUT, 82, 5));
        addPlayerInventory(playerInventory);
    }

    // 顺序要和上面的 EXTRA_* 一致，大数拆两格
    private static IntSupplier[] extras(CrystalFormerBlockEntity be) {
        List<IntSupplier> list = new ArrayList<>(EXTRA_COUNT);
        Collections.addAll(list, MachineData.wide(be::getProgress));
        Collections.addAll(list, MachineData.wide(CrystalFormerBlockEntity::required));
        list.add(() -> be.getStatus().ordinal());
        Collections.addAll(list, MachineData.wide(CrystalFormerBlockEntity::costPerTick));
        return list.toArray(IntSupplier[]::new);
    }

    public int progress() {
        return data.extraWide(EXTRA_PROGRESS);
    }

    public int required() {
        return data.extraWide(EXTRA_REQUIRED);
    }

    public CrystalFormerBlockEntity.Status status() {
        return CrystalFormerBlockEntity.Status.byId(data.extra(EXTRA_STATUS));
    }

    public int costPerTick() {
        return data.extraWide(EXTRA_COST);
    }
}
