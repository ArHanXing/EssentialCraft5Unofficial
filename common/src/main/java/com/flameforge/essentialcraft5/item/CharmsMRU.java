package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.api.ECCapabilities;
import com.flameforge.essentialcraft5.api.IMRUHandlerItem;
import com.flameforge.essentialcraft5.mru.MRUDrain;
import com.flameforge.essentialcraft5.mru.MRUItemStorage;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.capabilities.ICapabilityProvider;

import java.util.List;

// 这些物品本身不是储存物品，不会被别的装备当电池抽；canAfford 是给客户端预判用的，原作没有
public final class CharmsMRU {

    // 同原作 ItemMRUGeneric.maxMRU 的默认值
    public static final int MAX_MRU = 5000;

    private CharmsMRU() {
    }

    public static ICapabilityProvider storage(ItemStack stack) {
        return new MRUItemStorage(stack, MAX_MRU, false);
    }

    public static int storedMRU(ItemStack stack) {
        IMRUHandlerItem handler = stack.getCapability(ECCapabilities.MRU_ITEM).orElse(null);
        return handler == null ? 0 : handler.getMRU();
    }

    public static void setStoredMRU(ItemStack stack, int amount) {
        stack.getCapability(ECCapabilities.MRU_ITEM).ifPresent(handler -> handler.setMRU(amount));
    }

    // 先看物品自己存的：翅膀每刻都问，自己够就不用翻背包和饰品栏。
    // 只给客户端预判用，客户端看到的 NBT 是服务端同步来的；真正扣费一律在服务端走 MRUDrain。
    public static boolean canAfford(Player player, ItemStack own, int amount) {
        return amount <= 0 || storedMRU(own) >= amount || MRUDrain.canAfford(player, own, amount);
    }

    public static void appendMRU(ItemStack stack, List<Component> tooltip) {
        stack.getCapability(ECCapabilities.MRU_ITEM).ifPresent(handler ->
                tooltip.add(Component.translatable("tooltip.essentialcraft5.mru", handler.getMRU(), handler.getMaxMRU())
                        .withStyle(ChatFormatting.GRAY)));
    }

    public static List<ItemStack> emptyAndFull(ItemStack empty) {
        ItemStack full = empty.copy();
        setStoredMRU(full, MAX_MRU);
        return List.of(empty, full);
    }

    // MRU 变化不触发重新举起的动画，同原作只在换物品时触发
    public static boolean reequip(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || !oldStack.is(newStack.getItem());
    }
}
