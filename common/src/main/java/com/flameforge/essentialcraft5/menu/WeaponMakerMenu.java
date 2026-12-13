package com.flameforge.essentialcraft5.menu;

import com.flameforge.essentialcraft5.block.WeaponMakerBlock;
import com.flameforge.essentialcraft5.blockentity.WeaponMakerBlockEntity;
import com.flameforge.essentialcraft5.gun.GunType;
import com.flameforge.essentialcraft5.registry.ECWeaponMaker;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

// 原作按钮包带着客户端给的坐标，服务端直接取那个坐标的方块实体，不查距离、不查是不是开着这个界面；这里不收坐标，服务端再查一遍。
// 只有坐标打开时（开发展示厅）按客户端那一格的方块认枪种。
// 从背包 Shift 进来不按格子序号放：同一种锭能进好几类格子，狙击台一组魔力锭会整组塞进排在前面的镜材格，四样部件一样都没齐。
// 所以按用途排先后，先给每个肯收的空格各放 1 个，再轮流往同种堆里每格补 1 个：组装时每格各扣 1，几格数量齐平才能连着做几把。
public class WeaponMakerMenu extends MachineMenu {

    public static final int BUTTON_ASSEMBLE = 0;

    private static final List<List<GunType.SlotRole>> QUICK_MOVE_ORDER = List.of(
            List.of(GunType.SlotRole.CORE, GunType.SlotRole.SOUL),
            List.of(GunType.SlotRole.BASE),
            List.of(GunType.SlotRole.DEVICE),
            List.of(GunType.SlotRole.HANDLE),
            List.of(GunType.SlotRole.SCOPE_HOUSING, GunType.SlotRole.SCOPE, GunType.SlotRole.LENS_HOUSING, GunType.SlotRole.LENS),
            List.of(GunType.SlotRole.LENS_OPT, GunType.SlotRole.SCOPE_OPT));

    private final GunType gunType;
    private final IItemHandler handler;
    @Nullable
    private final WeaponMakerBlockEntity maker;
    private final int[] quickMoveOrder;

    public WeaponMakerMenu(int id, Inventory playerInventory, WeaponMakerBlockEntity be) {
        this(id, playerInventory, be.getBlockPos(), be.gunType(), be.getInventory(), MachineData.server(be), be);
    }

    public WeaponMakerMenu(int id, Inventory playerInventory, FriendlyByteBuf buf) {
        this(id, playerInventory, OpenData.read(playerInventory, buf));
    }

    private WeaponMakerMenu(int id, Inventory playerInventory, OpenData open) {
        this(id, playerInventory, open.pos(), open.type(),
                clientHandler(open.type().layout().size(), (slot, stack) -> WeaponMakerBlockEntity.slotRule(open.type(), slot, stack)),
                MachineData.client(0), null);
    }

    private WeaponMakerMenu(int id, Inventory playerInventory, BlockPos pos, GunType type, IItemHandler handler, MachineData data,
                            @Nullable WeaponMakerBlockEntity be) {
        super(ECWeaponMaker.WEAPON_MAKER_MENU.get(), id, playerInventory, pos, data, ECWeaponMaker.maker(type).get(), be);
        this.gunType = type;
        this.handler = handler;
        this.maker = be;
        for (GunType.Slot slot : type.layout().slots()) {
            addMachineSlot(slot.role() == GunType.SlotRole.OUTPUT
                    ? new OutputSlot(handler, slot.index(), slot.x(), slot.y())
                    : new SlotItemHandler(handler, slot.index(), slot.x(), slot.y()));
        }
        addPlayerInventory(playerInventory);
        this.quickMoveOrder = quickMoveOrder(type);
    }

    // 布局里的格子按序号加进菜单，菜单下标等于物品栏下标，这里才能直接用
    private static int[] quickMoveOrder(GunType type) {
        List<Integer> order = new ArrayList<>();
        for (List<GunType.SlotRole> group : QUICK_MOVE_ORDER) {
            for (GunType.Slot slot : type.layout().slots()) {
                if (group.contains(slot.role())) {
                    order.add(slot.index());
                }
            }
        }
        return order.stream().mapToInt(Integer::intValue).toArray();
    }

