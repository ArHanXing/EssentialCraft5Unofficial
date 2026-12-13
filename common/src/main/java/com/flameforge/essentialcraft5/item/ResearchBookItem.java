package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.client.guide.GuideClient;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import org.jetbrains.annotations.Nullable;

import java.util.List;

// 旧存档里带 tier 的书读进来照样能用，NBT 不再读取。
// 潜行右键对着方块时原版跳过方块自己的右键直接走到 use，所以潜行右键机器查的是机器本身。
public class ResearchBookItem extends Item {

    public ResearchBookItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) {
            boolean sneaking = player.isShiftKeyDown();
            DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> GuideClient.useBook(sneaking));
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.essentialcraft5.research_book.use").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.essentialcraft5.research_book.sneak").withStyle(ChatFormatting.DARK_GRAY));
        // 和 Screen.hasControlDown 一致：Mac 上是 Cmd（Util 是两端都有的类，不碰客户端的 Minecraft.ON_OSX）
        String ctrl = Util.getPlatform() == Util.OS.OSX ? "Cmd" : "Ctrl";
        tooltip.add(Component.translatable("tooltip.essentialcraft5.research_book.ctrl", ctrl).withStyle(ChatFormatting.DARK_GRAY));
        // 查阅键是客户端的按键绑定，默认不绑定；玩家自己绑了才写出来
        Component key = DistExecutor.unsafeCallWhenOn(Dist.CLIENT, () -> GuideClient::lookupKeyName);
        if (key != null) {
            tooltip.add(Component.translatable("tooltip.essentialcraft5.research_book.lookup", key).withStyle(ChatFormatting.DARK_GRAY));
        }
    }
}
