package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.api.ECCapabilities;
import com.flameforge.essentialcraft5.api.IMRUHandlerItem;
import com.flameforge.essentialcraft5.mru.MRUDrain;
import com.flameforge.essentialcraft5.mru.MRUItemStorage;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import org.jetbrains.annotations.Nullable;

import java.util.List;

// 自带的 MRU 不算储存物品，不会被别的物品当电池抽。
// 三把矩阵武器是 SwordItem 继承不了，共用这里的静态方法。
public class MRUStaffItem extends Item implements CreativeVariants {

    /** 原作 ItemMRUGeneric.maxMRU 的默认值 */
    public static final int MAX_MRU = 5000;

    public MRUStaffItem(Properties properties) {
        super(properties);
    }

    @Override
    public @Nullable ICapabilityProvider initCapabilities(ItemStack stack, @Nullable CompoundTag nbt) {
        return new MRUItemStorage(stack, MAX_MRU);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        mruTooltip(stack, tooltip);
        addUsage(stack, tooltip);
    }

    protected void addUsage(ItemStack stack, List<Component> tooltip) {
    }

    // 同原作 ItemMRUGeneric，只在换物品时重新举起
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || !oldStack.is(newStack.getItem());
    }

    @Override
    public List<ItemStack> creativeVariants() {
        return variants(this);
    }

    public static void mruTooltip(ItemStack stack, List<Component> tooltip) {
        stack.getCapability(ECCapabilities.MRU_ITEM).ifPresent(handler ->
                tooltip.add(Component.translatable("tooltip.essentialcraft5.mru", handler.getMRU(), handler.getMaxMRU())
                        .withStyle(ChatFormatting.GRAY)));
    }

    public static Component usage(String key, Object... args) {
        return Component.translatable(key, args).withStyle(ChatFormatting.DARK_GRAY);
    }

    public static List<ItemStack> variants(Item item) {
        return List.of(new ItemStack(item), full(item));
    }

    public static ItemStack full(Item item) {
        ItemStack full = new ItemStack(item);
        full.getCapability(ECCapabilities.MRU_ITEM).ifPresent(handler -> handler.setMRU(handler.getMaxMRU()));
        return full;
    }

    public static int storedMRU(ItemStack stack) {
        return stack.getCapability(ECCapabilities.MRU_ITEM).map(IMRUHandlerItem::getMRU).orElse(0);
    }

    // 判断和 MRUDrain.playerUseMRU 完全一样，只是不扣；同一 tick 里先查、做完再扣，中间没有别的东西动 MRU，扣费一定成功
    public static boolean canAfford(Player player, ItemStack stack, int amount) {
        return MRUDrain.canAfford(player, stack, amount);
    }

    public static void tellNoMRU(Player player, int cost) {
        player.displayClientMessage(Component.translatable("message.essentialcraft5.staffs.no_mru", cost).withStyle(ChatFormatting.RED), true);
    }

    public static void tellNoPermission(Player player) {
        player.displayClientMessage(Component.translatable("message.essentialcraft5.no_permission").withStyle(ChatFormatting.RED), true);
    }
}