    public static void writeOpenData(FriendlyByteBuf buf, BlockPos pos, GunType type) {
        buf.writeBlockPos(pos);
        buf.writeByte(type.ordinal());
    }

    public GunType gunType() {
        return gunType;
    }

    public IItemHandler handler() {
        return handler;
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (!(player instanceof ServerPlayer serverPlayer) || maker == null || maker.isRemoved()) {
            return false;
        }
        // 原版 handleContainerButtonClick 已经查过这些，这里再查一遍（直接调用时也安全）
        if (id != BUTTON_ASSEMBLE || serverPlayer.isSpectator() || !stillValid(serverPlayer)) {
            return false;
        }
        return maker.assemble();
    }

    // 写回背包那一格的做法同 MachineMenu.quickMoveStack：原版 doClick 会接着再调一次，直到返回空或那一格换了东西
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (index < gunType.layout().size()) {
            return super.quickMoveStack(player, index);
        }
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        if (!moveIntoBench(stack)) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.set(stack);
        }
        if (stack.getCount() == original.getCount()) {
            return ItemStack.EMPTY;
        }
        slot.onTake(player, stack);
        return original;
    }

    private boolean moveIntoBench(ItemStack stack) {
        boolean moved = false;
        for (int index : quickMoveOrder) {
            if (stack.isEmpty()) {
                return true;
            }
            Slot target = slots.get(index);
            if (!target.hasItem() && target.mayPlace(stack) && target.getMaxStackSize(stack) > 0) {
                target.setByPlayer(stack.split(1));
                moved = true;
            }
        }
        // 先算好数量，每格只写一次
        List<Slot> targets = new ArrayList<>();
        List<Integer> counts = new ArrayList<>();
        List<Integer> limits = new ArrayList<>();
        for (int index : quickMoveOrder) {
            Slot target = slots.get(index);
            ItemStack existing = target.getItem();
            if (existing.isEmpty() || !ItemStack.isSameItemSameComponents(existing, stack) || !target.mayPlace(stack)) {
                continue;
            }
            int limit = Math.min(target.getMaxStackSize(stack), stack.getMaxStackSize());
            if (existing.getCount() < limit) {
                targets.add(target);
                counts.add(existing.getCount());
                limits.add(limit);
            }
        }
        int left = stack.getCount();
        boolean progress = true;
        while (left > 0 && progress) {
            progress = false;
            for (int i = 0; i < targets.size() && left > 0; i++) {
                if (counts.get(i) < limits.get(i)) {
                    counts.set(i, counts.get(i) + 1);
                    left--;
                    progress = true;
                }
            }
        }
        for (int i = 0; i < targets.size(); i++) {
            Slot target = targets.get(i);
            if (counts.get(i) != target.getItem().getCount()) {
                // set 而不是 setChanged：SlotItemHandler 的 setChanged 不通知物品栏（同 MachineMenu）
                target.set(target.getItem().copyWithCount(counts.get(i)));
                moved = true;
            }
        }
        stack.setCount(left);
        return moved;
    }

    private record OpenData(BlockPos pos, GunType type) {

        static OpenData read(Inventory playerInventory, FriendlyByteBuf buf) {
            BlockPos pos = buf.readBlockPos();
            GunType type = null;
            if (buf.readableBytes() > 0) {
                int ordinal = buf.readByte();
                if (ordinal >= 0 && ordinal < GunType.values().length) {
                    type = GunType.values()[ordinal];
                }
            }
            if (type == null) {
                type = playerInventory.player.level().getBlockState(pos).getBlock() instanceof WeaponMakerBlock block
                        ? block.gunType() : GunType.PISTOL;
            }
            return new OpenData(pos, type);
        }
    }
}
