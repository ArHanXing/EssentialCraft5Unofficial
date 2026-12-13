package com.flameforge.essentialcraft5.menu;

import com.flameforge.essentialcraft5.demon.DemonWant;
import com.flameforge.essentialcraft5.entity.DemonEntity;
import com.flameforge.essentialcraft5.registry.ECDemon;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

// 原作的格子在恶魔身上、所有人共用，整组吃掉、成交后不清空、报酬掉地上谁都能捡；这里每人一个临时格，只收要的东西、上限为要的数量。
// 放够时服务端先扣东西再成交，报酬直接进背包；关界面或恶魔离开后退回剩下的。打开时只写恶魔的实体 id，不加网络包。
// 两样要价时按对得上、又够数的几样里最便宜的那样成交：报酬和交哪样无关，按最便宜的对玩家总是最好。
// 混合端上界面点击先过服务端插件的点击事件，插件取消了就什么都不发生。
public class DemonTradeMenu extends AbstractContainerMenu {

    // 原作唯一那格的位置
    public static final int SLOT_X = 80;
    public static final int SLOT_Y = 30;
    public static final int WANT_X = 52;
    public static final int WANT_Y = 30;
    public static final int WANT_X_FIRST = 20;
    public static final int PLAYER_INVENTORY_X = 8;
    public static final int PLAYER_INVENTORY_Y = 84;
    private static final int OFFER_SLOT = 0;

    @Nullable
    private final DemonEntity demon;
    private final Player player;
    private final SimpleContainer offer;
    /** 成交过程中又触发了格子变化（扣东西本身也是一次变化），别再进一次 */
    private boolean settling;

    public DemonTradeMenu(int id, Inventory inventory, FriendlyByteBuf buf) {
        this(id, inventory, find(inventory.player.level(), buf.readVarInt()));
    }

    public DemonTradeMenu(int id, Inventory inventory, @Nullable DemonEntity demon) {
        super(ECDemon.DEMON_TRADE_MENU.get(), id);
        this.demon = demon;
        this.player = inventory.player;
        this.offer = new SimpleContainer(1) {
            @Override
            public void setChanged() {
                super.setChanged();
                DemonTradeMenu.this.slotsChanged(this);
            }
        };
        addSlot(new OfferSlot(offer, OFFER_SLOT, SLOT_X, SLOT_Y));
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inventory, col + row * 9 + 9, PLAYER_INVENTORY_X + col * 18, PLAYER_INVENTORY_Y + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inventory, col, PLAYER_INVENTORY_X + col * 18, PLAYER_INVENTORY_Y + 58));
        }
    }

    @Nullable
    private static DemonEntity find(Level level, int entityId) {
        Entity entity = level.getEntity(entityId);
        return entity instanceof DemonEntity demon ? demon : null;
    }

    @Nullable
    public DemonEntity demon() {
        return demon;
    }

    @Nullable
    public DemonWant want() {
        return demon == null ? null : demon.want();
    }

    public List<DemonWant> wants() {
        return demon == null ? List.of() : demon.wants();
    }

    public ItemStack offered() {
        return offer.getItem(OFFER_SLOT);
    }

    @Override
    public void slotsChanged(Container container) {
        super.slotsChanged(container);
        if (container == offer && player instanceof ServerPlayer serverPlayer) {
            settle(serverPlayer);
        }
    }

    private void settle(ServerPlayer serverPlayer) {
        if (settling || demon == null || !demon.isAvailable() || !demon.canTrade(serverPlayer)) {
            return;
        }
        ItemStack stack = offer.getItem(OFFER_SLOT);
        DemonWant met = null;
        for (DemonWant want : demon.wants()) {
            if (want.matches(stack) && stack.getCount() >= want.count() && (met == null || want.count() < met.count())) {
                met = want;
            }
        }
        if (met == null) {
            return;
        }
        settling = true;
        try {
            // 先扣后给：扣掉要的数量，再让恶魔付报酬、离开
            offer.removeItem(OFFER_SLOT, met.count());
            demon.completeTrade(serverPlayer);
        } finally {
            settling = false;
        }
    }

    @Override
    public boolean stillValid(Player player) {
        if (demon == null) {
            // 客户端找不到恶魔时只画背包；服务端的菜单一定带着恶魔
            return player.level().isClientSide;
        }
        return demon.isAvailable() && demon.canTrade(player) && player.distanceToSqr(demon) <= DemonEntity.TRADE_RANGE * DemonEntity.TRADE_RANGE;
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        if (player instanceof ServerPlayer) {
            clearContainer(player, offer);
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        if (index == OFFER_SLOT) {
            if (!moveItemStackTo(stack, 1, slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else if (!slots.get(OFFER_SLOT).mayPlace(stack) || !moveItemStackTo(stack, OFFER_SLOT, OFFER_SLOT + 1, false)) {
            return ItemStack.EMPTY;
        }
        // 正好放够数时，搬的过程中投放格一变就当场成交（slotsChanged → settle），那一刻被点的这一格已经是 0 个；
        // 报酬按「先叠同种、再找第一个空格」给，可能正好放进这一格。格子里已经换成报酬时不能再清空，不然报酬就没了
        if (stack.isEmpty() && slot.getItem() == stack) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        if (stack.getCount() == original.getCount()) {
            return ItemStack.EMPTY;
        }
        slot.onTake(player, stack);
        return original;
    }

    private final class OfferSlot extends Slot {

        OfferSlot(Container container, int index, int x, int y) {
            super(container, index, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            if (demon == null || !demon.isAvailable()) {
                return false;
            }
            for (DemonWant want : wants()) {
                if (want.matches(stack)) {
                    return true;
                }
            }
            return false;
        }

        @Override
        public int getMaxStackSize() {
            int max = 1;
            for (DemonWant want : wants()) {
                max = Math.max(max, want.count());
            }
            return max;
        }

        @Override
        public int getMaxStackSize(ItemStack stack) {
            int min = Integer.MAX_VALUE;
            for (DemonWant want : wants()) {
                if (want.matches(stack)) {
                    min = Math.min(min, want.count());
                }
            }
            return Math.min(min == Integer.MAX_VALUE ? 1 : min, stack.getMaxStackSize());
        }
    }
}
