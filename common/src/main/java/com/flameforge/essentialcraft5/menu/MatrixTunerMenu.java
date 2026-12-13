package com.flameforge.essentialcraft5.menu;

import com.flameforge.essentialcraft5.blockentity.MatrixTunerBlockEntity;
import com.flameforge.essentialcraft5.registry.ECMatrixTuner;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.items.IItemHandler;
import org.jetbrains.annotations.Nullable;

import java.util.function.IntSupplier;

// 按钮不带任何参数，服务端自己判这人是不是主人或 OP
public class MatrixTunerMenu extends MachineMenu {

    public static final int BUTTON_TOGGLE = 0;

    public static final int EXTRA_STATUS = 0;
    public static final int EXTRA_PUBLIC = 1;
    public static final int EXTRA_REMAINING = 2;
    private static final int EXTRA_COUNT = 4;

    @Nullable
    private final MatrixTunerBlockEntity tuner;

    public MatrixTunerMenu(int id, Inventory playerInventory, MatrixTunerBlockEntity be) {
        this(id, playerInventory, be.getBlockPos(), be.getInventory(), MachineData.serverWithESPE(be, extras(be)), be);
    }

    public MatrixTunerMenu(int id, Inventory playerInventory, FriendlyByteBuf buf) {
        this(id, playerInventory, buf.readBlockPos(),
                clientHandler(MatrixTunerBlockEntity.SLOTS, MatrixTunerBlockEntity::slotRule),
                MachineData.clientWithESPE(EXTRA_COUNT), null);
    }

    private static IntSupplier[] extras(MatrixTunerBlockEntity be) {
        IntSupplier[] extras = new IntSupplier[EXTRA_COUNT];
        extras[EXTRA_STATUS] = () -> be.status().ordinal();
        extras[EXTRA_PUBLIC] = () -> be.isPublic() ? 1 : 0;
        System.arraycopy(MachineData.wide(be::remaining), 0, extras, EXTRA_REMAINING, 2);
        return extras;
    }

    private MatrixTunerMenu(int id, Inventory playerInventory, BlockPos pos, IItemHandler handler, MachineData data,
                            @Nullable MatrixTunerBlockEntity be) {
        super(ECMatrixTuner.MATRIX_TUNER_MENU.get(), id, playerInventory, pos, data, ECMatrixTuner.MATRIX_TUNER.get(), be);
        this.tuner = be;
        addMachineSlot(FilteredSlot.boundGem(handler, MatrixTunerBlockEntity.SLOT_GEM, 152, 44));
        addPlayerInventory(playerInventory);
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (tuner == null || !(player instanceof ServerPlayer serverPlayer) || id != BUTTON_TOGGLE) {
            return false;
        }
        if (!tuner.canToggle(serverPlayer)) {
            serverPlayer.displayClientMessage(Component.translatable("message.essentialcraft5.matrix_tuner.not_owner")
                    .withStyle(ChatFormatting.RED), true);
            return false;
        }
        tuner.setPublic(!tuner.isPublic());
        return true;
    }

    public MatrixTunerBlockEntity.Status status() {
        return MatrixTunerBlockEntity.Status.byId(data.extra(EXTRA_STATUS));
    }

    public boolean isPublic() {
        return data.extra(EXTRA_PUBLIC) != 0;
    }

    public int remaining() {
        return data.extraWide(EXTRA_REMAINING);
    }
}
