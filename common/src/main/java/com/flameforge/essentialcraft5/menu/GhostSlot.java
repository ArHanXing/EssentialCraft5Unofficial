package com.flameforge.essentialcraft5.menu;

import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.inventory.Slot;

import java.util.function.Predicate;

// 原作过滤器和合成框架的格子是普通 Slot，放进去的是真物品，格子里的东西既在 NBT 里又能取出来，能刷物品；幽灵格放样本不消耗。
// mayPickup、mayPlace 恒假，原版的点击、Shift、拖拽、双击收集、丢弃都动不了它，改样本只走 GhostSlots.handleClick
public class GhostSlot extends Slot {

    private final Predicate<ItemStack> accepts;

    public GhostSlot(Container container, int index, int x, int y) {
        this(container, index, x, y, stack -> true);
    }

    public GhostSlot(Container container, int index, int x, int y, Predicate<ItemStack> accepts) {
        super(container, index, x, y);
        this.accepts = accepts;
    }

    public boolean acceptsSample(ItemStack stack) {
        return stack.isEmpty() || accepts.test(stack);
    }

    public boolean setSample(ItemStack stack) {
        if (!acceptsSample(stack)) {
            return false;
        }
        set(GhostSlots.sampleOf(stack));
        return true;
    }

    public void clearSample() {
        set(ItemStack.EMPTY);
    }

    @Override
    public boolean mayPlace(ItemStack stack) {
        return false;
    }

    @Override
    public boolean mayPickup(Player player) {
        return false;
    }

    @Override
    public int getMaxStackSize() {
        return 1;
    }

    @Override
    public int getMaxStackSize(ItemStack stack) {
        return 1;
    }
}
