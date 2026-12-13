package com.flameforge.essentialcraft5.menu;

import com.flameforge.essentialcraft5.blockentity.ForceDomeBlockEntity;
import com.flameforge.essentialcraft5.registry.ECForceDome;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.items.IItemHandler;
import org.jetbrains.annotations.Nullable;

import java.util.function.IntSupplier;

// 开关用红石，没有按钮。半径最多 64，覆盖的区块不超过 81 块。
// 提示里的名额上限、领地结论记多久直接读配置，服务端配置进服时会发给客户端
public class ForceDomeMenu extends MachineMenu {

    public static final int EXTRA_STATUS = 0;
    public static final int EXTRA_BLOCKABLE = 1;
    public static final int EXTRA_UNCONFIRMED = 2;
    public static final int EXTRA_DENIED = 3;
    public static final int EXTRA_RADIUS = 4;
    public static final int EXTRA_OWNER_STATE = 5;
    public static final int EXTRA_COST = 6;
    public static final int EXTRA_FULL_COST = 8;
    private static final int EXTRA_COUNT = 10;

    public ForceDomeMenu(int id, Inventory playerInventory, ForceDomeBlockEntity be) {
        this(id, playerInventory, be.getBlockPos(), be.getInventory(), MachineData.server(be, extras(be)), be);
    }

    public ForceDomeMenu(int id, Inventory playerInventory, FriendlyByteBuf buf) {
        this(id, playerInventory, buf.readBlockPos(), clientHandler(ForceDomeBlockEntity.SLOTS, ForceDomeBlockEntity::slotRule),
                MachineData.client(EXTRA_COUNT), null);
    }

    private ForceDomeMenu(int id, Inventory playerInventory, BlockPos pos, IItemHandler handler, MachineData data,
                          @Nullable ForceDomeBlockEntity be) {
        super(ECForceDome.FORCE_DOME_MENU.get(), id, playerInventory, pos, data, ECForceDome.FORCE_DOME.get(), be);
        addMachineSlot(FilteredSlot.boundGem(handler, ForceDomeBlockEntity.SLOT_GEM, 152, 5));
        addPlayerInventory(playerInventory);
    }

    private static IntSupplier[] extras(ForceDomeBlockEntity be) {
        IntSupplier[] cost = MachineData.wide(be::costPerSecond);
        IntSupplier[] full = MachineData.wide(be::fullCostPerSecond);
        return new IntSupplier[] {
                () -> be.status().ordinal(),
                be::blockableChunks,
                be::unconfirmedChunks,
                be::deniedChunks,
                be::effectiveRadius,
                () -> ECProtection.ownerState(be).ordinal(),
                cost[0], cost[1],
                full[0], full[1]
        };
    }

    public ForceDomeBlockEntity.Status status() {
        return ForceDomeBlockEntity.Status.byId(data.extra(EXTRA_STATUS));
    }

    public int blockable() {
        return data.extra(EXTRA_BLOCKABLE);
    }

    public int unconfirmed() {
        return data.extra(EXTRA_UNCONFIRMED);
    }

    public int denied() {
        return data.extra(EXTRA_DENIED);
    }

    public int radius() {
        return data.extra(EXTRA_RADIUS);
    }

    public ECProtection.OwnerState ownerState() {
        int id = data.extra(EXTRA_OWNER_STATE);
        ECProtection.OwnerState[] values = ECProtection.OwnerState.values();
        return id >= 0 && id < values.length ? values[id] : ECProtection.OwnerState.NONE;
    }

    public int costPerSecond() {
        return data.extraWide(EXTRA_COST);
    }

    public int fullCostPerSecond() {
        return data.extraWide(EXTRA_FULL_COST);
    }
}
