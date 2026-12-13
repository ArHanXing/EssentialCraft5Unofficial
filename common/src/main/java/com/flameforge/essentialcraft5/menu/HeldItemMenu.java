package com.flameforge.essentialcraft5.menu;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.network.NetworkHooks;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

// 原作每 tick 把菜单内容写进当前手持的物品，界面不随物品离手失效：数字键把另一个过滤器换到手上，内容就写进新的那个；从副手打开写进的是主手。
// 所以手持那格换成锁定槽，数字键、F 键换不走；stillValid 按打开时的同一个对象比，被换走、丢掉、用完、切了快捷栏都立刻关界面。
// 样本变化后马上 commit 写回，不靠每 tick 写，写之前量体积，超过上限就撤销这次改动。
// 两端跑同一个 clicked（客户端预测），服务端结果由原版菜单同步回来；界面按钮走 clickMenuButton，改完调 commit()。
public abstract class HeldItemMenu extends AbstractContainerMenu {

    @FunctionalInterface
    public interface Factory {
        AbstractContainerMenu create(int id, Inventory inventory, InteractionHand hand);
    }

    protected final Inventory playerInventory;
    protected final InteractionHand hand;
    private final int heldSlot;
    private final ItemStack opened;

    protected HeldItemMenu(@Nullable MenuType<?> type, int id, Inventory inventory, InteractionHand hand) {
        super(type, id);
        this.playerInventory = inventory;
        this.hand = hand;
        this.heldSlot = hand == InteractionHand.MAIN_HAND ? inventory.selected : Inventory.SLOT_OFFHAND;
        this.opened = inventory.getItem(heldSlot);
    }

    public static void open(ServerPlayer player, InteractionHand hand, Component title, Factory factory) {
        if (player instanceof FakePlayer || player.getItemInHand(hand).isEmpty()) {
            return;
        }
        NetworkHooks.openScreen(player, new SimpleMenuProvider((id, inventory, p) -> factory.create(id, inventory, hand), title),
                buf -> buf.writeEnum(hand));
    }

    public static InteractionHand readHand(FriendlyByteBuf buf) {
        return buf.readEnum(InteractionHand.class);
    }

    public InteractionHand hand() {
        return hand;
    }

    public int heldSlot() {
        return heldSlot;
    }

    protected final ItemStack held() {
        return playerInventory.getItem(heldSlot);
    }

    // 两端都会调，写的是各自那份；只写本菜单管的数据，别的 NBT 不动。
    // commit() 先写在副本上量体积，通过了才换到手上；返回 false 时菜单撤销这次改动
    protected abstract boolean saveTo(ItemStack held);

    // 幽灵格点击后自动调，失败时撤销那次点击；模式按钮之类改了别的状态的，子类自己调，失败时自己把状态改回去
    protected final boolean commit() {
        ItemStack held = held();
        if (held.isEmpty() || !isOpenedItem(held)) {
            return false;
        }
        ItemStack probe = held.copy();
        if (!saveTo(probe)) {
            return false;
        }
        CompoundTag tag = probe.getTag();
        if (tag != null && tag.sizeInBytes() > GhostSlots.MAX_ITEM_BYTES) {
            return false;
        }
        held.setTag(tag);
        return true;
    }

    // 副手不在这 36 格里，数字键 40 靠 clicked 挡
    protected void addPlayerInventory(Inventory inventory, int x, int y) {
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addInventorySlot(inventory, col + row * 9 + 9, x + col * 18, y + row * 18);
            }
        }
        for (int col = 0; col < 9; col++) {
            addInventorySlot(inventory, col, x + col * 18, y + 58);
        }
    }

    private void addInventorySlot(Inventory inventory, int index, int x, int y) {
        addSlot(index == heldSlot ? new LockedSlot(inventory, index, x, y) : new Slot(inventory, index, x, y));
    }

    // 客户端的物品对象每次同步都会换新，不按身份比；客户端只做预测，结果以服务端为准
    private boolean isOpenedItem(ItemStack current) {
        if (playerInventory.player.level().isClientSide) {
            return !current.isEmpty();
        }
        return current == opened && !opened.isEmpty();
    }

    @Override
    public boolean stillValid(Player player) {
        return !opened.isEmpty() && player.getItemInHand(hand) == opened;
    }

    @Override
    public void clicked(int slotId, int button, ClickType type, Player player) {
        // 手持那格已经不是打开时那件（下一刻就会因 stillValid 关掉）：这期间的点击一律不理，免得写进换上来的另一件物品（原作的复制点）
        if (!isOpenedItem(held())) {
            return;
        }
        if (slotId >= 0 && slotId < slots.size() && slots.get(slotId) instanceof LockedSlot) {
            return;
        }
        if (type == ClickType.SWAP && button == heldSlot) {
            return;
        }
        List<ItemStack> before = ghostContents();
        if (GhostSlots.handleClick(this, slotId, button, type, player)) {
            if (!sameContents(before, ghostContents()) && !commit()) {
                restoreGhosts(before);
            }
            return;
        }
        super.clicked(slotId, button, type, player);
    }

    // 从背包 Shift 复制样本在 GhostSlots.handleClick 里做，这里两边都不搬
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean canDragTo(Slot slot) {
        return !(slot instanceof GhostSlot) && !(slot instanceof LockedSlot) && super.canDragTo(slot);
    }

    @Override
    public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        return !(slot instanceof GhostSlot) && !(slot instanceof LockedSlot) && super.canTakeItemForPickAll(stack, slot);
    }

    private List<ItemStack> ghostContents() {
        List<ItemStack> out = new ArrayList<>();
        for (Slot slot : slots) {
            if (slot instanceof GhostSlot) {
                out.add(slot.getItem().copy());
            }
        }
        return out;
    }

    private static boolean sameContents(List<ItemStack> a, List<ItemStack> b) {
        if (a.size() != b.size()) {
            return false;
        }
        for (int i = 0; i < a.size(); i++) {
            if (!ItemStack.matches(a.get(i), b.get(i))) {
                return false;
            }
        }
        return true;
    }

    private void restoreGhosts(List<ItemStack> before) {
        int i = 0;
        for (Slot slot : slots) {
            if (slot instanceof GhostSlot) {
                slot.set(before.get(i++));
            }
        }
    }

    // 数字键换走在 clicked 里另外挡
    public static class LockedSlot extends Slot {
        public LockedSlot(Inventory inventory, int index, int x, int y) {
            super(inventory, index, x, y);
        }

        @Override
        public boolean mayPickup(Player player) {
            return false;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return false;
        }
    }
}
