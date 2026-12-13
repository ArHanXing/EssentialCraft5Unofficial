package com.flameforge.essentialcraft5.menu;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.blockentity.MRUCoilBlockEntity;
import com.flameforge.essentialcraft5.registry.ECTesla;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.function.IntSupplier;
import java.util.function.Predicate;

// 原作 ContainerMRUCoil。0、1 号格只有主人和创造模式的人能拿放：白名单上的人能打开但只能看，
// 否则名单成员能把白名单换成只写自己名字的、让别的成员挨打，或者拿走宝石关掉线圈。
// 服务端每次按方块实体现判，客户端按同步来的标志位预测，第一次同步之前当成不能编辑；stillValid 另查访问权，从白名单上删掉的人界面随即关掉。
public class MRUCoilMenu extends MachineMenu {

    public static final int BUTTON_TOGGLE_PLAYERS = 0;

    public static final int EXTRA_STATUS = 0;
    public static final int EXTRA_RADIUS = 1;
    public static final int EXTRA_FLAGS = 2;
    public static final int EXTRA_MISMATCH_X = 3;
    public static final int EXTRA_MISMATCH_Y = 4;
    public static final int EXTRA_MISMATCH_Z = 5;
    public static final int EXTRA_COST = 6;
    private static final int EXTRA_COUNT = 8;

    public static final int FLAG_HURT_PLAYERS = 1;
    public static final int FLAG_HAS_OWNER = 1 << 1;
    public static final int FLAG_PLAYERS_ALLOWED = 1 << 2;
    public static final int FLAG_EDITABLE = 1 << 3;
    public static final int FLAG_MISMATCH = 1 << 4;
    public static final int FLAG_TRESPASSERS_ONLY = 1 << 5;

    @Nullable
    private final MRUCoilBlockEntity coil;
    private final Player player;

    public MRUCoilMenu(int id, Inventory playerInventory, MRUCoilBlockEntity be, Player player) {
        this(id, playerInventory, be.getBlockPos(), be.getInventory(), serverData(be, player), be, player);
    }

    public MRUCoilMenu(int id, Inventory playerInventory, FriendlyByteBuf buf) {
        this(id, playerInventory, buf.readBlockPos(), MachineMenu.clientHandler(MRUCoilBlockEntity.SLOTS, MRUCoilBlockEntity::slotRule),
                MachineData.client(EXTRA_COUNT), null, playerInventory.player);
    }

    private MRUCoilMenu(int id, Inventory playerInventory, BlockPos pos, IItemHandler handler, MachineData data,
                        @Nullable MRUCoilBlockEntity be, Player player) {
        super(ECTesla.MRU_COIL_MENU.get(), id, playerInventory, pos, data, ECTesla.MRU_COIL.get(), be);
        this.coil = be;
        this.player = player;
        EditorSlot gem = new EditorSlot(this, handler, MRUCoilBlockEntity.SLOT_GEM, 108, 23,
                stack -> MRUCoilBlockEntity.slotRule(MRUCoilBlockEntity.SLOT_GEM, stack));
        gem.setBackground(InventoryMenu.BLOCK_ATLAS, EssentialCraft5.id("item/elemental/drop_air"));
        addMachineSlot(gem);
        addMachineSlot(new EditorSlot(this, handler, MRUCoilBlockEntity.SLOT_LIST, 140, 41,
                stack -> MRUCoilBlockEntity.slotRule(MRUCoilBlockEntity.SLOT_LIST, stack)));
        addPlayerInventory(playerInventory);
    }

    private static MachineData serverData(MRUCoilBlockEntity be, Player player) {
        IntSupplier[] cost = MachineData.wide(be::mruPerHit);
        return MachineData.server(be,
                () -> be.status().ordinal(),
                be::radius,
                () -> flags(be, player),
                () -> offset(be, 0),
                () -> offset(be, 1),
                () -> offset(be, 2),
                cost[0],
                cost[1]);
    }

    private static int flags(MRUCoilBlockEntity be, Player player) {
        int flags = 0;
        if (be.hurtPlayersEnabled()) {
            flags |= FLAG_HURT_PLAYERS;
        }
        if (ECProtection.owner(be) != null) {
            flags |= FLAG_HAS_OWNER;
        }
        if (MRUCoilBlockEntity.playersAllowedByConfig()) {
            flags |= FLAG_PLAYERS_ALLOWED;
        }
        if (be.canEdit(player)) {
            flags |= FLAG_EDITABLE;
        }
        if (be.mismatchOffset() != null) {
            flags |= FLAG_MISMATCH;
        }
        if (be.trespassersOnly()) {
            flags |= FLAG_TRESPASSERS_ONLY;
        }
        return flags;
    }

    private static int offset(MRUCoilBlockEntity be, int axis) {
        BlockPos off = be.mismatchOffset();
        if (off == null) {
            return 0;
        }
        int value = axis == 0 ? off.getX() : axis == 1 ? off.getY() : off.getZ();
        return Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, value));
    }

    @Nullable
    public MRUCoilBlockEntity.Status status() {
        int id = data.extra(EXTRA_STATUS);
        MRUCoilBlockEntity.Status[] values = MRUCoilBlockEntity.Status.values();
        return id >= 0 && id < values.length ? values[id] : null;
    }

    public int radius() {
        return data.extra(EXTRA_RADIUS);
    }

    public boolean hasFlag(int flag) {
        return (data.extra(EXTRA_FLAGS) & flag) != 0;
    }

    @Nullable
    public BlockPos mismatchPos() {
        if (!hasFlag(FLAG_MISMATCH)) {
            return null;
        }
        return pos.offset(data.extra(EXTRA_MISMATCH_X), data.extra(EXTRA_MISMATCH_Y), data.extra(EXTRA_MISMATCH_Z));
    }

    public int mruPerHit() {
        return data.extraWide(EXTRA_COST);
    }

    public boolean canEditSlots() {
        return coil != null ? coil.canEdit(player) : hasFlag(FLAG_EDITABLE);
    }

    @Override
    public boolean stillValid(Player player) {
        return super.stillValid(player) && (coil == null || coil.canView(player));
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (!canEditSlots()) {
            // 不能编辑的人：机器格里的拿不出来；背包里的也不往机器格里塞（mayPlace 本来就挡，这里整个跳过，省得白算）
            return ItemStack.EMPTY;
        }
        return super.quickMoveStack(player, index);
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (coil == null || player.level().isClientSide) {
            return false;
        }
        if (id != BUTTON_TOGGLE_PLAYERS || !coil.canEdit(player)) {
            return false;
        }
        coil.setHurtPlayers(!coil.hurtPlayersEnabled());
        return true;
    }

    public static final class EditorSlot extends FilteredSlot {
        private final MRUCoilMenu menu;

        EditorSlot(MRUCoilMenu menu, IItemHandler handler, int index, int x, int y, Predicate<ItemStack> filter) {
            super(handler, index, x, y, filter);
            this.menu = menu;
        }

        @Override
        public boolean mayPlace(@NotNull ItemStack stack) {
            return menu.canEditSlots() && super.mayPlace(stack);
        }

        @Override
        public boolean mayPickup(Player player) {
            return menu.canEditSlots() && super.mayPickup(player);
        }
    }
}
