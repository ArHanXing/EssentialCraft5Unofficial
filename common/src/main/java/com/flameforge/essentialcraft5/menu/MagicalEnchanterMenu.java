package com.flameforge.essentialcraft5.menu;

import com.flameforge.essentialcraft5.blockentity.MagicalEnchanterBlockEntity;
import com.flameforge.essentialcraft5.registry.ECDevices;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.jetbrains.annotations.Nullable;

// 槽位坐标照搬原作 ContainerMagicalEnchanter；原作输出槽能往里放东西，这里改成只能取
public class MagicalEnchanterMenu extends MachineMenu {

    public static final int EXTRA_STATUS = 0;
    public static final int EXTRA_POWER = 1;
    public static final int EXTRA_LEVEL = 2;
    public static final int EXTRA_PROGRESS = 3;
    public static final int EXTRA_REQUIRED = 4;
    private static final int EXTRA_COUNT = 5;

    public MagicalEnchanterMenu(int id, Inventory playerInventory, MagicalEnchanterBlockEntity be) {
        this(id, playerInventory, be.getBlockPos(), be.getInventory(),
                MachineData.server(be, be::statusCode, be::power, be::lockedLevel, be::getProgress, be::requiredProgress), be);
    }

    public MagicalEnchanterMenu(int id, Inventory playerInventory, FriendlyByteBuf buf) {
        this(id, playerInventory, buf.readBlockPos(),
                clientHandler(MagicalEnchanterBlockEntity.SLOTS, MagicalEnchanterBlockEntity::slotRule),
                MachineData.client(EXTRA_COUNT), null);
    }

    private MagicalEnchanterMenu(int id, Inventory playerInventory, BlockPos pos, IItemHandler handler, MachineData data,
                                 @Nullable MagicalEnchanterBlockEntity be) {
        super(ECDevices.MAGICAL_ENCHANTER_MENU.get(), id, playerInventory, pos, data, ECDevices.MAGICAL_ENCHANTER.get(), be);
        addMachineSlot(FilteredSlot.boundGem(handler, MagicalEnchanterBlockEntity.SLOT_GEM, 155, 23));
        addMachineSlot(new SlotItemHandler(handler, MagicalEnchanterBlockEntity.SLOT_INPUT, 26, 23));
        addMachineSlot(new OutputSlot(handler, MagicalEnchanterBlockEntity.SLOT_OUTPUT, 94, 23));
        addPlayerInventory(playerInventory);
    }

    public int status() {
        return data.extra(EXTRA_STATUS);
    }

    public int power() {
        return data.extra(EXTRA_POWER);
    }

    public int level() {
        return data.extra(EXTRA_LEVEL);
    }

    public int progress() {
        return data.extra(EXTRA_PROGRESS);
    }

    public int required() {
        return data.extra(EXTRA_REQUIRED);
    }
}
